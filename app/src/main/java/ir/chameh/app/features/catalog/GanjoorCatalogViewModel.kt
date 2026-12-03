package ir.chameh.app.features.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.DownloadTask
import ir.chameh.app.domain.model.GanjoorSourceMetadata
import ir.chameh.app.domain.model.PoetSummary
import ir.chameh.app.domain.model.RemoteError
import ir.chameh.app.domain.model.RemotePoetSummary
import ir.chameh.app.domain.repository.DownloadRepository
import ir.chameh.app.domain.repository.GanjoorRepository
import ir.chameh.app.domain.repository.LibraryRepository
import ir.chameh.app.domain.text.PersianTextNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * ViewModel for [GanjoorCatalogScreen].
 *
 * Fetches real poets from Ganjoor, performs normalized Persian catalog search via
 * [PersianTextNormalizer], tracks local download status per poet (none, downloading,
 * partial, complete, or local), and exposes incremental pagination slices for smooth rendering.
 */
class GanjoorCatalogViewModel(
  private val ganjoorRepository: GanjoorRepository,
  private val libraryRepository: LibraryRepository? = null,
  private val downloadRepository: DownloadRepository? = null,
  private val pageSize: Int = DEFAULT_PAGE_SIZE,
) : ViewModel() {

  init {
    require(pageSize > 0) { "pageSize must be positive" }
  }

  private val _uiState = MutableStateFlow<GanjoorCatalogUiState>(GanjoorCatalogUiState.Loading)
  val uiState: StateFlow<GanjoorCatalogUiState> = _uiState.asStateFlow()

  private val rawSearchQuery = MutableStateFlow("")
  private val remoteCatalog = MutableStateFlow<List<RemotePoetSummary>?>(null)
  private val visibleLimit = MutableStateFlow(pageSize)
  private val loadFailure = MutableStateFlow<Throwable?>(null)
  private val isFetching = MutableStateFlow(true)

  private var fetchJob: Job? = null

  init {
    observeState()
    loadCatalog()
  }

  private fun observeState() {
    val localPoetsFlow: Flow<List<PoetSummary>> =
      libraryRepository
        ?.observePoetSummariesPage(limit = LOCAL_POETS_LIMIT, offset = 0)
        ?.catch { emit(emptyList()) }
        ?: flowOf(emptyList())

    val tasksFlow: Flow<List<DownloadTask>> =
      downloadRepository
        ?.observeAllTasks()
        ?.catch { emit(emptyList()) }
        ?: flowOf(emptyList())

    viewModelScope.launch {
      combine(
        combine(rawSearchQuery, remoteCatalog, visibleLimit, loadFailure, isFetching) {
          query,
          catalog,
          limit,
          failure,
          fetching ->
          CatalogQuerySnapshot(
            query = query,
            catalog = catalog,
            limit = limit,
            failure = failure,
            isFetching = fetching,
          )
        },
        localPoetsFlow,
        tasksFlow,
      ) { snapshot, localPoets, tasks ->
        buildUiState(
          snapshot = snapshot,
          localPoets = localPoets,
          tasks = tasks,
        )
      }.collect { state ->
        _uiState.value = state
      }
    }
  }

  fun onSearchQueryChange(query: String) {
    rawSearchQuery.value = query
    visibleLimit.value = pageSize
  }

  fun clearSearch() {
    rawSearchQuery.value = ""
    visibleLimit.value = pageSize
  }

  fun loadMore() {
    val current = _uiState.value as? GanjoorCatalogUiState.Content ?: return
    if (!current.hasMore) return
    visibleLimit.value = visibleLimit.value + pageSize
  }

  fun retry() {
    loadCatalog()
  }

  private fun loadCatalog() {
    fetchJob?.cancel()
    isFetching.value = true
    loadFailure.value = null
    fetchJob =
      viewModelScope.launch {
        try {
          val result = ganjoorRepository.fetchPoets()
          result.fold(
            onSuccess = { poets ->
              remoteCatalog.value = poets.sortedWith(compareBy({ it.sortOrder }, { it.ganjoorId }))
              loadFailure.value = null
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

  private fun buildUiState(
    snapshot: CatalogQuerySnapshot,
    localPoets: List<PoetSummary>,
    tasks: List<DownloadTask>,
  ): GanjoorCatalogUiState {
    val catalog = snapshot.catalog
    if (snapshot.isFetching && catalog == null) {
      return GanjoorCatalogUiState.Loading
    }
    val failure = snapshot.failure
    if (failure != null && catalog == null) {
      return when (failure) {
        is RemoteError.Offline -> GanjoorCatalogUiState.Offline
        else -> GanjoorCatalogUiState.Error(failure.message)
      }
    }

    val poets = catalog.orEmpty()
    if (poets.isEmpty()) {
      return GanjoorCatalogUiState.Empty(query = snapshot.query)
    }

    val normalizedQuery = PersianTextNormalizer.normalizePoetName(snapshot.query)
    val filtered =
      if (normalizedQuery.isEmpty()) {
        poets
      } else {
        poets.filter { poet ->
          val normalizedName = PersianTextNormalizer.normalizePoetName(poet.name)
          val normalizedNickname =
            poet.nickname?.let { PersianTextNormalizer.normalizePoetName(it) }.orEmpty()
          normalizedName.contains(normalizedQuery) || normalizedNickname.contains(normalizedQuery)
        }
      }

    if (filtered.isEmpty()) {
      return GanjoorCatalogUiState.Empty(query = snapshot.query)
    }

    val localByGanjoorId =
      localPoets
        .filter { it.poet.sourceType == GanjoorSourceMetadata.SOURCE_TYPE && it.poet.sourceId != null }
        .associateBy { it.poet.sourceId }

    val tasksByGanjoorId = tasks.groupBy { it.ganjoorPoetId }

    val visibleSlice = filtered.take(snapshot.limit)
    val items =
      visibleSlice.map { remote ->
        val key = remote.ganjoorId.toString()
        val localSummary = localByGanjoorId[key]
        val poetTasks = tasksByGanjoorId[remote.ganjoorId].orEmpty()
        val activeTask = poetTasks.firstOrNull { it.status.isActive }
        val completedTasks = poetTasks.filter { it.status == DownloadStatus.COMPLETED }
        val knownTotalCollections =
          completedTasks.maxOfOrNull { it.totalAvailableCollections }?.takeIf { it > 0 }
        val hasFullCompletion = completedTasks.any { it.scope == DownloadScope.ALL_COLLECTIONS }
        val localCount = localSummary?.collectionCount ?: 0

        val downloadState =
          when {
            activeTask != null -> CatalogDownloadState.DOWNLOADING
            localCount <= 0 -> CatalogDownloadState.NOT_DOWNLOADED
            knownTotalCollections != null && localCount >= knownTotalCollections ->
              CatalogDownloadState.COMPLETE
            hasFullCompletion && knownTotalCollections == null -> CatalogDownloadState.COMPLETE
            knownTotalCollections != null && localCount in 1 until knownTotalCollections ->
              CatalogDownloadState.PARTIAL
            completedTasks.isNotEmpty() &&
              completedTasks.none { it.scope == DownloadScope.ALL_COLLECTIONS } ->
              CatalogDownloadState.PARTIAL
            else -> CatalogDownloadState.DOWNLOADED
          }

        CatalogPoetItem(
          poet = remote,
          downloadState = downloadState,
          localPoetId = localSummary?.poet?.id,
          localCollectionCount = localCount,
        )
      }

    return GanjoorCatalogUiState.Content(
      poets = items,
      totalCatalogCount = poets.size,
      totalFilteredCount = filtered.size,
      query = snapshot.query,
      hasMore = visibleSlice.size < filtered.size,
      isLoadingMore = false,
    )
  }

  private data class CatalogQuerySnapshot(
    val query: String,
    val catalog: List<RemotePoetSummary>?,
    val limit: Int,
    val failure: Throwable?,
    val isFetching: Boolean,
  )

  class Factory(
    private val ganjoorRepository: GanjoorRepository,
    private val libraryRepository: LibraryRepository? = null,
    private val downloadRepository: DownloadRepository? = null,
    private val pageSize: Int = DEFAULT_PAGE_SIZE,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(GanjoorCatalogViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return GanjoorCatalogViewModel(
        ganjoorRepository = ganjoorRepository,
        libraryRepository = libraryRepository,
        downloadRepository = downloadRepository,
        pageSize = pageSize,
      ) as T
    }
  }

  companion object {
    const val DEFAULT_PAGE_SIZE = 25
    private const val LOCAL_POETS_LIMIT = 1_000
  }
}
