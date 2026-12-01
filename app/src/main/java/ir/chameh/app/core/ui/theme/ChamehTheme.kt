package ir.chameh.app.core.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat

val LocalChamehColors = staticCompositionLocalOf<ChamehColorPalette> { MinimalWhitePalette }
val LocalChamehTypography = staticCompositionLocalOf<ChamehTypography> { defaultChamehTypography() }
val LocalChamehThemeMode = staticCompositionLocalOf<ThemeMode> { ThemeMode.DEFAULT }

object ChamehTheme {
  val colors: ChamehColorPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalChamehColors.current

  val typography: ChamehTypography
    @Composable
    @ReadOnlyComposable
    get() = LocalChamehTypography.current

  val themeMode: ThemeMode
    @Composable
    @ReadOnlyComposable
    get() = LocalChamehThemeMode.current
}

/**
 * Root theme wrapper for Chameh.
 *
 * Applies the selected [themeMode], enforces Persian RTL layout direction consistently
 * across the entire composition tree, and synchronizes system bar icon contrast.
 */
@Composable
fun ChamehTheme(
  themeMode: ThemeMode = ThemeMode.DEFAULT,
  typography: ChamehTypography = defaultChamehTypography(),
  content: @Composable () -> Unit,
) {
  val palette = paletteFor(themeMode)
  val view = LocalView.current

  if (!view.isInEditMode) {
    SideEffect {
      val window = view.context.findActivity()?.window
      if (window != null) {
        val insetsController = WindowCompat.getInsetsController(window, view)
        insetsController.isAppearanceLightStatusBars = !palette.isDark
        insetsController.isAppearanceLightNavigationBars = !palette.isDark
      }
    }
  }

  CompositionLocalProvider(
    LocalLayoutDirection provides LayoutDirection.Rtl,
    LocalChamehColors provides palette,
    LocalChamehTypography provides typography,
    LocalChamehThemeMode provides themeMode,
  ) {
    MaterialTheme(
      colorScheme = palette.toMaterialColorScheme(),
      typography = typography.toMaterialTypography(),
      content = content,
    )
  }
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
