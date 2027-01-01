package ir.chameh.app

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Accessibility regression checks for the primary Home navigation controls.
 *
 * These checks validate the semantics exposed to accessibility services and the
 * minimum interactive target size. Broader screen, RTL, theme and font-scale
 * coverage remains part of Stage 6B.
 */
@RunWith(AndroidJUnit4::class)
class HomeAccessibilityInstrumentedTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun primaryHomeActionsExposeClickSemanticsAndAccessibleTouchTargets() {
    composeTestRule.waitUntil(timeoutMillis = 15_000L) {
      composeTestRule.onAllNodesWithTag("home_screen").fetchSemanticsNodes().isNotEmpty()
    }

    val interactiveTags = listOf(
      "home_settings_button",
      "home_search_bar",
      "home_section_library",
      "home_section_poets",
      "home_section_downloads",
    )

    interactiveTags.forEach { tag ->
      val node = composeTestRule.onNodeWithTag(tag)
      node.assertIsDisplayed()
      node.assertHasClickAction()

      val bounds = node.fetchSemanticsNode().boundsInRoot
      val minimumTargetPx = 48f * composeTestRule.density.density
      assertTrue(
        "$tag must expose at least a 48dp by 48dp interactive target; " +
          "actual bounds were ${bounds.width}x${bounds.height}px",
        bounds.width >= minimumTargetPx && bounds.height >= minimumTargetPx,
      )
    }
  }
}
