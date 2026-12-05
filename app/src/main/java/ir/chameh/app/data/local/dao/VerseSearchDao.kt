package ir.chameh.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.RawQuery
import androidx.room.Embedded
import androidx.sqlite.db.SupportSQLiteQuery
import ir.chameh.app.data.local.entity.CollectionEntity
import ir.chameh.app.data.local.entity.PoemEntity
import ir.chameh.app.data.local.entity.PoetEntity
import ir.chameh.app.data.local.entity.VerseEntity
import ir.chameh.app.data.local.entity.VerseSearchEntity
import kotlinx.coroutines.flow.Flow

/** Projection containing authoritative display text and the complete navigation hierarchy. */
data class VerseSearchResultRow(
  @ColumnInfo(name = "verse_id") val verseId: Long,
  @ColumnInfo(name = "poem_id") val poemId: Long,
  @ColumnInfo(name = "collection_id") val collectionId: Long,
  @ColumnInfo(name = "poet_id") val poetId: Long,
  @ColumnInfo(name = "verse_position") val versePosition: Int,
  @ColumnInfo(name = "verse_text") val verseText: String,
  @ColumnInfo(name = "poem_title") val poemTitle: String,
  @ColumnInfo(name = "collection_title") val collectionTitle: String,
  @ColumnInfo(name = "poet_name") val poetName: String,
  @ColumnInfo(name = "rank") val rank: Int,
)

/**
 * Search and maintenance operations for the trigger-maintained FTS4 index.
 * Dynamic user input is always bound through SupportSQLiteQuery, never interpolated into SQL.
 */
@Dao
interface VerseSearchDao {

  @RawQuery(
    observedEntities = [
      VerseSearchEntity::class,
      VerseEntity::class,
      PoemEntity::class,
      CollectionEntity::class,
      PoetEntity::class,
    ],
  )
  fun observeSearch(query: SupportSQLiteQuery): Flow<List<VerseSearchResultRow>>

  @androidx.room.Query("DELETE FROM verse_search")
  suspend fun clearIndex()

  @androidx.room.Query(
    """
    INSERT INTO verse_search (rowid, verse_text, poem_title)
    SELECT verses.id, verses.normalized_text, poems.normalized_title
    FROM verses
    INNER JOIN poems ON poems.id = verses.poem_id
    """,
  )
  suspend fun repopulateFromLibrary()

  @androidx.room.Query("SELECT COUNT(*) FROM verse_search")
  suspend fun countIndexedVerses(): Int
}
