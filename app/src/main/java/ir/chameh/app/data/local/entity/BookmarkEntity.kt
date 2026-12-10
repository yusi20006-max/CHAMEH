package ir.chameh.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "bookmarks",
  foreignKeys = [
    ForeignKey(
      entity = PoemEntity::class,
      parentColumns = ["id"],
      childColumns = ["poem_id"],
      onDelete = ForeignKey.CASCADE,
      onUpdate = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["poem_id"], unique = true)],
)
data class BookmarkEntity(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0L,
  @ColumnInfo(name = "poem_id")
  val poemId: Long,
  @ColumnInfo(name = "created_at")
  val createdAt: Long,
)
