package ir.chameh.app

import ir.chameh.app.core.settings.AppSettings
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.core.ui.theme.defaultChamehTypography
import ir.chameh.app.core.ui.theme.paletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {

  @Test
  fun exactlyFourThemesExist() {
    assertEquals(4, ThemeMode.entries.size)
    assertEquals(
      listOf(
        ThemeMode.MINIMAL_WHITE,
        ThemeMode.DARK_LAPIS,
        ThemeMode.DARK_GREEN,
        ThemeMode.CHEERFUL_SOFT,
      ),
      ThemeMode.entries,
    )
  }

  @Test
  fun themeIdentifiersAreUniqueAndNonBlank() {
    val ids = ThemeMode.entries.map { it.id }
    assertTrue(ids.all { it.isNotBlank() })
    assertEquals(ids.size, ids.toSet().size)
  }

  @Test
  fun defaultThemeIsMinimalWhite() {
    assertEquals(ThemeMode.MINIMAL_WHITE, ThemeMode.DEFAULT)
    assertEquals(ThemeMode.MINIMAL_WHITE, AppSettings().themeMode)
  }

  @Test
  fun fromIdResolvesAllThemesAndFallsBackSafely() {
    ThemeMode.entries.forEach { mode ->
      assertEquals(mode, ThemeMode.fromId(mode.id))
    }
    assertEquals(ThemeMode.DEFAULT, ThemeMode.fromId(null))
    assertEquals(ThemeMode.DEFAULT, ThemeMode.fromId(""))
    assertEquals(ThemeMode.DEFAULT, ThemeMode.fromId("   "))
    assertEquals(ThemeMode.DEFAULT, ThemeMode.fromId("nonexistent_theme"))
  }

  @Test
  fun allFourThemesHaveDistinctCompletePalettes() {
    val palettes = ThemeMode.entries.map { it to paletteFor(it) }

    // Each theme has a distinct background color.
    assertEquals(4, palettes.map { it.second.background }.toSet().size)

    // Light vs Dark expectations match specifications.
    assertFalse(paletteFor(ThemeMode.MINIMAL_WHITE).isDark)
    assertTrue(paletteFor(ThemeMode.DARK_LAPIS).isDark)
    assertTrue(paletteFor(ThemeMode.DARK_GREEN).isDark)
    assertFalse(paletteFor(ThemeMode.CHEERFUL_SOFT).isDark)

    // Text colors must differ from backgrounds and Material3 ColorScheme maps cleanly.
    palettes.forEach { (_, palette) ->
      assertNotEquals(palette.background, palette.mainText)
      assertNotEquals(palette.surface, palette.mainText)
      assertNotEquals(palette.background, palette.primary)
      val scheme = palette.toMaterialColorScheme()
      assertEquals(palette.background, scheme.background)
      assertEquals(palette.surface, scheme.surface)
      assertEquals(palette.primary, scheme.primary)
      assertEquals(palette.mainText, scheme.onBackground)
      assertEquals(palette.error, scheme.error)
    }
  }

  @Test
  fun typographyProvidesAllRequiredStylesIncludingPoetryText() {
    val typography = defaultChamehTypography()
    assertTrue(typography.display.fontSize > typography.headline.fontSize)
    assertTrue(typography.headline.fontSize > typography.body.fontSize)
    assertTrue(typography.bodyLarge.fontSize > typography.bodySmall.fontSize)
    assertTrue(typography.poetryText.lineHeight > typography.poetryText.fontSize)

    val materialTypography = typography.toMaterialTypography()
    assertEquals(typography.display.fontSize, materialTypography.displaySmall.fontSize)
    assertEquals(typography.body.fontSize, materialTypography.bodyMedium.fontSize)
  }
}
