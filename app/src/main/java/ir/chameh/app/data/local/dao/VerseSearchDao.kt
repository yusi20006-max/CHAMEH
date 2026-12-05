package ir.chameh.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query

/**
 * Maintenance operations for the trigger-maintained FTS4 index.
 *
 * Search query construction and ranking are deliberately owned by Stage 5A.3.
 */
@Dao
interface VerseSearchDao {

  @Query("DELETE FROM verse_search")
  suspend fun clearIndex()

  @Query(
    """
    INSERT INTO verse_search (rowid, verse_text, poem_title)
    SELECT verses.id, verses.normalized_text, poems.normalized_title
    FROM verses
    INNER JOIN poems ON poems.id = verses.poem_id
    """,
  )
  suspend fun repopulateFromLibrary()

  @Query("SELECT COUNT(*) FROM verse_search")
  suspend fun countIndexedVerses(): Int
}
