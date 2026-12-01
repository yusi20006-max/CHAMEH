package ir.chameh.app.domain.model

/**
 * Domain representation of a verse / line belonging to a single [Poem].
 *
 * Supports both classical two-hemistich Persian couplets (using [firstHemistich] and
 * [secondHemistich]) and free-form / Nimaic / asymmetric structures (where hemistich
 * fields remain `null` and [text] holds the complete preserved verse line).
 */
data class Verse(
  val id: Long = 0L,
  val poemId: Long,
  val position: Int,
  val text: String,
  val normalizedText: String,
  val firstHemistich: String? = null,
  val secondHemistich: String? = null,
  val createdAt: Long = 0L,
)
