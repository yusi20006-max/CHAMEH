package ir.chameh.app

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.entity.CollectionEntity
import ir.chameh.app.data.local.entity.PoemEntity
import ir.chameh.app.data.local.entity.PoetEntity
import ir.chameh.app.data.local.entity.VerseEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChamehDatabaseTest {

  private lateinit var database: ChamehDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database = DatabaseModule.createInMemoryDatabase(context)
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun insertAndRetrieveFullHierarchyWithPreservedOrder() = runBlocking {
    val now = 1_700_000_000_000L

    val poet2Id =
      database.poetDao().insert(
        PoetEntity(
          name = "شاعر دوم",
          normalizedName = "شاعر دوم",
          slug = "test-poet-2",
          sortOrder = 2,
          createdAt = now,
          updatedAt = now,
        ),
      )
    val poet1Id =
      database.poetDao().insert(
        PoetEntity(
          name = "شاعر یکم",
          normalizedName = "شاعر یکم",
          slug = "test-poet-1",
          sortOrder = 1,
          createdAt = now,
          updatedAt = now,
        ),
      )

    val poets = database.poetDao().observeAll().first()
    assertEquals(listOf(poet1Id, poet2Id), poets.map { it.id })

    val colBId =
      database.collectionDao().insert(
        CollectionEntity(
          poetId = poet1Id,
          title = "دفتر دوم",
          normalizedTitle = "دفتر دوم",
          sortOrder = 2,
          slug = "book-2",
          createdAt = now,
          updatedAt = now,
        ),
      )
    val colAId =
      database.collectionDao().insert(
        CollectionEntity(
          poetId = poet1Id,
          title = "دفتر یکم",
          normalizedTitle = "دفتر یکم",
          sortOrder = 1,
          slug = "book-1",
          createdAt = now,
          updatedAt = now,
        ),
      )

    val collections = database.collectionDao().observeByPoetId(poet1Id).first()
    assertEquals(listOf(colAId, colBId), collections.map { it.id })

    val poemBId =
      database.poemDao().insert(
        PoemEntity(
          collectionId = colAId,
          title = "شعر دوم",
          normalizedTitle = "شعر دوم",
          sortOrder = 2,
          slug = "poem-2",
          createdAt = now,
          updatedAt = now,
        ),
      )
    val poemAId =
      database.poemDao().insert(
        PoemEntity(
          collectionId = colAId,
          title = "شعر یکم",
          normalizedTitle = "شعر یکم",
          sortOrder = 1,
          slug = "poem-1",
          createdAt = now,
          updatedAt = now,
        ),
      )

    val poems = database.poemDao().observeByCollectionId(colAId).first()
    assertEquals(listOf(poemAId, poemBId), poems.map { it.id })

    // Insert out-of-order verses including both couplet and single-line free-form structures.
    database.verseDao().insertAll(
      listOf(
        VerseEntity(
          poemId = poemAId,
          position = 2,
          text = "سطر آزاد بدون تقسیم اجباری دو مصراع",
          normalizedText = "سطر آزاد بدون تقسیم اجباری دو مصراع",
          firstHemistich = null,
          secondHemistich = null,
          createdAt = now,
        ),
        VerseEntity(
          poemId = poemAId,
          position = 1,
          text = "مصراع نخست آزمایشی / مصراع دوم آزمایشی",
          normalizedText = "مصراع نخست آزمایشی / مصراع دوم آزمایشی",
          firstHemistich = "مصراع نخست آزمایشی",
          secondHemistich = "مصراع دوم آزمایشی",
          createdAt = now,
        ),
      ),
    )

    val verses = database.verseDao().observeByPoemId(poemAId).first()
    assertEquals(listOf(1, 2), verses.map { it.position })
    assertEquals("مصراع نخست آزمایشی", verses[0].firstHemistich)
    assertEquals("مصراع دوم آزمایشی", verses[0].secondHemistich)
    assertNull(verses[1].firstHemistich)
    assertNull(verses[1].secondHemistich)
  }

  @Test
  fun foreignKeysRejectOrphanRecordsAtEveryLevel() = runBlocking {
    val now = 1_700_000_000_000L

    // Orphan collection referencing nonexistent poet
    try {
      database.collectionDao().insert(
        CollectionEntity(
          poetId = 999L,
          title = "دفتر یتیم",
          normalizedTitle = "دفتر یتیم",
          slug = "orphan-collection",
          createdAt = now,
          updatedAt = now,
        ),
      )
      fail("Expected SQLiteConstraintException for orphan CollectionEntity")
    } catch (_: SQLiteConstraintException) {
      // Expected
    }

    // Orphan poem referencing nonexistent collection
    try {
      database.poemDao().insert(
        PoemEntity(
          collectionId = 999L,
          title = "شعر یتیم",
          normalizedTitle = "شعر یتیم",
          slug = "orphan-poem",
          createdAt = now,
          updatedAt = now,
        ),
      )
      fail("Expected SQLiteConstraintException for orphan PoemEntity")
    } catch (_: SQLiteConstraintException) {
      // Expected
    }

    // Orphan verse referencing nonexistent poem
    try {
      database.verseDao().insert(
        VerseEntity(
          poemId = 999L,
          position = 1,
          text = "بیت یتیم",
          normalizedText = "بیت یتیم",
          createdAt = now,
        ),
      )
      fail("Expected SQLiteConstraintException for orphan VerseEntity")
    } catch (_: SQLiteConstraintException) {
      // Expected
    }
  }

  @Test
  fun deletingParentCascadesSafelyToAllChildren() = runBlocking {
    val now = 1_700_000_000_000L
    val poetId =
      database.poetDao().insert(
        PoetEntity(
          name = "شاعر آزمون حذف",
          normalizedName = "شاعر آزمون حذف",
          slug = "cascade-poet",
          createdAt = now,
          updatedAt = now,
        ),
      )
    val collectionId =
      database.collectionDao().insert(
        CollectionEntity(
          poetId = poetId,
          title = "دفتر آزمون حذف",
          normalizedTitle = "دفتر آزمون حذف",
          slug = "cascade-col",
          createdAt = now,
          updatedAt = now,
        ),
      )
    val poemId =
      database.poemDao().insert(
        PoemEntity(
          collectionId = collectionId,
          title = "شعر آزمون حذف",
          normalizedTitle = "شعر آزمون حذف",
          slug = "cascade-poem",
          createdAt = now,
          updatedAt = now,
        ),
      )
    database.verseDao().insert(
      VerseEntity(
        poemId = poemId,
        position = 1,
        text = "بیت آزمون حذف",
        normalizedText = "بیت آزمون حذف",
        createdAt = now,
      ),
    )

    assertEquals(1, database.poetDao().count())
    assertEquals(1, database.collectionDao().count())
    assertEquals(1, database.poemDao().count())
    assertEquals(1, database.verseDao().count())

    database.poetDao().deleteById(poetId)

    assertEquals(0, database.poetDao().count())
    assertEquals(0, database.collectionDao().count())
    assertEquals(0, database.poemDao().count())
    assertEquals(0, database.verseDao().count())
  }

  @Test
  fun uniqueConstraintsPreventDuplicatesAcrossEntities() = runBlocking {
    val now = 1_700_000_000_000L
    val poetId =
      database.poetDao().insert(
        PoetEntity(
          name = "شاعر یکتا",
          normalizedName = "شاعر یکتا",
          slug = "unique-poet",
          sourceType = "ganjoor",
          sourceId = "42",
          createdAt = now,
          updatedAt = now,
        ),
      )

    // Duplicate poet slug
    try {
      database.poetDao().insert(
        PoetEntity(
          name = "شاعر تکراری",
          normalizedName = "شاعر تکراری",
          slug = "unique-poet",
          createdAt = now,
          updatedAt = now,
        ),
      )
      fail("Expected duplicate poet slug rejection")
    } catch (_: SQLiteConstraintException) {
      // Expected
    }

    // Duplicate (source_type, source_id)
    try {
      database.poetDao().insert(
        PoetEntity(
          name = "شاعر منبع تکراری",
          normalizedName = "شاعر منبع تکراری",
          slug = "another-slug",
          sourceType = "ganjoor",
          sourceId = "42",
          createdAt = now,
          updatedAt = now,
        ),
      )
      fail("Expected duplicate source_type+source_id rejection")
    } catch (_: SQLiteConstraintException) {
      // Expected
    }

    val colId =
      database.collectionDao().insert(
        CollectionEntity(
          poetId = poetId,
          title = "مجموعه یکتا",
          normalizedTitle = "مجموعه یکتا",
          slug = "unique-col",
          createdAt = now,
          updatedAt = now,
        ),
      )

    val poemId =
      database.poemDao().insert(
        PoemEntity(
          collectionId = colId,
          title = "شعر یکتا",
          normalizedTitle = "شعر یکتا",
          slug = "unique-poem",
          createdAt = now,
          updatedAt = now,
        ),
      )

    database.verseDao().insert(
      VerseEntity(
        poemId = poemId,
        position = 1,
        text = "بیت اول",
        normalizedText = "بیت اول",
        createdAt = now,
      ),
    )

    // Duplicate verse position within same poem
    try {
      database.verseDao().insert(
        VerseEntity(
          poemId = poemId,
          position = 1,
          text = "بیت تکراری در جایگاه یک",
          normalizedText = "بیت تکراری در جایگاه یک",
          createdAt = now,
        ),
      )
      fail("Expected duplicate (poem_id, position) rejection")
    } catch (_: SQLiteConstraintException) {
      // Expected
    }
  }

  @Test
  fun transactionRollsBackAllWritesWhenFailureOccursMidway() = runBlocking {
    val now = 1_700_000_000_000L

    try {
      database.withTransaction {
        val poetId =
          database.poetDao().insert(
            PoetEntity(
              name = "شاعر تراکنش",
              normalizedName = "شاعر تراکنش",
              slug = "tx-poet",
              createdAt = now,
              updatedAt = now,
            ),
          )
        database.collectionDao().insert(
          CollectionEntity(
            poetId = poetId,
            title = "دفتر تراکنش",
            normalizedTitle = "دفتر تراکنش",
            slug = "tx-col",
            createdAt = now,
            updatedAt = now,
          ),
        )
        throw IllegalStateException("Simulated mid-import failure")
      }
      fail("Expected transaction to throw")
    } catch (_: IllegalStateException) {
      // Expected
    }

    assertEquals(0, database.poetDao().count())
    assertEquals(0, database.collectionDao().count())
  }

  @Test
  fun bulkInsertHandlesOneThousandVersesAtomicallyInOrder() = runBlocking {
    val now = 1_700_000_000_000L
    val poetId =
      database.poetDao().insert(
        PoetEntity(
          name = "شاعر حجم بالا",
          normalizedName = "شاعر حجم بالا",
          slug = "bulk-poet",
          createdAt = now,
          updatedAt = now,
        ),
      )
    val colId =
      database.collectionDao().insert(
        CollectionEntity(
          poetId = poetId,
          title = "مثنوی حجیم آزمایشی",
          normalizedTitle = "مثنوی حجیم آزمایشی",
          slug = "bulk-col",
          createdAt = now,
          updatedAt = now,
        ),
      )
    val poemId =
      database.poemDao().insert(
        PoemEntity(
          collectionId = colId,
          title = "بخش آزمایشی ۱۰۰۰ بیتی",
          normalizedTitle = "بخش آزمایشی 1000 بیتی",
          slug = "bulk-poem",
          createdAt = now,
          updatedAt = now,
        ),
      )

    val verses =
      (1..1_000).map { index ->
        VerseEntity(
          poemId = poemId,
          position = index,
          text = "بیت آزمایشی شماره $index",
          normalizedText = "بیت آزمایشی شماره $index",
          createdAt = now,
        )
      }

    database.withTransaction {
      verses.chunked(500).forEach { chunk ->
        database.verseDao().insertAll(chunk)
      }
    }

    val stored = database.verseDao().getByPoemId(poemId)
    assertEquals(1_000, stored.size)
    assertEquals(1, stored.first().position)
    assertEquals(1_000, stored.last().position)
    assertNotNull(database.poemDao().getById(poemId))
    assertTrue(database.verseDao().observeCountByPoemId(poemId).first() == 1_000)
  }

  @Test
  fun ftsTriggersTrackVerseAndPoemChangesAndIndexCanBeRebuilt() = runBlocking {
    val now = 1_700_000_000_000L
    val poetId = database.poetDao().insert(
      PoetEntity(name = "حافظ", normalizedName = "حافظ", slug = "fts-poet", createdAt = now, updatedAt = now),
    )
    val collectionId = database.collectionDao().insert(
      CollectionEntity(poetId = poetId, title = "غزلیات", normalizedTitle = "غزلیات", slug = "fts-collection", createdAt = now, updatedAt = now),
    )
    val poem = PoemEntity(
      collectionId = collectionId,
      title = "غزل بهار",
      normalizedTitle = "غزل بهار",
      slug = "fts-poem",
      createdAt = now,
      updatedAt = now,
    )
    val poemId = database.poemDao().insert(poem)
    val verseId = database.verseDao().insert(
      VerseEntity(poemId = poemId, position = 0, text = "باران آمد و گل خندید", normalizedText = "باران آمد و گل خندید", createdAt = now),
    )

    assertEquals(listOf(verseId), matchingVerseIds("باران"))
    assertEquals(listOf(verseId), matchingVerseIds("غزل"))

    database.openHelper.writableDatabase.execSQL(
      "UPDATE verses SET normalized_text = ? WHERE id = ?",
      arrayOf<Any?>("خزان رسید و گل پژمرد", verseId),
    )
    assertTrue(matchingVerseIds("باران").isEmpty())
    assertEquals(listOf(verseId), matchingVerseIds("خزان"))

    database.poemDao().update(poem.copy(id = poemId, normalizedTitle = "قصیده پاییز"))
    assertTrue(matchingVerseIds("غزل").isEmpty())
    assertEquals(listOf(verseId), matchingVerseIds("پاییز"))

    database.openHelper.writableDatabase.execSQL("DELETE FROM verse_search")
    assertEquals(0, database.verseSearchDao().countIndexedVerses())
    database.rebuildVerseSearchIndex()
    assertEquals(1, database.verseSearchDao().countIndexedVerses())
    assertEquals(listOf(verseId), matchingVerseIds("خزان"))

    database.verseDao().deleteByPoemId(poemId)
    assertEquals(0, database.verseSearchDao().countIndexedVerses())
  }

  private fun matchingVerseIds(term: String): List<Long> =
    database.openHelper.readableDatabase.query(
      "SELECT rowid FROM verse_search WHERE verse_search MATCH ? ORDER BY rowid",
      arrayOf(term),
    ).use { cursor ->
      buildList {
        while (cursor.moveToNext()) add(cursor.getLong(0))
      }
    }

}
