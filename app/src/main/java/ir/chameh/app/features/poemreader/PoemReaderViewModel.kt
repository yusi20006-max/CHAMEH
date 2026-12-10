package ir.chameh.app.features.poemreader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for [PoemReaderScreen] loading a poem, its verses in ascending `position` order,
 * and its parent collection and poet context from [LibraryRepository].
 */
class PoemReaderViewModel(
  private val poemId: Long,
  private val libraryRepository: LibraryRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow<PoemReaderUiState>(PoemReaderUiState.Loading)
  val uiState: StateFlow<PoemReaderUiState> = _uiState.asStateFlow()

  val isBookmarked: StateFlow<Boolean> =
    libraryRepository
      .observeIsBookmarked(poemId)
      .catch { emit(false) }
      .stateIn(viewModelScope, SharingStarted.Eagerly, false)

  private val _bookmarkFailed = MutableStateFlow(false)
  val bookmarkFailed: StateFlow<Boolean> = _bookmarkFailed.asStateFlow()

  private var observeJob: Job? = null
  private var bookmarkJob: Job? = null
  private var cachedCollection: Collection? = null
  private var cachedPoet: Poet? = null

  init {
    load()
  }

  fun retry() {
    load()
  }

  /** Toggles the saved state; taps are ignored while a previous write is still running. */
  fun toggleBookmark() {
    if (bookmarkJob?.isActive == true) return
    bookmarkJob =
      viewModelScope.launch {
        try {
          if (libraryRepository.observeIsBookmarked(poemId).first()) {
            libraryRepository.removeBookmark(poemId)
          } else {
            libraryRepository.addBookmark(poemId)
          }
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Exception) {
          // The stored state is unchanged, so isBookmarked keeps reflecting the database.
          _bookmarkFailed.value = true
        }
      }
  }

  fun consumeBookmarkFailure() {
    _bookmarkFailed.value = false
  }

  private fun load() {
    observeJob?.cancel()
    _uiState.value = PoemReaderUiState.Loading
    observeJob =
      viewModelScope.launch {
        combine(
          libraryRepository.observePoemById(poemId),
          libraryRepository.observeVersesByPoem(poemId),
        ) { poem, verses -> poem to verses }
          .catch { throwable ->
            if (throwable is CancellationException) throw throwable
            _uiState.value = PoemReaderUiState.Error(throwable.message)
          }
          .collect { (poem, verses) ->
            if (poem == null) {
              _uiState.value = PoemReaderUiState.NotFound
              return@collect
            }

            try {
              val collection =
                cachedCollection?.takeIf { it.id == poem.collectionId }
                  ?: libraryRepository.getCollectionById(poem.collectionId).also {
                    cachedCollection = it
                  }
              val poet =
                collection?.let { col ->
                  cachedPoet?.takeIf { it.id == col.poetId }
                    ?: libraryRepository.getPoetById(col.poetId).also { cachedPoet = it }
                }

              _uiState.value =
                if (verses.isEmpty()) {
                  PoemReaderUiState.Empty(
                    poem = poem,
                    collection = collection,
                    poet = poet,
                  )
                } else {
                  PoemReaderUiState.Content(
                    poem = poem,
                    collection = collection,
                    poet = poet,
                    verses = verses,
                  )
                }
            } catch (cancellation: CancellationException) {
              throw cancellation
            } catch (throwable: Throwable) {
              _uiState.value = PoemReaderUiState.Error(throwable.message)
            }
          }
      }
  }

  class Factory(
    private val poemId: Long,
    private val libraryRepository: LibraryRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(PoemReaderViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return PoemReaderViewModel(
        poemId = poemId,
        libraryRepository = libraryRepository,
      ) as T
    }
  }
}
