package ir.chameh.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.core.ui.theme.paletteFor
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG 2.x contrast regression guard for the four permanent themes. Text colors must reach 4.5:1
 * on the surfaces they are drawn on. This is deterministic math on the palette, not a screenshot.
 */
class ThemeContrastTest {

  private fun contrast(a: Color, b: Color): Double {
    val l1 = a.luminance().toDouble()
    val l2 = b.luminance().toDouble()
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
  }

  @Test
  fun textColorsReachAaContrastOnEverySurfaceInEveryTheme() {
    val failures = mutableListOf<String>()
    ThemeMode.entries.forEach { mode ->
      val colors = paletteFor(mode)
      val surfaces =
        mapOf(
          "background" to colors.background,
          "surface" to colors.surface,
          "surfaceVariant" to colors.surfaceVariant,
        )
      val texts =
        mapOf(
          "mainText" to colors.mainText,
          "secondaryText" to colors.secondaryText,
          "accent" to colors.accent,
          "primary" to colors.primary,
          "error" to colors.error,
        )
      texts.forEach { (textName, text) ->
        surfaces.forEach { (surfaceName, surface) ->
          val ratio = contrast(text, surface)
          if (ratio < 4.5) failures += "$mode $textName on $surfaceName = ${"%.2f".format(ratio)}"
        }
      }
      val selected = contrast(colors.onSelectedState, colors.selectedState)
      if (selected < 4.5) failures += "$mode onSelectedState on selectedState = ${"%.2f".format(selected)}"
    }
    assertTrue("Contrast below 4.5:1: $failures", failures.isEmpty())
  }
}
