package ir.chameh.app

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import ir.chameh.app.core.settings.PoetryFontSize
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Verse
import ir.chameh.app.features.poemreader.PoemReaderScreen
import ir.chameh.app.features.poemreader.PoemReaderUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReaderBookmarkButtonTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val content =
    PoemReaderUiState.Content(
      poem = Poem(id = 1L, collectionId = 1L, title = "شعر", normalizedTitle = "", sortOrder = 1, slug = "s"),
      collection = null,
      poet = null,
      verses = listOf(Verse(id = 1L, poemId = 1L, position = 0, text = "بیت", normalizedText = "")),
    )

  private fun show(isBookmarked: Boolean, onToggle: () -> Unit) {
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        PoemReaderScreen(
          uiState = content,
          fontSize = PoetryFontSize.MEDIUM,
          onSelectFontSize = {},
          onRetry = {},
          onNavigateBack = {},
          isBookmarked = isBookmarked,
          onToggleBookmark = onToggle,
        )
      }
    }
  }

  @Test
  fun buttonOffersSaveWhenNotBookmarkedAndInvokesToggle() {
    var toggles = 0
    show(isBookmarked = false, onToggle = { toggles++ })
    composeTestRule
      .onNodeWithTag("reader_bookmark_button")
      .assertContentDescriptionEquals("ذخیرهٔ شعر")
      .performClick()
    assertEquals(1, toggles)
  }

  @Test
  fun buttonOffersRemoveWhenBookmarked() {
    show(isBookmarked = true, onToggle = {})
    composeTestRule
      .onNodeWithTag("reader_bookmark_button")
      .assertContentDescriptionEquals("حذف شعر از ذخیره‌ها")
  }
}
