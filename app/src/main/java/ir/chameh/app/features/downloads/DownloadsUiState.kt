package ir.chameh.app.features.downloads

import ir.chameh.app.domain.model.DownloadTask
import ir.chameh.app.domain.model.DownloadedPoetSummary

sealed interface DownloadsUiState {
  data object Loading : DownloadsUiState

  data object Empty : DownloadsUiState

  data class Error(val message: String?) : DownloadsUiState

  data class Content(
    val tasks: List<DownloadTask>,
    val downloadedPoets: List<DownloadedPoetSummary>,
  ) : DownloadsUiState
}

sealed interface DownloadsFeedbackEvent {
  data object Deleted : DownloadsFeedbackEvent

  data object DeleteError : DownloadsFeedbackEvent
}
