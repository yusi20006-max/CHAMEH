package ir.chameh.app.domain.model

/**
 * Aggregate counts of locally stored poetry library records.
 */
data class LibraryStats(
  val poetCount: Int = 0,
  val collectionCount: Int = 0,
  val poemCount: Int = 0,
  val verseCount: Int = 0,
) {
  val isEmpty: Boolean
    get() = poetCount == 0 && collectionCount == 0 && poemCount == 0 && verseCount == 0
}
