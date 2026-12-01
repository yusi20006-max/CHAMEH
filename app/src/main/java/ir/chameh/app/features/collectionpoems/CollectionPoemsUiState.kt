package ir.chameh.app.features.collectionpoems

import androidx.compose.runtime.Immutable
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Poet

/**
 * Immutable UI state for [CollectionPoemsScreen].
 */
@Immutable
sealed interface CollectionPoemsUiState {
  data object Loading : CollectionPoemsUiState

  data object NotFound : CollectionPoemsUiState

  data class Error(val message: String? = null) : CollectionPoemsUiState

  data class Empty(
    val collection: Collection,
    val poet: Poet?,
  ) : CollectionPoemsUiState

  data class Content(
    val collection: Collection,
    val poet: Poet?,
    val poems: List<Poem>,
    val totalCount: Int,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val loadMoreError: Boolean = false,
  ) : CollectionPoemsUiState
}
