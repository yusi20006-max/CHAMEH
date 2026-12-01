package ir.chameh.app.core.ui.theme

import androidx.annotation.StringRes
import ir.chameh.app.R

/**
 * The four fixed visual themes supported by Chameh.
 *
 * Each theme has a stable persistence [id] so saved user preferences remain
 * compatible across app updates.
 */
enum class ThemeMode(
  val id: String,
  @param:StringRes val titleRes: Int,
  @param:StringRes val descriptionRes: Int,
  val isDark: Boolean,
) {
  MINIMAL_WHITE(
    id = "minimal_white",
    titleRes = R.string.theme_minimal_white_title,
    descriptionRes = R.string.theme_minimal_white_desc,
    isDark = false,
  ),
  DARK_LAPIS(
    id = "dark_lapis",
    titleRes = R.string.theme_dark_lapis_title,
    descriptionRes = R.string.theme_dark_lapis_desc,
    isDark = true,
  ),
  DARK_GREEN(
    id = "dark_green",
    titleRes = R.string.theme_dark_green_title,
    descriptionRes = R.string.theme_dark_green_desc,
    isDark = true,
  ),
  CHEERFUL_SOFT(
    id = "cheerful_soft",
    titleRes = R.string.theme_cheerful_soft_title,
    descriptionRes = R.string.theme_cheerful_soft_desc,
    isDark = false,
  );

  companion object {
    val DEFAULT: ThemeMode = MINIMAL_WHITE

    fun fromId(id: String?): ThemeMode {
      if (id.isNullOrBlank()) return DEFAULT
      return entries.firstOrNull { it.id == id } ?: DEFAULT
    }
  }
}
