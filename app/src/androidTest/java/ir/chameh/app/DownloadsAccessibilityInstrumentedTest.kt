package ir.chameh.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.features.downloads.DownloadsScreen
import ir.chameh.app.features.downloads.DownloadsUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** RTL accessibility baseline for the downloads empty state and catalog action. */
@RunWith(AndroidJUnit4::class)
class DownloadsAccessibilityInstrumentedTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun emptyStateAndCatalogActionRemainAccessibleInRtl() {
    var catalogOpened = false
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
          DownloadsScreen(
            uiState = DownloadsUiState.Empty,
            onCancelTask = {},
            onRetryTask = {},
            onDeletePoet = {},
            onDeleteCollection = {},
            onOpenCatalog = { catalogOpened = true },
            onOpenPoet = {},
            onOpenCollection = {},
            onRetryObserve = {},
            onNavigateBack = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("downloads_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("downloads_empty_state").assertIsDisplayed()
    val action = composeTestRule.onNodeWithTag("downloads_empty_catalog_button")
    action.assertIsDisplayed().assertHasClickAction()
    action.performClick()
    composeTestRule.runOnIdle { assertTrue(catalogOpened) }
  }
}
