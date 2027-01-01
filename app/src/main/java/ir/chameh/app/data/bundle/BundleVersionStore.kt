package ir.chameh.app.data.bundle

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Provenance of one successfully imported poet bundle. */
data class BundleVersionRecord(
  val ganjoorPoetId: Int,
  val slug: String,
  val schemaVersion: Int,
  val format: String,
  val upstreamCommit: String,
  val license: String,
  val attribution: String,
  val sha256: String,
  val downloadedBytes: Long,
  val importedAtMillis: Long,
)

/**
 * Records which bundle version produced the imported data. Room has no provenance column and
 * this phase deliberately avoids a schema migration, so records live in a small JSON file in
 * private app storage, keyed by Ganjoor poet id. Recording happens only after the transactional
 * import commits; a failed import never overwrites the previous record.
 */
interface BundleVersionStore {
  fun record(record: BundleVersionRecord)

  fun recordFor(ganjoorPoetId: Int): BundleVersionRecord?
}

class FileBundleVersionStore(
  private val directory: File,
) : BundleVersionStore {

  private val file: File
    get() = File(directory, FILE_NAME)

  @Synchronized
  override fun record(record: BundleVersionRecord) {
    if (!directory.exists()) {
      directory.mkdirs()
    }
    val records = readAll().toMutableList()
    records.removeAll { it.ganjoorPoetId == record.ganjoorPoetId }
    records += record
    val array = JSONArray()
    records.forEach { item ->
      array.put(
        JSONObject().apply {
          put("ganjoorPoetId", item.ganjoorPoetId)
          put("slug", item.slug)
          put("schemaVersion", item.schemaVersion)
          put("format", item.format)
          put("upstreamCommit", item.upstreamCommit)
          put("license", item.license)
          put("attribution", item.attribution)
          put("sha256", item.sha256)
          put("downloadedBytes", item.downloadedBytes)
          put("importedAtMillis", item.importedAtMillis)
        },
      )
    }
    val tempFile = File(directory, "$FILE_NAME.tmp")
    tempFile.writeText(array.toString(), Charsets.UTF_8)
    if (!tempFile.renameTo(file)) {
      tempFile.copyTo(file, overwrite = true)
      tempFile.delete()
    }
  }

  @Synchronized
  override fun recordFor(ganjoorPoetId: Int): BundleVersionRecord? =
    readAll().firstOrNull { it.ganjoorPoetId == ganjoorPoetId }

  private fun readAll(): List<BundleVersionRecord> {
    if (!file.exists()) {
      return emptyList()
    }
    return try {
      val array = JSONArray(file.readText(Charsets.UTF_8))
      List(array.length()) { index ->
        val item = array.getJSONObject(index)
        BundleVersionRecord(
          ganjoorPoetId = item.getInt("ganjoorPoetId"),
          slug = item.getString("slug"),
          schemaVersion = item.getInt("schemaVersion"),
          format = item.getString("format"),
          upstreamCommit = item.getString("upstreamCommit"),
          license = item.getString("license"),
          attribution = item.getString("attribution"),
          sha256 = item.getString("sha256"),
          downloadedBytes = item.getLong("downloadedBytes"),
          importedAtMillis = item.getLong("importedAtMillis"),
        )
      }
    } catch (_: Exception) {
      // A corrupt provenance file must never break downloads; it is rebuilt on next import.
      emptyList()
    }
  }

  companion object {
    const val FILE_NAME = "bundle-versions.json"
  }
}
