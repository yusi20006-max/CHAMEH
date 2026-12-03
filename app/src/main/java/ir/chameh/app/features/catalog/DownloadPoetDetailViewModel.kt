package ir.chameh.app.features.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.DownloadCollectionSelection
import ir.chameh.app.domain.model.DownloadRequest
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.DownloadTask
import ir.chameh.app.domain.model.EnqueueDownloadResult
import ir.chameh.app.domain.model.GanjoorSourceMetadata
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.domain.model.RemoteError
import ir.chameh.app.domain.model.RemotePoetDetail
import ir.chameh.app.domain.repository.DownloadRepository
import ir.chameh.app.domain.repository.GanjoorRepository
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * ViewModel for [DownloadPoetDetailScreen].
 *
 * Loads remote poet metadata and selectable collections from Ganjoor, detects which
 * collections already exist locally in Room, and coordinates enqueueing/cancelling/retrying
 * selective or full poet downloads via [DownloadRepository].
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DownloadPoetDetailViewModel(
  private val ganjoorPoetId: Int,
  private val ganjoorRepository: GanjoorRepository,
  private val libraryRepository: LibraryRepository? = null,
  private val downloadRepository: DownloadRepository? = null,
) : ViewModel() {

  private val _uiState =
    MutableStateFlow<DownloadPoetDetailUiState>(DownloadPoetDetailUiState.Loading)
  val uiState: StateFlow<DownloadPoetDetailUiState> = _uiState.asStateFlow()

  private val _feedbackEvent = MutableStateFlow<DownloadFeedbackEvent?>(null)
  val feedbackEvent: StateFlow<DownloadFeedbackEvent?> = _feedbackEvent.asStateFlow()

  private val remoteDetail = MutableStateFlow<RemotePoetDetail?>(null)
  private val loadFailure = MutableStateFlow<Throwable?>(null)
  private val isFetching = MutableStateFlow(true)
  private val selectedCatIds = MutableStateFlow<Set<Int>>(emptySet())
  private var selectionInitialized = false
  private var fetchJob: Job? = null

  init {
    observeState()
    loadPoetDetail()
  }

  private fun observeState() {
    val localPoetAndCollectionsFlow: Flow<Pair<Poet?, List<Collection>>> =
      if (libraryRepository == null) {
        flowOf(null to emptyList())
      } else {
        libraryRepository
          .observePoets()
          .map { poets ->
            poets.firstOrNull {
              it.sourceType == GanjoorSourceMetadata.SOURCE_TYPE &&
                it.sourceId == ganjoorPoetId.toString()
            }
          }
          .flatMapLatest { localPoet ->
            if (localPoet == null) {
              flowOf(null to emptyList())
            } else {
              libraryRepository
                .observeCollectionsByPoet(localPoet.id)
                .map { collections -> localPoet to collections }
            }
          }
          .catch { emit(null to emptyList()) }
      }

    val tasksFlow: Flow<List<DownloadTask>> =
      downloadRepository
        ?.observeTasksForPoet(ganjoorPoetId)
        ?.catch { emit(emptyList()) }
        ?: flowOf(emptyList())

    viewModelScope.launch {
      combine(
        remoteDetail,
        loadFailure,
        isFetching,
        selectedCatIds,
        combine(localPoetAndCollectionsFlow, tasksFlow) { localPair, tasks -> localPair to tasks },
      ) { detail, failure, fetching, selectedIds, (localPair, tasks) ->
        if (fetching && detail == null) {
          DownloadPoetDetailUiState.Loading
        } else if (failure != null && detail == null) {
          when (failure) {
            is RemoteError.Offline -> DownloadPoetDetailUiState.Offline
            else -> DownloadPoetDetailUiState.Error(failure.message)
          }
        } else if (detail == null) {
          DownloadPoetDetailUiState.Error(null)
        } else {
          val (localPoet, localCollections) = localPair
          val downloadedSourceIds =
            localCollections
              .filter { it.sourceType == GanjoorSourceMetadata.SOURCE_TYPE && it.sourceId != null }
              .mapNotNull { it.sourceId }
              .toSet()

          val selectableCollections =
            detail.collections.map { node ->
              val isDownloaded = downloadedSourceIds.contains(node.ganjoorCatId.toString())
              SelectableRemoteCollection(
                node = node,
                isSelected = selectedIds.contains(node.ganjoorCatId),
                isAlreadyDownloaded = isDownloaded,
              )
            }

          val activeTask = tasks.firstOrNull { it.status.isActive }
          val latestTerminalTask =
            if (activeTask == null) tasks.firstOrNull { it.status.isTerminal } else null

          DownloadPoetDetailUiState.Content(
            poet = detail.poet,
            collections = selectableCollections,
            downloadedCollectionsCount = selectableCollections.count { it.isAlreadyDownloaded },
            localPoetId = localPoet?.id,
            activeTask = activeTask,
            latestTerminalTask = latestTerminalTask,
          )
        }
      }.collect { state ->
        _uiState.value = state
      }
    }
  }

  fun retry() {
    loadPoetDetail()
  }

  fun toggleCollectionSelection(catId: Int) {
    val current = selectedCatIds.value
    selectedCatIds.value =
      if (current.contains(catId)) {
        current - catId
      } else {
        current + catId
      }
  }

  fun selectAllCollections() {
    val detail = remoteDetail.value ?: return
    selectedCatIds.value = detail.collections.map { it.ganjoorCatId }.toSet()
  }

  fun clearSelection() {
    selectedCatIds.value = emptySet()
  }

  fun downloadSelected() {
    val content = _uiState.value as? DownloadPoetDetailUiState.Content ?: return
    val repo = downloadRepository ?: return
    val selected = content.collections.filter { it.isSelected }
    if (selected.isEmpty()) {
      _feedbackEvent.value = DownloadFeedbackEvent.SelectAtLeastOne
      return
    }
    val scope =
      if (selected.size == content.collections.size) {
        DownloadScope.ALL_COLLECTIONS
      } else {
        DownloadScope.SELECTED_COLLECTIONS
      }
    enqueueInternal(
      repo = repo,
      poetName = content.poet.name,
      scope = scope,
      selections =
        selected.map {
          DownloadCollectionSelection(
            ganjoorCatId = it.node.ganjoorCatId,
            title = it.node.title,
            urlSlug = it.node.urlSlug,
            isDirectRootPoems = it.node.isDirectRootPoems,
          )
        },
      totalAvailableCollections = content.collections.size,
    )
  }

  fun downloadAllCollections() {
    val content = _uiState.value as? DownloadPoetDetailUiState.Content ?: return
    val repo = downloadRepository ?: return
    if (content.collections.isEmpty()) return
    enqueueInternal(
      repo = repo,
      poetName = content.poet.name,
      scope = DownloadScope.ALL_COLLECTIONS,
      selections =
        content.collections.map {
          DownloadCollectionSelection(
            ganjoorCatId = it.node.ganjoorCatId,
            title = it.node.title,
            urlSlug = it.node.urlSlug,
            isDirectRootPoems = it.node.isDirectRootPoems,
          )
        },
      totalAvailableCollections = content.collections.size,
    )
  }

  fun cancelActiveDownload(taskId: String) {
    val repo = downloadRepository ?: return
    viewModelScope.launch {
      repo.cancelDownload(taskId)
    }
  }

  fun retryTask(taskId: String) {
    val repo = downloadRepository ?: return
    viewModelScope.launch {
      repo.retryDownload(taskId)
    }
  }

  fun consumeFeedbackEvent() {
    _feedbackEvent.value = null
  }

  private fun enqueueInternal(
    repo: DownloadRepository,
    poetName: String,
    scope: DownloadScope,
    selections: List<DownloadCollectionSelection>,
    totalAvailableCollections: Int,
  ) {
    viewModelScope.launch {
      val result =
        repo.enqueueDownload(
          DownloadRequest(
            ganjoorPoetId = ganjoorPoetId,
            poetName = poetName,
            scope = scope,
            collections = selections,
            totalAvailableCollections = totalAvailableCollections,
          ),
        )
      _feedbackEvent.value =
        when (result) {
          is EnqueueDownloadResult.Enqueued -> DownloadFeedbackEvent.Enqueued
          is EnqueueDownloadResult.DuplicateActive -> DownloadFeedbackEvent.DuplicateActive
          is EnqueueDownloadResult.InvalidRequest -> DownloadFeedbackEvent.Invalid(result.reason)
        }
    }
  }

  private fun loadPoetDetail() {
    fetchJob?.cancel()
    isFetching.value = true
    loadFailure.value = null
    fetchJob =
      viewModelScope.launch {
        try {
          ganjoorRepository.fetchPoetDetail(ganjoorPoetId).fold(
            onSuccess = { detail ->
              remoteDetail.value = detail
              loadFailure.value = null
              if (!selectionInitialized) {
                selectionInitialized = true
                // Default to selecting collections not yet downloaded (or all if none downloaded).
                selectedCatIds.value = detail.collections.map { it.ganjoorCatId }.toSet()
              }
            },
            onFailure = { throwable ->
              loadFailure.value = throwable
            },
          )
        } catch (cancellation: CancellationException) {
          throw cancellation
        } finally {
          isFetching.value = false
        }
      }
  }

  sealed interface DownloadFeedbackEvent {
    data object Enqueued : DownloadFeedbackEvent

    data object DuplicateActive : DownloadFeedbackEvent

    data object SelectAtLeastOne : DownloadFeedbackEvent

    data class Invalid(val message: String) : DownloadFeedbackEvent
  }

  class Factory(
    private val ganjoorPoetId: Int,
    private val ganjoorRepository: GanjoorRepository,
    private val libraryRepository: LibraryRepository? = null,
    private val downloadRepository: DownloadRepository? = null,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(DownloadPoetDetailViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return DownloadPoetDetailViewModel(
        ganjoorPoetId = ganjoorPoetId,
        ganjoorRepository = ganjoorRepository,
        libraryRepository = libraryRepository,
        downloadRepository = downloadRepository,
      ) as T
    }
  }
}
