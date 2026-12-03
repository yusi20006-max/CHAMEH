package ir.chameh.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room persistence model for background download and import jobs.
 *
 * Added in schema version 2 via [ir.chameh.app.data.local.database.ChamehDatabase.MIGRATION_1_2].
 */
@Entity(
  tableName = "download_tasks",
  indices = [
    Index(value = ["status"]),
    Index(value = ["ganjoor_poet_id", "status"]),
    Index(value = ["updated_at"]),
  ],
)
data class DownloadTaskEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "source_type")
  val sourceType: String,
  @ColumnInfo(name = "ganjoor_poet_id")
  val ganjoorPoetId: Int,
  @ColumnInfo(name = "poet_name")
  val poetName: String,
  @ColumnInfo(name = "scope")
  val scope: String,
  @ColumnInfo(name = "selected_collections_json")
  val selectedCollectionsJson: String,
  @ColumnInfo(name = "selected_collections_label")
  val selectedCollectionsLabel: String,
  @ColumnInfo(name = "total_available_collections")
  val totalAvailableCollections: Int,
  @ColumnInfo(name = "status")
  val status: String,
  @ColumnInfo(name = "processed_collections")
  val processedCollections: Int = 0,
  @ColumnInfo(name = "total_collections")
  val totalCollections: Int = 0,
  @ColumnInfo(name = "processed_poems")
  val processedPoems: Int = 0,
  @ColumnInfo(name = "total_poems")
  val totalPoems: Int = 0,
  @ColumnInfo(name = "processed_verses")
  val processedVerses: Int = 0,
  @ColumnInfo(name = "payload_bytes")
  val payloadBytes: Long = 0L,
  @ColumnInfo(name = "error_message")
  val errorMessage: String? = null,
  @ColumnInfo(name = "local_poet_id")
  val localPoetId: Long? = null,
  @ColumnInfo(name = "created_at")
  val createdAt: Long,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long,
  @ColumnInfo(name = "completed_at")
  val completedAt: Long? = null,
)
