package ir.chameh.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "verses",
  foreignKeys = [
    ForeignKey(
      entity = PoemEntity::class,
      parentColumns = ["id"],
      childColumns = ["poem_id"],
      onDelete = ForeignKey.CASCADE,
      onUpdate = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    // Full-text verse search will use an FTS virtual table in Stage 5 rather than a bulky B-Tree
    // index on full verse strings, keeping bulk Ganjoor imports fast and storage lean.
    Index(value = ["poem_id", "position"], unique = true),
  ],
)
data class VerseEntity(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0L,
  @ColumnInfo(name = "poem_id")
  val poemId: Long,
  val position: Int,
  val text: String,
  @ColumnInfo(name = "normalized_text")
  val normalizedText: String,
  @ColumnInfo(name = "first_hemistich")
  val firstHemistich: String? = null,
  @ColumnInfo(name = "second_hemistich")
  val secondHemistich: String? = null,
  @ColumnInfo(name = "created_at")
  val createdAt: Long,
)
