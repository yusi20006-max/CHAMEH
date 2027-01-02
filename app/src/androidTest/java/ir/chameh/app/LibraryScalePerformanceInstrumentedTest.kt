package ir.chameh.app

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.entity.CollectionEntity
import ir.chameh.app.data.local.entity.PoemEntity
import ir.chameh.app.data.local.entity.PoetEntity
import ir.chameh.app.data.local.entity.VerseEntity
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.SearchRequest
import ir.chameh.app.domain.text.PersianTextNormalizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Repeatable, non-gating scale baseline for Room/SQLite on an actual Android runtime.
 *
 * The synthetic dataset is test-only and is never written to production app storage.
 * Timings are emitted to Logcat and the instrumentation report; no device-specific latency
 * threshold is asserted because emulator and physical-device performance differ substantially.
 */
@RunWith(AndroidJUnit4::class)
class LibraryScalePerformanceInstrumentedTest {

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val databaseName = "chameh-scale-performance-test.db"

  private val triggerCallback =
    object : RoomDatabase.Callback() {
      override fun onCreate(db: SupportSQLiteDatabase) {
        ChamehDatabase.installVerseSearchTriggers(db)
      }

      override fun onOpen(db: SupportSQLiteDatabase) {
        db.execSQL("PRAGMA foreign_keys = ON")
      }
    }

  private lateinit var database: ChamehDatabase
  private lateinit var repository: LibraryRepositoryImpl

  @Before
  fun setUp() {
    context.deleteDatabase(databaseName)
    database =
      Room.databaseBuilder(context, ChamehDatabase::class.java, databaseName)
        .addMigrations(*ChamehDatabase.MIGRATIONS)
        .addCallback(triggerCallback)
        .build()
    repository = LibraryRepositoryImpl(database)
  }

  @After
  fun tearDown() {
    database.close()
    context.deleteDatabase(databaseName)
  }

  @Test
  fun recordsRoomReadBaselineForSyntheticLargeLibrary() {
    runBlocking {
    val seedStart = SystemClock.elapsedRealtimeNanos()
    val firstPoetId = seedLibrary()
    val seedMillis = (SystemClock.elapsedRealtimeNanos() - seedStart) / 1_000_000

    val poetPageMillis = measureMedianMillis {
      database.poetDao().observePageWithCounts(limit = 5, offset = 0).first()
    }
    val firstCollectionId = database.collectionDao().observeByPoetId(firstPoetId).first().first().id
    val collectionPageMillis = measureMedianMillis {
      database.collectionDao().observeByPoetIdWithPoemCount(firstPoetId).first()
    }
    val poemPageMillis = measureMedianMillis {
      database.poemDao().observePageByCollectionId(
        collectionId = firstCollectionId,
        limit = 25,
        offset = 0,
      ).first()
    }
    // Bookmark every 20th poem (100 bookmarks) and measure the single-JOIN
    // summaries read that replaced the 1 + 2N lookup pattern (issue #10).
    seedBookmarks()
    val bookmarkSummariesMillis = measureMedianMillis {
      repository.observeBookmarkedPoemSummaries().first()
    }
    assertEquals(BOOKMARK_COUNT, repository.observeBookmarkedPoemSummaries().first().size)

    val searchMillis = measureMedianMillis {
      repository.observeSearch(SearchRequest(query = "واژه آزمایشی", limit = 20)).first()
    }

    val stats = repository.observeLibraryStats().first()
    assertEquals(POET_COUNT, stats.poetCount)
    assertEquals(POET_COUNT * COLLECTIONS_PER_POET, stats.collectionCount)
    assertEquals(POET_COUNT * COLLECTIONS_PER_POET * POEMS_PER_COLLECTION, stats.poemCount)
    assertEquals(
      POET_COUNT * COLLECTIONS_PER_POET * POEMS_PER_COLLECTION * VERSES_PER_POEM,
      stats.verseCount,
    )

    val searchResult = repository.observeSearch(SearchRequest(query = "واژه آزمایشی", limit = 20)).first()
    assertTrue("synthetic FTS dataset should produce search hits", searchResult.results.isNotEmpty())

    Log.i(
      TAG,
      "dataset poets=${stats.poetCount}, collections=${stats.collectionCount}, " +
        "poems=${stats.poemCount}, verses=${stats.verseCount}; " +
        "seed_ms=$seedMillis; median_ms{poet_page=$poetPageMillis, " +
        "collection_page=$collectionPageMillis, poem_page=$poemPageMillis, " +
        "fts_search=$searchMillis, bookmark_summaries=$bookmarkSummariesMillis}",
    )
    }
  }

  private suspend fun seedLibrary(): Long {
    val now = System.currentTimeMillis()
    val poetIds =
      database.poetDao().insertAll(
        (0 until POET_COUNT).map { poetIndex ->
          PoetEntity(
            name = "شاعر آزمایشی $poetIndex",
            normalizedName = PersianTextNormalizer.normalize("شاعر آزمایشی $poetIndex"),
            slug = "scale-poet-$poetIndex",
            sortOrder = poetIndex,
            createdAt = now,
            updatedAt = now,
          )
        },
      )

    val collections =
      poetIds.flatMapIndexed { poetIndex, poetId ->
        (0 until COLLECTIONS_PER_POET).map { collectionIndex ->
          CollectionEntity(
            poetId = poetId,
            title = "مجموعه آزمایشی $poetIndex-$collectionIndex",
            normalizedTitle = PersianTextNormalizer.normalize("مجموعه آزمایشی $poetIndex-$collectionIndex"),
            sortOrder = collectionIndex,
            slug = "scale-collection-$poetIndex-$collectionIndex",
            createdAt = now,
            updatedAt = now,
          )
        }
      }
    val collectionIds = insertInBatches(collections) { database.collectionDao().insertAll(it) }

    val poems =
      collectionIds.flatMapIndexed { collectionIndex, collectionId ->
        (0 until POEMS_PER_COLLECTION).map { poemIndex ->
          PoemEntity(
            collectionId = collectionId,
            title = "غزل آزمایشی $collectionIndex-$poemIndex",
            normalizedTitle = PersianTextNormalizer.normalize("غزل آزمایشی $collectionIndex-$poemIndex"),
            sortOrder = poemIndex,
            slug = "scale-poem-$collectionIndex-$poemIndex",
            createdAt = now,
            updatedAt = now,
          )
        }
      }
    val poemIds = insertInBatches(poems) { database.poemDao().insertAll(it) }

    val verses =
      poemIds.flatMap { poemId ->
        (0 until VERSES_PER_POEM).map { position ->
          val text = "واژه آزمایشی برای سنجش کارایی و مقیاس کتابخانه"
          VerseEntity(
            poemId = poemId,
            position = position,
            text = text,
            normalizedText = PersianTextNormalizer.normalizeVerseText(text),
            createdAt = now,
          )
        }
      }
    insertInBatches(verses) { database.verseDao().insertAll(it) }

    return poetIds.first()
  }

  private fun seedBookmarks() {
    // Fresh synthetic database: poem ids are 1..2000, so every 20th id is 100 bookmarks.
    database.openHelper.writableDatabase.execSQL(
      "INSERT INTO bookmarks (poem_id, created_at) " +
        "SELECT id, 1700000000000 FROM poems WHERE id % 20 = 0",
    )
  }

  private suspend fun <T> insertInBatches(
    rows: List<T>,
    insert: suspend (List<T>) -> List<Long>,
  ): List<Long> {
    val ids = ArrayList<Long>(rows.size)
    rows.chunked(INSERT_BATCH_SIZE).forEach { batch -> ids += insert(batch) }
    return ids
  }

  private suspend fun measureMedianMillis(block: suspend () -> Any): Long {
    repeat(WARMUP_ITERATIONS) { block() }
    val samples =
      List(MEASURED_ITERATIONS) {
        val start = SystemClock.elapsedRealtimeNanos()
        block()
        (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000
      }
    return samples.sorted()[samples.size / 2]
  }

  private companion object {
    const val TAG = "ChamehScaleBaseline"
    const val POET_COUNT = 5
    const val COLLECTIONS_PER_POET = 8
    const val POEMS_PER_COLLECTION = 50
    const val VERSES_PER_POEM = 4
    const val BOOKMARK_COUNT = 100
    const val INSERT_BATCH_SIZE = 200
    const val WARMUP_ITERATIONS = 2
    const val MEASURED_ITERATIONS = 5
  }
}
