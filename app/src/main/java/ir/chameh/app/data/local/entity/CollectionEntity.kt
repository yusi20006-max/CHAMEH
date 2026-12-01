package ir.chameh.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "collections",
  foreignKeys = [
    ForeignKey(
      entity = PoetEntity::class,
      parentColumns = ["id"],
      childColumns = ["poet_id"],
      onDelete = ForeignKey.CASCADE,
      onUpdate = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["poet_id", "slug"], unique = true),
    Index(value = ["poet_id", "source_type", "source_id"], unique = true),
    Index(value = ["poet_id", "sort_order", "id"]),
    Index(value = ["normalized_title"]),
  ],
)
data class CollectionEntity(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0L,
  @ColumnInfo(name = "poet_id")
  val poetId: Long,
  val title: String,
  @ColumnInfo(name = "normalized_title")
  val normalizedTitle: String,
  val description: String? = null,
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
