package ir.chameh.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * First-launch smoke test on a real Android runtime (the CI emulator): the real MainActivity starts,
 * opens the real Room database and DataStore, and shows the Home screen.
 */
@RunWith(AndroidJUnit4::class)
class LaunchSmokeInstrumentedTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun mainActivityLaunchesAndShowsHome() {
    composeTestRule.waitUntil(timeoutMillis = 15_000L) {
      composeTestRule.onAllNodesWithTag("home_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()
  }
}
