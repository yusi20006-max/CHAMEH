package ir.chameh.app.data.bundle

import com.squareup.moshi.JsonClass

/**
 * Manifest of the versioned `chameh-data` release (issue #79, phase 1).
 *
 * The manifest is poet-level only: it has no collection list, rootCatId, description, image or
 * years, so it cannot feed the catalog or the collection picker yet. Phase 1 therefore uses it
 * only to execute a download whose collections were already selected through the Ganjoor API
 * catalog, and the catalog stays on the API until the manifest is extended additively.
 *
 * Field names mirror `data/build_bundles.py` in the data repository exactly.
 */
@JsonClass(generateAdapter = true)
data class BundleManifest(
  val schemaVersion: Int,
  val format: String,
  val upstream: String,
  val upstreamCommit: String,
  val license: String,
  val attribution: String,
  val poets: List<BundlePoetEntry>,
)

/** One poet bundle entry: `<slug>.ndjson.gz` plus its integrity and count metadata. */
@JsonClass(generateAdapter = true)
data class BundlePoetEntry(
  val slug: String,
  val ganjoorId: Int,
  val name: String,
  val file: String,
  val bytes: Long,
  val uncompressedBytes: Long,
  val sha256: String,
  val collections: Int,
  val poems: Int,
  val verses: Int,
  val skippedPoems: Int,
)

/**
 * Strict manifest validation. Any violation is a permanent integrity failure: the caller must not
 * import anything and must not silently fall back to the API, because a malformed or unexpected
 * manifest signals corruption or tampering rather than a missing release.
 */
object BundleManifestValidator {
  const val SUPPORTED_SCHEMA_VERSION = 1
  const val SUPPORTED_FORMAT = "chameh-ndjson-gz-1"
  const val EXPECTED_LICENSE = "CC BY-NC-SA 4.0"
  const val EXPECTED_UPSTREAM = "https://github.com/ganjoor/ganjoor-data"

  /** Initial legally reviewed allowlist; expanding it needs a separate rights decision. */
  val ALLOWED_POET_SLUGS = setOf("hafez", "saadi", "moulavi", "khayyam", "ferdousi")

  const val MAX_MANIFEST_BYTES = 1_048_576L
  const val MAX_BUNDLE_BYTES = 67_108_864L
  const val MAX_UNCOMPRESSED_BYTES = 268_435_456L
  const val MAX_COMPRESSION_RATIO = 200L
  const val MAX_POETS = 64
  const val MAX_COLLECTIONS_PER_POET = 1_000
  const val MAX_POEMS_PER_POET = 50_000
  const val MAX_VERSES_PER_POET = 2_000_000

  private val slugPattern = Regex("[a-z0-9]+(?:-[a-z0-9]+)*")
  private val sha256Pattern = Regex("[0-9a-f]{64}")
  private val commitPattern = Regex("[0-9a-f]{7,40}")

  /** Returns a Persian failure message, or null when the manifest is fully valid. */
  fun validate(manifest: BundleManifest): String? {
    if (manifest.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
      return "نسخهٔ ساختار فهرست بسته‌های داده پشتیبانی نمی‌شود."
    }
    if (manifest.format != SUPPORTED_FORMAT) {
      return "قالب بسته‌های داده پشتیبانی نمی‌شود."
    }
    if (manifest.upstream != EXPECTED_UPSTREAM) {
      return "منبع بالادستی بسته‌های داده معتبر نیست."
    }
    if (!commitPattern.matches(manifest.upstreamCommit)) {
      return "شناسهٔ نسخهٔ منبع داده در فهرست بسته‌ها معتبر نیست."
    }
    if (manifest.license != EXPECTED_LICENSE) {
      return "مجوز بسته‌های داده با مجوز مورد انتظار هم‌خوانی ندارد."
    }
    if (manifest.attribution.isBlank() || !manifest.attribution.contains("ganjoor.net")) {
      return "ذکر منبع در فهرست بسته‌های داده کامل نیست."
    }
    if (manifest.poets.isEmpty() || manifest.poets.size > MAX_POETS) {
      return "فهرست بسته‌های داده خالی یا بیش از حد بزرگ است."
    }

    val seenIds = HashSet<Int>()
    val seenSlugs = HashSet<String>()
    val seenFiles = HashSet<String>()
    for (entry in manifest.poets) {
      validateEntry(entry)?.let {
        return it
      }
      if (!seenIds.add(entry.ganjoorId) || !seenSlugs.add(entry.slug) || !seenFiles.add(entry.file)) {
        return "فهرست بسته‌های داده شامل شاعر تکراری است."
      }
    }
    return null
  }

  private fun validateEntry(entry: BundlePoetEntry): String? {
    if (entry.ganjoorId <= 0 || entry.name.isBlank()) {
      return "مشخصات یکی از شاعران در فهرست بسته‌های داده ناقص است."
    }
    if (!slugPattern.matches(entry.slug) || entry.slug !in ALLOWED_POET_SLUGS) {
      return "شاعر «${entry.slug}» در فهرست مجاز بسته‌های داده نیست."
    }
    // The file name is never taken as a path or URL from the manifest: it must be exactly the
    // expected basename and is appended to a fixed HTTPS base by the data source.
    if (entry.file != "${entry.slug}.ndjson.gz") {
      return "نام فایل بستهٔ شاعر در فهرست داده معتبر نیست."
    }
    if (!sha256Pattern.matches(entry.sha256)) {
      return "اثر انگشت SHA-256 بستهٔ شاعر معتبر نیست."
    }
    if (entry.bytes <= 0 || entry.bytes > MAX_BUNDLE_BYTES) {
      return "اندازهٔ بستهٔ شاعر خارج از محدودهٔ مجاز است."
    }
    if (entry.uncompressedBytes <= 0 || entry.uncompressedBytes > MAX_UNCOMPRESSED_BYTES) {
      return "اندازهٔ بازشدهٔ بستهٔ شاعر خارج از محدودهٔ مجاز است."
    }
    if (entry.uncompressedBytes > entry.bytes * MAX_COMPRESSION_RATIO) {
      return "نسبت فشردگی بستهٔ شاعر غیرعادی است."
    }
    if (entry.collections <= 0 || entry.collections > MAX_COLLECTIONS_PER_POET) {
      return "تعداد مجموعه‌های بستهٔ شاعر خارج از محدودهٔ مجاز است."
    }
    if (entry.poems <= 0 || entry.poems > MAX_POEMS_PER_POET) {
      return "تعداد اشعار بستهٔ شاعر خارج از محدودهٔ مجاز است."
    }
    if (entry.verses < entry.poems || entry.verses > MAX_VERSES_PER_POET) {
      return "تعداد ابیات بستهٔ شاعر خارج از محدودهٔ مجاز است."
    }
    if (entry.skippedPoems < 0) {
      return "شمارندهٔ اشعار ردشدهٔ بستهٔ شاعر معتبر نیست."
    }
    return null
  }
}
