package ir.chameh.app.components

import java.net.URI

private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

/**
 * Converts ASCII digits (`0..9`) to Persian digits (`۰..۹`) for natural Persian typography.
 */
fun String.toPersianDigits(): String {
  val sb = StringBuilder(length)
  for (ch in this) {
    if (ch in '0'..'9') {
      sb.append(PERSIAN_DIGITS[ch - '0'])
    } else {
      sb.append(ch)
    }
  }
  return sb.toString()
}

fun Int.toPersianDigits(): String = toString().toPersianDigits()

/**
 * Formats optional birth/death years cleanly in Persian.
 * Returns `null` when neither year exists so UI can hide the element completely.
 */
fun formatPoetLifespan(
  birthYear: Int?,
  deathYear: Int?,
  bornPrefix: String,
  diedPrefix: String,
): String? =
  when {
    birthYear != null && deathYear != null ->
      "${birthYear.toPersianDigits()} – ${deathYear.toPersianDigits()}"
    birthYear != null -> "$bornPrefix ${birthYear.toPersianDigits()}"
    deathYear != null -> "$diedPrefix ${deathYear.toPersianDigits()}"
    else -> null
  }

/**
 * Validates whether a poet portrait URL is a real, well-formed network or local URI.
 * Rejects blank strings, relative garbage, or unsupported schemes.
 */
fun isValidImageUrl(url: String?): Boolean {
  val trimmed = url?.trim() ?: return false
  if (trimmed.isEmpty()) return false
  return try {
    val uri = URI(trimmed)
    val scheme = uri.scheme?.lowercase() ?: return false
    when (scheme) {
      "http", "https" -> !uri.host.isNullOrBlank()
      "file", "content" -> !uri.path.isNullOrBlank()
      else -> false
    }
  } catch (_: Exception) {
    false
  }
}
