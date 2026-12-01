package ir.chameh.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ir.chameh.app.data.local.entity.VerseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VerseDao {

  @Query("SELECT * FROM verses WHERE poem_id = :poemId ORDER BY position ASC, id ASC")
  fun observeByPoemId(poemId: Long): Flow<List<VerseEntity>>

  @Query("SELECT * FROM verses WHERE poem_id = :poemId ORDER BY position ASC, id ASC")
  suspend fun getByPoemId(poemId: Long): List<VerseEntity>

  @Query("SELECT COUNT(*) FROM verses")
  fun observeCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM verses")
  suspend fun count(): Int

  @Query("SELECT COUNT(*) FROM verses WHERE poem_id = :poemId")
  fun observeCountByPoemId(poemId: Long): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(verse: VerseEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAll(verses: List<VerseEntity>): List<Long>

  @Query("DELETE FROM verses WHERE poem_id = :poemId")
  suspend fun deleteByPoemId(poemId: Long): Int
}
