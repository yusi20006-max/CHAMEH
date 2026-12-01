package ir.chameh.app.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Centralized semantic color tokens for Chameh.
 *
 * All UI surfaces and components must read colors from [ChamehTheme.colors]
 * or [androidx.compose.material3.MaterialTheme.colorScheme] rather than
 * hard-coding color literals.
 */
@Immutable
data class ChamehColorPalette(
  val isDark: Boolean,
  val background: Color,
  val surface: Color,
  val surfaceVariant: Color,
  val primary: Color,
  val onPrimary: Color,
  val secondary: Color,
  val onSecondary: Color,
  val accent: Color,
  val onAccent: Color,
  val mainText: Color,
  val secondaryText: Color,
  val divider: Color,
  val border: Color,
  val error: Color,
  val onError: Color,
  val selectedState: Color,
  val onSelectedState: Color,
) {
  fun toMaterialColorScheme(): ColorScheme =
    if (isDark) {
      darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = selectedState,
        onPrimaryContainer = onSelectedState,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = surfaceVariant,
        onSecondaryContainer = mainText,
        tertiary = accent,
        onTertiary = onAccent,
        background = background,
        onBackground = mainText,
        surface = surface,
        onSurface = mainText,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = secondaryText,
        outline = border,
        outlineVariant = divider,
        error = error,
        onError = onError,
      )
    } else {
      lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = selectedState,
        onPrimaryContainer = onSelectedState,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = surfaceVariant,
        onSecondaryContainer = mainText,
        tertiary = accent,
        onTertiary = onAccent,
        background = background,
        onBackground = mainText,
        surface = surface,
        onSurface = mainText,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = secondaryText,
        outline = border,
        outlineVariant = divider,
        error = error,
        onError = onError,
      )
    }
}

/**
 * Theme 1: Minimal White — Clean paper-white background, subtle grays, high legibility.
 */
val MinimalWhitePalette =
  ChamehColorPalette(
    isDark = false,
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFAFAFA),
    surfaceVariant = Color(0xFFF3F4F6),
    primary = Color(0xFF1F2937),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF4B5563),
    onSecondary = Color(0xFFFFFFFF),
    accent = Color(0xFF374151),
    onAccent = Color(0xFFFFFFFF),
    mainText = Color(0xFF111827),
    secondaryText = Color(0xFF5B6472),
    divider = Color(0xFFE8EAED),
    border = Color(0xFFD5DAE1),
    error = Color(0xFFB42318),
    onError = Color(0xFFFFFFFF),
    selectedState = Color(0xFFECEFF3),
    onSelectedState = Color(0xFF111827),
  )

/**
 * Theme 2: Dark Lapis — Deep black/charcoal base with calm Persian lapis lazuli accents.
 */
val DarkLapisPalette =
  ChamehColorPalette(
    isDark = true,
    background = Color(0xFF0B0E14),
    surface = Color(0xFF121722),
    surfaceVariant = Color(0xFF1A2233),
    primary = Color(0xFF6E9AE8),
    onPrimary = Color(0xFF0A1426),
    secondary = Color(0xFF93A8C7),
    onSecondary = Color(0xFF0E1624),
    accent = Color(0xFF4E7ED4),
    onAccent = Color(0xFFFFFFFF),
    mainText = Color(0xFFECEFF4),
    secondaryText = Color(0xFF9BA7BC),
    divider = Color(0xFF1F293D),
    border = Color(0xFF2B3852),
    error = Color(0xFFF07178),
    onError = Color(0xFF2B0B0E),
    selectedState = Color(0xFF1C2A45),
    onSelectedState = Color(0xFFDBE8FF),
  )

/**
 * Theme 3: Dark Green — Very dark charcoal-black surfaces with restrained deep botanical green.
 */
val DarkGreenPalette =
  ChamehColorPalette(
    isDark = true,
    background = Color(0xFF0B0F0D),
    surface = Color(0xFF121916),
    surfaceVariant = Color(0xFF1A2420),
    primary = Color(0xFF6FA88B),
    onPrimary = Color(0xFF0A1C13),
    secondary = Color(0xFF8EA89A),
    onSecondary = Color(0xFF0D1A13),
    accent = Color(0xFF4E8A6D),
    onAccent = Color(0xFFFFFFFF),
    mainText = Color(0xFFEAF0EC),
    secondaryText = Color(0xFF97A99F),
    divider = Color(0xFF1E2B24),
    border = Color(0xFF2A3B32),
    error = Color(0xFFE57373),
    onError = Color(0xFF2A0C0C),
    selectedState = Color(0xFF192D24),
    onSelectedState = Color(0xFFD6EDE0),
  )

/**
 * Theme 4: Cheerful Soft Colors — Harmonious pastel-inspired warm linen & Persian tile teal palette.
 */
val CheerfulSoftPalette =
  ChamehColorPalette(
    isDark = false,
    background = Color(0xFFFFFBF7),
    surface = Color(0xFFFFF5EC),
    surfaceVariant = Color(0xFFF5ECE4),
    primary = Color(0xFF2F7A78),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFC97A63),
    onSecondary = Color(0xFFFFFFFF),
    accent = Color(0xFFD68C45),
    onAccent = Color(0xFFFFFFFF),
    mainText = Color(0xFF262322),
    secondaryText = Color(0xFF635B57),
    divider = Color(0xFFEAE0D6),
    border = Color(0xFFDDD0C3),
    error = Color(0xFFC2413B),
    onError = Color(0xFFFFFFFF),
    selectedState = Color(0xFFE4F1EF),
    onSelectedState = Color(0xFF1B4B4A),
  )

fun paletteFor(themeMode: ThemeMode): ChamehColorPalette =
  when (themeMode) {
    ThemeMode.MINIMAL_WHITE -> MinimalWhitePalette
    ThemeMode.DARK_LAPIS -> DarkLapisPalette
    ThemeMode.DARK_GREEN -> DarkGreenPalette
    ThemeMode.CHEERFUL_SOFT -> CheerfulSoftPalette
  }
