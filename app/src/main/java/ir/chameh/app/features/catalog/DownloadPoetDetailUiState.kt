package ir.chameh.app.features.catalog

import ir.chameh.app.domain.model.DownloadTask
import ir.chameh.app.domain.model.RemoteCollectionNode
import ir.chameh.app.domain.model.RemotePoetSummary

data class SelectableRemoteCollection(
  val node: RemoteCollectionNode,
  val isSelected: Boolean,
  val isAlreadyDownloaded: Boolean,
)

sealed interface DownloadPoetDetailUiState {
  data object Loading : DownloadPoetDetailUiState

  data object Offline : DownloadPoetDetailUiState

  data class Error(val message: String? = null) : DownloadPoetDetailUiState

  data class Content(
    val poet: RemotePoetSummary,
    val collections: List<SelectableRemoteCollection>,
    val downloadedCollectionsCount: Int,
    val localPoetId: Long?,
    val activeTask: DownloadTask?,
    val latestTerminalTask: DownloadTask?,
  ) : DownloadPoetDetailUiState {
    val selectedCount: Int
      get() = collections.count { it.isSelected }

    val allSelected: Boolean
      get() = collections.isNotEmpty() && selectedCount == collections.size
  }
}
