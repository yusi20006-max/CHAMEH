package ir.chameh.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ir.chameh.app.data.local.entity.DownloadTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadTaskDao {

  @Query("SELECT * FROM download_tasks ORDER BY created_at DESC, id DESC")
  fun observeAll(): Flow<List<DownloadTaskEntity>>

  @Query(
    """
    SELECT * FROM download_tasks
    WHERE source_type = :sourceType AND ganjoor_poet_id = :ganjoorPoetId
    ORDER BY created_at DESC, id DESC
    """,
  )
  fun observeByPoetId(sourceType: String, ganjoorPoetId: Int): Flow<List<DownloadTaskEntity>>

  @Query(
    """
    SELECT * FROM download_tasks
    WHERE source_type = :sourceType AND status = 'COMPLETED'
    ORDER BY completed_at DESC, created_at DESC
    """,
  )
  fun observeCompletedBySourceType(sourceType: String): Flow<List<DownloadTaskEntity>>

  @Query(
    """
    SELECT * FROM download_tasks
    WHERE source_type = :sourceType AND ganjoor_poet_id = :ganjoorPoetId AND status = 'COMPLETED'
    """,
  )
  suspend fun getCompletedByPoetId(sourceType: String, ganjoorPoetId: Int): List<DownloadTaskEntity>

  @Query("SELECT * FROM download_tasks WHERE id = :taskId LIMIT 1")
  suspend fun getById(taskId: String): DownloadTaskEntity?

  @Query(
    """
    SELECT * FROM download_tasks
    WHERE source_type = :sourceType
      AND ganjoor_poet_id = :ganjoorPoetId
      AND status IN ('QUEUED', 'DOWNLOADING', 'VERIFYING', 'IMPORTING', 'RETRYING')
    ORDER BY created_at DESC
    LIMIT 1
    """,
  )
  suspend fun getActiveForPoet(sourceType: String, ganjoorPoetId: Int): DownloadTaskEntity?

  @Query(
    """
    SELECT * FROM download_tasks
    WHERE status IN ('QUEUED', 'DOWNLOADING', 'VERIFYING', 'IMPORTING', 'RETRYING')
    ORDER BY created_at ASC
    """,
  )
  suspend fun getActiveTasks(): List<DownloadTaskEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(task: DownloadTaskEntity)

  @Update
  suspend fun update(task: DownloadTaskEntity): Int

  @Query(
    """
    UPDATE download_tasks
    SET status = :status,
        processed_collections = :processedCollections,
        total_collections = :totalCollections,
        processed_poems = :processedPoems,
        total_poems = :totalPoems,
        processed_verses = :processedVerses,
        payload_bytes = :payloadBytes,
        updated_at = :updatedAt
    WHERE id = :taskId AND status != 'CANCELLED'
    """,
  )
  suspend fun updateProgress(
    taskId: String,
    status: String,
    processedCollections: Int,
    totalCollections: Int,
    processedPoems: Int,
    totalPoems: Int,
    processedVerses: Int,
    payloadBytes: Long,
    updatedAt: Long,
  ): Int

  @Query(
    """
    UPDATE download_tasks
    SET status = :status,
        processed_collections = :processedCollections,
        total_collections = :totalCollections,
        processed_poems = :processedPoems,
        total_poems = :totalPoems,
        processed_verses = :processedVerses,
        payload_bytes = :payloadBytes,
        error_message = NULL,
        local_poet_id = :localPoetId,
        updated_at = :updatedAt,
        completed_at = :completedAt
    WHERE id = :taskId AND status != 'CANCELLED'
    """,
  )
  suspend fun markCompleted(
    taskId: String,
    status: String,
    processedCollections: Int,
    totalCollections: Int,
    processedPoems: Int,
    totalPoems: Int,
    processedVerses: Int,
    payloadBytes: Long,
    localPoetId: Long,
    updatedAt: Long,
    completedAt: Long,
  ): Int

  @Query(
    """
    UPDATE download_tasks
    SET status = :status,
        error_message = :errorMessage,
        updated_at = :updatedAt
    WHERE id = :taskId AND status != 'CANCELLED'
    """,
  )
  suspend fun markFailed(
    taskId: String,
    status: String,
    errorMessage: String?,
    updatedAt: Long,
  ): Int

  @Query(
    """
    UPDATE download_tasks
    SET status = :status,
        error_message = NULL,
        updated_at = :updatedAt
    WHERE id = :taskId AND status != 'CANCELLED'
    """,
  )
  suspend fun markStatus(
    taskId: String,
    status: String,
    updatedAt: Long,
  ): Int

  @Query(
    """
    UPDATE download_tasks
    SET status = 'CANCELLED',
        error_message = NULL,
        updated_at = :updatedAt
    WHERE id = :taskId
      AND status IN ('QUEUED', 'DOWNLOADING', 'VERIFYING', 'IMPORTING', 'RETRYING')
    """,
  )
  suspend fun markCancelled(taskId: String, updatedAt: Long): Int

  @Query("DELETE FROM download_tasks WHERE id = :taskId")
  suspend fun deleteById(taskId: String): Int

  @Query(
    """
    DELETE FROM download_tasks
    WHERE source_type = :sourceType AND ganjoor_poet_id = :ganjoorPoetId
    """,
  )
  suspend fun deleteByPoet(sourceType: String, ganjoorPoetId: Int): Int
}
