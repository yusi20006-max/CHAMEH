package ir.chameh.app.core.settings

import ir.chameh.app.core.ui.theme.ThemeMode

/**
 * Immutable user preferences state for Chameh.
 */
data class AppSettings(
  val themeMode: ThemeMode = ThemeMode.DEFAULT,
  val poetryFontSize: PoetryFontSize = PoetryFontSize.DEFAULT,
  val lineSpacing: LineSpacing = LineSpacing.DEFAULT,
  val verseSpacing: VerseSpacing = VerseSpacing.DEFAULT,
  val showVerseNumbers: Boolean = false,
)
