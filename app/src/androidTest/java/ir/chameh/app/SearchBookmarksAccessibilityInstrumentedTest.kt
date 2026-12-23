package ir.chameh.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.features.bookmarks.BookmarkItem
import ir.chameh.app.features.bookmarks.BookmarksScreen
import ir.chameh.app.features.bookmarks.BookmarksUiState
import ir.chameh.app.features.search.SearchScreen
import ir.chameh.app.features.search.SearchUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** RTL regression coverage for search input and bookmark navigation. */
@RunWith(AndroidJUnit4::class)
class SearchBookmarksAccessibilityInstrumentedTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun searchInputHasLabelAndClearActionInRtl() {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
          var query by remember { mutableStateOf("") }
          SearchScreen(
            uiState = SearchUiState(query = query),
            onQueryChange = { query = it },
            onClearQuery = { query = "" },
            onRetry = {},
            onLoadMore = {},
            onOpenResult = {},
            onNavigateBack = {},
          )
        }
      }
    }
    val input = composeTestRule.onNodeWithTag("search_query_input")
    input.assertIsDisplayed()
    input.assert(hasContentDescription(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.search_title)))
    input.performTextInput("حافظ ۱۲۳ ABC")
    val clear = composeTestRule.onNodeWithTag("search_clear_button")
    clear.assertIsDisplayed().assertHasClickAction()
    clear.performClick()
    clear.assertDoesNotExist()
  }

  @Test
  fun mixedDirectionBookmarkRemainsActionableInRtl() {
    var opened: Long? = null
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
          BookmarksScreen(
            uiState = BookmarksUiState.Content(
              listOf(BookmarkItem(42L, "غزل ۱۲۳ (ABC)", "حافظ • دیوان")),
            ),
            onOpenPoem = { opened = it },
            onNavigateBack = {},
          )
        }
      }
    }
    val row = composeTestRule.onNodeWithTag("bookmark_item_42")
    row.assertIsDisplayed().assertHasClickAction()
    row.performClick()
    composeTestRule.runOnIdle { assertEquals(42L, opened) }
  }
}
