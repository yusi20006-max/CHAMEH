package ir.chameh.app.features.poetdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * ViewModel for [PoetDetailScreen] loading a single poet and their ordered collections
 * with real poem counts from [LibraryRepository] without N+1 queries.
 */
class PoetDetailViewModel(
  private val poetId: Long,
  private val libraryRepository: LibraryRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow<PoetDetailUiState>(PoetDetailUiState.Loading)
  val uiState: StateFlow<PoetDetailUiState> = _uiState.asStateFlow()

  private var observeJob: Job? = null

  init {
    load()
  }

  fun retry() {
    load()
  }

  private fun load() {
    observeJob?.cancel()
    _uiState.value = PoetDetailUiState.Loading
    observeJob =
      viewModelScope.launch {
        combine(
          libraryRepository.observePoetById(poetId),
          libraryRepository.observeCollectionSummariesByPoet(poetId),
        ) { poet, collections ->
          if (poet == null) {
            PoetDetailUiState.NotFound
          } else {
            PoetDetailUiState.Content(
              poet = poet,
              collections = collections,
              totalPoemCount = collections.sumOf { it.poemCount },
            )
          }
        }
          .catch { throwable ->
            if (throwable is CancellationException) throw throwable
            _uiState.value = PoetDetailUiState.Error(throwable.message)
          }
          .collect { state ->
            _uiState.value = state
          }
      }
  }

  class Factory(
    private val poetId: Long,
    private val libraryRepository: LibraryRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(PoetDetailViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return PoetDetailViewModel(
        poetId = poetId,
        libraryRepository = libraryRepository,
      ) as T
    }
  }
}
