package ir.chameh.app.features.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.chameh.app.domain.repository.DownloadRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * ViewModel for [DownloadsScreen], driving reactive task tracking, cancel/retry controls,
 * and source-isolated offline deletions.
 */
class DownloadsViewModel(
  private val downloadRepository: DownloadRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow<DownloadsUiState>(DownloadsUiState.Loading)
  val uiState: StateFlow<DownloadsUiState> = _uiState.asStateFlow()

  private val _feedbackEvent = MutableStateFlow<DownloadsFeedbackEvent?>(null)
  val feedbackEvent: StateFlow<DownloadsFeedbackEvent?> = _feedbackEvent.asStateFlow()

  private var observeJob: Job? = null

  init {
    observeDownloads()
  }

  fun retryObserve() {
    observeDownloads()
  }

  fun cancelTask(taskId: String) {
    viewModelScope.launch {
      downloadRepository.cancelDownload(taskId)
    }
  }

  fun retryTask(taskId: String) {
    viewModelScope.launch {
      downloadRepository.retryDownload(taskId)
    }
  }

  fun deletePoet(poetId: Long) {
    viewModelScope.launch {
      val deleted =
        try {
          downloadRepository.deleteDownloadedPoet(poetId)
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Exception) {
          false
        }
      _feedbackEvent.value =
        if (deleted) DownloadsFeedbackEvent.Deleted else DownloadsFeedbackEvent.DeleteError
    }
  }

  fun deleteCollection(collectionId: Long) {
    viewModelScope.launch {
      val deleted =
        try {
          downloadRepository.deleteDownloadedCollection(collectionId)
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Exception) {
          false
        }
      _feedbackEvent.value =
        if (deleted) DownloadsFeedbackEvent.Deleted else DownloadsFeedbackEvent.DeleteError
    }
  }

  fun consumeFeedbackEvent() {
    _feedbackEvent.value = null
  }

  private fun observeDownloads() {
    observeJob?.cancel()
    _uiState.value = DownloadsUiState.Loading
    observeJob =
      viewModelScope.launch {
        combine(
          downloadRepository.observeAllTasks(),
          downloadRepository.observeDownloadedPoets(),
        ) { tasks, downloadedPoets ->
          if (tasks.isEmpty() && downloadedPoets.isEmpty()) {
            DownloadsUiState.Empty
          } else {
            DownloadsUiState.Content(
              tasks = tasks,
              downloadedPoets = downloadedPoets,
            )
          }
        }
          .catch { throwable ->
            _uiState.value = DownloadsUiState.Error(throwable.message)
          }
          .collect { state ->
            _uiState.value = state
          }
      }
  }

  class Factory(
    private val downloadRepository: DownloadRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(DownloadsViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return DownloadsViewModel(downloadRepository = downloadRepository) as T
    }
  }
}
