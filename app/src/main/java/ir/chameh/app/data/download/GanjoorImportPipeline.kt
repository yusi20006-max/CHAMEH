package ir.chameh.app.data.download

import ir.chameh.app.data.bundle.BundleDataSource
import ir.chameh.app.data.bundle.BundleException
import ir.chameh.app.data.bundle.BundleVersionRecord
import ir.chameh.app.data.bundle.BundleVersionStore
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.mapper.decodeCollectionSelections
import ir.chameh.app.data.remote.GanjoorMappers
import ir.chameh.app.domain.model.CollectionImportBundle
import ir.chameh.app.domain.model.DownloadCollectionSelection
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.GanjoorSourceMetadata
import ir.chameh.app.domain.model.PoemImportBundle
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.RemoteError
import ir.chameh.app.domain.model.RemotePoemSummary
import ir.chameh.app.domain.model.RemotePoetSummary
import ir.chameh.app.domain.model.VerseImportInput
import ir.chameh.app.domain.repository.GanjoorRepository
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

/**
 * Staged Ganjoor download, integrity verification, and atomic Room import pipeline.
 *
 * When a [BundleDataSource] is injected (feature flag on; off by default, issue #79) and the
 * poet is present in the bundle manifest, phases 1-3 are replaced by a verified bundle download
 * filtered into the same staging file. Verification, the transactional import, and the
 * `(sourceType = "ganjoor", sourceId)` in-place update semantics are shared, so bookmarks
 * survive an API-to-bundle switch. A missing/unreachable manifest or a poet outside the
 * manifest falls back to the API phases below; integrity failures never fall back silently.
 *
 * Execution phases:
 * 1. Fetch & validate poet metadata and recursively traverse selected collections (cycle-safe).
 * 2. Download each poem sequentially while checking cancellation and streaming validated records
 *    to an isolated temp staging file under private app storage.
 * 3. Re-read and verify the complete staged payload structure, counts, ordering, and uniqueness.
 * 4. Commit via [LibraryRepository.importPoetBundle] inside a single atomic Room transaction.
 * 5. Delete staging temp files unconditionally in `finally` regardless of outcome.
 */
class GanjoorImportPipeline(
  private val cacheRootDir: File,
  private val database: ChamehDatabase,
  private val ganjoorRepository: GanjoorRepository,
  private val libraryRepository: LibraryRepository,
  private val clock: () -> Long = { System.currentTimeMillis() },
  private val bundleDataSource: BundleDataSource? = null,
  private val bundleVersionStore: BundleVersionStore? = null,
) : DownloadTaskExecutor {

  private val taskDao = database.downloadTaskDao()

  override suspend fun execute(
    taskId: String,
    isCancelled: () -> Boolean,
  ): DownloadExecutionOutcome {
    val task =
      taskDao.getById(taskId)
        ?: return DownloadExecutionOutcome.PermanentFailure("وظیفهٔ دریافت در پایگاه داده یافت نشد.")

    val selections = decodeCollectionSelections(task.selectedCollectionsJson)
    if (selections.isEmpty()) {
      return DownloadExecutionOutcome.PermanentFailure("هیچ مجموعهٔ معتبری برای دریافت ثبت نشده است.")
    }

    val stagingDir = File(cacheRootDir, STAGING_DIR_NAME)
    val stagingFile = resolveSafeStagingFile(stagingDir = stagingDir, taskId = taskId)

    try {
      suspend fun checkCancelled(): Boolean {
        currentCoroutineContext().ensureActive()
        if (isCancelled()) return true
        val latestStatus = taskDao.getById(taskId)?.status
        return latestStatus == DownloadStatus.CANCELLED.name
      }

      if (checkCancelled()) {
        return DownloadExecutionOutcome.Cancelled
      }

      taskDao.updateProgress(
        taskId = taskId,
        status = DownloadStatus.DOWNLOADING.name,
        processedCollections = 0,
        totalCollections = selections.size,
        processedPoems = 0,
        totalPoems = 0,
        processedVerses = 0,
        payloadBytes = 0L,
        updatedAt = clock(),
      )

      // Bundle path (issue #79): only when injected by the feature flag. A null outcome means
      // "fall back to the API phases"; any non-null outcome is final for this task.
      val bundleSource = bundleDataSource
      if (bundleSource != null) {
        val bundleOutcome =
          tryBundleDownload(
            bundleSource = bundleSource,
            taskId = taskId,
            ganjoorPoetId = task.ganjoorPoetId,
            selections = selections,
            stagingFile = stagingFile,
            checkCancelled = ::checkCancelled,
          )
        if (bundleOutcome != null) {
          return bundleOutcome
        }
        if (checkCancelled()) {
          return DownloadExecutionOutcome.Cancelled
        }
      }

      // Phase 1: Remote poet metadata
      val poetDetail =
        ganjoorRepository.fetchPoetDetail(task.ganjoorPoetId).getOrElse { error ->
          return mapThrowableToOutcome(error)
        }
      val remotePoet = poetDetail.poet

      if (checkCancelled()) {
        return DownloadExecutionOutcome.Cancelled
      }

      // Phase 2: Recursive cycle-safe discovery across selected categories
      val discoveredCollections = ArrayList<DiscoveredCollection>(selections.size)
      val seenCollectionIds = HashSet<Int>()

      for ((collectionIndex, selection) in selections.withIndex()) {
        if (checkCancelled()) {
          return DownloadExecutionOutcome.Cancelled
        }
        if (!seenCollectionIds.add(selection.ganjoorCatId)) {
          continue
        }

        val detailNode =
          poetDetail.collections.firstOrNull { it.ganjoorCatId == selection.ganjoorCatId }

        val poems =
          if (selection.isDirectRootPoems) {
            val rootTree =
              ganjoorRepository.fetchCategory(selection.ganjoorCatId, includePoems = true)
                .getOrElse { error -> return mapThrowableToOutcome(error) }
            dedupePoems(rootTree.poems)
          } else {
            traverseCategoryTree(
              rootCatId = selection.ganjoorCatId,
              checkCancelled = ::checkCancelled,
            ).getOrElse { outcome -> return outcome }
          }

        val resolvedDescription = detailNode?.description
        val resolvedSortOrder = detailNode?.sortOrder ?: collectionIndex

        discoveredCollections +=
          DiscoveredCollection(
            selection = selection,
            description = resolvedDescription,
            sortOrder = resolvedSortOrder,
            poems = poems,
          )
      }

      val totalCollections = discoveredCollections.size
      val totalPoems = discoveredCollections.sumOf { it.poems.size }
      if (totalCollections == 0 || totalPoems == 0) {
        return DownloadExecutionOutcome.PermanentFailure(
          "مجموعه‌های انتخاب‌شده فاقد شعر معتبر برای دریافت هستند.",
        )
      }
      if (totalPoems > MAX_POEMS_PER_TASK) {
        return DownloadExecutionOutcome.PermanentFailure(
          "تعداد اشعار این درخواست از سقف مجاز ایمن فراتر است.",
        )
      }

      taskDao.updateProgress(
        taskId = taskId,
        status = DownloadStatus.DOWNLOADING.name,
        processedCollections = 0,
        totalCollections = totalCollections,
        processedPoems = 0,
        totalPoems = totalPoems,
        processedVerses = 0,
        payloadBytes = 0L,
        updatedAt = clock(),
      )

      // Phase 3: Download poems incrementally and stream validated records into private staging file
      if (!stagingDir.exists()) {
        stagingDir.mkdirs()
      }
      var downloadedPoems = 0
      var downloadedCollections = 0
      var downloadedVerses = 0

      BufferedWriter(
        OutputStreamWriter(FileOutputStream(stagingFile, false), StandardCharsets.UTF_8),
      ).use { writer ->
        writer.write(encodePoetMetaLine(remotePoet))
        writer.newLine()

        for (discovered in discoveredCollections) {
          if (checkCancelled()) {
            return DownloadExecutionOutcome.Cancelled
          }

          writer.write(encodeCollectionLine(discovered))
          writer.newLine()

          for (poemSummary in discovered.poems) {
            if (checkCancelled()) {
              return DownloadExecutionOutcome.Cancelled
            }

            val remotePoem =
              ganjoorRepository.fetchPoem(poemSummary.ganjoorId).getOrElse { error ->
                return mapThrowableToOutcome(error)
              }

            val verseInputs = GanjoorMappers.mapVersesToImportInputs(remotePoem.verses)
            if (verseInputs.isEmpty()) {
              return DownloadExecutionOutcome.PermanentFailure(
                "شعر «${remotePoem.title}» فاقد بیت یا متن معتبر است.",
              )
            }

            writer.write(
              encodePoemLine(
                collectionCatId = discovered.selection.ganjoorCatId,
                poemId = remotePoem.ganjoorId,
                title = remotePoem.title,
                slug = remotePoem.urlSlug,
                excerpt = remotePoem.excerpt,
                verses = verseInputs,
              ),
            )
            writer.newLine()

            downloadedPoems++
            downloadedVerses += verseInputs.size

            val shouldFlushProgress =
              totalPoems <= 50 ||
                downloadedPoems % PROGRESS_UPDATE_STEP == 0 ||
                downloadedPoems == totalPoems
            if (shouldFlushProgress) {
              writer.flush()
              taskDao.updateProgress(
                taskId = taskId,
                status = DownloadStatus.DOWNLOADING.name,
                processedCollections = downloadedCollections,
                totalCollections = totalCollections,
                processedPoems = downloadedPoems,
                totalPoems = totalPoems,
                processedVerses = downloadedVerses,
                payloadBytes = stagingFile.length(),
                updatedAt = clock(),
              )
            }
          }

          downloadedCollections++
          writer.flush()
          taskDao.updateProgress(
            taskId = taskId,
            status = DownloadStatus.DOWNLOADING.name,
            processedCollections = downloadedCollections,
            totalCollections = totalCollections,
            processedPoems = downloadedPoems,
            totalPoems = totalPoems,
            processedVerses = downloadedVerses,
            payloadBytes = stagingFile.length(),
            updatedAt = clock(),
          )
        }
      }

      if (checkCancelled()) {
        return DownloadExecutionOutcome.Cancelled
      }

      // Phases 4-5 are shared with the bundle path.
      return verifyAndImport(
        taskId = taskId,
        stagingFile = stagingFile,
        totalCollections = totalCollections,
        totalPoems = totalPoems,
        totalVerses = downloadedVerses,
        payloadBytes = stagingFile.length(),
        checkCancelled = ::checkCancelled,
        onImportCommitted = null,
      )
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: Exception) {
      return mapThrowableToOutcome(error)
    } finally {
      if (stagingFile.exists()) {
        stagingFile.delete()
      }
    }
  }

  /**
   * Attempts the bundle download for one task. Returns null only for the documented API
   * fallback cases (manifest unavailable, poet outside the manifest); integrity failures are
   * permanent outcomes and transport failures of a chosen bundle are transient outcomes.
   */
  private suspend fun tryBundleDownload(
    bundleSource: BundleDataSource,
    taskId: String,
    ganjoorPoetId: Int,
    selections: List<DownloadCollectionSelection>,
    stagingFile: File,
    checkCancelled: suspend () -> Boolean,
  ): DownloadExecutionOutcome? {
    val manifest =
      bundleSource.fetchManifest().getOrElse { error ->
        if (error is CancellationException) throw error
        if (error is BundleException && error.kind == BundleException.Kind.PERMANENT) {
          return DownloadExecutionOutcome.PermanentFailure(
            error.message ?: "فهرست بسته‌های داده معتبر نیست.",
          )
        }
        return null
      }
    val entry = manifest.poets.firstOrNull { it.ganjoorId == ganjoorPoetId } ?: return null
    val selectedCatIds = selections.map { it.ganjoorCatId }.toSet()

    var lastReportedBytes = 0L
    val staged =
      try {
        bundleSource
          .stagePoetBundle(
            entry = entry,
            selectedCatIds = selectedCatIds,
            stagingFile = stagingFile,
            isCancelled = checkCancelled,
            onDownloadedBytes = { downloadedBytes ->
              // Real byte progress only; poem counters stay at zero until filtering is done so
              // no fake progress is reported.
              if (downloadedBytes - lastReportedBytes >= PROGRESS_BYTES_STEP ||
                downloadedBytes == entry.bytes
              ) {
                lastReportedBytes = downloadedBytes
                taskDao.updateProgress(
                  taskId = taskId,
                  status = DownloadStatus.DOWNLOADING.name,
                  processedCollections = 0,
                  totalCollections = selectedCatIds.size,
                  processedPoems = 0,
                  totalPoems = 0,
                  processedVerses = 0,
                  payloadBytes = downloadedBytes,
                  updatedAt = clock(),
                )
              }
            },
          )
          .getOrElse { error ->
            if (error is CancellationException) throw error
            return when {
              error is BundleException && error.kind == BundleException.Kind.PERMANENT ->
                DownloadExecutionOutcome.PermanentFailure(
                  error.message ?: "بستهٔ داده معتبر نیست و وارد نشد.",
                )
              error is BundleException && error.kind == BundleException.Kind.FALLBACK -> null
              else ->
                DownloadExecutionOutcome.TransientFailure(
                  error.message ?: "دریافت بستهٔ داده ناموفق بود.",
                )
            }
          }
      } catch (cancelled: CancellationException) {
        if (checkCancelled()) {
          return DownloadExecutionOutcome.Cancelled
        }
        throw cancelled
      }

    if (checkCancelled()) {
      return DownloadExecutionOutcome.Cancelled
    }

    // payloadBytes for the bundle path is the compressed bytes actually downloaded.
    return verifyAndImport(
      taskId = taskId,
      stagingFile = stagingFile,
      totalCollections = staged.collections,
      totalPoems = staged.poems,
      totalVerses = staged.verses,
      payloadBytes = staged.downloadedBytes,
      checkCancelled = checkCancelled,
      onImportCommitted = {
        try {
          bundleVersionStore?.record(
            BundleVersionRecord(
              ganjoorPoetId = entry.ganjoorId,
              slug = entry.slug,
              schemaVersion = manifest.schemaVersion,
              format = manifest.format,
              upstreamCommit = manifest.upstreamCommit,
              license = manifest.license,
              attribution = manifest.attribution,
              sha256 = entry.sha256,
              downloadedBytes = staged.downloadedBytes,
              importedAtMillis = clock(),
            ),
          )
        } catch (_: Exception) {
          // Provenance recording must never fail an already-committed import.
        }
      },
    )
  }

  /** Shared phases 4-5: verify the staging file, then commit it in one Room transaction. */
  private suspend fun verifyAndImport(
    taskId: String,
    stagingFile: File,
    totalCollections: Int,
    totalPoems: Int,
    totalVerses: Int,
    payloadBytes: Long,
    checkCancelled: suspend () -> Boolean,
    onImportCommitted: (() -> Unit)?,
  ): DownloadExecutionOutcome {
    if (!stagingFile.exists() || stagingFile.length() <= 0L) {
      return DownloadExecutionOutcome.PermanentFailure("فایل موقت دریافت ناقص یا خالی است.")
    }

    taskDao.updateProgress(
      taskId = taskId,
      status = DownloadStatus.VERIFYING.name,
      processedCollections = totalCollections,
      totalCollections = totalCollections,
      processedPoems = totalPoems,
      totalPoems = totalPoems,
      processedVerses = totalVerses,
      payloadBytes = payloadBytes,
      updatedAt = clock(),
    )

    val validatedBundle =
      verifyAndBuildBundle(
        stagingFile = stagingFile,
        expectedCollections = totalCollections,
        expectedPoems = totalPoems,
        expectedVerses = totalVerses,
      ).getOrElse { failureMessage ->
        return DownloadExecutionOutcome.PermanentFailure(failureMessage)
      }

    if (checkCancelled()) {
      return DownloadExecutionOutcome.Cancelled
    }

    taskDao.updateProgress(
      taskId = taskId,
      status = DownloadStatus.IMPORTING.name,
      processedCollections = totalCollections,
      totalCollections = totalCollections,
      processedPoems = totalPoems,
      totalPoems = totalPoems,
      processedVerses = totalVerses,
      payloadBytes = payloadBytes,
      updatedAt = clock(),
    )

    val importResult =
      libraryRepository.importPoetBundle(
        bundle = validatedBundle,
        onProgress = null,
      )
    onImportCommitted?.invoke()

    val doneAt = clock()
    taskDao.markCompleted(
      taskId = taskId,
      status = DownloadStatus.COMPLETED.name,
      processedCollections = importResult.collectionsImported,
      totalCollections = totalCollections,
      processedPoems = importResult.poemsImported,
      totalPoems = totalPoems,
      processedVerses = importResult.versesImported,
      payloadBytes = payloadBytes,
      localPoetId = importResult.poetId,
      updatedAt = doneAt,
      completedAt = doneAt,
    )

    return DownloadExecutionOutcome.Success
  }

  private suspend fun traverseCategoryTree(
    rootCatId: Int,
    checkCancelled: suspend () -> Boolean,
  ): TreeResult {
    val queue = ArrayDeque<Int>()
    val visitedCats = HashSet<Int>()
    val seenPoemIds = HashSet<Int>()
    val collectedPoems = ArrayList<RemotePoemSummary>()

    queue.addLast(rootCatId)

    while (queue.isNotEmpty()) {
      if (checkCancelled()) {
        return TreeResult.Failure(DownloadExecutionOutcome.Cancelled)
      }
      val catId = queue.removeFirst()
      if (!visitedCats.add(catId)) {
        continue
      }
      if (visitedCats.size > MAX_CATEGORIES_PER_COLLECTION) {
        return TreeResult.Failure(
          DownloadExecutionOutcome.PermanentFailure(
            "تعداد زیربخش‌های مجموعه بیش از حد مجاز است.",
          ),
        )
      }

      val categoryTree =
        ganjoorRepository.fetchCategory(catId, includePoems = true).getOrElse { error ->
          return TreeResult.Failure(mapThrowableToOutcome(error))
        }

      for (poem in categoryTree.poems) {
        if (poem.ganjoorId > 0 && seenPoemIds.add(poem.ganjoorId)) {
          collectedPoems += poem
        }
      }

      for (child in categoryTree.children) {
        if (child.ganjoorCatId > 0 && !visitedCats.contains(child.ganjoorCatId)) {
          queue.addLast(child.ganjoorCatId)
        }
      }
    }

    return TreeResult.Success(collectedPoems)
  }

  private fun dedupePoems(poems: List<RemotePoemSummary>): List<RemotePoemSummary> {
    val seenIds = HashSet<Int>()
    return poems.filter { it.ganjoorId > 0 && seenIds.add(it.ganjoorId) }
  }

  private fun verifyAndBuildBundle(
    stagingFile: File,
    expectedCollections: Int,
    expectedPoems: Int,
    expectedVerses: Int,
  ): VerifyResult {
    var poetMeta: JSONObject? = null
    val collectionMap = LinkedHashMap<Int, MutableCollectionRecord>()
    val seenCollectionSlugs = HashSet<String>()
    var verifiedPoemCount = 0
    var verifiedVerseCount = 0

    try {
      BufferedReader(
        InputStreamReader(FileInputStream(stagingFile), StandardCharsets.UTF_8),
      ).use { reader ->
        var line: String? = reader.readLine()
        while (line != null) {
          if (line.isBlank()) {
            line = reader.readLine()
            continue
          }
          val obj = JSONObject(line)
          when (obj.optString("type", "")) {
            "meta" -> {
              if (poetMeta != null) {
                return VerifyResult.Invalid("فایل موقت شامل ابردادهٔ تکراری شاعر است.")
              }
              val poetId = obj.optInt("ganjoorId", -1)
              val name = obj.optString("name", "").trim()
              val slug = obj.optString("slug", "").trim()
              if (poetId <= 0 || name.isEmpty() || slug.isEmpty()) {
                return VerifyResult.Invalid("مشخصات شاعر در فایل موقت نامعتبر است.")
              }
              poetMeta = obj
            }

            "collection" -> {
              val catId = obj.optInt("catId", -1)
              val title = obj.optString("title", "").trim()
              val rawSlug = obj.optString("slug", "").trim()
              if (catId <= 0 || title.isEmpty() || rawSlug.isEmpty()) {
                return VerifyResult.Invalid("مشخصات یکی از مجموعه‌ها در فایل موقت ناقص است.")
              }
              if (collectionMap.containsKey(catId)) {
                return VerifyResult.Invalid("مجموعهٔ تکراری در فایل موقت یافت شد.")
              }
              val uniqueSlug = ensureUniqueSlug(rawSlug, "cat-$catId", seenCollectionSlugs)
              collectionMap[catId] =
                MutableCollectionRecord(
                  catId = catId,
                  title = title,
                  slug = uniqueSlug,
                  description = obj.optString("description", "").trim().takeIf { it.isNotEmpty() },
                  sortOrder = obj.optInt("sortOrder", collectionMap.size),
                )
            }

            "poem" -> {
              val catId = obj.optInt("catId", -1)
              val poemId = obj.optInt("poemId", -1)
              val title = obj.optString("title", "").trim()
              val rawSlug = obj.optString("slug", "").trim()
              val collectionRecord = collectionMap[catId]
                ?: return VerifyResult.Invalid("شعر به مجموعه‌ای نامشخص ارجاع دارد.")

              if (poemId <= 0 || title.isEmpty() || rawSlug.isEmpty()) {
                return VerifyResult.Invalid("مشخصات شعر در فایل موقت ناقص است.")
              }
              if (!collectionRecord.seenPoemIds.add(poemId)) {
                return VerifyResult.Invalid("شعر تکراری در مجموعهٔ «${collectionRecord.title}» یافت شد.")
              }

              val versesArray = obj.optJSONArray("verses")
                ?: return VerifyResult.Invalid("شعر «$title» فاقد آرایهٔ ابیات است.")
              if (versesArray.length() == 0) {
                return VerifyResult.Invalid("شعر «$title» بدون بیت است.")
              }

              val verses = ArrayList<VerseImportInput>(versesArray.length())
              for (i in 0 until versesArray.length()) {
                val verseObj = versesArray.optJSONObject(i)
                  ?: return VerifyResult.Invalid("ساختار بیت در شعر «$title» نامعتبر است.")
                val pos = verseObj.optInt("p", -1)
                val text = verseObj.optString("t", "")
                if (pos != i || text.isBlank()) {
                  return VerifyResult.Invalid("ترتیب یا متن بیت در شعر «$title» معتبر نیست.")
                }
                val h1 = verseObj.optString("h1", "").takeIf { it.isNotBlank() }
                val h2 = verseObj.optString("h2", "").takeIf { it.isNotBlank() }
                verses +=
                  VerseImportInput(
                    position = pos,
                    text = text,
                    firstHemistich = h1,
                    secondHemistich = h2,
                  )
              }

              val uniqueSlug =
                ensureUniqueSlug(rawSlug, "poem-$poemId", collectionRecord.seenPoemSlugs)
              collectionRecord.poems +=
                PoemImportBundle(
                  title = title,
                  slug = uniqueSlug,
                  sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
                  sourceId = poemId.toString(),
                  excerpt = obj.optString("excerpt", "").trim().takeIf { it.isNotEmpty() },
                  sortOrder = collectionRecord.poems.size,
                  verses = verses,
                )
              verifiedPoemCount++
              verifiedVerseCount += verses.size
            }

            else -> {
              return VerifyResult.Invalid("رکورد ناشناخته در فایل موقت مشاهده شد.")
            }
          }
          line = reader.readLine()
        }
      }
    } catch (_: Exception) {
      return VerifyResult.Invalid("ساختار فایل موقت قابل خواندن یا راستی‌آزمایی نیست.")
    }

    val meta = poetMeta ?: return VerifyResult.Invalid("ابردادهٔ شاعر در فایل موقت وجود ندارد.")
    if (collectionMap.size != expectedCollections ||
      verifiedPoemCount != expectedPoems ||
      verifiedVerseCount != expectedVerses
    ) {
      return VerifyResult.Invalid("تعداد داده‌های فایل موقت با مقادیر دریافت‌شده هم‌خوانی ندارد.")
    }

    val collectionBundles =
      collectionMap.values
        .filter { it.poems.isNotEmpty() }
        .map { record ->
          CollectionImportBundle(
            title = record.title,
            slug = record.slug,
            sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
            sourceId = record.catId.toString(),
            description = record.description,
            sortOrder = record.sortOrder,
            poems = record.poems,
          )
        }

    if (collectionBundles.isEmpty()) {
      return VerifyResult.Invalid("هیچ مجموعهٔ معتبری برای واردکردن باقی نمانده است.")
    }

    return VerifyResult.Valid(
      PoetImportBundle(
        name = meta.getString("name"),
        slug = meta.getString("slug"),
        sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
        sourceId = meta.getInt("ganjoorId").toString(),
        description = meta.optString("description", "").trim().takeIf { it.isNotEmpty() },
        birthYear = meta.optInt("birthYear", -1).takeIf { it > 0 },
        deathYear = meta.optInt("deathYear", -1).takeIf { it > 0 },
        imageUrl = meta.optString("imageUrl", "").trim().takeIf { it.isNotEmpty() },
        sortOrder = meta.optInt("sortOrder", 0),
        collections = collectionBundles,
      ),
    )
  }

  private fun ensureUniqueSlug(
    candidate: String,
    idSuffix: String,
    seen: MutableSet<String>,
  ): String {
    if (seen.add(candidate)) return candidate
    val disambiguated = "$candidate-$idSuffix"
    if (seen.add(disambiguated)) return disambiguated
    var counter = 2
    while (!seen.add("$disambiguated-$counter")) {
      counter++
    }
    return "$disambiguated-$counter"
  }

  private fun encodePoetMetaLine(poet: RemotePoetSummary): String =
    JSONObject()
      .apply {
        put("type", "meta")
        put("ganjoorId", poet.ganjoorId)
        put("name", poet.name)
        put(
          "slug",
          GanjoorMappers.buildSafeSlug(poet.fullUrl, null, "ganjoor-poet-${poet.ganjoorId}"),
        )
        put("description", poet.description.orEmpty())
        put("birthYear", poet.birthYearInLHijri ?: -1)
        put("deathYear", poet.deathYearInLHijri ?: -1)
        put("imageUrl", poet.imageUrl.orEmpty())
        put("sortOrder", poet.sortOrder)
      }
      .toString()

  private fun encodeCollectionLine(discovered: DiscoveredCollection): String =
    JSONObject()
      .apply {
        put("type", "collection")
        put("catId", discovered.selection.ganjoorCatId)
        put("title", discovered.selection.title)
        put("slug", discovered.selection.urlSlug)
        put("description", discovered.description.orEmpty())
        put("sortOrder", discovered.sortOrder)
      }
      .toString()

  private fun encodePoemLine(
    collectionCatId: Int,
    poemId: Int,
    title: String,
    slug: String,
    excerpt: String?,
    verses: List<VerseImportInput>,
  ): String {
    val versesArray = JSONArray()
    verses.forEach { verse ->
      versesArray.put(
        JSONObject().apply {
          put("p", verse.position)
          put("t", verse.text)
          if (verse.firstHemistich != null) put("h1", verse.firstHemistich)
          if (verse.secondHemistich != null) put("h2", verse.secondHemistich)
        },
      )
    }
    return JSONObject()
      .apply {
        put("type", "poem")
        put("catId", collectionCatId)
        put("poemId", poemId)
        put("title", title)
        put("slug", slug)
        put("excerpt", excerpt.orEmpty())
        put("verses", versesArray)
      }
      .toString()
  }

  private fun mapThrowableToOutcome(error: Throwable): DownloadExecutionOutcome =
    when (error) {
      is CancellationException -> throw error
      is RemoteError.Offline ->
        DownloadExecutionOutcome.TransientFailure(error.message ?: "اتصال اینترنت برقرار نیست.")
      is RemoteError.Timeout ->
        DownloadExecutionOutcome.TransientFailure(error.message ?: "پاسخ سرور گنجور با تأخیر مواجه شد.")
      is RemoteError.HttpError -> {
        if (error.code >= 500 || error.code == 429 || error.code == 408) {
          DownloadExecutionOutcome.TransientFailure(error.message ?: "خطای موقت سرور گنجور.")
        } else {
          DownloadExecutionOutcome.PermanentFailure(error.message ?: "خطای درخواست گنجور.")
        }
      }
      is RemoteError.MalformedPayload,
      is IllegalArgumentException, ->
        DownloadExecutionOutcome.PermanentFailure(
          error.message ?: "ساختار دادهٔ دریافت‌شده معتبر نیست.",
        )
      else ->
        DownloadExecutionOutcome.TransientFailure(
          error.message ?: "خطای غیرمنتظره در دریافت اطلاعات.",
        )
    }

  private fun resolveSafeStagingFile(stagingDir: File, taskId: String): File {
    val sanitized = taskId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80).ifEmpty { "task" }
    val target = File(stagingDir, "$sanitized.ndjson")
    val dirCanonical = stagingDir.canonicalPath
    val targetCanonical = target.canonicalPath
    require(targetCanonical.startsWith(dirCanonical + File.separator)) {
      "Unsafe staging file path"
    }
    return target
  }

  private data class DiscoveredCollection(
    val selection: DownloadCollectionSelection,
    val description: String?,
    val sortOrder: Int,
    val poems: List<RemotePoemSummary>,
  )

  private class MutableCollectionRecord(
    val catId: Int,
    val title: String,
    val slug: String,
    val description: String?,
    val sortOrder: Int,
    val seenPoemIds: HashSet<Int> = HashSet(),
    val seenPoemSlugs: HashSet<String> = HashSet(),
    val poems: MutableList<PoemImportBundle> = ArrayList(),
  )

  private sealed interface TreeResult {
    data class Success(val poems: List<RemotePoemSummary>) : TreeResult

    data class Failure(val outcome: DownloadExecutionOutcome) : TreeResult

    inline fun getOrElse(onFailure: (DownloadExecutionOutcome) -> Nothing): List<RemotePoemSummary> =
      when (this) {
        is Success -> poems
        is Failure -> onFailure(outcome)
      }
  }

  private sealed interface VerifyResult {
    data class Valid(val bundle: PoetImportBundle) : VerifyResult

    data class Invalid(val message: String) : VerifyResult

    inline fun getOrElse(onInvalid: (String) -> Nothing): PoetImportBundle =
      when (this) {
        is Valid -> bundle
        is Invalid -> onInvalid(message)
      }
  }

  companion object {
    const val STAGING_DIR_NAME = "ganjoor_staging"
    private const val PROGRESS_UPDATE_STEP = 5
    private const val PROGRESS_BYTES_STEP = 512L * 1024L
    private const val MAX_CATEGORIES_PER_COLLECTION = 500
    private const val MAX_POEMS_PER_TASK = 50_000
  }
}
