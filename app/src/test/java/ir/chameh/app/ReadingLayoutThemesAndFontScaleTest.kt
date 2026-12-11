package ir.chameh.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.width
import ir.chameh.app.core.settings.PoetryFontSize
import ir.chameh.app.core.settings.ReadingLayout
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Verse
import ir.chameh.app.features.poemreader.PoemReaderScreen
import ir.chameh.app.features.poemreader.PoemReaderUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1600dp")
class ReadingLayoutThemesAndFontScaleTest {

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

  private var themeMode by mutableStateOf(ThemeMode.MINIMAL_WHITE)
  private var fontScale by mutableStateOf(1f)

  @Test
  fun versesAndNumbersStayVisibleInEveryThemeAtDefaultAndLargeSystemFont() {
    composeTestRule.setContent {
      val base = LocalDensity.current
      CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
        ChamehTheme(themeMode = themeMode) {
          PoemReaderScreen(
            uiState = content,
            fontSize = PoetryFontSize.MEDIUM,
            onSelectFontSize = {},
            onRetry = {},
            onNavigateBack = {},
            readingLayout = ReadingLayout(showVerseNumbers = true),
          )
        }
      }
    }

    listOf(1f, 2f).forEach { scale ->
      fontScale = scale
      ThemeMode.entries.forEach { mode ->
        themeMode = mode
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("verse_first_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("verse_number_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("verse_free_1").assertIsDisplayed()
        val numberWidth =
          composeTestRule.onNodeWithTag("verse_number_0").getUnclippedBoundsInRoot().width.value
        assertTrue(
          "number text too narrow for $mode at font scale $scale: $numberWidth dp (expected >= 28)",
          // The column is at least 32dp wide, but the tagged text node sits inside the 4dp end
          // padding, so its own width is at least 28dp.
          numberWidth >= 27.5f,
        )
      }
    }
  }
}
