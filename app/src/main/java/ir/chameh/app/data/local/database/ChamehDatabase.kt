package ir.chameh.app.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ir.chameh.app.data.local.dao.CollectionDao
import ir.chameh.app.data.local.dao.DownloadTaskDao
import ir.chameh.app.data.local.dao.PoemDao
import ir.chameh.app.data.local.dao.PoetDao
import ir.chameh.app.data.local.dao.VerseDao
import ir.chameh.app.data.local.database.converters.DatabaseConverters
import ir.chameh.app.data.local.entity.CollectionEntity
import ir.chameh.app.data.local.entity.DownloadTaskEntity
import ir.chameh.app.data.local.entity.PoemEntity
import ir.chameh.app.data.local.entity.PoetEntity
import ir.chameh.app.data.local.entity.VerseEntity

/**
 * Local-first SQLite database for Chameh's offline Persian poetry library.
 *
 * Schema versioning & migration policy:
 * - Current schema version is [SCHEMA_VERSION] (2).
 * - `exportSchema = true` exports versioned JSON schemas into `app/schemas/` so every
 *   schema upgrade is verified against exported schemas with explicit [Migration] objects.
 * - Destructive fallback migrations are intentionally NOT enabled in production.
 */
@Database(
  entities = [
    PoetEntity::class,
    CollectionEntity::class,
    PoemEntity::class,
    VerseEntity::class,
    DownloadTaskEntity::class,
  ],
  version = ChamehDatabase.SCHEMA_VERSION,
  exportSchema = true,
)
@TypeConverters(DatabaseConverters::class)
abstract class ChamehDatabase : RoomDatabase() {

  abstract fun poetDao(): PoetDao

  abstract fun collectionDao(): CollectionDao

  abstract fun poemDao(): PoemDao

  abstract fun verseDao(): VerseDao

  abstract fun downloadTaskDao(): DownloadTaskDao

  companion object {
    const val DATABASE_NAME = "chameh_library.db"
    const val SCHEMA_VERSION = 2

    /**
     * Upgrades schema version 1 -> 2 by creating the persistent `download_tasks` table and
     * its status/poet/timestamp indexes while preserving all existing library tables untouched.
     */
    val MIGRATION_1_2: Migration =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `download_tasks` (
              `id` TEXT NOT NULL,
              `source_type` TEXT NOT NULL,
              `ganjoor_poet_id` INTEGER NOT NULL,
              `poet_name` TEXT NOT NULL,
              `scope` TEXT NOT NULL,
              `selected_collections_json` TEXT NOT NULL,
              `selected_collections_label` TEXT NOT NULL,
              `total_available_collections` INTEGER NOT NULL,
              `status` TEXT NOT NULL,
              `processed_collections` INTEGER NOT NULL,
              `total_collections` INTEGER NOT NULL,
              `processed_poems` INTEGER NOT NULL,
              `total_poems` INTEGER NOT NULL,
              `processed_verses` INTEGER NOT NULL,
              `payload_bytes` INTEGER NOT NULL,
              `error_message` TEXT,
              `local_poet_id` INTEGER,
              `created_at` INTEGER NOT NULL,
              `updated_at` INTEGER NOT NULL,
              `completed_at` INTEGER,
              PRIMARY KEY(`id`)
            )
            """.trimIndent(),
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_download_tasks_status` ON `download_tasks` (`status`)",
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_download_tasks_ganjoor_poet_id_status` ON `download_tasks` (`ganjoor_poet_id`, `status`)",
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_download_tasks_updated_at` ON `download_tasks` (`updated_at`)",
          )
        }
      }

    val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)
  }
}
