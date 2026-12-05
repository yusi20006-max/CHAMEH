package ir.chameh.app

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.entity.DownloadTaskEntity
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.GanjoorSourceMetadata
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChamehMigrationTest {

  private val dbName = "chameh-migration-test.db"

  @get:Rule
  val helper: MigrationTestHelper =
    MigrationTestHelper(
      InstrumentationRegistry.getInstrumentation(),
      ChamehDatabase::class.java,
    )

  @Test
  fun migrate1To2PreservesExistingPoetryDataAndAddsDownloadTasksTable() {
    val now = 1_700_000_000_000L

    // 1. Create schema v1 using exported 1.json and seed poetry data from Stage 2/3.
    helper.createDatabase(dbName, 1).apply {
      execSQL(
        """
        INSERT INTO poets (
          id, name, normalized_name, slug, source_type, source_id, description,
          birth_year, death_year, image_url, sort_order, created_at, updated_at
        ) VALUES (
          10, 'حافظ', 'حافظ', 'hafez', 'local', 'hafez-1', 'لسان‌الغیب',
          727, 792, NULL, 1, $now, $now
        )
        """.trimIndent(),
      )
      execSQL(
        """
        INSERT INTO collections (
          id, poet_id, title, normalized_title, description, sort_order, slug,
          source_type, source_id, created_at, updated_at
        ) VALUES (
          20, 10, 'غزلیات', 'غزلیات', NULL, 0, 'ghazal',
          'local', 'col-1', $now, $now
        )
        """.trimIndent(),
      )
      execSQL(
        """
        INSERT INTO poems (
          id, collection_id, title, normalized_title, poem_type, excerpt, sort_order,
          slug, source_type, source_id, created_at, updated_at
        ) VALUES (
          30, 20, 'غزل ۱', 'غزل ۱', 'ghazal', 'الا یا ایها الساقی', 0,
          'sh1', 'local', 'poem-1', $now, $now
        )
        """.trimIndent(),
      )
      execSQL(
        """
        INSERT INTO verses (
          id, poem_id, position, text, normalized_text, first_hemistich, second_hemistich, created_at
        ) VALUES (
          40, 30, 0, 'الا یا ایها الساقی ادر کاسا و ناولها',
          'الا یا ایها الساقی ادر کاسا و ناولها',
          'الا یا ایها الساقی', 'ادر کاسا و ناولها', $now
        )
        """.trimIndent(),
      )
      close()
    }

    // 2. Run MIGRATION_1_2 and validate against exported 2.json schema.
    val migratedSqlDb =
      helper.runMigrationsAndValidate(
        dbName,
        2,
        true,
        ChamehDatabase.MIGRATION_1_2,
      )
    migratedSqlDb.close()

    // 3. Reopen through Room v2 and confirm both legacy poetry tables and new download_tasks work.
    val context = ApplicationProvider.getApplicationContext<Context>()
    val roomDb =
      Room.databaseBuilder(context, ChamehDatabase::class.java, dbName)
        .addMigrations(*ChamehDatabase.MIGRATIONS)
        .allowMainThreadQueries()
        .build()
    try {
      runBlocking {
        val poet = roomDb.poetDao().getById(10L)
        assertNotNull(poet)
        assertEquals("حافظ", poet?.name)

        val verses = roomDb.verseDao().getByPoemId(30L)
        assertEquals(1, verses.size)
        assertEquals("الا یا ایها الساقی", verses.single().firstHemistich)

        val task =
          DownloadTaskEntity(
            id = "mig-task-1",
            sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
            ganjoorPoetId = 2,
            poetName = "حافظ",
            scope = DownloadScope.SELECTED_COLLECTIONS.name,
            selectedCollectionsJson = """[{"id":25,"title":"غزلیات","slug":"ghazal","root":false}]""",
            selectedCollectionsLabel = "غزلیات",
            totalAvailableCollections = 2,
            status = DownloadStatus.QUEUED.name,
            createdAt = now,
            updatedAt = now,
          )
        roomDb.downloadTaskDao().insert(task)
        val tasks = roomDb.downloadTaskDao().observeAll().first()
        assertEquals(1, tasks.size)
        assertEquals("mig-task-1", tasks.single().id)
      }
    } finally {
      roomDb.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun migrate2To3PreservesPoetryAndDownloadDataAndBackfillsSearchIndex() {
    val now = 1_700_000_000_000L

    helper.createDatabase(dbName, 2).apply {
      execSQL(
        """
        INSERT INTO poets (
          id, name, normalized_name, slug, source_type, source_id, description,
          birth_year, death_year, image_url, sort_order, created_at, updated_at
        ) VALUES (
          10, 'حافظ', 'حافظ', 'hafez', 'ganjoor', '2', 'لسان‌الغیب',
          727, 792, NULL, 1, $now, $now
        )
        """.trimIndent(),
      )
      execSQL(
        """
        INSERT INTO collections (
          id, poet_id, title, normalized_title, description, sort_order, slug,
          source_type, source_id, created_at, updated_at
        ) VALUES (
          20, 10, 'غزلیات', 'غزلیات', NULL, 0, 'ghazal',
          'ganjoor', '20', $now, $now
        )
        """.trimIndent(),
      )
      execSQL(
        """
        INSERT INTO poems (
          id, collection_id, title, normalized_title, poem_type, excerpt, sort_order,
          slug, source_type, source_id, created_at, updated_at
        ) VALUES (
          30, 20, 'غزل ساقی', 'غزل ساقی', 'ghazal', 'الا یا ایها الساقی', 0,
          'sh1', 'ganjoor', '30', $now, $now
        )
        """.trimIndent(),
      )
      execSQL(
        """
        INSERT INTO verses (
          id, poem_id, position, text, normalized_text, first_hemistich, second_hemistich, created_at
        ) VALUES (
          40, 30, 0, 'الا یا ایها الساقی ادر کاسا و ناولها',
          'الا یا ایها الساقی ادر کاسا و ناولها',
          'الا یا ایها الساقی', 'ادر کاسا و ناولها', $now
        )
        """.trimIndent(),
      )
      execSQL(
        """
        INSERT INTO download_tasks (
          id, source_type, ganjoor_poet_id, poet_name, scope, selected_collections_json,
          selected_collections_label, total_available_collections, status, processed_collections,
          total_collections, processed_poems, total_poems, processed_verses, payload_bytes,
          error_message, local_poet_id, created_at, updated_at, completed_at
        ) VALUES (
          'migration-v2-task', 'ganjoor', 2, 'حافظ', 'ALL', '[]', 'همه', 1, 'QUEUED',
          0, 0, 0, 0, 0, 0, NULL, 10, $now, $now, NULL
        )
        """.trimIndent(),
      )
      close()
    }

    val migrated = helper.runMigrationsAndValidate(dbName, 3, true, ChamehDatabase.MIGRATION_2_3)
    try {
      migrated.query(
        "SELECT rowid FROM verse_search WHERE verse_search MATCH ?",
        arrayOf("ساقی"),
      ).use { cursor ->
        assertEquals(true, cursor.moveToFirst())
        assertEquals(40L, cursor.getLong(0))
      }
      migrated.query("SELECT text FROM verses WHERE id = 40").use { cursor ->
        assertEquals(true, cursor.moveToFirst())
        assertEquals("الا یا ایها الساقی ادر کاسا و ناولها", cursor.getString(0))
      }
      migrated.query("SELECT COUNT(*) FROM download_tasks WHERE id = 'migration-v2-task'").use { cursor ->
        assertEquals(true, cursor.moveToFirst())
        assertEquals(1, cursor.getInt(0))
      }
    } finally {
      migrated.close()
    }

    val context = ApplicationProvider.getApplicationContext<Context>()
    val roomDb = Room.databaseBuilder(context, ChamehDatabase::class.java, dbName)
      .addMigrations(*ChamehDatabase.MIGRATIONS)
      .allowMainThreadQueries()
      .build()
    try {
      runBlocking {
        assertEquals("حافظ", roomDb.poetDao().getById(10L)?.name)
        assertEquals(1, roomDb.verseDao().getByPoemId(30L).size)
        assertEquals(1, roomDb.verseSearchDao().countIndexedVerses())
        assertEquals("migration-v2-task", roomDb.downloadTaskDao().observeAll().first().single().id)
      }
    } finally {
      roomDb.close()
      context.deleteDatabase(dbName)
    }
  }

}
