package ir.chameh.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import ir.chameh.app.core.ui.theme.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1600dp")
class HeadingSemanticsTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

  private fun headingCount(): Int =
    composeTestRule.onAllNodes(isHeading).fetchSemanticsNodes().size

  @Test
  fun settingsAndAboutExposeHeadingsToScreenReaders() {
    composeTestRule.setContent {
      ChamehAppContent(
        selectedTheme = ThemeMode.MINIMAL_WHITE,
        onSelectTheme = {},
      )
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_settings_button").performClick()
    composeTestRule.waitForIdle()
    // Top bar title + "appearance" and "about" section labels.
    val settings = headingCount()
    assertTrue("settings should expose at least 3 headings, found $settings", settings >= 3)

    composeTestRule.onNodeWithTag("settings_about_row").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    // Top bar title + "principles" and "version" section labels.
    val about = headingCount()
    assertTrue("about should expose at least 3 headings, found $about", about >= 3)
  }
}
