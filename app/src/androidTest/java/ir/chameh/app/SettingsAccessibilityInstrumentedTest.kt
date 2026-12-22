package ir.chameh.app

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.chameh.app.core.ui.theme.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Settings navigation and theme picker accessibility baseline for Stage 6B. */
@RunWith(AndroidJUnit4::class)
class SettingsAccessibilityInstrumentedTest {
  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun settingsActionsExposeClickSemanticsAndAccessibleTouchTargets() {
    composeTestRule.waitUntil(timeoutMillis = 15_000L) {
      composeTestRule.onAllNodesWithTag("home_settings_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("home_settings_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 15_000L) {
      composeTestRule.onAllNodesWithTag("settings_screen").fetchSemanticsNodes().isNotEmpty()
    }

    val tags = ThemeMode.entries.map { "theme_option_${it.id}" } + "settings_about_row"
    tags.forEach { tag ->
      val node = composeTestRule.onNodeWithTag(tag)
      node.performScrollTo()
      node.assertIsDisplayed()
      node.assertHasClickAction()
      val bounds = node.fetchSemanticsNode().boundsInRoot
      val minimumTargetPx = 48f * composeTestRule.density.density
      assertTrue(
        "$tag must have at least a 48dp by 48dp interactive target; actual: ${bounds.width}x${bounds.height}px",
        bounds.width >= minimumTargetPx && bounds.height >= minimumTargetPx,
      )
    }
  }
}
