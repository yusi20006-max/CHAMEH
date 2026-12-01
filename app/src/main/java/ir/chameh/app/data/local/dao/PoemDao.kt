package ir.chameh.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ir.chameh.app.data.local.entity.PoemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PoemDao {

  @Query("SELECT * FROM poems WHERE collection_id = :collectionId ORDER BY sort_order ASC, id ASC")
  fun observeByCollectionId(collectionId: Long): Flow<List<PoemEntity>>

  @Query(
    "SELECT * FROM poems WHERE collection_id = :collectionId ORDER BY sort_order ASC, id ASC LIMIT :limit OFFSET :offset",
  )
  fun observePageByCollectionId(collectionId: Long, limit: Int, offset: Int): Flow<List<PoemEntity>>

  @Query("SELECT * FROM poems WHERE id = :poemId LIMIT 1")
  fun observeById(poemId: Long): Flow<PoemEntity?>

  @Query("SELECT * FROM poems WHERE id = :poemId LIMIT 1")
  suspend fun getById(poemId: Long): PoemEntity?

  @Query("SELECT * FROM poems WHERE collection_id = :collectionId AND slug = :slug LIMIT 1")
  suspend fun getByCollectionIdAndSlug(collectionId: Long, slug: String): PoemEntity?

  @Query(
    "SELECT * FROM poems WHERE collection_id = :collectionId AND source_type = :sourceType AND source_id = :sourceId LIMIT 1",
  )
  suspend fun getByCollectionIdAndSource(
    collectionId: Long,
    sourceType: String,
    sourceId: String,
  ): PoemEntity?

  @Query("SELECT COUNT(*) FROM poems")
  fun observeCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM poems")
  suspend fun count(): Int

  @Query("SELECT COUNT(*) FROM poems WHERE collection_id = :collectionId")
  fun observeCountByCollectionId(collectionId: Long): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(poem: PoemEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAll(poems: List<PoemEntity>): List<Long>

  @Update
  suspend fun update(poem: PoemEntity): Int

  @Query("DELETE FROM poems WHERE id = :poemId")
  suspend fun deleteById(poemId: Long): Int
}
