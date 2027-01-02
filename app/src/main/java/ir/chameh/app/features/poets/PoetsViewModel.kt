package ir.chameh.app.features.poets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Paginated ViewModel for [PoetsScreen] backed directly by [LibraryRepository].
 *
 * Loads poets incrementally in bounded pages ordered by `sortOrder`, guards against
 * duplicate concurrent page loads, and reacts cleanly if the local database count changes.
 */
class PoetsViewModel(
  private val libraryRepository: LibraryRepository,
  private val pageSize: Int = DEFAULT_PAGE_SIZE,
  // Injectable so tests can drive the ViewModel without depending on the (paused, under
  // Robolectric) main looper being idled by a polling loop; production keeps Main.immediate.
  private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) : ViewModel() {

  init {
    require(pageSize > 0) { "pageSize must be positive" }
  }

  private val _uiState = MutableStateFlow<PoetsUiState>(PoetsUiState.Loading)
  val uiState: StateFlow<PoetsUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null
  private var loadMoreJob: Job? = null
  private var lastKnownTotalCount: Int? = null
  private var initialLoadCompleted = false

  // Incremented on every (re)load of the first page. A load-more that started before a
  // reload must not overwrite the reloaded state with its stale snapshot (issue #23).
  private var loadGeneration = 0

  init {
    observeDatabaseChanges()
  }

  private fun observeDatabaseChanges() {
    viewModelScope.launch(mainDispatcher) {
      libraryRepository
        .observePoetCount()
        .distinctUntilChanged()
        .catch { throwable ->
          if (throwable is CancellationException) throw throwable
          _uiState.value = PoetsUiState.Error(throwable.message)
        }
        .collect { totalCount ->
          val previousCount = lastKnownTotalCount
          lastKnownTotalCount = totalCount
          if (!initialLoadCompleted || previousCount != totalCount) {
            loadInitialPage(knownTotalCount = totalCount)
          }
        }
    }
  }

  fun retry() {
    loadInitialPage(knownTotalCount = lastKnownTotalCount)
  }

  private fun loadInitialPage(knownTotalCount: Int?) {
    val generation = ++loadGeneration
    loadJob?.cancel()
    loadMoreJob?.cancel()
    loadMoreJob = null
    loadJob =
      viewModelScope.launch(mainDispatcher) {
        _uiState.value = PoetsUiState.Loading
        try {
          val totalCount = knownTotalCount ?: libraryRepository.observePoetCount().first()
          lastKnownTotalCount = totalCount
          if (totalCount == 0) {
            initialLoadCompleted = true
            _uiState.value = PoetsUiState.Empty
            return@launch
          }

          val firstPage =
            libraryRepository
              .observePoetSummariesPage(limit = pageSize, offset = 0)
              .first()

          if (generation != loadGeneration) return@launch
          initialLoadCompleted = true
          if (firstPage.isEmpty()) {
            _uiState.value = PoetsUiState.Empty
          } else {
            val effectiveTotal = maxOf(totalCount, firstPage.size)
            _uiState.value =
              PoetsUiState.Content(
                poets = firstPage,
                totalCount = effectiveTotal,
                isLoadingMore = false,
                hasMore = firstPage.size < effectiveTotal,
                loadMoreError = false,
              )
          }
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (throwable: Throwable) {
          _uiState.value = PoetsUiState.Error(throwable.message)
        }
      }
  }

  fun loadNextPage() {
    val current = _uiState.value as? PoetsUiState.Content ?: return
    if (current.isLoadingMore || !current.hasMore) return
    if (loadMoreJob?.isActive == true) return

    val nextOffset = current.poets.size
    val generation = loadGeneration
    _uiState.value = current.copy(isLoadingMore = true, loadMoreError = false)

    loadMoreJob =
      viewModelScope.launch(mainDispatcher) {
        try {
          val nextPage =
            libraryRepository
              .observePoetSummariesPage(limit = pageSize, offset = nextOffset)
              .first()

          // Merge into the latest state, not the snapshot captured at call time, and drop
          // the result entirely if a first-page reload superseded this load meanwhile.
          if (generation != loadGeneration) return@launch
          _uiState.update { state ->
            val latest = state as? PoetsUiState.Content ?: return@update state
            if (!latest.isLoadingMore) return@update state
            val merged = (latest.poets + nextPage).distinctBy { it.poet.id }
            val effectiveTotal = maxOf(latest.totalCount, merged.size)
            latest.copy(
              poets = merged,
              totalCount = effectiveTotal,
              isLoadingMore = false,
              hasMore = nextPage.isNotEmpty() && merged.size < effectiveTotal,
              loadMoreError = false,
            )
          }
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Throwable) {
          if (generation == loadGeneration) {
            _uiState.update { state ->
              val latest = state as? PoetsUiState.Content ?: return@update state
              latest.copy(isLoadingMore = false, loadMoreError = true)
            }
          }
        }
      }
  }

  class Factory(
    private val libraryRepository: LibraryRepository,
    private val pageSize: Int = DEFAULT_PAGE_SIZE,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(PoetsViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return PoetsViewModel(libraryRepository = libraryRepository, pageSize = pageSize) as T
    }
  }

  companion object {
    const val DEFAULT_PAGE_SIZE = 20
  }
}
