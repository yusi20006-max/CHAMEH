package ir.chameh.app.domain.model

/** A single offline search request. IDs are local database identifiers. */
data class SearchRequest(
  val query: String,
  val poetId: Long? = null,
  val collectionId: Long? = null,
  val limit: Int = DEFAULT_PAGE_SIZE,
  val offset: Int = 0,
) {
  companion object {
    const val DEFAULT_PAGE_SIZE = 30
    const val MAX_PAGE_SIZE = 100
  }
}

/** Original, display-safe search hit with a snippet range measured in UTF-16 offsets. */
data class SearchResult(
  val verseId: Long,
  val poemId: Long,
  val collectionId: Long,
  val poetId: Long,
  val versePosition: Int,
  val verseText: String,
  val poemTitle: String,
  val collectionTitle: String,
  val poetName: String,
  val snippet: String,
  val highlightStart: Int?,
  val highlightEnd: Int?,
  val rank: Int,
)

/** One page of search results. [hasMore] is determined by fetching one look-ahead row. */
data class SearchPage(
  val results: List<SearchResult>,
  val hasMore: Boolean,
  val nextOffset: Int?,
)
