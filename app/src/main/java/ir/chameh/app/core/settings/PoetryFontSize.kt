package ir.chameh.app.core.settings

import androidx.annotation.StringRes
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import ir.chameh.app.R

/**
 * Selectable Persian poetry reading font-size presets persisted in DataStore.
 *
 * [MEDIUM] matches the baseline [ir.chameh.app.core.ui.theme.ChamehTypography.poetryText]
 * scale (18sp / 36sp line height) so defaults remain consistent across the app.
 */
enum class PoetryFontSize(
  val id: String,
  @param:StringRes val labelRes: Int,
  val fontSize: TextUnit,
  val lineHeight: TextUnit,
) {
  SMALL(
    id = "small",
    labelRes = R.string.reader_font_size_small,
    fontSize = 16.sp,
    lineHeight = 32.sp,
  ),
  MEDIUM(
    id = "medium",
    labelRes = R.string.reader_font_size_medium,
    fontSize = 18.sp,
    lineHeight = 36.sp,
  ),
  LARGE(
    id = "large",
    labelRes = R.string.reader_font_size_large,
    fontSize = 21.sp,
    lineHeight = 42.sp,
  ),
  EXTRA_LARGE(
    id = "extra_large",
    labelRes = R.string.reader_font_size_extra_large,
    fontSize = 24.sp,
    lineHeight = 48.sp,
  );

  companion object {
    val DEFAULT: PoetryFontSize = MEDIUM

    fun fromId(id: String?): PoetryFontSize =
      entries.firstOrNull { it.id == id } ?: DEFAULT
  }
}
