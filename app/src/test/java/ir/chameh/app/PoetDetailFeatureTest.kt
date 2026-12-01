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
import ir.chameh.app.features.poetdetail.PoetDetailRoute
import ir.chameh.app.features.poetdetail.PoetDetailUiState
import ir.chameh.app.features.poetdetail.PoetDetailViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class PoetDetailFeatureTest {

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

  private fun awaitCondition(timeoutMillis: Long = 5_000L, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      if (condition()) return
      Thread.sleep(15)
    }
    shadowOf(Looper.getMainLooper()).idle()
    assertTrue("Timed out waiting for PoetDetailViewModel state", condition())
  }

  @Test
  fun existingPoetDisplaysDetailsAndOrderedCollectionsWithRealCounts() {
    val importResult =
      runBlocking {
        repository.importPoetBundle(
          PoetImportBundle(
            name = "سعدی",
            slug = "saadi",
            description = "استاد سخن و شاعر نامدار شیراز",
            birthYear = 606,
            deathYear = 690,
            imageUrl = "not-a-valid-url",
            collections =
              listOf(
                CollectionImportBundle(
                  title = "بوستان",
                  slug = "boostan",
                  sortOrder = 2,
                  poems = listOf(PoemImportBundle(title = "باب اول", slug = "bab-1")),
                ),
                CollectionImportBundle(
                  title = "غزلیات",
                  slug = "ghazaliat",
                  sortOrder = 1,
                  poems =
                    listOf(
                      PoemImportBundle(title = "غزل ۱", slug = "g1"),
                      PoemImportBundle(title = "غزل ۲", slug = "g2"),
                    ),
                ),
              ),
          ),
        )
      }

    val viewModel =
      PoetDetailViewModel(poetId = importResult.poetId, libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is PoetDetailUiState.Content }

    var selectedCollectionId: Long? = null
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.DARK_GREEN) {
        PoetDetailRoute(
          viewModel = viewModel,
          onCollectionClick = { selectedCollectionId = it },
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    val state = viewModel.uiState.value as PoetDetailUiState.Content
    assertEquals(listOf("غزلیات", "بوستان"), state.collections.map { it.collection.title })
    assertEquals(3, state.totalPoemCount)

    composeTestRule.onNodeWithTag("poet_detail_name").assertIsDisplayed()
    composeTestRule.onNodeWithText("۶۰۶ – ۶۹۰").assertIsDisplayed()
    composeTestRule.onNodeWithText("۲ مجموعه • ۳ شعر").assertIsDisplayed()
    composeTestRule.onNodeWithText("استاد سخن و شاعر نامدار شیراز").assertIsDisplayed()
    // Invalid image URL must be hidden without rendering a portrait node.
    composeTestRule.onNodeWithTag("poet_detail_portrait").assertDoesNotExist()

    val firstCollectionId = state.collections.first().collection.id
    composeTestRule.onNodeWithTag("collection_item_$firstCollectionId").performClick()
    composeTestRule.waitForIdle()
    assertEquals(firstCollectionId, selectedCollectionId)
  }

  @Test
  fun poetWithoutCollectionsHidesOptionalFieldsAndDisplaysEmptyCollectionsState() {
    val importResult =
      runBlocking {
        repository.importPoetBundle(
          PoetImportBundle(
            name = "خیام",
            slug = "khayyam",
          ),
        )
      }

    val viewModel =
      PoetDetailViewModel(poetId = importResult.poetId, libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is PoetDetailUiState.Content }

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        PoetDetailRoute(
          viewModel = viewModel,
          onCollectionClick = {},
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("poet_detail_name").assertIsDisplayed()
    composeTestRule.onNodeWithTag("poet_detail_lifespan").assertDoesNotExist()
    composeTestRule.onNodeWithTag("poet_detail_bio").assertDoesNotExist()
    composeTestRule.onNodeWithTag("poet_detail_portrait").assertDoesNotExist()
    composeTestRule.onNodeWithTag("poet_detail_empty_collections").assertIsDisplayed()
    composeTestRule.onNodeWithText("مجموعه‌ای ثبت نشده است").assertIsDisplayed()
  }

  @Test
  fun missingPoetShowsNotFoundStateWithBackAction() {
    val viewModel = PoetDetailViewModel(poetId = 999_999L, libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is PoetDetailUiState.NotFound }

    var backPressed = false
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.CHEERFUL_SOFT) {
        PoetDetailRoute(
          viewModel = viewModel,
          onCollectionClick = {},
          onNavigateBack = { backPressed = true },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("poet_detail_not_found_state").assertIsDisplayed()
    composeTestRule.onNodeWithText("شاعر موردنظر پیدا نشد").assertIsDisplayed()

    composeTestRule.onNodeWithTag("poet_detail_not_found_state_retry").performClick()
    composeTestRule.waitForIdle()
    assertTrue(backPressed)
  }
}
