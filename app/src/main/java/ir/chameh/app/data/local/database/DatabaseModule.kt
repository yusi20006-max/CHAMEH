package ir.chameh.app.data.local.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.repository.LibraryRepository

/**
 * Controlled lifecycle provider for [ChamehDatabase] and [LibraryRepository].
 *
 * Uses a thread-safe singleton backed by `applicationContext` to prevent multiple
 * competing database instances while keeping the dependency graph lightweight without Hilt.
 */
object DatabaseModule {

  @Volatile private var databaseInstance: ChamehDatabase? = null

  private val foreignKeyEnforcementCallback =
    object : RoomDatabase.Callback() {
      override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        // Fresh installs do not execute schema migrations, so install the same FTS triggers
        // that MIGRATION_2_3 installs for upgraded databases.
        ChamehDatabase.installVerseSearchTriggers(db)
      }

      override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        db.execSQL("PRAGMA foreign_keys = ON")
      }
    }

  fun getDatabase(context: Context): ChamehDatabase {
    return databaseInstance
      ?: synchronized(this) {
        databaseInstance
          ?: Room.databaseBuilder(
              context.applicationContext,
              ChamehDatabase::class.java,
              ChamehDatabase.DATABASE_NAME,
            )
            .addMigrations(*ChamehDatabase.MIGRATIONS)
            .addCallback(foreignKeyEnforcementCallback)
            .build()
            .also { databaseInstance = it }
      }
  }

  fun provideLibraryRepository(context: Context): LibraryRepository =
    LibraryRepositoryImpl(database = getDatabase(context))

  /**
   * Builds an isolated in-memory Room database for deterministic tests.
   * Not used by production code paths.
   */
  internal fun createInMemoryDatabase(context: Context): ChamehDatabase =
    Room.inMemoryDatabaseBuilder(
        context.applicationContext,
        ChamehDatabase::class.java,
      )
      .addCallback(foreignKeyEnforcementCallback)
      .build()
}
