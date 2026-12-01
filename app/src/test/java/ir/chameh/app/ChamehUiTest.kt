package ir.chameh.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import ir.chameh.app.core.settings.AppVersionInfo
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.core.ui.theme.paletteFor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChamehUiTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun homeScreenRendersPersianIdentitySectionsAndEmptyStates() {
    composeTestRule.setContent {
      ChamehAppContent(
        selectedTheme = ThemeMode.DEFAULT,
        onSelectTheme = {},
      )
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()
    composeTestRule.onNodeWithText("چامه").assertIsDisplayed()
    composeTestRule.onNodeWithText("کتابخانهٔ شعر فارسی").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_search_bar").assertIsDisplayed()

    // Default section is Library with authentic Persian empty state.
    composeTestRule.onNodeWithTag("home_section_library").assertIsSelected()
    composeTestRule.onNodeWithText("کتابخانهٔ شما هنوز خالی است").assertIsDisplayed()

    // Switch to Poets section.
    composeTestRule.onNodeWithTag("home_section_poets").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_section_poets").assertIsSelected()
    composeTestRule.onNodeWithText("فهرست شاعران هنوز بارگذاری نشده است").assertIsDisplayed()

    // Switch to Downloads section.
    composeTestRule.onNodeWithTag("home_section_downloads").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_section_downloads").assertIsSelected()
    composeTestRule.onNodeWithText("محتوایی برای مطالعهٔ آفلاین دریافت نشده است").assertIsDisplayed()
  }

  @Test
  fun chamehThemeEnforcesRtlLayoutDirection() {
    var observedDirection: LayoutDirection? = null

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        observedDirection = LocalLayoutDirection.current
      }
    }
    composeTestRule.waitForIdle()

    assertEquals(LayoutDirection.Rtl, observedDirection)
  }

  @Test
  fun navigationFlowsAcrossHomeSettingsAndAboutAndBack() {
    val testVersion =
      AppVersionInfo(
        versionName = "0.1.0",
        versionCode = 1,
        applicationId = "ir.chameh.app",
      )

    composeTestRule.setContent {
      ChamehAppContent(
        selectedTheme = ThemeMode.MINIMAL_WHITE,
        onSelectTheme = {},
        versionInfo = testVersion,
      )
    }
    composeTestRule.waitForIdle()

    // Home -> Settings
    composeTestRule.onNodeWithTag("home_settings_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    composeTestRule.onNodeWithText("0.1.0 (1)").performScrollTo().assertIsDisplayed()

    // Settings -> About
    composeTestRule.onNodeWithTag("settings_about_row").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("about_screen").assertIsDisplayed()
    composeTestRule
      .onNodeWithText("چامه، کتابخانه‌ای برای خواندن، نگهداری و همراه داشتن شعر فارسی.")
      .assertIsDisplayed()
    composeTestRule.onNodeWithText("ir.chameh.app").performScrollTo().assertIsDisplayed()

    // About -> Settings via back button
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()

    // Settings -> Home via back button
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()
  }

  @Test
  fun selectingAllFourThemesUpdatesSelectionAndActivePaletteImmediately() {
    var activeTheme by mutableStateOf(ThemeMode.DEFAULT)
    var observedPaletteBackground = paletteFor(ThemeMode.DEFAULT).background

    composeTestRule.setContent {
      ChamehTheme(themeMode = activeTheme) {
        observedPaletteBackground = ChamehTheme.colors.background
        ChamehAppContent(
          selectedTheme = activeTheme,
          onSelectTheme = { activeTheme = it },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_settings_button").performClick()
    composeTestRule.waitForIdle()

    ThemeMode.entries.forEach { targetTheme ->
      composeTestRule.onNodeWithTag("theme_option_${targetTheme.id}").performScrollTo().performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("theme_option_${targetTheme.id}").assertIsSelected()
      assertEquals(targetTheme, activeTheme)
      assertEquals(paletteFor(targetTheme).background, observedPaletteBackground)
    }
  }
}
