package ir.chameh.app.features.catalog

import ir.chameh.app.domain.model.RemotePoetSummary

enum class CatalogDownloadState {
  NOT_DOWNLOADED,
  DOWNLOADING,
  PARTIAL,
  COMPLETE,
  DOWNLOADED,
}

data class CatalogPoetItem(
  val poet: RemotePoetSummary,
  val downloadState: CatalogDownloadState,
  val localPoetId: Long? = null,
  val localCollectionCount: Int = 0,
)

sealed interface GanjoorCatalogUiState {
  data object Loading : GanjoorCatalogUiState

  data object Offline : GanjoorCatalogUiState

  data class Error(val message: String? = null) : GanjoorCatalogUiState

  data class Empty(val query: String = "") : GanjoorCatalogUiState

  data class Content(
    val poets: List<CatalogPoetItem>,
    val totalCatalogCount: Int,
    val totalFilteredCount: Int,
    val query: String,
    val hasMore: Boolean,
    val isLoadingMore: Boolean = false,
  ) : GanjoorCatalogUiState
}
