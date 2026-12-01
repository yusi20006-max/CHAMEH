package ir.chameh.app.domain.model

/**
 * Domain representation of a Persian poet stored in the local library.
 *
 * [id] is the internal local database identifier, while [slug], [sourceType], and [sourceId]
 * decouple dataset provenance so external datasets (such as Ganjoor) can be re-imported
 * cleanly without duplicating records.
 */
data class Poet(
  val id: Long = 0L,
  val name: String,
  val normalizedName: String,
  val slug: String,
  val sourceType: String? = null,
  val sourceId: String? = null,
  val description: String? = null,
  val birthYear: Int? = null,
  val deathYear: Int? = null,
  val imageUrl: String? = null,
  val sortOrder: Int = 0,
  val createdAt: Long = 0L,
  val updatedAt: Long = 0L,
)
