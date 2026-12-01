package ir.chameh.app.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/**
 * Centralized font family hook.
 *
 * Uses the clean Android system font by default to avoid unlicensed third-party fonts
 * and decorative calligraphy styles. Replacing this single definition updates typography
 * across the entire application once a properly licensed Persian reading font is chosen.
 */
val ChamehFontFamily: FontFamily = FontFamily.Default

private val PersianLineHeightStyle =
  LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
  )

/**
 * Centralized typography tokens tuned for Persian legibility and generous vertical rhythm.
 */
@Immutable
data class ChamehTypography(
  val display: TextStyle,
  val headline: TextStyle,
  val title: TextStyle,
  val titleMedium: TextStyle,
  val bodyLarge: TextStyle,
  val body: TextStyle,
  val bodySmall: TextStyle,
  val label: TextStyle,
  val labelSmall: TextStyle,
  val poetryText: TextStyle,
) {
  fun toMaterialTypography(): Typography =
    Typography(
      displaySmall = display,
      headlineSmall = headline,
      titleLarge = title,
      titleMedium = titleMedium,
      bodyLarge = bodyLarge,
      bodyMedium = body,
      bodySmall = bodySmall,
      labelLarge = label,
      labelSmall = labelSmall,
    )
}

fun defaultChamehTypography(fontFamily: FontFamily = ChamehFontFamily): ChamehTypography =
  ChamehTypography(
    display =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 42.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = PersianLineHeightStyle,
      ),
    headline =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = PersianLineHeightStyle,
      ),
    title =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = PersianLineHeightStyle,
      ),
    titleMedium =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = PersianLineHeightStyle,
      ),
    bodyLarge =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = PersianLineHeightStyle,
      ),
    body =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = PersianLineHeightStyle,
      ),
    bodySmall =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = PersianLineHeightStyle,
      ),
    label =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = PersianLineHeightStyle,
      ),
    labelSmall =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = PersianLineHeightStyle,
      ),
    // Dedicated style reserved for Persian poetry verses (beyt / mesra) in upcoming reader stages.
    poetryText =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = PersianLineHeightStyle,
      ),
  )
