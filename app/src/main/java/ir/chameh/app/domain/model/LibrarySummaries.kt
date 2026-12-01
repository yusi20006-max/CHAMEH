package ir.chameh.app.domain.model

/**
 * Lightweight projection of a [Poet] paired with real local counts from SQLite,
 * avoiding N+1 queries when rendering paginated poet lists.
 */
data class PoetSummary(
  val poet: Poet,
  val collectionCount: Int,
  val poemCount: Int,
)

/**
 * Lightweight projection of a [Collection] paired with its real local poem count,
 * avoiding N+1 queries on poet detail screens.
 */
data class CollectionSummary(
  val collection: Collection,
  val poemCount: Int,
)
