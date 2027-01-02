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
/**
 * A bookmarked [Poem] with its collection title and poet name resolved in one JOIN,
 * so the bookmarks list needs a single query regardless of how many bookmarks exist
 * (previously the ViewModel ran two extra queries per bookmark; issue #10).
 */
data class BookmarkSummary(
  val poem: Poem,
  val collectionTitle: String,
  val poetName: String,
)

data class CollectionSummary(
  val collection: Collection,
  val poemCount: Int,
)
