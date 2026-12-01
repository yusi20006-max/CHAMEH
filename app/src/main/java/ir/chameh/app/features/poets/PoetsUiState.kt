package ir.chameh.app.features.poets

import androidx.compose.runtime.Immutable
import ir.chameh.app.domain.model.PoetSummary

/**
 * Immutable UI state for the Poets browsing screen.
 */
@Immutable
sealed interface PoetsUiState {
  data object Loading : PoetsUiState

  data object Empty : PoetsUiState

  data class Error(val message: String? = null) : PoetsUiState

  data class Content(
    val poets: List<PoetSummary>,
    val totalCount: Int,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val loadMoreError: Boolean = false,
  ) : PoetsUiState
}
