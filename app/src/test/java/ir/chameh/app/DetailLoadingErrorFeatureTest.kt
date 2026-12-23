package ir.chameh.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.repository.LibraryRepository
import ir.chameh.app.features.poetdetail.PoetDetailRoute
import ir.chameh.app.features.poetdetail.PoetDetailUiState
import ir.chameh.app.features.poetdetail.PoetDetailViewModel
import ir.chameh.app.features.collectionpoems.CollectionPoemsRoute
import ir.chameh.app.features.collectionpoems.CollectionPoemsUiState
import ir.chameh.app.features.collectionpoems.CollectionPoemsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Regression coverage for loading, failure and retry on both detail routes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DetailLoadingErrorFeatureTest {
  @get:Rule val composeTestRule = createComposeRule()
  private lateinit var database: ir.chameh.app.data.local.database.ChamehDatabase
  private lateinit var base: LibraryRepository

  @Before
  fun setUp() {
    database = DatabaseModule.createInMemoryDatabase(ApplicationProvider.getApplicationContext<Context>())
    base = LibraryRepositoryImpl(database = database, clock = { 1_700_000_000_000L })
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun poetDetailShowsLoadingThenErrorAndRetries() {
    val gate = CompletableDeferred<Unit>()
    var attempts = 0
    val repository = object : LibraryRepository by base {
      override fun observePoetById(poetId: Long) = flow {
        gate.await()
        if (attempts++ == 0) error("Test failure")
        emit(null as ir.chameh.app.domain.model.Poet?)
      }
      override fun observeCollectionSummariesByPoet(poetId: Long) =
        flowOf(emptyList<ir.chameh.app.domain.model.CollectionSummary>())
    }
    val viewModel = PoetDetailViewModel(poetId = 1L, libraryRepository = repository)
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        PoetDetailRoute(viewModel = viewModel, onCollectionClick = {}, onNavigateBack = {})
      }
    }
    composeTestRule.onNodeWithTag("poet_detail_loading_state").assertIsDisplayed()
    gate.complete(Unit)
    composeTestRule.waitUntil(timeoutMillis = 10_000) { viewModel.uiState.value is PoetDetailUiState.Error }
    composeTestRule.onNodeWithTag("poet_detail_error_state").assertIsDisplayed()
    composeTestRule.onNodeWithTag("poet_detail_error_state_retry").performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) { viewModel.uiState.value is PoetDetailUiState.NotFound }
    composeTestRule.onNodeWithTag("poet_detail_not_found_state").assertIsDisplayed()
  }

  @Test
  fun collectionShowsLoadingThenErrorAndRetries() {
    val gate = CompletableDeferred<Unit>()
    var attempts = 0
    val repository = object : LibraryRepository by base {
      override fun observeCollectionById(collectionId: Long) = flow {
        gate.await()
        if (attempts++ == 0) error("Test failure")
        emit(null as ir.chameh.app.domain.model.Collection?)
      }
      override fun observePoemCountByCollection(collectionId: Long) = flowOf(0)
      override suspend fun getCollectionById(collectionId: Long): ir.chameh.app.domain.model.Collection? = null
    }
    val viewModel = CollectionPoemsViewModel(collectionId = 1L, libraryRepository = repository)
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        CollectionPoemsRoute(viewModel = viewModel, onPoemClick = {}, onNavigateBack = {})
      }
    }
    composeTestRule.onNodeWithTag("collection_poems_loading_state").assertIsDisplayed()
    gate.complete(Unit)
    composeTestRule.waitUntil(timeoutMillis = 10_000) { viewModel.uiState.value is CollectionPoemsUiState.Error }
    composeTestRule.onNodeWithTag("collection_poems_error_state").assertIsDisplayed()
    composeTestRule.onNodeWithTag("collection_poems_error_state_retry").performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) { viewModel.uiState.value is CollectionPoemsUiState.NotFound }
    composeTestRule.onNodeWithTag("collection_poems_not_found_state").assertIsDisplayed()
  }
}
