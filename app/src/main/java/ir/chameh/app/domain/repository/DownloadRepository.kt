package ir.chameh.app.domain.repository

import ir.chameh.app.domain.model.DownloadRequest
import ir.chameh.app.domain.model.DownloadTask
import ir.chameh.app.domain.model.DownloadedPoetSummary
import ir.chameh.app.domain.model.EnqueueDownloadResult
import kotlinx.coroutines.flow.Flow

/**
 * Persistent background download and offline content management contract.
 */
interface DownloadRepository {

  fun observeAllTasks(): Flow<List<DownloadTask>>

  fun observeTasksForPoet(ganjoorPoetId: Int): Flow<List<DownloadTask>>

  fun observeDownloadedPoets(): Flow<List<DownloadedPoetSummary>>

  suspend fun enqueueDownload(request: DownloadRequest): EnqueueDownloadResult

  suspend fun cancelDownload(taskId: String): Boolean

  suspend fun retryDownload(taskId: String): Boolean

  suspend fun deleteDownloadedCollection(collectionId: Long): Boolean

  suspend fun deleteDownloadedPoet(poetId: Long): Boolean

  suspend fun recoverInterruptedTasks()
}
