package ir.chameh.app.data.download

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * Abstracts background scheduling so [DownloadRepositoryImpl] can be verified cleanly with both
 * real [WorkManager] and deterministic unit tests.
 */
interface DownloadWorkScheduler {
  fun enqueue(taskId: String, ganjoorPoetId: Int)

  fun cancel(taskId: String, ganjoorPoetId: Int)

  suspend fun isWorkScheduledOrRunning(taskId: String, ganjoorPoetId: Int): Boolean
}

class WorkManagerDownloadScheduler(
  private val workManager: WorkManager,
) : DownloadWorkScheduler {

  override fun enqueue(taskId: String, ganjoorPoetId: Int) {
    val constraints =
      Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    val request =
      OneTimeWorkRequestBuilder<GanjoorDownloadWorker>()
        .setConstraints(constraints)
        .setInputData(workDataOf(GanjoorDownloadWorker.KEY_TASK_ID to taskId))
        .addTag(taskTag(taskId))
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
        .build()

    workManager.enqueueUniqueWork(
      uniqueWorkName(ganjoorPoetId),
      ExistingWorkPolicy.REPLACE,
      request,
    )
  }

  override fun cancel(taskId: String, ganjoorPoetId: Int) {
    workManager.cancelAllWorkByTag(taskTag(taskId))
    workManager.cancelUniqueWork(uniqueWorkName(ganjoorPoetId))
  }

  override suspend fun isWorkScheduledOrRunning(taskId: String, ganjoorPoetId: Int): Boolean {
    val infosByTag =
      try {
        workManager.getWorkInfosByTag(taskTag(taskId)).get()
      } catch (_: Exception) {
        emptyList()
      }
    if (infosByTag.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.BLOCKED }) {
      return true
    }
    val infosByUnique =
      try {
        workManager.getWorkInfosForUniqueWork(uniqueWorkName(ganjoorPoetId)).get()
      } catch (_: Exception) {
        emptyList()
      }
    return infosByUnique.any {
      it.state == WorkInfo.State.ENQUEUED ||
        it.state == WorkInfo.State.RUNNING ||
        it.state == WorkInfo.State.BLOCKED
    }
  }

  companion object {
    private const val BACKOFF_SECONDS = 15L

    fun uniqueWorkName(ganjoorPoetId: Int): String = "ganjoor_download_poet_$ganjoorPoetId"

    fun taskTag(taskId: String): String = "ganjoor_download_task_$taskId"
  }
}
