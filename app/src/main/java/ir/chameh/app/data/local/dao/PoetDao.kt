package ir.chameh.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ir.chameh.app.data.local.entity.PoetEntity
import kotlinx.coroutines.flow.Flow

data class PoetWithCounts(
  @Embedded val poet: PoetEntity,
  @ColumnInfo(name = "collection_count") val collectionCount: Int,
  @ColumnInfo(name = "poem_count") val poemCount: Int,
)

@Dao
interface PoetDao {

  @Query("SELECT * FROM poets ORDER BY sort_order ASC, id ASC")
  fun observeAll(): Flow<List<PoetEntity>>

  @Query("SELECT * FROM poets WHERE source_type = :sourceType ORDER BY sort_order ASC, id ASC")
  fun observeBySourceType(sourceType: String): Flow<List<PoetEntity>>

  @Query("SELECT * FROM poets ORDER BY sort_order ASC, id ASC LIMIT :limit OFFSET :offset")
  fun observePage(limit: Int, offset: Int): Flow<List<PoetEntity>>

  @Query(
    """
    SELECT p.*,
      (SELECT COUNT(*) FROM collections c WHERE c.poet_id = p.id) AS collection_count,
      (SELECT COUNT(*) FROM poems pm INNER JOIN collections c ON pm.collection_id = c.id WHERE c.poet_id = p.id) AS poem_count
    FROM poets p
    ORDER BY p.sort_order ASC, p.id ASC
    LIMIT :limit OFFSET :offset
    """,
  )
  fun observePageWithCounts(limit: Int, offset: Int): Flow<List<PoetWithCounts>>

  @Query("SELECT * FROM poets WHERE id = :poetId LIMIT 1")
  fun observeById(poetId: Long): Flow<PoetEntity?>

  @Query("SELECT * FROM poets WHERE id = :poetId LIMIT 1")
  suspend fun getById(poetId: Long): PoetEntity?

  @Query("SELECT * FROM poets WHERE slug = :slug LIMIT 1")
  suspend fun getBySlug(slug: String): PoetEntity?

  @Query("SELECT * FROM poets WHERE source_type = :sourceType AND source_id = :sourceId LIMIT 1")
  suspend fun getBySource(sourceType: String, sourceId: String): PoetEntity?

  @Query("SELECT COUNT(*) FROM poets")
  fun observeCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM poets")
  suspend fun count(): Int

  /**
   * Uses [OnConflictStrategy.ABORT] intentionally so duplicate slugs/sources are never
   * silently replaced via SQLite DELETE+INSERT (which would cascade-delete child collections).
   */
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(poet: PoetEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAll(poets: List<PoetEntity>): List<Long>

  @Update
  suspend fun update(poet: PoetEntity): Int

  @Query("DELETE FROM poets WHERE id = :poetId")
  suspend fun deleteById(poetId: Long): Int
}
