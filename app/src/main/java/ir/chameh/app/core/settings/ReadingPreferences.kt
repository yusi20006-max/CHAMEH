package ir.chameh.app.core.settings

/**
 * Line-height presets for the poetry reader. [multiplier] scales the line height of the selected
 * [PoetryFontSize]; [NORMAL] keeps the existing baseline.
 */
enum class LineSpacing(val id: String, val multiplier: Float) {
  COMPACT(id = "compact", multiplier = 0.85f),
  NORMAL(id = "normal", multiplier = 1.0f),
  RELAXED(id = "relaxed", multiplier = 1.2f);

  companion object {
    val DEFAULT: LineSpacing = NORMAL

    fun fromId(id: String?): LineSpacing = entries.firstOrNull { it.id == id } ?: DEFAULT
  }
}

/**
 * Vertical gap presets between verses (couplets or free-verse lines). [multiplier] scales the
 * reader's baseline gap; [NORMAL] keeps the existing baseline.
 */
enum class VerseSpacing(val id: String, val multiplier: Float) {
  TIGHT(id = "tight", multiplier = 0.6f),
  NORMAL(id = "normal", multiplier = 1.0f),
  WIDE(id = "wide", multiplier = 1.5f);

  companion object {
    val DEFAULT: VerseSpacing = NORMAL

    fun fromId(id: String?): VerseSpacing = entries.firstOrNull { it.id == id } ?: DEFAULT
  }
}
