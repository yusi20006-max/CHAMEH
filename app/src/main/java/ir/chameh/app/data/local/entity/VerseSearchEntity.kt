package ir.chameh.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.PrimaryKey

/**
 * Contentful FTS4 document index. One row per verse, keyed by the source verse ID.
 *
 * The text columns intentionally duplicate normalized source fields so that FTS can index a
 * verse and its poem title together while SQLite triggers keep the index transactionally aligned.
 * Original display text remains authoritative in [VerseEntity] and [PoemEntity].
 */
@Entity(tableName = "verse_search")
@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61)
data class VerseSearchEntity(
  @PrimaryKey
  @ColumnInfo(name = "rowid")
  val rowId: Long,
  @ColumnInfo(name = "verse_text")
  val verseText: String,
  @ColumnInfo(name = "poem_title")
  val poemTitle: String,
)
