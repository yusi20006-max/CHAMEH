package ir.chameh.app

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.domain.model.SearchRequest
import ir.chameh.app.domain.model.Verse
import ir.chameh.app.domain.text.PersianTextNormalizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs against the emulator's real SQLite and a real on-disk Room file (not Robolectric): data must
 * survive closing and reopening the database, and Persian full-text search must work there.
 */
@RunWith(AndroidJUnit4::class)
class DeviceDatabaseInstrumentedTest {

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val dbName = "chameh-device-test.db"

  private val triggerCallback =
    object : RoomDatabase.Callback() {
      override fun onCreate(db: SupportSQLiteDatabase) {
        ChamehDatabase.installVerseSearchTriggers(db)
      }

      override fun onOpen(db: SupportSQLiteDatabase) {
        db.execSQL("PRAGMA foreign_keys = ON")
      }
    }

  private fun open(): ChamehDatabase =
    Room.databaseBuilder(context, ChamehDatabase::class.java, dbName)
      .addMigrations(*ChamehDatabase.MIGRATIONS)
      .addCallback(triggerCallback)
      .build()

  @Before
  fun setUp() {
    context.deleteDatabase(dbName)
  }

  @After
  fun tearDown() {
    context.deleteDatabase(dbName)
  }

  private suspend fun seed(repository: LibraryRepositoryImpl, verseText: String): Long {
    val poetId =
      repository.insertPoet(Poet(name = "حافظ", normalizedName = PersianTextNormalizer.normalize("حافظ"), slug = "dev-poet", sortOrder = 1))
    val collectionId =
      repository.insertCollection(
        Collection(poetId = poetId, title = "غزلیات", normalizedTitle = PersianTextNormalizer.normalize("غزلیات"), sortOrder = 1, slug = "dev-col"),
      )
    val poemId =
      repository.insertPoem(
        Poem(collectionId = collectionId, title = "غزل ۱", normalizedTitle = PersianTextNormalizer.normalize("غزل ۱"), sortOrder = 1, slug = "dev-poem"),
      )
    repository.insertVerses(
      listOf(
        Verse(
          poemId = poemId,
          position = 0,
          text = verseText,
          normalizedText = PersianTextNormalizer.normalizeVerseText(verseText),
        ),
      ),
    )
    return poemId
  }

  @Test
  fun bookmarkAndPoemSurviveClosingAndReopeningTheDatabaseFile() = runBlocking {
    val first = open()
    val poemId = seed(LibraryRepositoryImpl(first), "دل می‌رود از دستم صاحبدلان خدارا")
    LibraryRepositoryImpl(first).addBookmark(poemId)
    first.close()

    val second = open()
    try {
      val repository = LibraryRepositoryImpl(second)
      assertTrue(repository.observeIsBookmarked(poemId).first())
      assertEquals(listOf(poemId), repository.observeBookmarkedPoems().first().map { it.id })
      assertEquals(1, repository.observeVerseCount().first())
    } finally {
      second.close()
    }
  }

  @Test
  fun persianSearchFindsAVerseAcrossArabicAndPersianLetterForms() = runBlocking {
    val db = open()
    try {
      val repository = LibraryRepositoryImpl(db)
      val poemId = seed(repository, "ای نسیم سحر آرامگاه یار کجاست")
      // Query typed with Arabic yeh and kaf (ي, ك) must still match the Persian text.
      val page = repository.observeSearch(SearchRequest(query = "نسيم سحر")).first()
      fun scalar(sql: String): String =
        db.openHelper.readableDatabase.query(sql).use { c -> if (c.moveToFirst()) c.getString(0) else "<none>" }
      val diagnostics =
        "verses=${scalar("SELECT COUNT(*) FROM verses")} " +
          "fts_rows=${scalar("SELECT COUNT(*) FROM verse_search")} " +
          "fts_text=${scalar("SELECT verse_text FROM verse_search LIMIT 1")} " +
          "verse_norm=${scalar("SELECT normalized_text FROM verses LIMIT 1")} " +
          "match_plain=${scalar("SELECT COUNT(*) FROM verse_search WHERE verse_search MATCH 'نسیم*'")} " +
          "match_and=${scalar("SELECT COUNT(*) FROM verse_search WHERE verse_search MATCH 'نسیم* AND سحر*'")} " +
          "triggers=${scalar("SELECT COUNT(*) FROM sqlite_master WHERE type='trigger'")} " +
          "sqlite=${scalar("SELECT sqlite_version()")}"
      assertTrue("expected a result; $diagnostics; got ${page.results}", page.results.isNotEmpty())
      assertEquals(poemId, page.results.first().poemId)

      val none = repository.observeSearch(SearchRequest(query = "کلمهٔ ناموجود")).first()
      assertFalse(none.results.any { it.poemId == poemId })
    } finally {
      db.close()
    }
  }

  @Test
  fun deletingPoetRemovesItsCollectionsPoemsVersesBookmarksAndSearchIndex() = runBlocking {
    val db = open()
    try {
      val repository = LibraryRepositoryImpl(db)
      val poetId =
        repository.insertPoet(
          Poet(
            name = "حافظ",
            normalizedName = PersianTextNormalizer.normalize("حافظ"),
            slug = "delete-test-poet",
            sortOrder = 1,
          ),
        )
      val collectionId =
        repository.insertCollection(
          Collection(
            poetId = poetId,
            title = "غزلیات",
            normalizedTitle = PersianTextNormalizer.normalize("غزلیات"),
            sortOrder = 1,
            slug = "delete-test-collection",
          ),
        )
      val poemId =
        repository.insertPoem(
          Poem(
            collectionId = collectionId,
            title = "غزل حذف",
            normalizedTitle = PersianTextNormalizer.normalize("غزل حذف"),
            sortOrder = 1,
            slug = "delete-test-poem",
          ),
        )
      repository.insertVerses(
        listOf(
          Verse(
            poemId = poemId,
            position = 0,
            text = "این متن باید پس از حذف شاعر پاک شود",
            normalizedText = PersianTextNormalizer.normalizeVerseText("این متن باید پس از حذف شاعر پاک شود"),
          ),
        ),
      )
      repository.addBookmark(poemId)

      assertTrue(repository.observeIsBookmarked(poemId).first())
      assertEquals(1, repository.observePoetCount().first())
      assertEquals(1, repository.observeCollectionCount().first())
      assertEquals(1, repository.observePoemCount().first())
      assertEquals(1, repository.observeVerseCount().first())

      assertTrue(repository.deletePoet(poetId))

      assertEquals(0, repository.observePoetCount().first())
      assertEquals(0, repository.observeCollectionCount().first())
      assertEquals(0, repository.observePoemCount().first())
      assertEquals(0, repository.observeVerseCount().first())
      assertTrue(repository.observeBookmarkedPoems().first().isEmpty())
      assertFalse(repository.observeIsBookmarked(poemId).first())

      val searchResults = repository.observeSearch(SearchRequest(query = "متن حذف")).first()
      assertTrue(searchResults.results.isEmpty())
      db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM verse_search").use { cursor ->
        assertTrue(cursor.moveToFirst())
        assertEquals(0, cursor.getInt(0))
      }
    } finally {
      db.close()
    }
  }

  @Test
  fun androidBackupIsDisabledForTheInstalledApplication() {
    val applicationInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
    assertEquals(
      0,
      applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP,
    )
    // Issue #12: cleartext traffic must stay explicitly disabled (manifest +
    // network_security_config), not merely defaulted off by targetSdk.
    assertEquals(
      0,
      applicationInfo.flags and
        android.content.pm.ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC,
    )
  }

}
