package ir.chameh.app.data.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ir.chameh.app.domain.model.DownloadStatus
import kotlinx.coroutines.CancellationException

/**
 * Persistent [CoroutineWorker] executing queued Ganjoor download and import jobs.
 *
 * Honors cancellation via [isStopped], limits retries on transient network errors, and avoids
 * retrying permanent validation failures.
 */
class GanjoorDownloadWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val taskId = inputData.getString(KEY_TASK_ID)?.trim().orEmpty()
    if (taskId.isEmpty()) {
      return Result.failure()
    }

    val deps = resolveDependencies() ?: return Result.failure()
    val dao = deps.libraryDatabase.downloadTaskDao()
    val existing = dao.getById(taskId) ?: return Result.failure()

    if (existing.status == DownloadStatus.CANCELLED.name || isStopped) {
      dao.markStatus(
        taskId = taskId,
        status = DownloadStatus.CANCELLED.name,
        updatedAt = System.currentTimeMillis(),
      )
      return Result.failure()
    }

    return try {
      when (val outcome = deps.downloadTaskExecutor.execute(taskId) { isStopped }) {
        DownloadExecutionOutcome.Success -> Result.success()

        DownloadExecutionOutcome.Cancelled -> {
          dao.markStatus(
            taskId = taskId,
            status = DownloadStatus.CANCELLED.name,
            updatedAt = System.currentTimeMillis(),
          )
          Result.failure()
        }

        is DownloadExecutionOutcome.TransientFailure -> {
          val now = System.currentTimeMillis()
          if (runAttemptCount < MAX_WORK_ATTEMPTS && !isStopped) {
            dao.markFailed(
              taskId = taskId,
              status = DownloadStatus.RETRYING.name,
              errorMessage = outcome.message,
              updatedAt = now,
            )
            Result.retry()
          } else {
            dao.markFailed(
              taskId = taskId,
              status = DownloadStatus.FAILED.name,
              errorMessage = outcome.message,
              updatedAt = now,
            )
            Result.failure()
          }
        }

        is DownloadExecutionOutcome.PermanentFailure -> {
          dao.markFailed(
            taskId = taskId,
            status = DownloadStatus.FAILED.name,
            errorMessage = outcome.message,
            updatedAt = System.currentTimeMillis(),
          )
          Result.failure()
        }
      }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (unexpected: Exception) {
      dao.markFailed(
        taskId = taskId,
        status = DownloadStatus.FAILED.name,
        errorMessage = unexpected.message,
        updatedAt = System.currentTimeMillis(),
      )
      Result.failure()
    }
  }

  private fun resolveDependencies(): DownloadWorkerDependencyProvider? =
    testDependencyProvider ?: (applicationContext as? DownloadWorkerDependencyProvider)

  companion object {
    const val KEY_TASK_ID = "task_id"
    const val MAX_WORK_ATTEMPTS = 2

    @Volatile
    internal var testDependencyProvider: DownloadWorkerDependencyProvider? = null
  }
}
