package ir.chameh.app.data.download

import ir.chameh.app.data.local.database.ChamehDatabase

/**
 * Outcome returned by [DownloadTaskExecutor] to [GanjoorDownloadWorker].
 */
sealed interface DownloadExecutionOutcome {
  data object Success : DownloadExecutionOutcome

  data object Cancelled : DownloadExecutionOutcome

  data class TransientFailure(val message: String) : DownloadExecutionOutcome

  data class PermanentFailure(val message: String) : DownloadExecutionOutcome
}

/**
 * Executes a persisted download task end-to-end (fetch -> stage -> validate -> atomic import).
 */
fun interface DownloadTaskExecutor {
  suspend fun execute(
    taskId: String,
    isCancelled: () -> Boolean,
  ): DownloadExecutionOutcome
}

/**
 * Implemented by [ir.chameh.app.ChamehApplication] so background [androidx.work.CoroutineWorker]
 * instances can obtain the shared database and executor cleanly.
 */
interface DownloadWorkerDependencyProvider {
  val libraryDatabase: ChamehDatabase
  val downloadTaskExecutor: DownloadTaskExecutor
}
