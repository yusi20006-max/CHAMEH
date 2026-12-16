package ir.chameh.app

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ir.chameh.app.data.local.database.ChamehDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Room migrations run on the emulator's real SQLite, using the exported schema files as assets. */
@RunWith(AndroidJUnit4::class)
class DeviceMigrationInstrumentedTest {

  @get:Rule
  val helper: MigrationTestHelper =
    MigrationTestHelper(
      InstrumentationRegistry.getInstrumentation(),
      ChamehDatabase::class.java,
    )

  @Test
  fun migrateAllTheWayFromVersion1To4Validates() {
    helper.createDatabase("chameh-device-chain.db", 1).close()
    helper
      .runMigrationsAndValidate("chameh-device-chain.db", 4, true, *ChamehDatabase.MIGRATIONS)
      .close()
  }

  @Test
  fun migrate3To4KeepsPoemsAndRejectsDuplicateBookmarks() {
    val name = "chameh-device-3to4.db"
    helper.createDatabase(name, 3).apply {
      execSQL(
        "INSERT INTO poets (id, name, normalized_name, slug, source_type, source_id, description, " +
          "birth_year, death_year, image_url, sort_order, created_at, updated_at) " +
          "VALUES (10, 'p', 'p', 'p', 'local', 'p-1', NULL, NULL, NULL, NULL, 1, 1, 1)",
      )
      execSQL(
        "INSERT INTO collections (id, poet_id, title, normalized_title, description, sort_order, slug, " +
          "source_type, source_id, created_at, updated_at) " +
          "VALUES (20, 10, 'c', 'c', NULL, 0, 'c', 'local', 'c-1', 1, 1)",
      )
      execSQL(
        "INSERT INTO poems (id, collection_id, title, normalized_title, poem_type, excerpt, sort_order, " +
          "slug, source_type, source_id, created_at, updated_at) " +
          "VALUES (30, 20, 't', 't', 'ghazal', NULL, 0, 's', 'local', 'm-1', 1, 1)",
      )
      close()
    }

    val db = helper.runMigrationsAndValidate(name, 4, true, ChamehDatabase.MIGRATION_3_4)
    db.execSQL("INSERT INTO bookmarks (poem_id, created_at) VALUES (30, 1)")
    db.execSQL("INSERT OR IGNORE INTO bookmarks (poem_id, created_at) VALUES (30, 2)")

    db.query("SELECT COUNT(*) FROM poems").use {
      it.moveToFirst()
      assertEquals(1, it.getInt(0))
    }
    db.query("SELECT COUNT(*) FROM bookmarks").use {
      it.moveToFirst()
      assertEquals(1, it.getInt(0))
    }
    db.close()
  }
}
