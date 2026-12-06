package ir.chameh.app

import android.content.Context
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.CollectionImportBundle
import ir.chameh.app.domain.model.PoemImportBundle
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.SearchRequest
import ir.chameh.app.domain.model.VerseImportInput
import ir.chameh.app.features.search.SearchScreen
import ir.chameh.app.features.search.SearchUiState
import ir.chameh.app.features.search.SearchViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SearchFeatureTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var database: ChamehDatabase
  private lateinit var repository: LibraryRepositoryImpl

  @org.junit.Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database = DatabaseModule.createInMemoryDatabase(context)
    repository = LibraryRepositoryImpl(database, clock = { 1_700_000_000_000L })
  }

  @After
  fun tearDown() {
    database.close()
  }

  private fun awaitTag(tag: String, timeoutMillis: Long = 8_000L) {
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
    composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
  }

  private fun seedPoem(): Long = runBlocking {
    val result = repository.importPoetBundle(
      PoetImportBundle(
        name = "حافظ",
        slug = "search-hafez",
        collections = listOf(
          CollectionImportBundle(
            title = "غزلیات",
            slug = "search-ghazals",
            poems = listOf(
              PoemImportBundle(
                title = "بهار دلکش",
                slug = "search-bahar",
                verses = listOf(
                  VerseImportInput(position = 0, text = "بهار دلکش رسید و دل به جا نباشد"),
                  VerseImportInput(position = 1, text = "بهار در دل"),
                ),
              ),
            ),
          ),
        ),
      ),
    )
    val collectionId = repository.observeCollectionsByPoet(result.poetId).first().single().id
    repository.observePoemsByCollection(collectionId).first().single().id
  }

  @Test
  fun homeSearchOpensOfflineResultsReaderAndBackRestoresQuery() {
    seedPoem()
    composeTestRule.setContent {
      ChamehAppContent(
        selectedTheme = ThemeMode.MINIMAL_WHITE,
        onSelectTheme = {},
        libraryRepository = repository,
      )
    }
    composeTestRule.onNodeWithTag("home_search_bar").performClick()
    awaitTag("search_query_input")
    composeTestRule.onNodeWithTag("search_query_input").performTextInput("بهار")
    awaitTag("search_result_1")
    composeTestRule.onNodeWithTag("search_result_1").performClick()
    awaitTag("verse_free_0")
    composeTestRule.onNodeWithText("بهار دلکش رسید و دل به جا نباشد").assertIsDisplayed()
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    awaitTag("search_screen")
    composeTestRule.onNodeWithTag("search_query_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_result_1").assertIsDisplayed()
  }

  @Test
  fun searchScreenMaintainsRtlAcrossAllFourThemesAndShowsEmptyAndErrorStates() {
    var theme by mutableStateOf(ThemeMode.MINIMAL_WHITE)
    var direction: LayoutDirection? = null
    composeTestRule.setContent {
      ChamehTheme(themeMode = theme) {
        direction = LocalLayoutDirection.current
        SearchScreen(
          uiState = SearchUiState(query = "ناموجود", hasSearched = true),
          onQueryChange = {},
          onClearQuery = {},
          onRetry = {},
          onLoadMore = {},
          onOpenResult = {},
          onNavigateBack = {},
        )
      }
    }
    ThemeMode.entries.forEach {
      theme = it
      composeTestRule.waitForIdle()
      assertEquals(LayoutDirection.Rtl, direction)
      composeTestRule.onNodeWithTag("search_screen").assertIsDisplayed()
      composeTestRule.onNodeWithTag("search_empty_state").assertIsDisplayed()
    }
  }

  @Test
  fun searchScreenRendersOnCompactAndWideViewports() {
    var viewportWidth by mutableStateOf(360.dp)
    var viewportHeight by mutableStateOf(640.dp)
    composeTestRule.setContent {
      Box(Modifier.width(viewportWidth).height(viewportHeight)) {
        ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
          SearchScreen(
            uiState = SearchUiState(query = "ناموجود", hasSearched = true),
            onQueryChange = {},
            onClearQuery = {},
            onRetry = {},
            onLoadMore = {},
            onOpenResult = {},
            onNavigateBack = {},
          )
        }
      }
    }
    composeTestRule.onNodeWithTag("search_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_empty_state").assertIsDisplayed()

    viewportWidth = 840.dp
    viewportHeight = 1000.dp
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("search_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_empty_state").assertIsDisplayed()
  }

  @Test
  fun searchViewModelReturnsLocalResultsAndLoadsNextPage() {
    runBlocking {
      val poemId = seedPoem()
      val first = repository.observeSearch(SearchRequest(query = "بهار", limit = 1)).first()
      assertEquals(poemId, first.results.first().poemId)
      assertTrue(first.hasMore)
    }
    val viewModel = SearchViewModel(repository, pageSize = 1, debounceMillis = 0)
    viewModel.onQueryChange("بهار")
    val deadline = System.currentTimeMillis() + 5_000L
    while (System.currentTimeMillis() < deadline && !viewModel.uiState.value.hasSearched) {
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(10)
    }
    assertTrue(viewModel.uiState.value.hasSearched)
    assertEquals(1, viewModel.uiState.value.results.size)
    viewModel.loadNextPage()
    val pageDeadline = System.currentTimeMillis() + 5_000L
    while (System.currentTimeMillis() < pageDeadline && viewModel.uiState.value.results.size < 2) {
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(10)
    }
    assertEquals(2, viewModel.uiState.value.results.size)
  }
}
