package ir.chameh.app.domain.model

/**
 * Domain representation of a poet's book, Divan, or section belonging to a single [Poet].
 */
data class Collection(
  val id: Long = 0L,
  val poetId: Long,
  val title: String,
  val normalizedTitle: String,
  val description: String? = null,
  val sortOrder: Int = 0,
  val slug: String,
  val sourceType: String? = null,
  val sourceId: String? = null,
  val createdAt: Long = 0L,
  val updatedAt: Long = 0L,
)
