package ir.chameh.app

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.CollectionImportBundle
import ir.chameh.app.domain.model.ImportProgress
import ir.chameh.app.domain.model.LibraryStats
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.PoemImportBundle
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.Verse
import ir.chameh.app.domain.model.VerseImportInput
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class LibraryRepositoryTest {

  private lateinit var database: ChamehDatabase
  private lateinit var repository: LibraryRepository

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database = DatabaseModule.createInMemoryDatabase(context)
    repository = LibraryRepositoryImpl(database = database, clock = { 1_700_000_000_000L })
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun emptyDatabaseReturnsEmptyFlowsNullLookupsAndZeroStats() = runBlocking {
    assertTrue(repository.observePoets().first().isEmpty())
    assertTrue(repository.observeCollectionsByPoet(1L).first().isEmpty())
    assertTrue(repository.observePoemsByCollection(1L).first().isEmpty())
    assertTrue(repository.observeVersesByPoem(1L).first().isEmpty())

    assertNull(repository.getPoetById(404L))
    assertNull(repository.observePoetById(404L).first())
    assertNull(repository.getCollectionById(404L))
    assertNull(repository.getPoemById(404L))
    assertFalse(repository.deletePoet(404L))

    val stats = repository.observeLibraryStats().first()
    assertEquals(LibraryStats(0, 0, 0, 0), stats)
    assertTrue(stats.isEmpty)
  }

  @Test
  fun repositoryReadsWritesNormalizesAndPaginatesCorrectly() = runBlocking {
    val poetId =
      repository.insertPoet(
        Poet(
          name = "شاعرِ آزمایشيِ یکم",
          normalizedName = "",
          slug = "repo-poet-1",
          sortOrder = 2,
        ),
      )
    val poetEarlierId =
      repository.insertPoet(
        Poet(
          name = "شاعر آزمایشی نخست",
          normalizedName = "",
          slug = "repo-poet-0",
          sortOrder = 1,
        ),
      )

    // Verify ordering & non-destructive Persian normalization
    val allPoets = repository.observePoets().first()
    assertEquals(listOf(poetEarlierId, poetId), allPoets.map { it.id })
    assertEquals("شاعرِ آزمایشيِ یکم", allPoets[1].name)
    assertEquals("شاعر آزمایشی یکم", allPoets[1].normalizedName)

    // Pagination slice check
    val firstPage = repository.observePoetsPage(limit = 1, offset = 0).first()
    val secondPage = repository.observePoetsPage(limit = 1, offset = 1).first()
    assertEquals(listOf(poetEarlierId), firstPage.map { it.id })
    assertEquals(listOf(poetId), secondPage.map { it.id })

    val collectionId =
      repository.insertCollection(
        Collection(
          poetId = poetId,
          title = "دفترِ می‌آمد",
          normalizedTitle = "",
          sortOrder = 1,
          slug = "repo-col-1",
        ),
      )

    val poem2Id =
      repository.insertPoem(
        Poem(
          collectionId = collectionId,
          title = "قطعه ۲",
          normalizedTitle = "",
          sortOrder = 2,
          slug = "repo-poem-2",
        ),
      )
    val poem1Id =
      repository.insertPoem(
        Poem(
          collectionId = collectionId,
          title = "قطعه ۱",
          normalizedTitle = "",
          sortOrder = 1,
          slug = "repo-poem-1",
        ),
      )

    assertEquals(
      listOf(poem1Id, poem2Id),
      repository.observePoemsByCollection(collectionId).first().map { it.id },
    )
    assertEquals(
      listOf(poem2Id),
      repository.observePoemsPageByCollection(collectionId, limit = 1, offset = 1).first().map {
        it.id
      },
    )

    repository.insertVerses(
      listOf(
        Verse(
          poemId = poem1Id,
          position = 2,
          text = "بیتِ دوّمِ می‌رود",
          normalizedText = "",
        ),
        Verse(
          poemId = poem1Id,
          position = 1,
          text = "بیتِ اوّلِ كتاب",
          normalizedText = "",
          firstHemistich = "مصرع اول",
          secondHemistich = "مصرع دوم",
        ),
      ),
    )

    val verses = repository.observeVersesByPoem(poem1Id).first()
    assertEquals(listOf(1, 2), verses.map { it.position })
    assertEquals("بیتِ اوّلِ كتاب", verses[0].text)
    assertEquals("بیت اول کتاب", verses[0].normalizedText)
    assertEquals("بیت دوم می رود", verses[1].normalizedText)

    assertEquals(2, repository.observePoetCount().first())
    assertEquals(1, repository.observeCollectionCount().first())
    assertEquals(2, repository.observePoemCount().first())
    assertEquals(2, repository.observeVerseCount().first())
    assertEquals(LibraryStats(2, 1, 2, 2), repository.observeLibraryStats().first())
  }

  @Test
  fun importPoetBundleImportsIdempotentlyAndReportsProgress() = runBlocking {
    val progressEvents = mutableListOf<ImportProgress>()

    val bundle =
      PoetImportBundle(
        slug = "import-poet-1",
        name = "شاعرِ بستهٔ آزمایشی",
        sourceType = "ganjoor",
        sourceId = "100",
        sortOrder = 1,
        collections =
          listOf(
            CollectionImportBundle(
              slug = "divan",
              title = "دیوان آزمایشی",
              sourceId = "1001",
              sortOrder = 1,
              poems =
                listOf(
                  PoemImportBundle(
                    slug = "ghazal-1",
                    title = "غزلِ ۱",
                    sourceId = "10001",
                    poemType = "غزل",
                    sortOrder = 1,
                    verses =
                      listOf(
                        VerseImportInput(
                          position = 1,
                          text = "مصراع یک / مصراع دو",
                          firstHemistich = "مصراع یک",
                          secondHemistich = "مصراع دو",
                        ),
                        VerseImportInput(
                          position = 2,
                          text = "سطر دوم آزمایشی",
                        ),
                      ),
                  ),
                ),
            ),
          ),
      )

    val firstResult = repository.importPoetBundle(bundle) { progressEvents += it }
    assertEquals(1, firstResult.collectionsImported)
    assertEquals(1, firstResult.poemsImported)
    assertEquals(2, firstResult.versesImported)
    assertEquals(2, database.verseSearchDao().countIndexedVerses())
    assertEquals(1, matchingIndexedVerses("آزمایشی").size)
    assertTrue(progressEvents.isNotEmpty())
    assertEquals(1, progressEvents.last().processedCollections)
    assertEquals(1, progressEvents.last().processedPoems)

    // Re-importing the same slug updates in-place without duplicating or changing poetId.
    val updatedBundle =
      bundle.copy(
        name = "شاعر بسته آزمایشی (به‌روزشده)",
        collections =
          listOf(
            bundle.collections.first().copy(
              poems =
                listOf(
                  bundle.collections.first().poems.first().copy(
                    verses =
                      listOf(
                        VerseImportInput(position = 1, text = "متن به‌روزشدهٔ بیت اول"),
                      ),
                  ),
                ),
            ),
          ),
      )

    val secondResult = repository.importPoetBundle(updatedBundle)
    assertEquals(firstResult.poetId, secondResult.poetId)
    assertEquals(LibraryStats(1, 1, 1, 1), repository.observeLibraryStats().first())
    assertEquals(
      "شاعر بسته آزمایشی (به‌روزشده)",
      repository.getPoetBySlug("import-poet-1")?.name,
    )
    val poemId =
      repository
        .observePoemsByCollection(repository.observeCollectionsByPoet(firstResult.poetId).first()[0].id)
        .first()[0]
        .id
    assertEquals(
      listOf("متن به‌روزشدهٔ بیت اول"),
      repository.getVersesByPoem(poemId).map { it.text },
    )
    assertEquals(1, database.verseSearchDao().countIndexedVerses())
    assertTrue(matchingIndexedVerses("آزمایشی").isEmpty())
    assertEquals(1, matchingIndexedVerses("به‌روزشده").size)
    assertEquals(1, matchingIndexedVerses("غزل").size)
  }

  @Test
  fun importPoetBundleRollsBackCompletelyOnMidTransactionConstraintFailure() = runBlocking {
    val brokenBundle =
      PoetImportBundle(
        slug = "rollback-poet",
        name = "شاعر شکست میانه",
        collections =
          listOf(
            CollectionImportBundle(
              slug = "col-1",
              title = "دفتر اول",
              poems =
                listOf(
                  PoemImportBundle(
                    slug = "poem-ok",
                    title = "شعر سالم",
                    verses = listOf(VerseImportInput(position = 1, text = "بیت سالم")),
                  ),
                  PoemImportBundle(
                    slug = "poem-bad",
                    title = "شعر دارای جایگاه تکراری",
                    verses =
                      listOf(
                        VerseImportInput(position = 1, text = "بیت اول"),
                        VerseImportInput(position = 1, text = "بیت تکراری باعث خطا"),
                      ),
                  ),
                ),
            ),
          ),
      )

    try {
      repository.importPoetBundle(brokenBundle)
      fail("Expected SQLiteConstraintException due to duplicate verse position")
    } catch (_: SQLiteConstraintException) {
      // Expected
    }

    // Entire transaction must have rolled back: zero partial rows remain.
    assertEquals(LibraryStats(0, 0, 0, 0), repository.observeLibraryStats().first())
  }

  @Test
  fun importPoetBundleUpdatesInPlaceWhenUpstreamSlugChangesWithSameSourceId() = runBlocking {
    val initial =
      PoetImportBundle(
        slug = "poet-old-slug",
        name = "شاعر اولیه",
        sourceType = "ganjoor",
        sourceId = "77",
        collections =
          listOf(
            CollectionImportBundle(
              slug = "col-old-slug",
              title = "دفتر اولیه",
              sourceId = "770",
              poems =
                listOf(
                  PoemImportBundle(
                    slug = "poem-old-slug",
                    title = "شعر اولیه",
                    sourceId = "7700",
                    verses = listOf(VerseImportInput(position = 1, text = "بیت نسخه یک")),
                  ),
                ),
            ),
          ),
      )

    val first = repository.importPoetBundle(initial)
    val initialColId = repository.observeCollectionsByPoet(first.poetId).first().single().id
    val initialPoemId = repository.observePoemsByCollection(initialColId).first().single().id

    // Upstream renames all slugs while preserving (sourceType, sourceId)
    val renamed =
      initial.copy(
        slug = "poet-new-slug",
        collections =
          listOf(
            initial.collections.single().copy(
              slug = "col-new-slug",
              poems =
                listOf(
                  initial.collections.single().poems.single().copy(
                    slug = "poem-new-slug",
                    verses = listOf(VerseImportInput(position = 1, text = "بیت نسخه دو")),
                  ),
                ),
            ),
          ),
      )

    val second = repository.importPoetBundle(renamed)

    assertEquals(first.poetId, second.poetId)
    assertEquals(LibraryStats(1, 1, 1, 1), repository.observeLibraryStats().first())
    assertEquals("poet-new-slug", repository.getPoetById(first.poetId)?.slug)
    assertEquals(initialColId, repository.observeCollectionsByPoet(first.poetId).first().single().id)
    assertEquals("col-new-slug", repository.getCollectionById(initialColId)?.slug)
    assertEquals(initialPoemId, repository.observePoemsByCollection(initialColId).first().single().id)
    assertEquals("poem-new-slug", repository.getPoemById(initialPoemId)?.slug)
    assertEquals(
      listOf("بیت نسخه دو"),
      repository.getVersesByPoem(initialPoemId).map { it.text },
    )
  }

  @Test
  fun multipleSourcesCanCoexistWithSameNumericSourceIdUnderSamePoetAndBlankSourcesCoerceToNull() =
    runBlocking {
      val poetId =
        repository.insertPoet(
          Poet(
            name = "شاعر چندمنبعی",
            normalizedName = "",
            slug = "multi-source-poet",
            sourceType = "   ",
            sourceId = "",
          ),
        )
      val poet2Id =
        repository.insertPoet(
          Poet(
            name = "شاعر بدون منبع دوم",
            normalizedName = "",
            slug = "no-source-poet-2",
            sourceType = "",
            sourceId = "  ",
          ),
        )
      assertNull(repository.getPoetById(poetId)?.sourceType)
      assertNull(repository.getPoetById(poetId)?.sourceId)
      assertNull(repository.getPoetById(poet2Id)?.sourceId)

      val colSourceA =
        repository.insertCollection(
          Collection(
            poetId = poetId,
            title = "دفتر منبع الف",
            normalizedTitle = "",
            slug = "source-a-col",
            sourceType = "ganjoor",
            sourceId = "1",
          ),
        )
      val colSourceB =
        repository.insertCollection(
          Collection(
            poetId = poetId,
            title = "دفتر منبع ب",
            normalizedTitle = "",
            slug = "source-b-col",
            sourceType = "custom_pack",
            sourceId = "1",
          ),
        )

      assertEquals(2, repository.observeCollectionsByPoet(poetId).first().size)
      assertEquals("ganjoor", repository.getCollectionById(colSourceA)?.sourceType)
      assertEquals("custom_pack", repository.getCollectionById(colSourceB)?.sourceType)
    }

  @Test
  fun importPoemSlugCollisionKeepsExistingManualPoemAndPersistsResolvedGanjoorSlug() = runBlocking {
    val initial = PoetImportBundle(
      name = "شاعر مشترک",
      slug = "shared-poet",
      sourceType = "ganjoor",
      sourceId = "shared-poet-1",
      collections = listOf(
        CollectionImportBundle(
          title = "دفتر مشترک",
          slug = "shared-collection",
          sourceType = "ganjoor",
          sourceId = "shared-collection-1",
          poems = emptyList(),
        ),
      ),
    )
    val imported = repository.importPoetBundle(initial)
    val collectionId = repository.observeCollectionsByPoet(imported.poetId).first().single().id

    repository.insertPoem(
      Poem(
        collectionId = collectionId,
        title = "شعر دستی",
        normalizedTitle = "",
        sortOrder = 0,
        slug = "shared-poem",
        sourceType = "manual",
        sourceId = "manual-poem-1",
      ),
    )

    repository.importPoetBundle(
      initial.copy(
        collections = listOf(
          initial.collections.single().copy(
            poems = listOf(
              PoemImportBundle(
                title = "شعر گنجوری",
                slug = "shared-poem",
                sourceType = "ganjoor",
                sourceId = "ganjoor-poem-1",
                verses = listOf(VerseImportInput(position = 0, text = "بیت گنجوری")),
              ),
            ),
          ),
        ),
      ),
    )

    val poems = repository.observePoemsByCollection(collectionId).first()
    assertEquals(2, poems.size)
    assertEquals(setOf("shared-poem", "shared-poem-2"), poems.map { it.slug }.toSet())
    assertEquals("manual", poems.single { it.sourceId == "manual-poem-1" }.sourceType)
    assertEquals("ganjoor", poems.single { it.sourceId == "ganjoor-poem-1" }.sourceType)
  }


  private fun matchingIndexedVerses(term: String): List<Long> =
    database.openHelper.readableDatabase.query(
      "SELECT rowid FROM verse_search WHERE verse_search MATCH ? ORDER BY rowid",
      arrayOf(term),
    ).use { cursor ->
      buildList {
        while (cursor.moveToNext()) add(cursor.getLong(0))
      }
    }

}
