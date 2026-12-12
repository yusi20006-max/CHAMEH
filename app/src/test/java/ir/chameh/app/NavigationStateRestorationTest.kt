package ir.chameh.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import ir.chameh.app.core.ui.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavigationStateRestorationTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun navigationStackSurvivesStateRestoreAndBackStillWorks() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      ChamehAppContent(
        selectedTheme = ThemeMode.MINIMAL_WHITE,
        onSelectTheme = {},
      )
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_settings_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_about_row").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("about_screen").assertIsDisplayed()

    // Simulates the activity being recreated (e.g. rotation) with saved instance state.
    restorationTester.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("about_screen").assertIsDisplayed()

    // The restored back stack is intact: About -> Settings -> Home.
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()
  }
}
