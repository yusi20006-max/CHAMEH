package ir.chameh.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "poems",
  foreignKeys = [
    ForeignKey(
      entity = CollectionEntity::class,
      parentColumns = ["id"],
      childColumns = ["collection_id"],
      onDelete = ForeignKey.CASCADE,
      onUpdate = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["collection_id", "slug"], unique = true),
    Index(value = ["collection_id", "source_type", "source_id"], unique = true),
    Index(value = ["collection_id", "sort_order", "id"]),
    Index(value = ["normalized_title"]),
  ],
)
data class PoemEntity(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0L,
  @ColumnInfo(name = "collection_id")
  val collectionId: Long,
  val title: String,
  @ColumnInfo(name = "normalized_title")
  val normalizedTitle: String,
  @ColumnInfo(name = "poem_type")
  val poemType: String? = null,
  val excerpt: String? = null,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
  val slug: String,
  @ColumnInfo(name = "source_type")
  val sourceType: String? = null,
  @ColumnInfo(name = "source_id")
  val sourceId: String? = null,
  @ColumnInfo(name = "created_at")
  val createdAt: Long,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long,
)
