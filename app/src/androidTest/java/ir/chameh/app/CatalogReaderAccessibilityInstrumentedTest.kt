package ir.chameh.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.chameh.app.core.settings.PoetryFontSize
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.domain.model.RemotePoetSummary
import ir.chameh.app.domain.model.Verse
import ir.chameh.app.features.catalog.CatalogDownloadState
import ir.chameh.app.features.catalog.CatalogPoetItem
import ir.chameh.app.features.catalog.GanjoorCatalogScreen
import ir.chameh.app.features.catalog.GanjoorCatalogUiState
import ir.chameh.app.features.poemreader.PoemReaderScreen
import ir.chameh.app.features.poemreader.PoemReaderUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** RTL regression coverage for the catalog and poem reader accessibility surfaces. */
@RunWith(AndroidJUnit4::class)
class CatalogReaderAccessibilityInstrumentedTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun catalogSearchAndPoetNavigationRemainAccessibleInRtl() {
    var openedPoetId: Int? = null
    var changedQuery = ""
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
          GanjoorCatalogScreen(
            uiState = GanjoorCatalogUiState.Content(
              poets = listOf(
                CatalogPoetItem(
                  poet = RemotePoetSummary(
                    ganjoorId = 42,
                    name = "حافظ",
                    rootCatId = 42,
                  ),
                  downloadState = CatalogDownloadState.NOT_DOWNLOADED,
                ),
              ),
              totalCatalogCount = 1,
              totalFilteredCount = 1,
              query = "",
              hasMore = false,
            ),
            onQueryChange = { changedQuery = it },
            onClearSearch = {},
            onPoetClick = { openedPoetId = it },
            onLoadMore = {},
            onRetry = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("ganjoor_catalog_screen").assertIsDisplayed()
    val search = composeTestRule.onNodeWithTag("catalog_search_field")
    search.assertIsDisplayed()
    search.performTextInput("حافظ ۱۲۳ ABC")
    composeTestRule.runOnIdle { assertEquals("حافظ ۱۲۳ ABC", changedQuery) }

    val poet = composeTestRule.onNodeWithTag("catalog_poet_item_42")
    poet.assertIsDisplayed().assertHasClickAction()
    val bounds = poet.fetchSemanticsNode().boundsInRoot
    val minTargetPx = 48f * composeTestRule.density.density
    assertTrue(
      "Catalog poet row must expose a 48dp touch target; actual: ${bounds.width}x${bounds.height}px",
      bounds.width >= minTargetPx && bounds.height >= minTargetPx,
    )
    poet.performClick()
    composeTestRule.runOnIdle { assertEquals(42, openedPoetId) }
  }

  @Test
  fun readerContentAndPrimaryActionsRemainAccessibleInRtl() {
    var bookmarkToggles = 0
    var selectedFontSize: PoetryFontSize? = null
    val poem = Poem(
      collectionId = 7L,
      title = "غزل ۱۲۳ (ABC)",
      normalizedTitle = "غزل",
      slug = "ghazal",
    )
    val poet = Poet(name = "حافظ", normalizedName = "حافظ", slug = "hafez")
    val collection = Collection(
      poetId = 1L,
      title = "دیوان حافظ",
      normalizedTitle = "دیوان حافظ",
      slug = "divan",
    )
    val verse = Verse(
      id = 10L,
      poemId = poem.id,
      position = 0,
      text = "به نام خداوند جان و خرد",
      normalizedText = "به نام خداوند جان و خرد",
      firstHemistich = "به نام خداوند جان و خرد",
      secondHemistich = "کزین برتر اندیشه برنگذرد",
    )

    composeTestRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
          PoemReaderScreen(
            uiState = PoemReaderUiState.Content(
              poem = poem,
              collection = collection,
              poet = poet,
              verses = listOf(verse),
            ),
            fontSize = PoetryFontSize.MEDIUM,
            onSelectFontSize = { selectedFontSize = it },
            onRetry = {},
            onNavigateBack = {},
            onToggleBookmark = { bookmarkToggles++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("poem_reader_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("poem_reader_poem_title").assertIsDisplayed()
    composeTestRule.onNodeWithTag("verse_couplet_0").assertIsDisplayed()

    val bookmark = composeTestRule.onNodeWithTag("reader_bookmark_button")
    bookmark.assertIsDisplayed().assertHasClickAction()
    bookmark.performClick()
    composeTestRule.runOnIdle { assertEquals(1, bookmarkToggles) }

    val fontSize = composeTestRule.onNodeWithTag("reader_font_size_button")
    fontSize.assertIsDisplayed().assertHasClickAction()
    fontSize.performClick()
    val largeOption = composeTestRule.onNodeWithTag("font_size_option_large")
    largeOption.assertIsDisplayed().assertHasClickAction()
    largeOption.performClick()
    composeTestRule.runOnIdle { assertEquals(PoetryFontSize.LARGE, selectedFontSize) }
  }
}
