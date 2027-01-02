package ir.chameh.app

import ir.chameh.app.data.bundle.BundleManifest
import ir.chameh.app.data.bundle.BundlePoetEntry
import ir.chameh.app.data.bundle.BundleSkippedRecord
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import org.json.JSONArray
import org.json.JSONObject

/** Synthetic bundle fixture in the exact `chameh-ndjson-gz-1` staging format. */
internal data class FixturePoem(
  val poemId: Int,
  val title: String,
  val slug: String,
  val verses: List<String>,
)

internal data class FixtureCollection(
  val catId: Int,
  val title: String,
  val slug: String,
  val poems: List<FixturePoem>,
)

internal class FixtureBundle(
  val entry: BundlePoetEntry,
  val manifest: BundleManifest,
  val gzBytes: ByteArray,
  val ndjson: String,
) {
  fun manifestJson(): String =
    JSONObject().apply {
      put("schemaVersion", manifest.schemaVersion)
      put("format", manifest.format)
      put("upstream", manifest.upstream)
      put("upstreamCommit", manifest.upstreamCommit)
      put("license", manifest.license)
      put("attribution", manifest.attribution)
      put(
        "poets",
        JSONArray().apply {
          manifest.poets.forEach { poet ->
            put(
              JSONObject().apply {
                put("slug", poet.slug)
                poet.poet?.let { put("poet", it) }
                put("ganjoorId", poet.ganjoorId)
                put("name", poet.name)
                put("file", poet.file)
                put("bytes", poet.bytes)
                put("uncompressedBytes", poet.uncompressedBytes)
                put("sha256", poet.sha256)
                put("collections", poet.collections)
                put("poems", poet.poems)
                put("verses", poet.verses)
                put("skippedPoems", poet.skippedPoems)
                put("skippedByReason", JSONObject(poet.skippedByReason))
                put("skippedRecords", skippedRecordsJson(poet.skippedRecords))
              },
            )
          }
        },
      )
      put(
        "skippedPoets",
        JSONArray().apply {
          manifest.skippedPoets.forEach { skippedPoet ->
            put(
              JSONObject().apply {
                put("slug", skippedPoet.slug)
                put("poet", skippedPoet.poet)
                put("ganjoorId", skippedPoet.ganjoorId)
                put("name", skippedPoet.name)
                put("reason", skippedPoet.reason)
                put("skippedPoems", skippedPoet.skippedPoems)
                put("skippedByReason", JSONObject(skippedPoet.skippedByReason))
                put("skippedRecords", skippedRecordsJson(skippedPoet.skippedRecords))
              },
            )
          }
        },
      )
    }.toString()
}

internal fun sha256Hex(bytes: ByteArray): String =
  MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

internal fun gzipBytes(text: String): ByteArray {
  val output = ByteArrayOutputStream()
  GZIPOutputStream(output).use { it.write(text.toByteArray(Charsets.UTF_8)) }
  return output.toByteArray()
}

internal fun buildFixtureBundle(
  slug: String = "hafez",
  ganjoorId: Int = 2,
  name: String = "حافظ",
  collections: List<FixtureCollection> = defaultFixtureCollections(),
  extraLines: List<String> = emptyList(),
  entryOverrides: (BundlePoetEntry) -> BundlePoetEntry = { it },
  manifestOverrides: (BundleManifest) -> BundleManifest = { it },
): FixtureBundle {
  val lines = ArrayList<String>()
  lines +=
    JSONObject().apply {
      put("type", "meta")
      put("ganjoorId", ganjoorId)
      put("name", name)
      put("slug", slug)
      put("description", "توضیح آزمایشی")
      put("birthYear", 727)
      put("deathYear", 792)
      put("imageUrl", "")
      put("sortOrder", 1)
    }.toString()
  var poemCount = 0
  var verseCount = 0
  collections.forEachIndexed { index, collection ->
    lines +=
      JSONObject().apply {
        put("type", "collection")
        put("catId", collection.catId)
        put("title", collection.title)
        put("slug", collection.slug)
        put("description", "")
        put("sortOrder", index)
      }.toString()
    collection.poems.forEach { poem ->
      poemCount++
      verseCount += poem.verses.size
      lines +=
        JSONObject().apply {
          put("type", "poem")
          put("catId", collection.catId)
          put("poemId", poem.poemId)
          put("title", poem.title)
          put("slug", poem.slug)
          put("excerpt", poem.verses.firstOrNull().orEmpty())
          put(
            "verses",
            JSONArray().apply {
              poem.verses.forEachIndexed { verseIndex, text ->
                put(
                  JSONObject().apply {
                    put("p", verseIndex)
                    put("t", text)
                    put("h1", text)
                  },
                )
              }
            },
          )
        }.toString()
    }
  }
  lines += extraLines
  val ndjson = lines.joinToString(separator = "\n", postfix = "\n")
  val gz = gzipBytes(ndjson)
  val entry =
    entryOverrides(
      BundlePoetEntry(
        slug = slug,
        ganjoorId = ganjoorId,
        name = name,
        file = "$slug.ndjson.gz",
        bytes = gz.size.toLong(),
        uncompressedBytes = ndjson.toByteArray(Charsets.UTF_8).size.toLong(),
        sha256 = sha256Hex(gz),
        collections = collections.size,
        poems = poemCount,
        verses = verseCount,
        skippedPoems = 0,
      ),
    )
  val manifest =
    manifestOverrides(
      BundleManifest(
        schemaVersion = 1,
        format = "chameh-ndjson-gz-1",
        upstream = "https://github.com/ganjoor/ganjoor-data",
        upstreamCommit = "0123456789abcdef0123456789abcdef01234567",
        license = "CC BY-NC-SA 4.0",
        attribution = "Ganjoor (گنجور), https://ganjoor.net; https://github.com/ganjoor/ganjoor-data",
        poets = listOf(entry),
      ),
    )
  return FixtureBundle(entry = entry, manifest = manifest, gzBytes = gz, ndjson = ndjson)
}

internal fun defaultFixtureCollections(): List<FixtureCollection> =
  listOf(
    FixtureCollection(
      catId = 25,
      title = "غزلیات",
      slug = "ghazal",
      poems =
        listOf(
          FixturePoem(100, "غزل ۱", "sh1", listOf("الا یا ایها الساقی ادر کاسا و ناولها")),
          FixturePoem(101, "غزل ۲", "sh2", listOf("صلاح کار کجا و من خراب کجا")),
        ),
    ),
    FixtureCollection(
      catId = 26,
      title = "رباعیات",
      slug = "robai",
      poems =
        listOf(
          FixturePoem(102, "رباعی ۱", "rb1", listOf("می‌روم در شبِ بی‌انتهایِ می‌خانه")),
        ),
    ),
    FixtureCollection(
      catId = 27,
      title = "قصاید",
      slug = "ghaside",
      poems =
        listOf(
          FixturePoem(103, "قصیده ۱", "gs1", listOf("بیت نخست قصیده", "بیت دوم قصیده")),
        ),
    ),
  )

internal fun skippedRecordsJson(records: List<BundleSkippedRecord>): JSONArray =
  JSONArray().apply {
    records.forEach { record ->
      put(
        JSONObject().apply {
          put("poemId", record.poemId)
          put("categorySlug", record.categorySlug ?: JSONObject.NULL)
          put("reason", record.reason)
          put("sourceName", record.sourceName ?: JSONObject.NULL)
          record.path?.let { put("path", it) }
        },
      )
    }
  }
