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
  fun deletingPoetCascadesToBookmarks() = runBlocking {
    repository.addBookmark(poemId)
    assertTrue(repository.deletePoet(poetId))
    assertFalse(repository.observeIsBookmarked(poemId).first())
    assertTrue(repository.observeBookmarkedPoems().first().isEmpty())
  }
}
