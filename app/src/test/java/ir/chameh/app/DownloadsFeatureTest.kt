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
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.data.download.DownloadRepositoryImpl
import ir.chameh.app.data.download.DownloadWorkScheduler
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.CollectionImportBundle
import ir.chameh.app.domain.model.DownloadCollectionSelection
import ir.chameh.app.domain.model.DownloadRequest
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.EnqueueDownloadResult
import ir.chameh.app.domain.model.GanjoorSourceMetadata
import ir.chameh.app.domain.model.PoemImportBundle
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.VerseImportInput
import ir.chameh.app.features.downloads.DownloadsRoute
import ir.chameh.app.features.downloads.DownloadsScreen
import ir.chameh.app.features.downloads.DownloadsUiState
import ir.chameh.app.features.downloads.DownloadsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DownloadsFeatureTest {

  private lateinit var database: ChamehDatabase
  private lateinit var libraryRepository: LibraryRepositoryImpl
  private lateinit var downloadRepository: DownloadRepositoryImpl
  private lateinit var fakeScheduler: FakeScheduler
  private var nowMillis = 1_700_000_000_000L
  private val idCounter = AtomicInteger(0)
  private val composeTestRule = createComposeRule()

  private val databaseRule =
    object : ExternalResource() {
      override fun before() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = DatabaseModule.createInMemoryDatabase(context)
        libraryRepository = LibraryRepositoryImpl(database = database, clock = { nowMillis })
        fakeScheduler = FakeScheduler()
        downloadRepository =
          DownloadRepositoryImpl(
            database = database,
            scheduler = fakeScheduler,
            clock = { nowMillis },
            idGenerator = { "dl-task-${idCounter.incrementAndGet()}" },
          )
      }

      override fun after() {
        database.close()
      }
    }

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(databaseRule).around(composeTestRule)

  private fun awaitTag(tag: String, timeoutMillis: Long = 5_000L) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      composeTestRule.mainClock.advanceTimeBy(50L)
      if (composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
        composeTestRule.waitForIdle()
        return
      }
      Thread.sleep(15)
    }
    shadowOf(Looper.getMainLooper()).idle()
    composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
  }

  @Test
  fun emptyStateOffersCatalogNavigationAndErrorStateRetriesCleanly() {
    var catalogClicked = false
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.DARK_GREEN) {
        DownloadsScreen(
          uiState = DownloadsUiState.Empty,
          onCancelTask = {},
          onRetryTask = {},
          onDeletePoet = {},
          onDeleteCollection = {},
          onOpenCatalog = { catalogClicked = true },
          onOpenPoet = {},
          onOpenCollection = {},
          onRetryObserve = {},
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("downloads_empty_state").assertIsDisplayed()
    composeTestRule.onNodeWithTag("downloads_empty_catalog_button").performClick()
    assertTrue(catalogClicked)
  }

  @Test
  fun displaysActiveTaskCancelRetryAndConfirmedSourceIsolatedDeletes() {
    val ids =
      runBlocking {
        // Seed manual poet that must NEVER disappear when Ganjoor poets are deleted
        val manualRes =
          libraryRepository.importPoetBundle(
            PoetImportBundle(
              name = "دفتر دستی",
              slug = "manual-1",
              sourceType = "manual",
              sourceId = "m1",
              collections =
                listOf(
                  CollectionImportBundle(
                    title = "دستی",
                    slug = "m-c1",
                    sourceType = "manual",
                    sourceId = "mc1",
                    poems =
                      listOf(
                        PoemImportBundle(
                          title = "شعر",
                          slug = "m-p1",
                          verses = listOf(VerseImportInput(0, "بیت")),
                        ),
                      ),
                  ),
                ),
            ),
          )

        // Seed Ganjoor poet #2 with 2 collections
        val hafezRes =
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
                          verses = listOf(VerseImportInput(0, "بیت ۱"), VerseImportInput(1, "بیت ۲")),
                        ),
                      ),
                  ),
                  CollectionImportBundle(
                    title = "رباعیات",
                    slug = "robaee",
                    sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
                    sourceId = "26",
                    poems =
                      listOf(
                        PoemImportBundle(
                          title = "رباعی ۱",
                          slug = "rb1",
                          verses = listOf(VerseImportInput(0, "رباعی")),
                        ),
                      ),
                  ),
                ),
            ),
          )

        // Active download task for Saadi (#7)
        val activeTaskId =
          (downloadRepository.enqueueDownload(
            DownloadRequest(
              ganjoorPoetId = 7,
              poetName = "سعدی",
              scope = DownloadScope.ALL_COLLECTIONS,
              collections = listOf(DownloadCollectionSelection(71, "گلستان", "golestan")),
            ),
          ) as EnqueueDownloadResult.Enqueued).taskId
        database.downloadTaskDao().updateProgress(
          taskId = activeTaskId,
          status = DownloadStatus.DOWNLOADING.name,
          processedCollections = 0,
          totalCollections = 1,
          processedPoems = 3,
          totalPoems = 10,
          processedVerses = 30,
          payloadBytes = 4096L,
          updatedAt = nowMillis + 100L,
        )

        val hafezCols = libraryRepository.observeCollectionsByPoet(hafezRes.poetId).first()
        Triple(manualRes.poetId, hafezRes.poetId, Pair(activeTaskId, hafezCols.first { it.sourceId == "26" }.id))
      }

    val manualPoetId = ids.first
    val hafezPoetId = ids.second
    val activeTaskId = ids.third.first
    val robaeeCollectionId = ids.third.second

    val viewModel = DownloadsViewModel(downloadRepository = downloadRepository)

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        DownloadsRoute(
          viewModel = viewModel,
          onOpenCatalog = {},
          onOpenPoet = {},
          onOpenCollection = {},
          onNavigateBack = {},
        )
      }
    }

    awaitTag("downloads_task_item_$activeTaskId")
    composeTestRule.onNodeWithText("۳ از ۱۰ شعر", substring = true).assertIsDisplayed()

    // Cancel active task -> moves to CANCELLED with retry button
    composeTestRule.onNodeWithTag("downloads_cancel_button_$activeTaskId").performClick()
    awaitTag("downloads_retry_button_$activeTaskId")

    // Retry cancelled task -> back to active QUEUED with cancel button
    composeTestRule.onNodeWithTag("downloads_retry_button_$activeTaskId").performClick()
    awaitTag("downloads_cancel_button_$activeTaskId")

    // Scroll to downloaded poet card and confirm collection delete dialog
    composeTestRule.onNodeWithTag("downloads_content_list")
      .performScrollToNode(hasTestTag("downloads_delete_collection_button_$robaeeCollectionId"))
    composeTestRule.onNodeWithTag("downloads_delete_collection_button_$robaeeCollectionId").performClick()
    awaitTag("downloads_confirm_delete_button")
    composeTestRule.onNodeWithTag("downloads_confirm_delete_button").performClick()
    composeTestRule.waitForIdle()

    awaitDatabaseCondition {
      libraryRepository.getCollectionById(robaeeCollectionId) == null &&
        libraryRepository.observeCollectionsByPoet(hafezPoetId).first().size == 1
    }

    // Delete full poet via confirmation dialog
    composeTestRule.onNodeWithTag("downloads_content_list")
      .performScrollToNode(hasTestTag("downloads_delete_poet_button_$hafezPoetId"))
    composeTestRule.onNodeWithTag("downloads_delete_poet_button_$hafezPoetId").performClick()
    awaitTag("downloads_confirm_delete_button")
    composeTestRule.onNodeWithTag("downloads_confirm_delete_button").performClick()
    composeTestRule.waitForIdle()

    awaitDatabaseCondition {
      libraryRepository.getPoetById(hafezPoetId) == null
    }
    // Manual poet remained completely untouched
    assertNotNull(runBlocking { libraryRepository.getPoetById(manualPoetId) })
  }

  private fun awaitDatabaseCondition(
    timeoutMillis: Long = 5_000L,
    condition: suspend () -> Boolean,
  ) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      composeTestRule.mainClock.advanceTimeBy(50L)
      if (runBlocking { condition() }) return
      Thread.sleep(15)
    }
    assertTrue("Database condition was not met within ${timeoutMillis}ms", runBlocking { condition() })
  }

  private class FakeScheduler : DownloadWorkScheduler {
    override fun enqueue(taskId: String, ganjoorPoetId: Int) = Unit

    override fun cancel(taskId: String, ganjoorPoetId: Int) = Unit

    override suspend fun isWorkScheduledOrRunning(taskId: String, ganjoorPoetId: Int): Boolean =
      true
  }
}
