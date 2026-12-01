package ir.chameh.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "poets",
  indices = [
    Index(value = ["slug"], unique = true),
    Index(value = ["source_type", "source_id"], unique = true),
    Index(value = ["normalized_name"]),
    Index(value = ["sort_order", "id"]),
  ],
)
data class PoetEntity(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0L,
  val name: String,
  @ColumnInfo(name = "normalized_name")
  val normalizedName: String,
  val slug: String,
  @ColumnInfo(name = "source_type")
  val sourceType: String? = null,
  @ColumnInfo(name = "source_id")
  val sourceId: String? = null,
  val description: String? = null,
  @ColumnInfo(name = "birth_year")
  val birthYear: Int? = null,
  @ColumnInfo(name = "death_year")
  val deathYear: Int? = null,
  @ColumnInfo(name = "image_url")
  val imageUrl: String? = null,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
  @ColumnInfo(name = "created_at")
  val createdAt: Long,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long,
)
