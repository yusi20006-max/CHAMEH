package ir.chameh.app.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import ir.chameh.app.data.local.dao.BookmarkDao
import ir.chameh.app.data.local.dao.CollectionDao
import ir.chameh.app.data.local.dao.DownloadTaskDao
import ir.chameh.app.data.local.dao.PoemDao
import ir.chameh.app.data.local.dao.PoetDao
import ir.chameh.app.data.local.dao.VerseDao
import ir.chameh.app.data.local.dao.VerseSearchDao
import ir.chameh.app.data.local.database.converters.DatabaseConverters
import ir.chameh.app.data.local.entity.BookmarkEntity
import ir.chameh.app.data.local.entity.CollectionEntity
import ir.chameh.app.data.local.entity.DownloadTaskEntity
import ir.chameh.app.data.local.entity.PoemEntity
import ir.chameh.app.data.local.entity.PoetEntity
import ir.chameh.app.data.local.entity.VerseEntity
import ir.chameh.app.data.local.entity.VerseSearchEntity

/**
 * Local-first SQLite database for Chameh's offline Persian poetry library.
 *
 * Schema versioning & migration policy:
 * - Current schema version is [SCHEMA_VERSION] (4).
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
    VerseSearchEntity::class,
    BookmarkEntity::class,
  ],
  version = ChamehDatabase.SCHEMA_VERSION,
  exportSchema = true,
)
@TypeConverters(DatabaseConverters::class)
abstract class ChamehDatabase : RoomDatabase() {

  abstract fun bookmarkDao(): BookmarkDao

  abstract fun poetDao(): PoetDao

  abstract fun collectionDao(): CollectionDao

  abstract fun poemDao(): PoemDao

  abstract fun verseDao(): VerseDao

  abstract fun downloadTaskDao(): DownloadTaskDao

  abstract fun verseSearchDao(): VerseSearchDao

  /**
   * Rebuilds the derived FTS index from authoritative normalized source columns.
   *
   * Call from a maintenance/recovery path when an integrity check detects missing or stale rows.
   * The delete and backfill are atomic; readers never observe a partially rebuilt index.
   */
  suspend fun rebuildVerseSearchIndex() {
    withTransaction {
      verseSearchDao().clearIndex()
      verseSearchDao().repopulateFromLibrary()
    }
  }

  companion object {
    const val DATABASE_NAME = "chameh_library.db"
    const val SCHEMA_VERSION = 4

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

    /**
     * Adds the contentful FTS4 index, backfills all existing verses, and installs source-table
     * triggers. All work is executed by Room inside the migration transaction.
     */
    val MIGRATION_2_3: Migration =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(CREATE_VERSE_SEARCH_TABLE_SQL)
          db.execSQL(
            """
            INSERT INTO `verse_search` (`rowid`, `verse_text`, `poem_title`)
            SELECT `verses`.`id`, `verses`.`normalized_text`, `poems`.`normalized_title`
            FROM `verses`
            INNER JOIN `poems` ON `poems`.`id` = `verses`.`poem_id`
            """.trimIndent(),
          )
          installVerseSearchTriggers(db)
        }
      }


    /**
     * Adds one durable, unique bookmark per poem. Existing library rows remain untouched.
     */
    val MIGRATION_3_4: Migration =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `bookmarks` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `poem_id` INTEGER NOT NULL,
              `created_at` INTEGER NOT NULL,
              FOREIGN KEY(`poem_id`) REFERENCES `poems`(`id`)
                ON UPDATE CASCADE ON DELETE CASCADE
            )
            """.trimIndent(),
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_bookmarks_poem_id` ON `bookmarks` (`poem_id`)",
          )
        }
      }

    val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)

    private const val CREATE_VERSE_SEARCH_TABLE_SQL =
      "CREATE VIRTUAL TABLE IF NOT EXISTS `verse_search` USING FTS4(`verse_text` TEXT NOT NULL, `poem_title` TEXT NOT NULL, tokenize=unicode61)"

    /**
     * Installs the same triggers for fresh databases and migrated databases.
     *
     * Keep this function idempotent: Room calls the fresh-install callback once, while migrations
     * create the triggers as part of the atomic 2 -> 3 upgrade.
     */
    fun installVerseSearchTriggers(db: SupportSQLiteDatabase) {
      db.execSQL(
        """
        CREATE TRIGGER IF NOT EXISTS `verse_search_verses_after_insert`
        AFTER INSERT ON `verses`
        BEGIN
          INSERT INTO `verse_search` (`rowid`, `verse_text`, `poem_title`)
          SELECT NEW.id, NEW.normalized_text, `poems`.`normalized_title`
          FROM `poems`
          WHERE `poems`.`id` = NEW.poem_id;
        END
        """.trimIndent(),
      )
      db.execSQL(
        """
        CREATE TRIGGER IF NOT EXISTS `verse_search_verses_after_delete`
        AFTER DELETE ON `verses`
        BEGIN
          DELETE FROM `verse_search` WHERE `rowid` = OLD.id;
        END
        """.trimIndent(),
      )
      db.execSQL(
        """
        CREATE TRIGGER IF NOT EXISTS `verse_search_verses_after_update`
        AFTER UPDATE OF `normalized_text`, `poem_id` ON `verses`
        BEGIN
          DELETE FROM `verse_search` WHERE `rowid` = OLD.id;
          INSERT INTO `verse_search` (`rowid`, `verse_text`, `poem_title`)
          SELECT NEW.id, NEW.normalized_text, `poems`.`normalized_title`
          FROM `poems`
          WHERE `poems`.`id` = NEW.poem_id;
        END
        """.trimIndent(),
      )
      db.execSQL(
        """
        CREATE TRIGGER IF NOT EXISTS `verse_search_poems_after_title_update`
        AFTER UPDATE OF `normalized_title` ON `poems`
        BEGIN
          DELETE FROM `verse_search`
          WHERE `rowid` IN (
            SELECT `id` FROM `verses` WHERE `poem_id` = NEW.id
          );
          INSERT INTO `verse_search` (`rowid`, `verse_text`, `poem_title`)
          SELECT `verses`.`id`, `verses`.`normalized_text`, NEW.normalized_title
          FROM `verses`
          WHERE `verses`.`poem_id` = NEW.id;
        END
        """.trimIndent(),
      )
    }
  }
}
