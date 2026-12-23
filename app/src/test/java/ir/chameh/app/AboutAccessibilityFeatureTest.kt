package ir.chameh.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import ir.chameh.app.core.settings.AppVersionInfo
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.features.about.AboutScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AboutAccessibilityFeatureTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun versionMetadataIsReachableByScrolling() {
    val version = AppVersionInfo("1.2.3", 42, "ir.chameh.app")
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        AboutScreen(onNavigateBack = {}, versionInfo = version)
      }
    }
    composeTestRule.onNodeWithTag("about_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_version_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("ir.chameh.app").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("1.2.3").assertIsDisplayed()
    composeTestRule.onNodeWithText("42").assertIsDisplayed()
  }
}
