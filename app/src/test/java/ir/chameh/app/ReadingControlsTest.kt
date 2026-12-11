package ir.chameh.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.height
import ir.chameh.app.core.settings.LineSpacing
import ir.chameh.app.core.settings.PoetryFontSize
import ir.chameh.app.core.settings.ReadingLayout
import ir.chameh.app.core.settings.ReadingLayoutActions
import ir.chameh.app.core.settings.VerseSpacing
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Verse
import ir.chameh.app.features.poemreader.PoemReaderScreen
import ir.chameh.app.features.poemreader.PoemReaderUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReadingControlsTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val content =
    PoemReaderUiState.Content(
      poem = Poem(id = 1L, collectionId = 1L, title = "شعر", normalizedTitle = "", sortOrder = 1, slug = "s"),
      collection = null,
      poet = null,
      verses =
        listOf(
          Verse(id = 1L, poemId = 1L, position = 0, text = "یک دو", normalizedText = "", firstHemistich = "مصراع اول", secondHemistich = "مصراع دوم"),
          Verse(id = 2L, poemId = 1L, position = 1, text = "بیت آزاد", normalizedText = ""),
        ),
    )

  private var layout by mutableStateOf(ReadingLayout())

  private fun show() {
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        PoemReaderScreen(
          uiState = content,
          fontSize = PoetryFontSize.MEDIUM,
          onSelectFontSize = {},
          onRetry = {},
          onNavigateBack = {},
          readingLayout = layout,
          readingLayoutActions =
            ReadingLayoutActions(
              onSelectLineSpacing = { layout = layout.copy(lineSpacing = it) },
              onSelectVerseSpacing = { layout = layout.copy(verseSpacing = it) },
              onSetShowVerseNumbers = { layout = layout.copy(showVerseNumbers = it) },
            ),
        )
      }
    }
    composeTestRule.onNodeWithTag("reader_font_size_button").performClick()
    composeTestRule.waitForIdle()
  }

  private fun firstHemistichHeightDp(): Float =
    composeTestRule.onNodeWithTag("verse_first_0").getUnclippedBoundsInRoot().height.value

  @Test
  fun panelShowsDefaultsAndEverySpacingOptionCanBeSelected() {
    layout = ReadingLayout()
    show()
    composeTestRule.onNodeWithTag("reader_layout_panel").assertIsDisplayed()
    composeTestRule.onNodeWithTag("line_spacing_option_normal").assertIsSelected()
    composeTestRule.onNodeWithTag("verse_spacing_option_normal").assertIsSelected()
    composeTestRule.onNodeWithTag("verse_numbers_toggle").assertIsOff()

    LineSpacing.entries.forEach {
      composeTestRule.onNodeWithTag("line_spacing_option_${it.id}").performClick()
      composeTestRule.onNodeWithTag("line_spacing_option_${it.id}").assertIsSelected()
      assertEquals(it, layout.lineSpacing)
    }
    VerseSpacing.entries.forEach {
      composeTestRule.onNodeWithTag("verse_spacing_option_${it.id}").performClick()
      composeTestRule.onNodeWithTag("verse_spacing_option_${it.id}").assertIsSelected()
      assertEquals(it, layout.verseSpacing)
    }
  }

  @Test
  fun verseNumbersAppearOnlyWhenEnabled() {
    layout = ReadingLayout()
    show()
    composeTestRule.onNodeWithTag("verse_number_0").assertDoesNotExist()

    composeTestRule.onNodeWithTag("verse_numbers_toggle").performClick()
    composeTestRule.onNodeWithTag("verse_numbers_toggle").assertIsOn()
    composeTestRule.onNodeWithTag("verse_number_0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("verse_number_1").assertIsDisplayed()

    composeTestRule.onNodeWithTag("verse_numbers_toggle").performClick()
    composeTestRule.onNodeWithTag("verse_number_0").assertDoesNotExist()
  }

  @Test
  fun lineSpacingChangesTheRenderedLineHeight() {
    layout = ReadingLayout(lineSpacing = LineSpacing.COMPACT)
    show()
    val compact = firstHemistichHeightDp()

    composeTestRule.onNodeWithTag("line_spacing_option_relaxed").performClick()
    composeTestRule.waitForIdle()
    val relaxed = firstHemistichHeightDp()

    assertTrue("relaxed ($relaxed) should be taller than compact ($compact)", relaxed > compact)
  }
}
