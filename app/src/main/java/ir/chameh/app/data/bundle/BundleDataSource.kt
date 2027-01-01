package ir.chameh.app.data.bundle

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Typed bundle failure. The kind decides the pipeline behaviour (issue #79 fallback matrix):
 * - [Kind.FALLBACK]: the bundle source is simply unavailable (manifest missing/unreachable), so
 *   the download continues through the Ganjoor API exactly as before.
 * - [Kind.TRANSIENT]: a chosen bundle could not be downloaded right now (network cut, HTTP
 *   404/408/429/5xx); WorkManager retries the task and no API fallback happens inside the task.
 * - [Kind.PERMANENT]: integrity or format violation (SHA-256, schema, license, counts, caps);
 *   nothing is imported and there is no silent fallback.
 */
class BundleException(
  val kind: Kind,
  message: String,
  cause: Throwable? = null,
) : Exception(message, cause) {
  enum class Kind {
    FALLBACK,
    TRANSIENT,
    PERMANENT,
  }
}

/** Counts of the filtered staging file, plus the compressed bytes actually downloaded. */
data class StagedBundle(
  val collections: Int,
  val poems: Int,
  val verses: Int,
  val downloadedBytes: Long,
)

/**
 * Abstraction over the versioned bundle source. Implementations only stage a filtered NDJSON
 * file in the exact format the existing import pipeline already verifies; they never write to
 * Room directly, so the transactional `verifyAndBuildBundle` + `importPoetBundle` path and its
 * `(sourceType = "ganjoor", sourceId)` in-place updates (and therefore bookmarks) are shared
 * with the API path.
 */
interface BundleDataSource {
  suspend fun fetchManifest(): Result<BundleManifest>

  suspend fun stagePoetBundle(
    entry: BundlePoetEntry,
    selectedCatIds: Set<Int>,
    stagingFile: File,
    isCancelled: suspend () -> Boolean,
    onDownloadedBytes: suspend (Long) -> Unit = {},
  ): Result<StagedBundle>
}

/**
 * OkHttp implementation streaming the gzip bundle to a temp file next to the staging file,
 * verifying size and SHA-256 while downloading, then gunzipping and filtering by the selected
 * catIds into the staging file with full structure/count validation against the manifest entry.
 */
class OkHttpBundleDataSource(
  private val client: OkHttpClient,
  baseUrl: String,
  private val moshi: Moshi,
  private val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
  private val retryDelayMillis: Long = DEFAULT_RETRY_DELAY_MILLIS,
) : BundleDataSource {

  private val normalizedBaseUrl: String = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

  init {
    require(maxAttempts in 1..MAX_ATTEMPTS_CAP) { "maxAttempts out of range" }
    require(retryDelayMillis >= 0) { "retryDelayMillis must not be negative" }
  }

  override suspend fun fetchManifest(): Result<BundleManifest> =
    withContext(Dispatchers.IO) {
      var lastFailure: BundleException? = null
      for (attempt in 1..maxAttempts) {
        currentCoroutineContext().ensureActive()
        try {
          return@withContext Result.success(downloadManifestOnce())
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (error: BundleException) {
          if (error.kind == BundleException.Kind.PERMANENT) {
            return@withContext Result.failure(error)
          }
          lastFailure = error
          if (attempt < maxAttempts) {
            delay(retryDelayMillis * attempt)
          }
        }
      }
      // Manifest unavailable after bounded retries: the API remains the fallback, whatever the
      // transport failure was. Permanent integrity failures returned earlier never reach here.
      Result.failure(
        BundleException(
          BundleException.Kind.FALLBACK,
          lastFailure?.message ?: "فهرست بسته‌های داده در دسترس نیست.",
          lastFailure,
        ),
      )
    }

  private suspend fun downloadManifestOnce(): BundleManifest {
    val request = Request.Builder().url(normalizedBaseUrl + MANIFEST_FILE_NAME).get().build()
    val bodyBytes =
      executeCancellable(request) { response ->
        if (!response.isSuccessful) {
          throw BundleException(
            BundleException.Kind.FALLBACK,
            "فهرست بسته‌های داده در دسترس نیست (کد ${response.code}).",
          )
        }
        val body = response.body ?: throw fallback("پاسخ فهرست بسته‌های داده خالی است.")
        readBounded(body.byteStream(), BundleManifestValidator.MAX_MANIFEST_BYTES)
          ?: throw permanent("فهرست بسته‌های داده بیش از حد بزرگ است.")
      }
    val manifest =
      try {
        moshi.adapter(BundleManifest::class.java).fromJson(String(bodyBytes, StandardCharsets.UTF_8))
      } catch (error: JsonDataException) {
        throw permanent("ساختار فهرست بسته‌های داده معتبر نیست.", error)
      } catch (error: IOException) {
        throw permanent("ساختار فهرست بسته‌های داده خوانا نیست.", error)
      } ?: throw permanent("ساختار فهرست بسته‌های داده معتبر نیست.")
    BundleManifestValidator.validate(manifest)?.let { message ->
      throw permanent(message)
    }
    return manifest
  }

  override suspend fun stagePoetBundle(
    entry: BundlePoetEntry,
    selectedCatIds: Set<Int>,
    stagingFile: File,
    isCancelled: suspend () -> Boolean,
    onDownloadedBytes: suspend (Long) -> Unit,
  ): Result<StagedBundle> =
    withContext(Dispatchers.IO) {
      val stagingDir = stagingFile.absoluteFile.parentFile
        ?: return@withContext Result.failure(permanent("مسیر فایل موقت دریافت معتبر نیست."))
      if (!stagingDir.exists()) {
        stagingDir.mkdirs()
      }
      val partFile = File(stagingDir, stagingFile.nameWithoutExtension + PART_SUFFIX)
      requireInsideDirectory(stagingDir, partFile)
      requireInsideDirectory(stagingDir, stagingFile)

      try {
        var lastFailure: BundleException? = null
        var downloadedBytes = -1L
        for (attempt in 1..maxAttempts) {
          currentCoroutineContext().ensureActive()
          checkNotCancelled(isCancelled)
          try {
            downloadedBytes = downloadBundleOnce(entry, partFile, isCancelled, onDownloadedBytes)
            break
          } catch (cancelled: CancellationException) {
            throw cancelled
          } catch (error: BundleException) {
            if (error.kind != BundleException.Kind.TRANSIENT) {
              throw error
            }
            lastFailure = error
            if (attempt < maxAttempts) {
              delay(retryDelayMillis * attempt)
            }
          }
        }
        if (downloadedBytes < 0) {
          throw lastFailure
            ?: BundleException(BundleException.Kind.TRANSIENT, "دریافت بستهٔ داده ناموفق بود.")
        }
        val counts = filterBundle(entry, selectedCatIds, partFile, stagingFile, isCancelled)
        Result.success(
          StagedBundle(
            collections = counts.collections,
            poems = counts.poems,
            verses = counts.verses,
            downloadedBytes = downloadedBytes,
          ),
        )
      } catch (cancelled: CancellationException) {
        stagingFile.delete()
        throw cancelled
      } catch (error: BundleException) {
        stagingFile.delete()
        Result.failure(error)
      } catch (error: Exception) {
        stagingFile.delete()
        Result.failure(
          BundleException(
            BundleException.Kind.TRANSIENT,
            "خطای غیرمنتظره در دریافت بستهٔ داده رخ داد.",
            error,
          ),
        )
      } finally {
        partFile.delete()
      }
    }

  /** Downloads the gzip file, verifying exact size and SHA-256 before returning its byte count. */
  private suspend fun downloadBundleOnce(
    entry: BundlePoetEntry,
    partFile: File,
    isCancelled: suspend () -> Boolean,
    onDownloadedBytes: suspend (Long) -> Unit,
  ): Long {
    // entry.file was validated as exactly "<slug>.ndjson.gz"; it is appended to the fixed base
    // and never interpreted as a path or absolute URL from the manifest.
    val request = Request.Builder().url(normalizedBaseUrl + entry.file).get().build()
    return executeCancellable(request) { response ->
      if (!response.isSuccessful) {
        val kind =
          if (response.code == 404 || response.code == 408 || response.code == 429 ||
            response.code >= 500
          ) {
            BundleException.Kind.TRANSIENT
          } else {
            BundleException.Kind.PERMANENT
          }
        throw BundleException(
          kind,
          "دریافت بستهٔ دادهٔ شاعر ناموفق بود (کد ${response.code}).",
        )
      }
      val body = response.body ?: throw transient("پاسخ دریافت بستهٔ داده خالی است.")
      val digest = MessageDigest.getInstance("SHA-256")
      var total = 0L
      body.byteStream().use { input ->
        BufferedOutputStream(FileOutputStream(partFile, false)).use { output ->
          val buffer = ByteArray(BUFFER_SIZE)
          while (true) {
            checkNotCancelled(isCancelled)
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > entry.bytes || total > BundleManifestValidator.MAX_BUNDLE_BYTES) {
              throw permanent("اندازهٔ بستهٔ دادهٔ دریافت‌شده با فهرست هم‌خوانی ندارد.")
            }
            digest.update(buffer, 0, read)
            output.write(buffer, 0, read)
            onDownloadedBytes(total)
          }
        }
      }
      if (total != entry.bytes) {
        throw permanent("اندازهٔ بستهٔ دادهٔ دریافت‌شده با فهرست هم‌خوانی ندارد.")
      }
      val actualSha = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
      if (actualSha != entry.sha256) {
        throw permanent("اثر انگشت SHA-256 بستهٔ داده معتبر نیست و بسته وارد نشد.")
      }
      total
    }
  }

  /**
   * Gunzips [partFile], validates every record and the manifest counts over the whole bundle,
   * and writes only the meta record plus the selected collections/poems to [stagingFile] in the
   * existing staging NDJSON format. Returns the post-filter counts.
   */
  private suspend fun filterBundle(
    entry: BundlePoetEntry,
    selectedCatIds: Set<Int>,
    partFile: File,
    stagingFile: File,
    isCancelled: suspend () -> Boolean,
  ): StagedBundle {
    var metaSeen = false
    val seenCollectionIds = HashSet<Int>()
    val seenPoemIds = HashSet<Int>()
    val selectedPoemCounts = HashMap<Int, Int>()
    var totalCollections = 0
    var totalPoems = 0
    var totalVerses = 0
    var stagedCollections = 0
    var stagedPoems = 0
    var stagedVerses = 0

    try {
      FileInputStream(partFile).use { fileInput ->
        val counting = CountingInputStream(GZIPInputStream(fileInput))
        val reader =
          BufferedReader(InputStreamReader(counting, StandardCharsets.UTF_8), BUFFER_SIZE)
        OutputStreamWriter(FileOutputStream(stagingFile, false), StandardCharsets.UTF_8)
          .buffered()
          .use { writer ->
            while (true) {
              checkNotCancelled(isCancelled)
              if (counting.count > entry.uncompressedBytes ||
                counting.count > BundleManifestValidator.MAX_UNCOMPRESSED_BYTES
              ) {
                throw permanent("اندازهٔ بازشدهٔ بستهٔ داده با فهرست هم‌خوانی ندارد.")
              }
              val line = readLineBounded(reader) ?: break
              if (line.isBlank()) {
                throw permanent("رکورد خالی در بستهٔ داده یافت شد.")
              }
              val record =
                try {
                  JSONObject(line)
                } catch (error: Exception) {
                  throw permanent("ساختار یکی از رکوردهای بستهٔ داده معتبر نیست.", error)
                }
              when (record.optString("type", "")) {
                "meta" -> {
                  if (metaSeen || totalCollections > 0 || totalPoems > 0) {
                    throw permanent("ابردادهٔ شاعر در بستهٔ داده تکراری یا جابه‌جا است.")
                  }
                  if (record.optInt("ganjoorId", -1) != entry.ganjoorId ||
                    record.optString("slug", "") != entry.slug ||
                    record.optString("name", "").isBlank()
                  ) {
                    throw permanent("مشخصات شاعر در بستهٔ داده با فهرست هم‌خوانی ندارد.")
                  }
                  metaSeen = true
                  writer.write(line)
                  writer.newLine()
                }
                "collection" -> {
                  if (!metaSeen) {
                    throw permanent("بستهٔ داده پیش از ابردادهٔ شاعر آغاز شده است.")
                  }
                  val catId = record.optInt("catId", -1)
                  if (catId <= 0 || record.optString("title", "").isBlank() ||
                    record.optString("slug", "").isBlank()
                  ) {
                    throw permanent("مشخصات یکی از مجموعه‌ها در بستهٔ داده ناقص است.")
                  }
                  if (!seenCollectionIds.add(catId)) {
                    throw permanent("مجموعهٔ تکراری در بستهٔ داده یافت شد.")
                  }
                  totalCollections++
                  if (catId in selectedCatIds) {
                    stagedCollections++
                    writer.write(line)
                    writer.newLine()
                  }
                }
                "poem" -> {
                  val catId = record.optInt("catId", -1)
                  val poemId = record.optInt("poemId", -1)
                  if (catId !in seenCollectionIds) {
                    throw permanent("شعر در بستهٔ داده به مجموعه‌ای نامشخص ارجاع دارد.")
                  }
                  if (poemId <= 0 || record.optString("title", "").isBlank() ||
                    record.optString("slug", "").isBlank()
                  ) {
                    throw permanent("مشخصات یکی از اشعار در بستهٔ داده ناقص است.")
                  }
                  if (!seenPoemIds.add(poemId)) {
                    throw permanent("شعر تکراری در بستهٔ داده یافت شد.")
                  }
                  val verses = record.optJSONArray("verses")
                    ?: throw permanent("یکی از اشعار بستهٔ داده فاقد ابیات است.")
                  if (verses.length() == 0) {
                    throw permanent("یکی از اشعار بستهٔ داده بدون بیت است.")
                  }
                  for (index in 0 until verses.length()) {
                    val verse = verses.optJSONObject(index)
                      ?: throw permanent("ساختار بیت در بستهٔ داده معتبر نیست.")
                    if (verse.optInt("p", -1) != index || verse.optString("t", "").isBlank()) {
                      throw permanent("ترتیب یا متن بیت در بستهٔ داده معتبر نیست.")
                    }
                  }
                  totalPoems++
                  totalVerses += verses.length()
                  if (catId in selectedCatIds) {
                    stagedPoems++
                    stagedVerses += verses.length()
                    selectedPoemCounts[catId] = (selectedPoemCounts[catId] ?: 0) + 1
                    writer.write(line)
                    writer.newLine()
                  }
                }
                else -> throw permanent("رکورد ناشناخته در بستهٔ داده مشاهده شد.")
              }
            }
          }
        // Drain to EOF so the gzip CRC/trailer is validated and every decompressed byte the
        // reader buffered is accounted; then require the exact uncompressed size from the
        // manifest (also the zip-bomb guard, together with the in-loop cap above).
        val drain = ByteArray(BUFFER_SIZE)
        while (true) {
          val read = counting.read(drain)
          if (read < 0) break
          if (counting.count > entry.uncompressedBytes ||
            counting.count > BundleManifestValidator.MAX_UNCOMPRESSED_BYTES
          ) {
            throw permanent("اندازهٔ بازشدهٔ بستهٔ داده با فهرست هم‌خوانی ندارد.")
          }
        }
        if (counting.count != entry.uncompressedBytes) {
          throw permanent("اندازهٔ بازشدهٔ بستهٔ داده با فهرست هم‌خوانی ندارد.")
        }
      }
    } catch (error: BundleException) {
      throw error
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: IOException) {
      throw permanent("بستهٔ دادهٔ فشرده قابل بازکردن یا خواندن نیست.", error)
    }

    if (!metaSeen) {
      throw permanent("ابردادهٔ شاعر در بستهٔ داده وجود ندارد.")
    }
    if (totalCollections != entry.collections || totalPoems != entry.poems ||
      totalVerses != entry.verses
    ) {
      throw permanent("شمارش رکوردهای بستهٔ داده با فهرست هم‌خوانی ندارد.")
    }
    val missingSelections = selectedCatIds - seenCollectionIds
    if (missingSelections.isNotEmpty()) {
      throw permanent("برخی مجموعه‌های انتخاب‌شده در بستهٔ داده یافت نشدند.")
    }
    if (selectedCatIds.any { (selectedPoemCounts[it] ?: 0) == 0 }) {
      throw permanent("برخی مجموعه‌های انتخاب‌شده در بستهٔ داده فاقد شعر هستند.")
    }
    if (stagedPoems == 0 || stagedCollections == 0) {
      throw permanent("مجموعه‌های انتخاب‌شده فاقد شعر معتبر برای دریافت هستند.")
    }
    if (stagedPoems > BundleManifestValidator.MAX_POEMS_PER_POET) {
      throw permanent("تعداد اشعار این درخواست از سقف مجاز ایمن فراتر است.")
    }
    return StagedBundle(stagedCollections, stagedPoems, stagedVerses, downloadedBytes = 0L)
  }

  /**
   * Executes [request] blocking on the IO dispatcher, cancelling the OkHttp call when the
   * coroutine is cancelled, and maps transport failures through [mapTransportFailure].
   */
  private suspend fun <T> executeCancellable(
    request: Request,
    block: suspend (okhttp3.Response) -> T,
  ): T {
    val call = client.newCall(request)
    val handle =
      currentCoroutineContext()[kotlinx.coroutines.Job]?.invokeOnCompletion { cause ->
        if (cause is CancellationException) {
          call.cancel()
        }
      }
    var response: okhttp3.Response? = null
    try {
      response = call.execute()
      return block(response)
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: BundleException) {
      throw error
    } catch (error: IOException) {
      currentCoroutineContext().ensureActive()
      throw mapTransportFailure(error)
    } finally {
      response?.close()
      handle?.dispose()
    }
  }

  private fun mapTransportFailure(error: IOException): BundleException =
    when (error) {
      is SocketTimeoutException ->
        BundleException(
          BundleException.Kind.TRANSIENT,
          "پاسخ سرور بسته‌های داده بیش از حد طول کشید.",
          error,
        )
      else ->
        BundleException(
          BundleException.Kind.TRANSIENT,
          "اتصال به سرور بسته‌های داده برقرار نشد.",
          error,
        )
    }

  private suspend fun checkNotCancelled(isCancelled: suspend () -> Boolean) {
    currentCoroutineContext().ensureActive()
    if (isCancelled()) {
      throw CancellationException("Bundle download cancelled")
    }
  }

  private fun readBounded(input: InputStream, maxBytes: Long): ByteArray? =
    input.use { stream ->
      val output = java.io.ByteArrayOutputStream()
      val buffer = ByteArray(BUFFER_SIZE)
      var total = 0L
      while (true) {
        val read = stream.read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) return null
        output.write(buffer, 0, read)
      }
      output.toByteArray()
    }

  /** Reads one NDJSON line with a hard length cap so a hostile bundle cannot exhaust memory. */
  private fun readLineBounded(reader: BufferedReader): String? {
    val builder = StringBuilder()
    var any = false
    while (true) {
      val char = reader.read()
      if (char < 0) {
        return if (any) builder.toString() else null
      }
      any = true
      if (char == '\n'.code) {
        return builder.toString().removeSuffix("\r")
      }
      builder.append(char.toChar())
      if (builder.length > MAX_LINE_CHARS) {
        throw permanent("یکی از رکوردهای بستهٔ داده بیش از حد بلند است.")
      }
    }
  }

  private fun requireInsideDirectory(directory: File, file: File) {
    val dirCanonical = directory.canonicalPath
    val fileCanonical = file.canonicalPath
    require(fileCanonical.startsWith(dirCanonical + File.separator)) {
      "Unsafe bundle staging path"
    }
  }

  private fun fallback(message: String) = BundleException(BundleException.Kind.FALLBACK, message)

  private fun transient(message: String) = BundleException(BundleException.Kind.TRANSIENT, message)

  private fun permanent(message: String, cause: Throwable? = null) =
    BundleException(BundleException.Kind.PERMANENT, message, cause)

  private class CountingInputStream(
    private val delegate: InputStream,
  ) : InputStream() {
    var count: Long = 0L
      private set

    override fun read(): Int {
      val value = delegate.read()
      if (value >= 0) count++
      return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
      val read = delegate.read(buffer, offset, length)
      if (read > 0) count += read
      return read
    }

    override fun close() = delegate.close()
  }

  companion object {
    const val MANIFEST_FILE_NAME = "manifest.json"
    private const val PART_SUFFIX = ".ndjson.gz.part"
    private const val BUFFER_SIZE = 64 * 1024
    private const val MAX_LINE_CHARS = 8 * 1024 * 1024
    private const val DEFAULT_MAX_ATTEMPTS = 2
    private const val MAX_ATTEMPTS_CAP = 3
    private const val DEFAULT_RETRY_DELAY_MILLIS = 1_000L
  }
}
