package ir.chameh.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.features.bookmarks.BookmarkItem
import ir.chameh.app.features.bookmarks.BookmarksScreen
import ir.chameh.app.features.bookmarks.BookmarksUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookmarksScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  private fun show(state: BookmarksUiState, onOpenPoem: (Long) -> Unit = {}, onBack: () -> Unit = {}) {
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        BookmarksScreen(uiState = state, onOpenPoem = onOpenPoem, onNavigateBack = onBack)
      }
    }
  }

  @Test
  fun emptyStateIsShownWhenNothingIsSaved() {
    show(BookmarksUiState.Content(emptyList()))
    composeTestRule.onNodeWithTag("bookmarks_screen").assertIsDisplayed()
    composeTestRule.onNodeWithText("هنوز شعری ذخیره نشده است").assertIsDisplayed()
  }

  @Test
  fun errorStateIsShown() {
    show(BookmarksUiState.Error)
    composeTestRule.onNodeWithText("خطا در بارگذاری ذخیره‌ها").assertIsDisplayed()
  }

  @Test
  fun savedPoemShowsTitleAndContextAndOpensOnClick() {
    var opened = -1L
    show(
      BookmarksUiState.Content(listOf(BookmarkItem(7L, "غزل ۱", "حافظ • دیوان"))),
      onOpenPoem = { opened = it },
    )
    composeTestRule.onNodeWithText("غزل ۱").assertIsDisplayed()
    composeTestRule.onNodeWithText("حافظ • دیوان").assertIsDisplayed()
    composeTestRule.onNodeWithTag("bookmark_item_7").performClick()
    assertEquals(7L, opened)
  }
}
