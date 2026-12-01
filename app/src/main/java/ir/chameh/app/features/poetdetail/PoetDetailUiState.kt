package ir.chameh.app.features.poetdetail

import androidx.compose.runtime.Immutable
import ir.chameh.app.domain.model.CollectionSummary
import ir.chameh.app.domain.model.Poet

/**
 * Immutable UI state for [PoetDetailScreen].
 */
@Immutable
sealed interface PoetDetailUiState {
  data object Loading : PoetDetailUiState

  data object NotFound : PoetDetailUiState

  data class Error(val message: String? = null) : PoetDetailUiState

  data class Content(
    val poet: Poet,
    val collections: List<CollectionSummary>,
    val totalPoemCount: Int,
  ) : PoetDetailUiState
}
