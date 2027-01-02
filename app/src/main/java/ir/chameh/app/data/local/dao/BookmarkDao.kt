package ir.chameh.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ir.chameh.app.data.local.entity.BookmarkEntity
import ir.chameh.app.data.local.entity.PoemEntity
import kotlinx.coroutines.flow.Flow

data class BookmarkedPoemRow(
  @Embedded val poem: PoemEntity,
  @ColumnInfo(name = "collection_title") val collectionTitle: String,
  @ColumnInfo(name = "poet_name") val poetName: String,
)

@Dao
interface BookmarkDao {
  @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE poem_id = :poemId)")
  fun observeIsBookmarked(poemId: Long): Flow<Boolean>

  @Query(
    """
    SELECT poems.* FROM poems
    INNER JOIN bookmarks ON bookmarks.poem_id = poems.id
    ORDER BY bookmarks.created_at DESC, bookmarks.id DESC
    """,
  )
  fun observeBookmarkedPoems(): Flow<List<PoemEntity>>

  /**
   * One JOIN for the whole bookmarks list (newest first). Replaces the former
   * 1 + 2N query pattern where each bookmarked poem triggered separate
   * collection and poet lookups (issue #10).
   */
  @Query(
    """
    SELECT poems.*, collections.title AS collection_title, poets.name AS poet_name
    FROM bookmarks
    INNER JOIN poems ON poems.id = bookmarks.poem_id
    INNER JOIN collections ON collections.id = poems.collection_id
    INNER JOIN poets ON poets.id = collections.poet_id
    ORDER BY bookmarks.created_at DESC, bookmarks.id DESC
    """,
  )
  fun observeBookmarkedPoemRows(): Flow<List<BookmarkedPoemRow>>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insert(bookmark: BookmarkEntity): Long

  @Query("DELETE FROM bookmarks WHERE poem_id = :poemId")
  suspend fun deleteByPoemId(poemId: Long): Int
}
