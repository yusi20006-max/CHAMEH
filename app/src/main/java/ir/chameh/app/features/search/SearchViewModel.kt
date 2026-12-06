package ir.chameh.app.features.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.chameh.app.domain.model.SearchRequest
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Coordinates debounced, entirely local search and bounded pagination. */
class SearchViewModel(
  private val libraryRepository: LibraryRepository,
  private val pageSize: Int = SearchRequest.DEFAULT_PAGE_SIZE,
  private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
) : ViewModel() {
  private val _uiState = MutableStateFlow(SearchUiState())
  val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

  private var searchJob: Job? = null
  private var loadMoreJob: Job? = null

  init {
    require(pageSize in 1..SearchRequest.MAX_PAGE_SIZE) { "pageSize is invalid" }
    require(debounceMillis >= 0) { "debounceMillis must not be negative" }
  }

  fun onQueryChange(query: String) {
    searchJob?.cancel()
    loadMoreJob?.cancel()
    _uiState.value = SearchUiState(
      query = query,
      isLoading = query.isNotBlank(),
    )
    if (query.isBlank()) return

    searchJob = viewModelScope.launch {
      delay(debounceMillis)
      try {
        libraryRepository.observeSearch(
          SearchRequest(query = query, limit = pageSize, offset = 0),
        ).first().also { page ->
          if (_uiState.value.query == query) {
            _uiState.value = _uiState.value.copy(
              results = page.results,
              isLoading = false,
              hasMore = page.hasMore,
              hasSearched = true,
              error = null,
            )
          }
        }
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (throwable: Throwable) {
        if (_uiState.value.query == query) {
          _uiState.value = _uiState.value.copy(
            isLoading = false,
            hasSearched = true,
            error = throwable.message,
          )
        }
      }
    }
  }

  fun retry() {
    val query = _uiState.value.query
    if (query.isNotBlank()) {
      _uiState.value = _uiState.value.copy(isLoading = true, error = null)
      searchJob?.cancel()
      searchJob = viewModelScope.launch {
        try {
          val page = libraryRepository.observeSearch(
            SearchRequest(query = query, limit = pageSize, offset = 0),
          ).first()
          if (_uiState.value.query == query) {
            _uiState.value = _uiState.value.copy(
              results = page.results,
              isLoading = false,
              hasMore = page.hasMore,
              hasSearched = true,
              error = null,
            )
          }
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (throwable: Throwable) {
          if (_uiState.value.query == query) {
            _uiState.value = _uiState.value.copy(isLoading = false, error = throwable.message)
          }
        }
      }
    }
  }

  fun loadNextPage() {
    val current = _uiState.value
    if (current.query.isBlank() || !current.hasMore || current.isLoadingMore ||
      loadMoreJob?.isActive == true
    ) return

    val query = current.query
    val offset = current.results.size
    _uiState.value = current.copy(isLoadingMore = true, loadMoreError = false)
    loadMoreJob = viewModelScope.launch {
      try {
        val page = libraryRepository.observeSearch(
          SearchRequest(query = query, limit = pageSize, offset = offset),
        ).first()
        if (_uiState.value.query == query) {
          val merged = (_uiState.value.results + page.results).distinctBy { it.verseId }
          _uiState.value = _uiState.value.copy(
            results = merged,
            isLoadingMore = false,
            hasMore = page.hasMore,
            loadMoreError = false,
          )
        }
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Throwable) {
        if (_uiState.value.query == query) {
          _uiState.value = _uiState.value.copy(
            isLoadingMore = false,
            loadMoreError = true,
          )
        }
      }
    }
  }

  class Factory(
    private val libraryRepository: LibraryRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(SearchViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return SearchViewModel(libraryRepository) as T
    }
  }

  companion object {
    const val DEFAULT_DEBOUNCE_MILLIS = 250L
  }
}
