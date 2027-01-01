package ir.chameh.app

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.CollectionImportBundle
import ir.chameh.app.domain.model.PoemImportBundle
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.PoetSummary
import ir.chameh.app.domain.model.VerseImportInput
import ir.chameh.app.domain.repository.LibraryRepository
import ir.chameh.app.features.poets.PoetsRoute
import ir.chameh.app.features.poets.PoetsScreen
import ir.chameh.app.features.poets.PoetsUiState
import ir.chameh.app.features.poets.PoetsViewModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PoetsFeatureTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var database: ChamehDatabase
  private lateinit var repository: LibraryRepositoryImpl

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database = DatabaseModule.createInMemoryDatabase(context)
    repository = LibraryRepositoryImpl(database = database, clock = { 1_700_000_000_000L })
  }

  @After
  fun tearDown() {
    database.close()
  }

  private fun awaitCondition(timeoutMillis: Long = 10_000L, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      if (condition()) return
      Thread.sleep(15)
    }
    shadowOf(Looper.getMainLooper()).idle()
    assertTrue("Timed out waiting for expected ViewModel/Room state", condition())
  }

  @Test
  fun poetsScreenDisplaysPersianEmptyStateWhenDatabaseIsEmpty() {
    val viewModel = PoetsViewModel(libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is PoetsUiState.Empty }

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.DEFAULT) {
        PoetsRoute(viewModel = viewModel, onPoetClick = {})
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("poets_empty_state").assertIsDisplayed()
    composeTestRule.onNodeWithText("هنوز شاعری در کتابخانه وجود ندارد").assertIsDisplayed()
  }

  @Test
  fun poetsScreenDisplaysRealRoomPoetsOrderedBySortOrderWithCounts() {
    val (hafezResult, ferdowsiResult) =
      runBlocking {
        val hafez =
          repository.importPoetBundle(
            PoetImportBundle(
              name = "حافظ",
              slug = "hafez",
              sortOrder = 2,
              birthYear = 726,
              deathYear = 792,
              collections =
                listOf(
                  CollectionImportBundle(
                    title = "غزلیات",
                    slug = "ghazaliat",
                    poems =
                      listOf(
                        PoemImportBundle(
                          title = "غزل ۱",
                          slug = "ghazal-1",
                          verses =
                            listOf(VerseImportInput(position = 0, text = "الا یا ایها الساقی")),
                        ),
                      ),
                  ),
                ),
            ),
          )
        val ferdowsi =
          repository.importPoetBundle(
            PoetImportBundle(
              name = "فردوسی",
              slug = "ferdowsi",
              sortOrder = 1,
            ),
          )
        hafez to ferdowsi
      }

    val viewModel = PoetsViewModel(libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is PoetsUiState.Content }

    var clickedPoetId: Long? = null
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.DARK_LAPIS) {
        PoetsRoute(
          viewModel = viewModel,
          onPoetClick = { clickedPoetId = it },
        )
      }
    }
    composeTestRule.waitForIdle()

    val state = viewModel.uiState.value as PoetsUiState.Content
    assertEquals(listOf("فردوسی", "حافظ"), state.poets.map { it.poet.name })
    assertEquals(1, state.poets[1].collectionCount)
    assertEquals(1, state.poets[1].poemCount)

    composeTestRule.onNodeWithTag("poet_item_${ferdowsiResult.poetId}").assertIsDisplayed()
    composeTestRule.onNodeWithTag("poet_item_${hafezResult.poetId}").assertIsDisplayed()
    composeTestRule.onNodeWithText("۱ مجموعه • ۱ شعر • ۷۲۶ – ۷۹۲").assertIsDisplayed()

    composeTestRule.onNodeWithTag("poet_item_${hafezResult.poetId}").performClick()
    composeTestRule.waitForIdle()
    assertEquals(hafezResult.poetId, clickedPoetId)
  }

  @Test
  fun poetsViewModelPaginatesIncrementallyWithoutDuplicates() {
    runBlocking {
      repeat(7) { index ->
        repository.importPoetBundle(
          PoetImportBundle(
            name = "شاعر ${index + 1}",
            slug = "poet-${index + 1}",
            sortOrder = index + 1,
          ),
        )
      }
    }

    // Unconfined: pagination progress must not depend on idling Robolectric's paused main
    // looper from a polling loop, which timed out under CI load (issue #23).
    val viewModel =
      PoetsViewModel(
        libraryRepository = repository,
        pageSize = 3,
        mainDispatcher = Dispatchers.Unconfined,
      )
    awaitCondition { viewModel.uiState.value is PoetsUiState.Content }

    val page1 = viewModel.uiState.value as PoetsUiState.Content
    assertEquals(3, page1.poets.size)
    assertEquals(7, page1.totalCount)
    assertTrue(page1.hasMore)
    assertEquals(listOf("شاعر 1", "شاعر 2", "شاعر 3"), page1.poets.map { it.poet.name })

    // Trigger next page twice rapidly; duplicate request must be ignored.
    viewModel.loadNextPage()
    viewModel.loadNextPage()
    awaitCondition {
      val s = viewModel.uiState.value as? PoetsUiState.Content
      s != null && !s.isLoadingMore && s.poets.size == 6
    }

    val page2 = viewModel.uiState.value as PoetsUiState.Content
    assertEquals(6, page2.poets.size)
    assertEquals(6, page2.poets.distinctBy { it.poet.id }.size)
    assertTrue(page2.hasMore)

    // Final partial page.
    viewModel.loadNextPage()
    awaitCondition {
      val s = viewModel.uiState.value as? PoetsUiState.Content
      s != null && !s.isLoadingMore && s.poets.size == 7
    }

    val page3 = viewModel.uiState.value as PoetsUiState.Content
    assertEquals(7, page3.poets.size)
    assertFalse(page3.hasMore)
  }

  @Test
  fun poetsViewModelHandlesErrorAndRecoversOnRetry() {
    var shouldFail = true
    val failingRepo =
      object : LibraryRepository by repository {
        override fun observePoetCount(): Flow<Int> = flow {
          if (shouldFail) throw IOException("simulated read error")
          emit(0)
        }

        override fun observePoetSummariesPage(limit: Int, offset: Int): Flow<List<PoetSummary>> =
          flow {
            if (shouldFail) throw IOException("simulated read error")
            emit(emptyList())
          }
      }

    val viewModel = PoetsViewModel(libraryRepository = failingRepo)
    awaitCondition { viewModel.uiState.value is PoetsUiState.Error }

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.DEFAULT) {
        PoetsRoute(viewModel = viewModel, onPoetClick = {})
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("poets_error_state").assertIsDisplayed()
    composeTestRule.onNodeWithText("خطا در بارگذاری فهرست شاعران").assertIsDisplayed()

    shouldFail = false
    composeTestRule.onNodeWithTag("poets_error_state_retry").performClick()
    awaitCondition { viewModel.uiState.value is PoetsUiState.Empty }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("poets_empty_state").assertIsDisplayed()
  }

  @Test
  fun poetsScreenRendersLoadingStateCleanly() {
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.CHEERFUL_SOFT) {
        PoetsScreen(
          uiState = PoetsUiState.Loading,
          onPoetClick = {},
          onLoadMore = {},
          onRetry = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("poets_loading_state").assertIsDisplayed()
  }
}
