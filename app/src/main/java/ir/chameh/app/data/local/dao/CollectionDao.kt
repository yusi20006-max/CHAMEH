package ir.chameh.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ir.chameh.app.data.local.entity.CollectionEntity
import kotlinx.coroutines.flow.Flow

data class CollectionWithPoemCount(
  @Embedded val collection: CollectionEntity,
  @ColumnInfo(name = "poem_count") val poemCount: Int,
)

@Dao
interface CollectionDao {

  @Query("SELECT * FROM collections WHERE poet_id = :poetId ORDER BY sort_order ASC, id ASC")
  fun observeByPoetId(poetId: Long): Flow<List<CollectionEntity>>

  @Query(
    """
    SELECT c.*,
      (SELECT COUNT(*) FROM poems pm WHERE pm.collection_id = c.id) AS poem_count
    FROM collections c
    WHERE c.poet_id = :poetId
    ORDER BY c.sort_order ASC, c.id ASC
    """,
  )
  fun observeByPoetIdWithPoemCount(poetId: Long): Flow<List<CollectionWithPoemCount>>

  @Query("SELECT * FROM collections WHERE id = :collectionId LIMIT 1")
  fun observeById(collectionId: Long): Flow<CollectionEntity?>

  @Query("SELECT * FROM collections WHERE id = :collectionId LIMIT 1")
  suspend fun getById(collectionId: Long): CollectionEntity?

  @Query("SELECT * FROM collections WHERE poet_id = :poetId AND slug = :slug LIMIT 1")
  suspend fun getByPoetIdAndSlug(poetId: Long, slug: String): CollectionEntity?

  @Query(
    "SELECT * FROM collections WHERE poet_id = :poetId AND source_type = :sourceType AND source_id = :sourceId LIMIT 1",
  )
  suspend fun getByPoetIdAndSource(
    poetId: Long,
    sourceType: String,
    sourceId: String,
  ): CollectionEntity?

  @Query("SELECT COUNT(*) FROM collections")
  fun observeCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM collections")
  suspend fun count(): Int

  @Query("SELECT COUNT(*) FROM collections WHERE poet_id = :poetId")
  fun observeCountByPoetId(poetId: Long): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(collection: CollectionEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAll(collections: List<CollectionEntity>): List<Long>

  @Update
  suspend fun update(collection: CollectionEntity): Int

  @Query("DELETE FROM collections WHERE id = :collectionId")
  suspend fun deleteById(collectionId: Long): Int
}
