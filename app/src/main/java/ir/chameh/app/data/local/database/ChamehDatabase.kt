package ir.chameh.app.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import ir.chameh.app.data.local.dao.CollectionDao
import ir.chameh.app.data.local.dao.PoemDao
import ir.chameh.app.data.local.dao.PoetDao
import ir.chameh.app.data.local.dao.VerseDao
import ir.chameh.app.data.local.database.converters.DatabaseConverters
import ir.chameh.app.data.local.entity.CollectionEntity
import ir.chameh.app.data.local.entity.PoemEntity
import ir.chameh.app.data.local.entity.PoetEntity
import ir.chameh.app.data.local.entity.VerseEntity

/**
 * Local-first SQLite database for Chameh's offline Persian poetry library.
 *
 * Schema versioning & migration policy:
 * - Current schema version is [SCHEMA_VERSION] (1).
 * - `exportSchema = true` exports versioned JSON schemas into `app/schemas/` so future
 *   schema upgrades can be verified with explicit [Migration] implementations.
 * - Destructive fallback migrations are intentionally NOT enabled in production.
 */
@Database(
  entities = [
    PoetEntity::class,
    CollectionEntity::class,
    PoemEntity::class,
    VerseEntity::class,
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

  companion object {
    const val DATABASE_NAME = "chameh_library.db"
    const val SCHEMA_VERSION = 1

    /**
     * Explicit versioned migrations will be registered here starting with `MIGRATION_1_2`
     * whenever the schema evolves. No schema migrations exist yet at version 1.
     */
    val MIGRATIONS: Array<Migration> = emptyArray()
  }
}
