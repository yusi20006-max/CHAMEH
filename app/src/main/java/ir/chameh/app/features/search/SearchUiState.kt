package ir.chameh.app.features.search

import androidx.compose.runtime.Immutable
import ir.chameh.app.domain.model.SearchResult

@Immutable
data class SearchUiState(
  val query: String = "",
  val results: List<SearchResult> = emptyList(),
  val isLoading: Boolean = false,
  val isLoadingMore: Boolean = false,
  val hasMore: Boolean = false,
  val loadMoreError: Boolean = false,
  val error: String? = null,
  val hasSearched: Boolean = false,
)
