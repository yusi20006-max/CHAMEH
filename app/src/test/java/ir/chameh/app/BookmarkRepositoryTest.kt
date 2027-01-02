package ir.chameh.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookmarkRepositoryTest {

  private lateinit var database: ChamehDatabase
  private lateinit var repository: LibraryRepository
  private var poetId = 0L
  private var poemId = 0L

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database = DatabaseModule.createInMemoryDatabase(context)
    repository = LibraryRepositoryImpl(database = database, clock = { 1_700_000_000_000L })
    runBlocking {
      poetId = repository.insertPoet(Poet(name = "شاعر", normalizedName = "", slug = "bm-poet", sortOrder = 1))
      val collectionId =
        repository.insertCollection(
          Collection(poetId = poetId, title = "دفتر", normalizedTitle = "", sortOrder = 1, slug = "bm-col"),
        )
      poemId =
        repository.insertPoem(
          Poem(collectionId = collectionId, title = "شعر", normalizedTitle = "", sortOrder = 1, slug = "bm-poem"),
        )
    }
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun addAndRemoveAreIdempotent() = runBlocking {
    repository.addBookmark(poemId)
    repository.addBookmark(poemId)
    assertTrue(repository.observeIsBookmarked(poemId).first())
    assertEquals(listOf(poemId), repository.observeBookmarkedPoems().first().map { it.id })

    repository.removeBookmark(poemId)
    repository.removeBookmark(poemId)
    assertFalse(repository.observeIsBookmarked(poemId).first())
    assertTrue(repository.observeBookmarkedPoems().first().isEmpty())
  }

  @Test(expected = IllegalArgumentException::class)
  fun bookmarkingMissingPoemFails(): Unit = runBlocking {
    repository.addBookmark(404L)
  }

  @Test
  fun bookmarkSummariesResolveContextForManyBookmarksInOneFlow() = runBlocking {
    // 30 bookmarks across 3 poets/collections: context must come back resolved and
    // newest-first from the single JOIN, with no per-item lookups (issue #10).
    val expectedTitles = mutableListOf<String>()
    for (poetIndex in 1..3) {
      val otherPoetId =
        repository.insertPoet(
          Poet(name = "شاعر $poetIndex", normalizedName = "", slug = "bm-poet-$poetIndex", sortOrder = poetIndex),
        )
      val otherCollectionId =
        repository.insertCollection(
          Collection(
            poetId = otherPoetId,
            title = "دفتر $poetIndex",
            normalizedTitle = "",
            sortOrder = 1,
            slug = "bm-col-$poetIndex",
          ),
        )
      for (poemIndex in 1..10) {
        val title = "شعر $poetIndex-$poemIndex"
        val id =
          repository.insertPoem(
            Poem(
              collectionId = otherCollectionId,
              title = title,
              normalizedTitle = "",
              sortOrder = poemIndex,
              slug = "bm-poem-$poetIndex-$poemIndex",
            ),
          )
        repository.addBookmark(id)
        expectedTitles += title
      }
    }

    val summaries = repository.observeBookmarkedPoemSummaries().first()
    assertEquals(30, summaries.size)
    // Same created_at for all (fixed clock): order falls back to bookmark id DESC.
    assertEquals(expectedTitles.reversed(), summaries.map { it.poem.title })
    assertEquals("شاعر 3", summaries.first().poetName)
    assertEquals("دفتر 3", summaries.first().collectionTitle)
    assertEquals("شاعر 1", summaries.last().poetName)
    assertEquals("دفتر 1", summaries.last().collectionTitle)
    assertTrue(summaries.all { it.poetName.isNotBlank() && it.collectionTitle.isNotBlank() })
  }

  @Test
  fun deletingPoetCascadesToBookmarks() = runBlocking {
    repository.addBookmark(poemId)
    assertTrue(repository.deletePoet(poetId))
    assertFalse(repository.observeIsBookmarked(poemId).first())
    assertTrue(repository.observeBookmarkedPoems().first().isEmpty())
  }
}
