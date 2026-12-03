package ir.chameh.app

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.CollectionImportBundle
import ir.chameh.app.domain.model.DownloadRequest
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.DownloadTask
import ir.chameh.app.domain.model.DownloadedPoetSummary
import ir.chameh.app.domain.model.EnqueueDownloadResult
import ir.chameh.app.domain.model.GanjoorSourceMetadata
import ir.chameh.app.domain.model.PoemImportBundle
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.RemoteCategoryTree
import ir.chameh.app.domain.model.RemoteCollectionNode
import ir.chameh.app.domain.model.RemoteError
import ir.chameh.app.domain.model.RemotePoemDetail
import ir.chameh.app.domain.model.RemotePoetDetail
import ir.chameh.app.domain.model.RemotePoetSummary
import ir.chameh.app.domain.model.VerseImportInput
import ir.chameh.app.domain.repository.DownloadRepository
import ir.chameh.app.domain.repository.GanjoorRepository
import ir.chameh.app.features.catalog.DownloadPoetDetailRoute
import ir.chameh.app.features.catalog.DownloadPoetDetailUiState
import ir.chameh.app.features.catalog.DownloadPoetDetailViewModel
import ir.chameh.app.features.catalog.GanjoorCatalogRoute
import ir.chameh.app.features.catalog.GanjoorCatalogViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GanjoorCatalogFeatureTest {

  private lateinit var database: ChamehDatabase
  private lateinit var libraryRepository: LibraryRepositoryImpl
  private val composeTestRule = createComposeRule()

  private val databaseRule =
    object : ExternalResource() {
      override fun before() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = DatabaseModule.createInMemoryDatabase(context)
        libraryRepository = LibraryRepositoryImpl(database = database, clock = { 1_700_000_000_000L })
      }

      override fun after() {
        database.close()
      }
    }

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(databaseRule).around(composeTestRule)

  private fun awaitTag(
    tag: String,
    useUnmergedTree: Boolean = false,
    timeoutMillis: Long = 5_000L,
  ) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      composeTestRule.mainClock.advanceTimeBy(50L)
      if (composeTestRule.onAllNodesWithTag(tag, useUnmergedTree = useUnmergedTree).fetchSemanticsNodes().isNotEmpty()) {
        composeTestRule.waitForIdle()
        return
      }
      Thread.sleep(15)
    }
    shadowOf(Looper.getMainLooper()).idle()
    composeTestRule.onNodeWithTag(tag, useUnmergedTree = useUnmergedTree).assertIsDisplayed()
  }

  @Test
  fun catalogDisplaysPoetsSupportsNormalizedPersianSearchAndPagination() {
    val poets =
      (1..12).map { index ->
        RemotePoetSummary(
          ganjoorId = index,
          name =
            when (index) {
              1 -> "مولانا"
              2 -> "حافظ"
              3 -> "سعدی شیرازی"
              else -> "شاعر $index"
            },
          nickname = if (index == 1) "مولوی" else null,
          rootCatId = index * 10,
          sortOrder = index,
        )
      }
    val fakeGanjoor = FakeGanjoorRepository(poetsResult = Result.success(poets))
    val vm =
      GanjoorCatalogViewModel(
        ganjoorRepository = fakeGanjoor,
        libraryRepository = libraryRepository,
        pageSize = 5,
      )

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        GanjoorCatalogRoute(
          viewModel = vm,
          onPoetClick = {},
          onOpenDownloads = {},
          onNavigateBack = {},
        )
      }
    }

    awaitTag("catalog_poet_item_1")
    assertEquals(0, composeTestRule.onAllNodesWithTag("catalog_poet_item_8").fetchSemanticsNodes().size)

    // Load next slice via ViewModel pagination, then scroll LazyColumn to reveal item 8
    vm.loadMore()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("catalog_poets_list").performScrollToNode(hasTestTag("catalog_poet_item_8"))
    awaitTag("catalog_poet_item_8")

    // Arabic yeh/kaf variant matches normalized Persian poet name ("سعدي" -> "سعدی شیرازی")
    composeTestRule.onNodeWithTag("catalog_search_field").performTextInput("سعدي")
    awaitTag("catalog_poet_item_3")

    // Search miss shows clean search-empty state and clear button
    composeTestRule.onNodeWithTag("catalog_search_clear_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("catalog_search_field").performTextInput("عبارت ناموجود")
    awaitTag("catalog_empty_state")
    composeTestRule.onNodeWithTag("catalog_clear_search_empty_button").performClick()
    awaitTag("catalog_poet_item_1")
  }

  @Test
  fun catalogHandlesOfflineAndErrorRetryStatesAndDetectsPartialDownloadBadge() {
    runBlocking {
      // Seed Poet #2 (Hafez) locally with 1 collection out of 2 available in a completed task
      libraryRepository.importPoetBundle(
        PoetImportBundle(
          name = "حافظ",
          slug = "hafez",
          sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
          sourceId = "2",
          collections =
            listOf(
              CollectionImportBundle(
                title = "غزلیات",
                slug = "ghazal",
                sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
                sourceId = "25",
                poems =
                  listOf(
                    PoemImportBundle(
                      title = "غزل ۱",
                      slug = "sh1",
                      verses = listOf(VerseImportInput(0, "بیت اول")),
                    ),
                  ),
              ),
            ),
        ),
      )
    }

    var shouldReturnSuccess = false
    val fakeGanjoor =
      object : GanjoorRepository {
        override suspend fun fetchPoets(): Result<List<RemotePoetSummary>> =
          if (shouldReturnSuccess) {
            Result.success(
              listOf(
                RemotePoetSummary(ganjoorId = 2, name = "حافظ", rootCatId = 24),
              ),
            )
          } else {
            Result.failure(RemoteError.Offline())
          }

        override suspend fun fetchPoetDetail(ganjoorPoetId: Int): Result<RemotePoetDetail> =
          error("unused")

        override suspend fun fetchCategory(ganjoorCatId: Int, includePoems: Boolean): Result<RemoteCategoryTree> =
          error("unused")

        override suspend fun fetchPoem(ganjoorPoemId: Int): Result<RemotePoemDetail> =
          error("unused")
      }

    val fakeDownloads = FakeDownloadRepository()
    fakeDownloads.tasksFlow.value =
      listOf(
        DownloadTask(
          id = "task-hafez",
          sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          selectedCollectionIds = listOf(25),
          selectedCollectionsLabel = "غزلیات",
          totalAvailableCollections = 2,
          status = DownloadStatus.COMPLETED,
          processedCollections = 1,
          totalCollections = 1,
          processedPoems = 1,
          totalPoems = 1,
          createdAt = 1_700_000_000_000L,
          updatedAt = 1_700_000_001_000L,
          completedAt = 1_700_000_001_000L,
        ),
      )

    val vm =
      GanjoorCatalogViewModel(
        ganjoorRepository = fakeGanjoor,
        libraryRepository = libraryRepository,
        downloadRepository = fakeDownloads,
      )

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.DARK_LAPIS) {
        GanjoorCatalogRoute(
          viewModel = vm,
          onPoetClick = {},
          onOpenDownloads = {},
          onNavigateBack = {},
        )
      }
    }

    awaitTag("catalog_offline_state")
    shouldReturnSuccess = true
    composeTestRule.onNodeWithTag("catalog_offline_retry_button").performClick()

    awaitTag("catalog_poet_item_2")
    awaitTag("catalog_poet_badge_2", useUnmergedTree = true)
    composeTestRule.onNodeWithText("دریافت جزئی", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun poetDetailAllowsSelectiveCollectionDownloadEnqueue() {
    val detail =
      RemotePoetDetail(
        poet =
          RemotePoetSummary(
            ganjoorId = 2,
            name = "حافظ",
            description = "لسان‌الغیب",
            rootCatId = 24,
            birthYearInLHijri = 727,
            deathYearInLHijri = 792,
          ),
        collections =
          listOf(
            RemoteCollectionNode(ganjoorCatId = 25, title = "غزلیات", urlSlug = "ghazal", sortOrder = 0),
            RemoteCollectionNode(ganjoorCatId = 26, title = "رباعیات", urlSlug = "robaee", sortOrder = 1),
          ),
      )

    val fakeDownloads = FakeDownloadRepository()
    val vm =
      DownloadPoetDetailViewModel(
        ganjoorPoetId = 2,
        ganjoorRepository = FakeGanjoorRepository(detailResult = Result.success(detail)),
        libraryRepository = libraryRepository,
        downloadRepository = fakeDownloads,
      )

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.CHEERFUL_SOFT) {
        DownloadPoetDetailRoute(
          viewModel = vm,
          onOpenLocalPoet = {},
          onOpenDownloads = {},
          onNavigateBack = {},
        )
      }
    }

    awaitTag("download_poet_detail_list")
    composeTestRule.onNodeWithTag("download_poet_detail_list")
      .performScrollToNode(hasTestTag("download_collection_item_26"))
    // Uncheck collection 26 so only collection 25 is selected
    composeTestRule.onNodeWithTag("download_collection_item_26").performClick()
    composeTestRule.waitForIdle()

    val state = vm.uiState.value as DownloadPoetDetailUiState.Content
    assertEquals(1, state.selectedCount)
    assertTrue(state.collections.first().isSelected)

    composeTestRule.onNodeWithTag("download_poet_detail_list")
      .performScrollToNode(hasTestTag("download_selected_button"))
    composeTestRule.onNodeWithTag("download_selected_button").performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, fakeDownloads.enqueuedRequests.size)
    assertEquals(listOf(25), fakeDownloads.enqueuedRequests.single().collections.map { it.ganjoorCatId })
    composeTestRule.onNodeWithText("دریافت آثار در صف قرار گرفت.").assertIsDisplayed()
  }

  private class FakeGanjoorRepository(
    private val poetsResult: Result<List<RemotePoetSummary>> = Result.success(emptyList()),
    private val detailResult: Result<RemotePoetDetail> = Result.failure(RemoteError.Unexpected()),
  ) : GanjoorRepository {
    override suspend fun fetchPoets(): Result<List<RemotePoetSummary>> = poetsResult

    override suspend fun fetchPoetDetail(ganjoorPoetId: Int): Result<RemotePoetDetail> = detailResult

    override suspend fun fetchCategory(ganjoorCatId: Int, includePoems: Boolean): Result<RemoteCategoryTree> =
      Result.failure(RemoteError.Unexpected())

    override suspend fun fetchPoem(ganjoorPoemId: Int): Result<RemotePoemDetail> =
      Result.failure(RemoteError.Unexpected())
  }

  private class FakeDownloadRepository : DownloadRepository {
    val tasksFlow = MutableStateFlow<List<DownloadTask>>(emptyList())
    val enqueuedRequests = mutableListOf<DownloadRequest>()

    override fun observeAllTasks(): Flow<List<DownloadTask>> = tasksFlow

    override fun observeTasksForPoet(ganjoorPoetId: Int): Flow<List<DownloadTask>> = tasksFlow

    override fun observeDownloadedPoets(): Flow<List<DownloadedPoetSummary>> = MutableStateFlow(emptyList())

    override suspend fun enqueueDownload(request: DownloadRequest): EnqueueDownloadResult {
      enqueuedRequests += request
      return EnqueueDownloadResult.Enqueued("task-${request.ganjoorPoetId}")
    }

    override suspend fun cancelDownload(taskId: String): Boolean = true

    override suspend fun retryDownload(taskId: String): Boolean = true

    override suspend fun deleteDownloadedCollection(collectionId: Long): Boolean = true

    override suspend fun deleteDownloadedPoet(poetId: Long): Boolean = true

    override suspend fun recoverInterruptedTasks() {}
  }
}
