package ir.chameh.app.features.collectionpoems

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Paginated ViewModel for [CollectionPoemsScreen] backed by [LibraryRepository].
 *
 * Observes collection existence and poem count, fetches the owning [Poet] once, and loads
 * poems incrementally in bounded pages ordered by `sortOrder` without duplicate requests.
 */
class CollectionPoemsViewModel(
  private val collectionId: Long,
  private val libraryRepository: LibraryRepository,
  private val pageSize: Int = DEFAULT_PAGE_SIZE,
) : ViewModel() {

  init {
    require(pageSize > 0) { "pageSize must be positive" }
  }

  private val _uiState = MutableStateFlow<CollectionPoemsUiState>(CollectionPoemsUiState.Loading)
  val uiState: StateFlow<CollectionPoemsUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null
  private var lastKnownKey: Pair<Long?, Int>? = null
  private var cachedPoet: Poet? = null

  init {
    observeCollectionMetadata()
  }

  private fun observeCollectionMetadata() {
    viewModelScope.launch {
      combine(
        libraryRepository.observeCollectionById(collectionId),
        libraryRepository.observePoemCountByCollection(collectionId),
      ) { collection, poemCount -> collection to poemCount }
        .distinctUntilChanged()
        .catch { throwable ->
          if (throwable is CancellationException) throw throwable
          _uiState.value = CollectionPoemsUiState.Error(throwable.message)
        }
        .collect { (collection, poemCount) ->
          val key = collection?.id to poemCount
          if (lastKnownKey != key) {
            lastKnownKey = key
            loadInitialPage(collection = collection, totalCount = poemCount)
          }
        }
    }
  }

  fun retry() {
    loadJob?.cancel()
    loadJob =
      viewModelScope.launch {
        _uiState.value = CollectionPoemsUiState.Loading
        try {
          val collection = libraryRepository.getCollectionById(collectionId)
          val totalCount = libraryRepository.observePoemCountByCollection(collectionId).first()
          lastKnownKey = collection?.id to totalCount
          loadInitialPageInternal(collection = collection, totalCount = totalCount)
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (throwable: Throwable) {
          _uiState.value = CollectionPoemsUiState.Error(throwable.message)
        }
      }
  }

  private fun loadInitialPage(collection: Collection?, totalCount: Int) {
    loadJob?.cancel()
    loadJob =
      viewModelScope.launch {
        _uiState.value = CollectionPoemsUiState.Loading
        try {
          loadInitialPageInternal(collection = collection, totalCount = totalCount)
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (throwable: Throwable) {
          _uiState.value = CollectionPoemsUiState.Error(throwable.message)
        }
      }
  }

  private suspend fun loadInitialPageInternal(collection: Collection?, totalCount: Int) {
    if (collection == null) {
      _uiState.value = CollectionPoemsUiState.NotFound
      return
    }

    val poet =
      cachedPoet?.takeIf { it.id == collection.poetId }
        ?: libraryRepository.getPoetById(collection.poetId).also { cachedPoet = it }

    if (totalCount == 0) {
      _uiState.value = CollectionPoemsUiState.Empty(collection = collection, poet = poet)
      return
    }

    val firstPage =
      libraryRepository
        .observePoemsPageByCollection(collectionId = collectionId, limit = pageSize, offset = 0)
        .first()

    if (firstPage.isEmpty()) {
      _uiState.value = CollectionPoemsUiState.Empty(collection = collection, poet = poet)
    } else {
      val effectiveTotal = maxOf(totalCount, firstPage.size)
      _uiState.value =
        CollectionPoemsUiState.Content(
          collection = collection,
          poet = poet,
          poems = firstPage,
          totalCount = effectiveTotal,
          isLoadingMore = false,
          hasMore = firstPage.size < effectiveTotal,
          loadMoreError = false,
        )
    }
  }

  fun loadNextPage() {
    val current = _uiState.value as? CollectionPoemsUiState.Content ?: return
    if (current.isLoadingMore || !current.hasMore) return
    if (loadJob?.isActive == true) return

    val nextOffset = current.poems.size
    _uiState.value = current.copy(isLoadingMore = true, loadMoreError = false)

    loadJob =
      viewModelScope.launch {
        try {
          val nextPage =
            libraryRepository
              .observePoemsPageByCollection(
                collectionId = collectionId,
                limit = pageSize,
                offset = nextOffset,
              )
              .first()

          val merged = (current.poems + nextPage).distinctBy { it.id }
          val effectiveTotal = maxOf(current.totalCount, merged.size)
          val hasMore = nextPage.isNotEmpty() && merged.size < effectiveTotal

          _uiState.value =
            current.copy(
              poems = merged,
              totalCount = effectiveTotal,
              isLoadingMore = false,
              hasMore = hasMore,
              loadMoreError = false,
            )
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Throwable) {
          _uiState.value = current.copy(isLoadingMore = false, loadMoreError = true)
        }
      }
  }

  class Factory(
    private val collectionId: Long,
    private val libraryRepository: LibraryRepository,
    private val pageSize: Int = DEFAULT_PAGE_SIZE,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(CollectionPoemsViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return CollectionPoemsViewModel(
        collectionId = collectionId,
        libraryRepository = libraryRepository,
        pageSize = pageSize,
      ) as T
    }
  }

  companion object {
    const val DEFAULT_PAGE_SIZE = 30
  }
}
