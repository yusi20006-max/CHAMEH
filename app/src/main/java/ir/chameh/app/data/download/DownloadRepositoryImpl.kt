package ir.chameh.app.data.download

import androidx.room.withTransaction
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.entity.DownloadTaskEntity
import ir.chameh.app.data.local.mapper.decodeCollectionSelections
import ir.chameh.app.data.local.mapper.encodeCollectionSelections
import ir.chameh.app.data.local.mapper.toDomain
import ir.chameh.app.domain.model.DownloadCollectionSelection
import ir.chameh.app.domain.model.DownloadRequest
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.DownloadTask
import ir.chameh.app.domain.model.DownloadedCollectionInfo
import ir.chameh.app.domain.model.DownloadedPoetSummary
import ir.chameh.app.domain.model.EnqueueDownloadResult
import ir.chameh.app.domain.model.GanjoorSourceMetadata
import ir.chameh.app.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Room + WorkManager backed implementation of [DownloadRepository].
 *
 * Guarantees duplicate-active job prevention per poet, persistent task state across restarts,
 * real item-based progress reporting, and strict source isolation during offline deletions.
 */
class DownloadRepositoryImpl(
  private val database: ChamehDatabase,
  private val scheduler: DownloadWorkScheduler,
  private val clock: () -> Long = { System.currentTimeMillis() },
  private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : DownloadRepository {

  private val taskDao = database.downloadTaskDao()
  private val poetDao = database.poetDao()
  private val collectionDao = database.collectionDao()
  private val enqueueMutex = Mutex()

  override fun observeAllTasks(): Flow<List<DownloadTask>> =
    taskDao.observeAll().map { entities -> entities.map { it.toDomain() } }

  override fun observeTasksForPoet(ganjoorPoetId: Int): Flow<List<DownloadTask>> =
    taskDao
      .observeByPoetId(
        sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
        ganjoorPoetId = ganjoorPoetId,
      )
      .map { entities -> entities.map { it.toDomain() } }

  override fun observeDownloadedPoets(): Flow<List<DownloadedPoetSummary>> =
    combine(
      poetDao.observeBySourceType(GanjoorSourceMetadata.SOURCE_TYPE),
      collectionDao.observeBySourceTypeWithCounts(GanjoorSourceMetadata.SOURCE_TYPE),
      taskDao.observeCompletedBySourceType(GanjoorSourceMetadata.SOURCE_TYPE),
    ) { poetEntities, collectionRows, completedTasks ->
      val collectionsByPoetId = collectionRows.groupBy { it.collection.poetId }
      val tasksByGanjoorPoetId = completedTasks.groupBy { it.ganjoorPoetId }

      poetEntities.mapNotNull { poetEntity ->
        val localCollections = collectionsByPoetId[poetEntity.id].orEmpty()
        if (localCollections.isEmpty()) {
          return@mapNotNull null
        }

        val ganjoorPoetId = poetEntity.sourceId?.toIntOrNull()
        val matchingTasks =
          if (ganjoorPoetId != null) {
            tasksByGanjoorPoetId[ganjoorPoetId].orEmpty()
          } else {
            emptyList()
          }

        val collectionInfos =
          localCollections.map { row ->
            val catId = row.collection.sourceId?.toIntOrNull()
            val matchingTaskTimestamp =
              matchingTasks
                .filter { task ->
                  catId != null &&
                    decodeCollectionSelections(task.selectedCollectionsJson)
                      .any { it.ganjoorCatId == catId }
                }
                .maxOfOrNull { it.completedAt ?: it.updatedAt }
            DownloadedCollectionInfo(
              collection = row.collection.toDomain(),
              poemCount = row.poemCount,
              verseCount = row.verseCount,
              downloadedAt = matchingTaskTimestamp ?: row.collection.updatedAt,
            )
          }

        val latestTaskTimestamp = matchingTasks.maxOfOrNull { it.completedAt ?: it.updatedAt }
        val payloadBytes =
          matchingTasks
            .filter { it.payloadBytes > 0L }
            .maxOfOrNull { it.payloadBytes }
            ?: 0L

        DownloadedPoetSummary(
          poet = poetEntity.toDomain(),
          collections = collectionInfos,
          totalPoems = collectionInfos.sumOf { it.poemCount },
          totalVerses = collectionInfos.sumOf { it.verseCount },
          latestDownloadedAt =
            latestTaskTimestamp ?: collectionInfos.maxOf { it.downloadedAt },
          totalPayloadBytes = payloadBytes,
        )
      }
    }

  override suspend fun enqueueDownload(request: DownloadRequest): EnqueueDownloadResult {
    if (request.ganjoorPoetId <= 0) {
      return EnqueueDownloadResult.InvalidRequest("شناسهٔ شاعر در گنجور معتبر نیست.")
    }
    if (request.poetName.isBlank()) {
      return EnqueueDownloadResult.InvalidRequest("نام شاعر نباید خالی باشد.")
    }
    val validCollections =
      request.collections
        .filter { it.ganjoorCatId > 0 && it.title.isNotBlank() && it.urlSlug.isNotBlank() }
        .distinctBy { it.ganjoorCatId }
    if (validCollections.isEmpty()) {
      return EnqueueDownloadResult.InvalidRequest("حداقل یک مجموعهٔ معتبر برای دریافت انتخاب کنید.")
    }

    return enqueueMutex.withLock {
      val now = clock()
      val existingActive =
        taskDao.getActiveForPoet(
          sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
          ganjoorPoetId = request.ganjoorPoetId,
        )
      if (existingActive != null) {
        return@withLock EnqueueDownloadResult.DuplicateActive(existingActive.id)
      }

      val taskId = idGenerator()
      val label = buildCollectionsLabel(request.scope, validCollections)
      val entity =
        DownloadTaskEntity(
          id = taskId,
          sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
          ganjoorPoetId = request.ganjoorPoetId,
          poetName = request.poetName.trim(),
          scope = request.scope.name,
          selectedCollectionsJson = encodeCollectionSelections(validCollections),
          selectedCollectionsLabel = label,
          totalAvailableCollections = request.totalAvailableCollections.coerceAtLeast(validCollections.size),
          status = DownloadStatus.QUEUED.name,
          processedCollections = 0,
          totalCollections = validCollections.size,
          processedPoems = 0,
          totalPoems = 0,
          processedVerses = 0,
          payloadBytes = 0L,
          errorMessage = null,
          localPoetId = null,
          createdAt = now,
          updatedAt = now,
          completedAt = null,
        )
      taskDao.insert(entity)
      scheduler.enqueue(taskId = taskId, ganjoorPoetId = request.ganjoorPoetId)
      EnqueueDownloadResult.Enqueued(taskId)
    }
  }

  override suspend fun cancelDownload(taskId: String): Boolean {
    val task = taskDao.getById(taskId) ?: return false
    val status = DownloadStatus.entries.firstOrNull { it.name == task.status } ?: return false
    if (!status.isActive) return false

    // Win the database state transition before asking WorkManager to stop the worker.
    // A worker that finishes concurrently can no longer turn a completed task into CANCELLED,
    // and its late progress/completion writes are rejected by the DAO guards.
    val updated = taskDao.markCancelled(taskId = taskId, updatedAt = clock())
    if (updated == 0) return false

    scheduler.cancel(taskId = taskId, ganjoorPoetId = task.ganjoorPoetId)
    return true
  }

  override suspend fun retryDownload(taskId: String): Boolean =
    enqueueMutex.withLock {
      val task = taskDao.getById(taskId) ?: return@withLock false
      val status = DownloadStatus.entries.firstOrNull { it.name == task.status } ?: return@withLock false
      if (status != DownloadStatus.FAILED && status != DownloadStatus.CANCELLED) {
        return@withLock false
      }
      val existingActive =
        taskDao.getActiveForPoet(
          sourceType = task.sourceType,
          ganjoorPoetId = task.ganjoorPoetId,
        )
      if (existingActive != null && existingActive.id != taskId) {
        return@withLock false
      }

      val now = clock()
      val reset =
        task.copy(
          status = DownloadStatus.QUEUED.name,
          processedCollections = 0,
          totalCollections = decodeCollectionSelections(task.selectedCollectionsJson).size,
          processedPoems = 0,
          totalPoems = 0,
          processedVerses = 0,
          payloadBytes = 0L,
          errorMessage = null,
          updatedAt = now,
          completedAt = null,
        )
      val updated = taskDao.update(reset)
      if (updated > 0) {
        scheduler.enqueue(taskId = taskId, ganjoorPoetId = task.ganjoorPoetId)
        true
      } else {
        false
      }
    }

  override suspend fun deleteDownloadedCollection(collectionId: Long): Boolean {
    val now = clock()
    return database.withTransaction {
      val collection = collectionDao.getById(collectionId) ?: return@withTransaction false
      if (collection.sourceType != GanjoorSourceMetadata.SOURCE_TYPE) {
        return@withTransaction false
      }

      val poet = poetDao.getById(collection.poetId) ?: return@withTransaction false
      if (poet.sourceType != GanjoorSourceMetadata.SOURCE_TYPE) {
        return@withTransaction false
      }

      val ganjoorPoetId = poet.sourceId?.toIntOrNull()
      if (ganjoorPoetId != null &&
        taskDao.getActiveForPoet(GanjoorSourceMetadata.SOURCE_TYPE, ganjoorPoetId) != null
      ) {
        return@withTransaction false
      }

      val deletedRows = collectionDao.deleteById(collectionId)
      if (deletedRows <= 0) return@withTransaction false

      val remainingCount = collectionDao.countByPoetId(poet.id)
      val deletedCatId = collection.sourceId?.toIntOrNull()

      if (remainingCount <= 0) {
        poetDao.deleteById(poet.id)
        if (ganjoorPoetId != null) {
          taskDao.deleteByPoet(GanjoorSourceMetadata.SOURCE_TYPE, ganjoorPoetId)
        }
      } else if (ganjoorPoetId != null && deletedCatId != null) {
        val completedTasks =
          taskDao.getCompletedByPoetId(GanjoorSourceMetadata.SOURCE_TYPE, ganjoorPoetId)
        for (task in completedTasks) {
          val selections = decodeCollectionSelections(task.selectedCollectionsJson)
          val remainingSelections = selections.filterNot { it.ganjoorCatId == deletedCatId }
          if (remainingSelections.isEmpty()) {
            taskDao.deleteById(task.id)
          } else if (remainingSelections.size != selections.size || task.scope == DownloadScope.ALL_COLLECTIONS.name) {
            val newScope = DownloadScope.SELECTED_COLLECTIONS
            taskDao.update(
              task.copy(
                scope = newScope.name,
                selectedCollectionsJson = encodeCollectionSelections(remainingSelections),
                selectedCollectionsLabel = buildCollectionsLabel(newScope, remainingSelections),
                updatedAt = now,
              ),
            )
          }
        }
      }
      true
    }
  }

  override suspend fun deleteDownloadedPoet(poetId: Long): Boolean {
    val initialPoet = poetDao.getById(poetId) ?: return false
    if (initialPoet.sourceType != GanjoorSourceMetadata.SOURCE_TYPE) {
      return false
    }

    val ganjoorPoetId = initialPoet.sourceId?.toIntOrNull()
    if (ganjoorPoetId != null) {
      val activeTask = taskDao.getActiveForPoet(GanjoorSourceMetadata.SOURCE_TYPE, ganjoorPoetId)
      if (activeTask != null) {
        scheduler.cancel(taskId = activeTask.id, ganjoorPoetId = ganjoorPoetId)
      }
    }

    return database.withTransaction {
      val poet = poetDao.getById(poetId) ?: return@withTransaction false
      if (poet.sourceType != GanjoorSourceMetadata.SOURCE_TYPE) {
        return@withTransaction false
      }
      if (ganjoorPoetId != null) {
        taskDao.deleteByPoet(GanjoorSourceMetadata.SOURCE_TYPE, ganjoorPoetId)
      }
      poetDao.deleteById(poetId) > 0
    }
  }

  override suspend fun recoverInterruptedTasks() {
    val activeTasks = taskDao.getActiveTasks()
    if (activeTasks.isEmpty()) return

    val now = clock()
    for (task in activeTasks) {
      val workScheduled =
        scheduler.isWorkScheduledOrRunning(
          taskId = task.id,
          ganjoorPoetId = task.ganjoorPoetId,
        )
      if (!workScheduled) {
        val status = DownloadStatus.entries.firstOrNull { it.name == task.status }
        when (status) {
          DownloadStatus.QUEUED,
          DownloadStatus.RETRYING, -> {
            scheduler.enqueue(taskId = task.id, ganjoorPoetId = task.ganjoorPoetId)
          }

          DownloadStatus.DOWNLOADING,
          DownloadStatus.VERIFYING,
          DownloadStatus.IMPORTING, -> {
            // Interrupted mid-flight (app killed); mark cleanly recoverable and re-queue cleanly.
            taskDao.update(
              task.copy(
                status = DownloadStatus.QUEUED.name,
                processedCollections = 0,
                processedPoems = 0,
                totalPoems = 0,
                processedVerses = 0,
                payloadBytes = 0L,
                errorMessage = null,
                updatedAt = now,
              ),
            )
            scheduler.enqueue(taskId = task.id, ganjoorPoetId = task.ganjoorPoetId)
          }

          else -> Unit
        }
      }
    }
  }

  companion object {
    internal fun buildCollectionsLabel(
      scope: DownloadScope,
      collections: List<DownloadCollectionSelection>,
    ): String {
      if (collections.isEmpty()) return ""
      if (scope == DownloadScope.ALL_COLLECTIONS) {
        return "تمام مجموعه‌ها (${collections.size})"
      }
      return if (collections.size <= 2) {
        collections.joinToString(separator = "، ") { it.title }
      } else {
        "${collections.take(2).joinToString("، ") { it.title }} و ${collections.size - 2} مورد دیگر"
      }
    }
  }
}
