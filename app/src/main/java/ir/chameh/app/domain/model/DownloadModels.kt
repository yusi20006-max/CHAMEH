package ir.chameh.app.domain.model

/**
 * Persistent lifecycle states for offline content downloads and imports.
 */
enum class DownloadStatus {
  QUEUED,
  DOWNLOADING,
  VERIFYING,
  IMPORTING,
  COMPLETED,
  FAILED,
  CANCELLED,
  RETRYING,
  ;

  val isActive: Boolean
    get() =
      this == QUEUED ||
        this == DOWNLOADING ||
        this == VERIFYING ||
        this == IMPORTING ||
        this == RETRYING

  val isTerminal: Boolean
    get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

enum class DownloadScope {
  ALL_COLLECTIONS,
  SELECTED_COLLECTIONS,
}

data class DownloadCollectionSelection(
  val ganjoorCatId: Int,
  val title: String,
  val urlSlug: String,
  val isDirectRootPoems: Boolean = false,
)

data class DownloadRequest(
  val ganjoorPoetId: Int,
  val poetName: String,
  val scope: DownloadScope,
  val collections: List<DownloadCollectionSelection>,
  val totalAvailableCollections: Int = collections.size,
)

/**
 * Domain projection of a persisted download/import task with real, non-fabricated progress metrics.
 */
data class DownloadTask(
  val id: String,
  val sourceType: String,
  val ganjoorPoetId: Int,
  val poetName: String,
  val scope: DownloadScope,
  val selectedCollectionsLabel: String,
  val selectedCollectionIds: List<Int>,
  val totalAvailableCollections: Int,
  val status: DownloadStatus,
  val processedCollections: Int = 0,
  val totalCollections: Int = 0,
  val processedPoems: Int = 0,
  val totalPoems: Int = 0,
  val processedVerses: Int = 0,
  val payloadBytes: Long = 0L,
  val errorMessage: String? = null,
  val localPoetId: Long? = null,
  val createdAt: Long,
  val updatedAt: Long,
  val completedAt: Long? = null,
) {
  /**
   * Computes factual progress strictly from real item counts reported by the pipeline.
   * Returns `null` when total counts have not yet been discovered from the server.
   */
  val realProgressFraction: Float?
    get() =
      when {
        status == DownloadStatus.COMPLETED -> 1f
        totalPoems > 0 -> (processedPoems.toFloat() / totalPoems.toFloat()).coerceIn(0f, 1f)
        totalCollections > 0 && processedCollections > 0 ->
          (processedCollections.toFloat() / totalCollections.toFloat()).coerceIn(0f, 0.99f)
        else -> null
      }
}

sealed interface EnqueueDownloadResult {
  data class Enqueued(val taskId: String) : EnqueueDownloadResult

  data class DuplicateActive(val existingTaskId: String) : EnqueueDownloadResult

  data class InvalidRequest(val reason: String) : EnqueueDownloadResult
}

/**
 * Local downloaded collection summary used in the Downloads management screen.
 */
data class DownloadedCollectionInfo(
  val collection: Collection,
  val poemCount: Int,
  val verseCount: Int,
  val downloadedAt: Long,
)

/**
 * Local downloaded poet summary built directly from Room + verified download records.
 */
data class DownloadedPoetSummary(
  val poet: Poet,
  val collections: List<DownloadedCollectionInfo>,
  val totalPoems: Int,
  val totalVerses: Int,
  val latestDownloadedAt: Long,
  val totalPayloadBytes: Long = 0L,
)
