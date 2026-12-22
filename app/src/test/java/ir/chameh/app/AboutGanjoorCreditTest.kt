package ir.chameh.app

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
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
class AboutGanjoorCreditTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun aboutScreenShowsAClickableLinkToTheGanjoorDataRepository() {
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        AboutScreen(onNavigateBack = {})
      }
    }
    composeTestRule.onNodeWithTag("about_ganjoor_link").performScrollTo().assertIsDisplayed().assertHasClickAction()
  }
}
