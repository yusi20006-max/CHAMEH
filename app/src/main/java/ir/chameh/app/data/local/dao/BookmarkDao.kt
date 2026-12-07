package ir.chameh.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ir.chameh.app.data.local.entity.BookmarkEntity
import ir.chameh.app.data.local.entity.PoemEntity
import kotlinx.coroutines.flow.Flow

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

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insert(bookmark: BookmarkEntity): Long

  @Query("DELETE FROM bookmarks WHERE poem_id = :poemId")
  suspend fun deleteByPoemId(poemId: Long): Int
}
