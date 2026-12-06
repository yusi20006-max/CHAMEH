package ir.chameh.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.entity.CollectionEntity
import ir.chameh.app.data.local.entity.PoemEntity
import ir.chameh.app.data.local.entity.PoetEntity
import ir.chameh.app.data.local.entity.VerseEntity
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.SearchRequest
import ir.chameh.app.domain.search.PersianSearchQueryBuilder
import ir.chameh.app.domain.search.PersianSearchSnippetBuilder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PersianSearchTest {
  private lateinit var database: ir.chameh.app.data.local.database.ChamehDatabase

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
  fun queryBuilderQuotesAndNormalizesPersianInputAndRejectsUnsafeEmptyInput() {
    assertEquals("بهار*", PersianSearchQueryBuilder.build("بِهار؟"))
    assertEquals("کتاب* AND خانه*", PersianSearchQueryBuilder.build("كتاب‌خانه"))
    assertEquals("شیراز*", PersianSearchQueryBuilder.build("شيراز"))
    assertEquals("می* AND روم*", PersianSearchQueryBuilder.build("می‌روم"))
    assertEquals("میروم*", PersianSearchQueryBuilder.build("می‍روم"))
    assertEquals("کتاب* AND یکی*", PersianSearchQueryBuilder.build("كتاب يكي"))
    assertEquals("ai* AND 1404* AND بهار*", PersianSearchQueryBuilder.build("AI ۱۴۰۴، بِهار!"))
    assertNull(PersianSearchQueryBuilder.build("!!! ؟؟ ..."))
    assertNull(PersianSearchQueryBuilder.build("و"))
    assertNull(PersianSearchQueryBuilder.build(null))
  }

  @Test
  fun snippetUsesOriginalTextAndReturnsValidHighlightOffsets() {
    val original = "در این شبِ بلند، بهارِ دل از راه می‌رسد"
    val snippet = PersianSearchSnippetBuilder.build(original, "بهار")
    assertTrue(snippet.text.contains("بهارِ"))
    assertTrue(snippet.text.contains("شبِ"))
    assertNotNull(snippet.highlightStart)
    assertNotNull(snippet.highlightEnd)
    assertEquals("بهارِ", snippet.text.substring(snippet.highlightStart!!, snippet.highlightEnd!!))
  }

  @Test
  fun searchRanksExactMatchesThenSupportsPrefixFiltersAndStablePagination() = runBlocking {
    val now = 1_700_000_000_000L
    val poetA = database.poetDao().insert(
      PoetEntity(name = "حافظ", normalizedName = "حافظ", slug = "search-hafez", sortOrder = 0, createdAt = now, updatedAt = now),
    )
    val poetB = database.poetDao().insert(
      PoetEntity(name = "سعدی", normalizedName = "سعدی", slug = "search-saadi", sortOrder = 1, createdAt = now, updatedAt = now),
    )
    val collectionA = database.collectionDao().insert(
      CollectionEntity(poetId = poetA, title = "غزلیات", normalizedTitle = "غزلیات", slug = "search-ghazals", createdAt = now, updatedAt = now),
    )
    val collectionB = database.collectionDao().insert(
      CollectionEntity(poetId = poetB, title = "بوستان", normalizedTitle = "بوستان", slug = "search-bustan", createdAt = now, updatedAt = now),
    )
    val poemExact = database.poemDao().insert(
      PoemEntity(collectionId = collectionA, title = "غزل شبانه", normalizedTitle = "غزل شبانه", slug = "search-exact", sortOrder = 0, createdAt = now, updatedAt = now),
    )
    val poemTitle = database.poemDao().insert(
      PoemEntity(collectionId = collectionA, title = "بهار", normalizedTitle = "بهار", slug = "search-title", sortOrder = 1, createdAt = now, updatedAt = now),
    )
    val poemPrefix = database.poemDao().insert(
      PoemEntity(collectionId = collectionB, title = "قصیده", normalizedTitle = "قصیده", slug = "search-prefix", createdAt = now, updatedAt = now),
    )
    val exactVerseId = database.verseDao().insert(
      VerseEntity(poemId = poemExact, position = 0, text = "بهار", normalizedText = "بهار", createdAt = now),
    )
    database.verseDao().insert(
      VerseEntity(poemId = poemExact, position = 1, text = "بِهارِ دل از راه رسید", normalizedText = "بهار دل از راه رسید", createdAt = now),
    )
    database.verseDao().insert(
      VerseEntity(poemId = poemTitle, position = 0, text = "شب آرام است", normalizedText = "شب آرام است", createdAt = now),
    )
    val prefixVerseId = database.verseDao().insert(
      VerseEntity(poemId = poemPrefix, position = 0, text = "بهارستان شکوفا شد", normalizedText = "بهارستان شکوفا شد", createdAt = now),
    )

    val repository = LibraryRepositoryImpl(database)
    val firstPage = repository.observeSearch(SearchRequest(query = "بهار", limit = 1)).first()
    assertEquals(1, firstPage.results.size)
    assertEquals(exactVerseId, firstPage.results.single().verseId)
    assertEquals(0, firstPage.results.single().rank)
    assertTrue(firstPage.hasMore)
    assertEquals("بهار", firstPage.results.single().verseText)
    assertTrue(firstPage.results.single().snippet.contains("بهار"))

    val secondPage = repository.observeSearch(
      SearchRequest(query = "بهار", limit = 1, offset = firstPage.nextOffset!!),
    ).first()
    assertEquals(1, secondPage.results.size)
    assertEquals(1, secondPage.results.single().rank)
    assertFalse(secondPage.results.first().verseId == firstPage.results.first().verseId)

    val all = repository.observeSearch(SearchRequest(query = "بهار", limit = 10)).first()
    assertTrue(all.results.any { it.verseId == prefixVerseId })
    assertEquals(all.results.size, all.results.map { it.verseId }.distinct().size)
    assertEquals(listOf(0, 1, 2, 2), all.results.map { it.rank }.sorted())

    val filtered = repository.observeSearch(
      SearchRequest(query = "بهار", poetId = poetB, collectionId = collectionB, limit = 10),
    ).first()
    assertEquals(listOf(prefixVerseId), filtered.results.map { it.verseId })

    val empty = repository.observeSearch(SearchRequest(query = "!!!")).first()
    assertTrue(empty.results.isEmpty())
    assertFalse(empty.hasMore)
    assertNull(empty.nextOffset)
  }

  @Test(expected = IllegalArgumentException::class)
  fun rejectsInvalidPaginationLimit() {
    runBlocking {
      LibraryRepositoryImpl(database).observeSearch(SearchRequest(query = "بهار", limit = 0))
    }
  }
}
