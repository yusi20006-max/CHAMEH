package ir.chameh.app.domain.model

/**
 * Domain representation of a poem belonging to a single [Collection].
 */
data class Poem(
  val id: Long = 0L,
  val collectionId: Long,
  val title: String,
  val normalizedTitle: String,
  val poemType: String? = null,
  val excerpt: String? = null,
  val sortOrder: Int = 0,
  val slug: String,
  val sourceType: String? = null,
  val sourceId: String? = null,
  val createdAt: Long = 0L,
  val updatedAt: Long = 0L,
)
