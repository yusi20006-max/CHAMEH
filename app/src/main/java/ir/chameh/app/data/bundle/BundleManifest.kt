package ir.chameh.app.data.bundle

import com.squareup.moshi.JsonClass

/**
 * Manifest of the versioned `chameh-data` release (issue #79).
 *
 * The manifest is poet-level only: it has no collection list, rootCatId, description, image or
 * years, so it cannot feed the catalog or the collection picker yet. Phase 1 therefore uses it
 * only to execute a download whose collections were already selected through the Ganjoor API
 * catalog, and the catalog stays on the API until the manifest is extended additively.
 *
 * Schema version 2 (current `chameh-data` builder) adds an exclusion report so poems and poets
 * dropped for rights/quality reasons are visible instead of vanishing silently: each poet entry
 * carries `poet`, `skippedByReason` and `skippedRecords`, and the manifest carries `skippedPoets`
 * for allowlisted poets with no eligible approved poems. Schema version 1 manifests (without
 * those fields) remain accepted; the report fields default to empty and are validated whenever
 * present, in either version.
 *
 * Field names mirror `build_bundles.py` in the data repository exactly.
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
  val skippedPoets: List<BundleSkippedPoet> = emptyList(),
)

/** One poet bundle entry: `<slug>.ndjson.gz` plus its integrity and count metadata. */
@JsonClass(generateAdapter = true)
data class BundlePoetEntry(
  val slug: String,
  /** Allowlist slug of the poet in the data repository; present from schema version 2. */
  val poet: String? = null,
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
  val skippedByReason: Map<String, Int> = emptyMap(),
  val skippedRecords: List<BundleSkippedRecord> = emptyList(),
)

/**
 * One poem excluded from a bundle, as reported by the data builder. Report-only data: none of
 * these fields is ever used as a path, URL or import input.
 */
@JsonClass(generateAdapter = true)
data class BundleSkippedRecord(
  val poemId: Int,
  /** Top-level category slug, or null for poems unreachable from the top-level categories. */
  val categorySlug: String?,
  val reason: String,
  /** Upstream `SourceName`, or null when not applicable (for example duplicates). */
  val sourceName: String?,
  /** Source file path inside the poet directory; only unreachable records carry it. */
  val path: String? = null,
)

/** An allowlisted poet that produced no bundle because no poem was eligible and approved. */
@JsonClass(generateAdapter = true)
data class BundleSkippedPoet(
  val slug: String,
  val poet: String,
  val ganjoorId: Int,
  val name: String,
  val reason: String,
  val skippedPoems: Int,
  val skippedByReason: Map<String, Int> = emptyMap(),
  val skippedRecords: List<BundleSkippedRecord> = emptyList(),
)

/**
 * Strict manifest validation. Any violation is a permanent integrity failure: the caller must not
 * import anything and must not silently fall back to the API, because a malformed or unexpected
 * manifest signals corruption or tampering rather than a missing release.
 */
object BundleManifestValidator {
  const val SUPPORTED_SCHEMA_VERSION = 2
  val SUPPORTED_SCHEMA_VERSIONS = setOf(1, 2)
  const val SUPPORTED_FORMAT = "chameh-ndjson-gz-1"
  const val EXPECTED_LICENSE = "CC BY-NC-SA 4.0"
  const val EXPECTED_UPSTREAM = "https://github.com/ganjoor/ganjoor-data"

  /** Initial legally reviewed allowlist; expanding it needs a separate rights decision. */
  val ALLOWED_POET_SLUGS = setOf("hafez", "saadi", "moulavi", "khayyam", "ferdousi")

  /** Exclusion reasons the data builder may report; mirrors `verify_bundles.py`. */
  val SKIP_REASONS =
    setOf(
      "unapproved-source",
      "no-verses",
      "duplicate",
      "unreachable-from-top-level-categories",
    )
  const val SKIPPED_POET_REASON = "no-eligible-approved-poems"

  // Schema v2 embeds the per-poem exclusion report in the manifest, so it can legitimately be
  // far larger than the poet-level v1 manifest; the cap stays bounded but must fit that report.
  const val MAX_MANIFEST_BYTES = 16_777_216L
  const val MAX_BUNDLE_BYTES = 67_108_864L
  const val MAX_UNCOMPRESSED_BYTES = 268_435_456L
  const val MAX_COMPRESSION_RATIO = 200L
  const val MAX_POETS = 64
  const val MAX_COLLECTIONS_PER_POET = 1_000
  const val MAX_POEMS_PER_POET = 50_000
  const val MAX_VERSES_PER_POET = 2_000_000
  const val MAX_SKIPPED_RECORDS_PER_POET = 50_000
  const val MAX_REPORT_TEXT_LENGTH = 512

  private val slugPattern = Regex("[a-z0-9]+(?:-[a-z0-9]+)*")
  private val sha256Pattern = Regex("[0-9a-f]{64}")
  private val commitPattern = Regex("[0-9a-f]{7,40}")

  /** Returns a Persian failure message, or null when the manifest is fully valid. */
  fun validate(manifest: BundleManifest): String? {
    if (manifest.schemaVersion !in SUPPORTED_SCHEMA_VERSIONS) {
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
    if (manifest.skippedPoets.size > MAX_POETS) {
      return "گزارش شاعران حذف‌شده در فهرست بسته‌های داده بیش از حد بزرگ است."
    }

    val seenIds = HashSet<Int>()
    val seenSlugs = HashSet<String>()
    val seenPoets = HashSet<String>()
    val seenFiles = HashSet<String>()
    for (entry in manifest.poets) {
      validateEntry(entry, manifest.schemaVersion)?.let {
        return it
      }
      if (
        !seenIds.add(entry.ganjoorId) ||
          !seenSlugs.add(entry.slug) ||
          !seenFiles.add(entry.file) ||
          (entry.poet != null && !seenPoets.add(entry.poet))
      ) {
        return "فهرست بسته‌های داده شامل شاعر تکراری است."
      }
    }
    for (skippedPoet in manifest.skippedPoets) {
      validateSkippedPoet(skippedPoet)?.let {
        return it
      }
      if (
        !seenIds.add(skippedPoet.ganjoorId) ||
          !seenSlugs.add(skippedPoet.slug) ||
          !seenPoets.add(skippedPoet.poet)
      ) {
        return "شاعر حذف‌شده در فهرست بسته‌های داده تکراری یا هم‌پوشان با شاعران موجود است."
      }
    }
    return null
  }

  private fun validateEntry(entry: BundlePoetEntry, schemaVersion: Int): String? {
    if (entry.ganjoorId <= 0 || entry.name.isBlank()) {
      return "مشخصات یکی از شاعران در فهرست بسته‌های داده ناقص است."
    }
    if (!slugPattern.matches(entry.slug) || entry.slug !in ALLOWED_POET_SLUGS) {
      return "شاعر «${entry.slug}» در فهرست مجاز بسته‌های داده نیست."
    }
    // Schema v2 entries always name the allowlist poet slug; a v1 entry may omit it, but when
    // present it must still be an allowlisted slug.
    if (schemaVersion >= 2 && entry.poet == null) {
      return "مشخصات یکی از شاعران در فهرست بسته‌های داده ناقص است."
    }
    if (entry.poet != null && entry.poet !in ALLOWED_POET_SLUGS) {
      return "شاعر «${entry.poet}» در فهرست مجاز بسته‌های داده نیست."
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
    return validateSkippedReport(
      entry.skippedPoems,
      entry.skippedByReason,
      entry.skippedRecords,
      reportRequired = schemaVersion >= 2,
    )
  }

  private fun validateSkippedPoet(skippedPoet: BundleSkippedPoet): String? {
    if (skippedPoet.ganjoorId <= 0 || skippedPoet.name.isBlank()) {
      return "مشخصات یکی از شاعران حذف‌شده در فهرست بسته‌های داده ناقص است."
    }
    if (!slugPattern.matches(skippedPoet.slug)) {
      return "مشخصات یکی از شاعران حذف‌شده در فهرست بسته‌های داده ناقص است."
    }
    if (skippedPoet.poet !in ALLOWED_POET_SLUGS) {
      return "شاعر «${skippedPoet.poet}» در فهرست مجاز بسته‌های داده نیست."
    }
    if (skippedPoet.reason != SKIPPED_POET_REASON) {
      return "دلیل حذف یکی از شاعران در فهرست بسته‌های داده معتبر نیست."
    }
    return validateSkippedReport(
      skippedPoet.skippedPoems,
      skippedPoet.skippedByReason,
      skippedPoet.skippedRecords,
      reportRequired = true,
    )
  }

  /**
   * The exclusion report must be internally consistent, exactly as `verify_bundles.py` checks it
   * in the data repository: the counters must match the records, and each record must follow the
   * builder's shape for its reason. A v1 manifest carries only the `skippedPoems` counter and
   * no report, so the counter alone is accepted there; as soon as any report field is present
   * (always the case in v2) the full consistency checks apply.
   */
  private fun validateSkippedReport(
    skippedPoems: Int,
    skippedByReason: Map<String, Int>,
    skippedRecords: List<BundleSkippedRecord>,
    reportRequired: Boolean,
  ): String? {
    if (skippedPoems < 0 || skippedPoems > MAX_SKIPPED_RECORDS_PER_POET) {
      return "شمارندهٔ اشعار ردشدهٔ بستهٔ شاعر معتبر نیست."
    }
    if (!reportRequired && skippedByReason.isEmpty() && skippedRecords.isEmpty()) {
      return null
    }
    if (skippedRecords.size != skippedPoems) {
      return "گزارش اشعار ردشدهٔ بستهٔ شاعر با شمارندهٔ آن هم‌خوانی ندارد."
    }
    val expectedByReason = skippedRecords.groupingBy { it.reason }.eachCount()
    if (skippedByReason != expectedByReason) {
      return "گزارش اشعار ردشدهٔ بستهٔ شاعر با شمارندهٔ آن هم‌خوانی ندارد."
    }
    for (record in skippedRecords) {
      validateSkippedRecord(record)?.let {
        return it
      }
    }
    return null
  }

  private fun validateSkippedRecord(record: BundleSkippedRecord): String? {
    if (record.poemId <= 0 || record.reason !in SKIP_REASONS) {
      return "یکی از رکوردهای گزارش اشعار ردشده معتبر نیست."
    }
    if (record.sourceName != null && record.sourceName.length > MAX_REPORT_TEXT_LENGTH) {
      return "یکی از رکوردهای گزارش اشعار ردشده معتبر نیست."
    }
    if (record.reason == "unreachable-from-top-level-categories") {
      if (record.categorySlug != null) {
        return "یکی از رکوردهای گزارش اشعار ردشده معتبر نیست."
      }
      val path = record.path
      if (path.isNullOrBlank() || path.length > MAX_REPORT_TEXT_LENGTH) {
        return "یکی از رکوردهای گزارش اشعار ردشده معتبر نیست."
      }
    } else {
      val categorySlug = record.categorySlug
      if (
        categorySlug.isNullOrBlank() ||
          categorySlug.length > MAX_REPORT_TEXT_LENGTH ||
          record.path != null
      ) {
        return "یکی از رکوردهای گزارش اشعار ردشده معتبر نیست."
      }
    }
    if (record.reason == "duplicate" && record.sourceName != null) {
      return "یکی از رکوردهای گزارش اشعار ردشده معتبر نیست."
    }
    return null
  }
}
