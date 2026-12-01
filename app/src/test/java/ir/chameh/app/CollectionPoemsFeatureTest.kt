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
import ir.chameh.app.features.collectionpoems.CollectionPoemsRoute
import ir.chameh.app.features.collectionpoems.CollectionPoemsUiState
import ir.chameh.app.features.collectionpoems.CollectionPoemsViewModel
import kotlinx.coroutines.flow.first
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
class CollectionPoemsFeatureTest {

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
    assertTrue("Timed out waiting for CollectionPoemsViewModel state", condition())
  }

  @Test
  fun collectionPoemsDisplaysPoetNameCollectionTitleAndOrderedPoems() {
    val collectionId =
      runBlocking {
        val result =
          repository.importPoetBundle(
            PoetImportBundle(
              name = "مولانا",
              slug = "molavi",
              collections =
                listOf(
                  CollectionImportBundle(
                    title = "دیوان شمس",
                    slug = "shams",
                    poems =
                      listOf(
                        PoemImportBundle(
                          title = "غزل دوم",
                          slug = "g-2",
                          sortOrder = 2,
                          excerpt = "ای قوم به حج رفته کجایید کجایید",
                        ),
                        PoemImportBundle(
                          title = "غزل اول",
                          slug = "g-1",
                          sortOrder = 1,
                          excerpt = "بشنو از نی چون حکایت می‌کند",
                        ),
                      ),
                  ),
                ),
            ),
          )
        repository.observeCollectionsByPoet(result.poetId).first().single().id
      }

    val viewModel =
      CollectionPoemsViewModel(collectionId = collectionId, libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is CollectionPoemsUiState.Content }

    var clickedPoemId: Long? = null
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        CollectionPoemsRoute(
          viewModel = viewModel,
          onPoemClick = { clickedPoemId = it },
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    val state = viewModel.uiState.value as CollectionPoemsUiState.Content
    assertEquals(listOf("غزل اول", "غزل دوم"), state.poems.map { it.title })
    assertEquals("مولانا", state.poet?.name)
    assertEquals(2, state.totalCount)

    composeTestRule.onNodeWithText("دیوان شمس").assertIsDisplayed()
    composeTestRule.onNodeWithText("مولانا • ۲ شعر").assertIsDisplayed()
    composeTestRule.onNodeWithText("غزل اول").assertIsDisplayed()
    composeTestRule.onNodeWithText("غزل دوم").assertIsDisplayed()

    val firstPoemId = state.poems.first().id
    composeTestRule.onNodeWithTag("poem_item_$firstPoemId").performClick()
    composeTestRule.waitForIdle()
    assertEquals(firstPoemId, clickedPoemId)
  }

  @Test
  fun collectionPoemsPaginatesWithoutDuplicateRequests() {
    val collectionId =
      runBlocking {
        val result =
          repository.importPoetBundle(
            PoetImportBundle(
              name = "عطار",
              slug = "attar",
              collections =
                listOf(
                  CollectionImportBundle(
                    title = "منطق‌الطیر",
                    slug = "mantegh",
                    poems =
                      (1..8).map { idx ->
                        PoemImportBundle(
                          title = "شعر $idx",
                          slug = "poem-$idx",
                          sortOrder = idx,
                        )
                      },
                  ),
                ),
            ),
          )
        repository.observeCollectionsByPoet(result.poetId).first().single().id
      }

    val viewModel =
      CollectionPoemsViewModel(
        collectionId = collectionId,
        libraryRepository = repository,
        pageSize = 3,
      )
    awaitCondition { viewModel.uiState.value is CollectionPoemsUiState.Content }

    val page1 = viewModel.uiState.value as CollectionPoemsUiState.Content
    assertEquals(3, page1.poems.size)
    assertEquals(8, page1.totalCount)
    assertTrue(page1.hasMore)

    // Guard duplicate rapid triggers.
    viewModel.loadNextPage()
    viewModel.loadNextPage()
    awaitCondition {
      val s = viewModel.uiState.value as? CollectionPoemsUiState.Content
      s != null && !s.isLoadingMore && s.poems.size == 6
    }

    val page2 = viewModel.uiState.value as CollectionPoemsUiState.Content
    assertEquals(6, page2.poems.distinctBy { it.id }.size)
    assertTrue(page2.hasMore)

    viewModel.loadNextPage()
    awaitCondition {
      val s = viewModel.uiState.value as? CollectionPoemsUiState.Content
      s != null && !s.isLoadingMore && s.poems.size == 8
    }

    val page3 = viewModel.uiState.value as CollectionPoemsUiState.Content
    assertEquals(8, page3.poems.size)
    assertFalse(page3.hasMore)
  }

  @Test
  fun emptyCollectionShowsPersianEmptyState() {
    val collectionId =
      runBlocking {
        val result =
          repository.importPoetBundle(
            PoetImportBundle(
              name = "نظامی",
              slug = "nezami",
              collections =
                listOf(
                  CollectionImportBundle(
                    title = "خسرو و شیرین",
                    slug = "khosrow",
                    poems = emptyList(),
                  ),
                ),
            ),
          )
        repository.observeCollectionsByPoet(result.poetId).first().single().id
      }

    val viewModel =
      CollectionPoemsViewModel(collectionId = collectionId, libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is CollectionPoemsUiState.Empty }

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.DARK_LAPIS) {
        CollectionPoemsRoute(
          viewModel = viewModel,
          onPoemClick = {},
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("collection_poems_empty_state").assertIsDisplayed()
    composeTestRule.onNodeWithText("شعری در این مجموعه نیست").assertIsDisplayed()
  }

  @Test
  fun missingCollectionShowsNotFoundStateWithBackAction() {
    val viewModel =
      CollectionPoemsViewModel(collectionId = 777_777L, libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is CollectionPoemsUiState.NotFound }

    var backPressed = false
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.DARK_GREEN) {
        CollectionPoemsRoute(
          viewModel = viewModel,
          onPoemClick = {},
          onNavigateBack = { backPressed = true },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("collection_poems_not_found_state").assertIsDisplayed()
    composeTestRule.onNodeWithText("مجموعهٔ موردنظر پیدا نشد").assertIsDisplayed()

    composeTestRule.onNodeWithTag("collection_poems_not_found_state_retry").performClick()
    composeTestRule.waitForIdle()
    assertTrue(backPressed)
  }
}
