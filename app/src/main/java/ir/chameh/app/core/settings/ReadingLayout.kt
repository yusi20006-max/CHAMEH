package ir.chameh.app.core.settings

import androidx.annotation.StringRes
import ir.chameh.app.R

/** Reader layout preferences passed down to the poem reader. */
data class ReadingLayout(
  val lineSpacing: LineSpacing = LineSpacing.DEFAULT,
  val verseSpacing: VerseSpacing = VerseSpacing.DEFAULT,
  val showVerseNumbers: Boolean = false,
)

/** Callbacks used by the reader to change [ReadingLayout]; defaults do nothing. */
data class ReadingLayoutActions(
  val onSelectLineSpacing: (LineSpacing) -> Unit = {},
  val onSelectVerseSpacing: (VerseSpacing) -> Unit = {},
  val onSetShowVerseNumbers: (Boolean) -> Unit = {},
)

@StringRes
fun LineSpacing.labelResId(): Int =
  when (this) {
    LineSpacing.COMPACT -> R.string.reader_line_spacing_compact
    LineSpacing.NORMAL -> R.string.reader_spacing_normal
    LineSpacing.RELAXED -> R.string.reader_line_spacing_relaxed
  }

@StringRes
fun VerseSpacing.labelResId(): Int =
  when (this) {
    VerseSpacing.TIGHT -> R.string.reader_verse_spacing_tight
    VerseSpacing.NORMAL -> R.string.reader_spacing_normal
    VerseSpacing.WIDE -> R.string.reader_verse_spacing_wide
  }
