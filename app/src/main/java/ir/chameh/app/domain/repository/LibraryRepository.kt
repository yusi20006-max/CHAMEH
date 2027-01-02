package ir.chameh.app.domain.repository

import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.BookmarkSummary
import ir.chameh.app.domain.model.CollectionSummary
import ir.chameh.app.domain.model.ImportProgress
import ir.chameh.app.domain.model.ImportResult
import ir.chameh.app.domain.model.LibraryStats
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.PoetSummary
import ir.chameh.app.domain.model.SearchPage
import ir.chameh.app.domain.model.SearchRequest
import ir.chameh.app.domain.model.Verse
import kotlinx.coroutines.flow.Flow

/**
 * Offline library repository contract abstracting local persistence from UI and domain consumers.
 */
interface LibraryRepository {

  // ---- Poets ----
  fun observePoets(): Flow<List<Poet>>

  fun observePoetsPage(limit: Int, offset: Int): Flow<List<Poet>>

  fun observePoetSummariesPage(limit: Int, offset: Int): Flow<List<PoetSummary>>

  fun observePoetById(poetId: Long): Flow<Poet?>

  suspend fun getPoetById(poetId: Long): Poet?

  suspend fun getPoetBySlug(slug: String): Poet?

  // ---- Collections ----
  fun observeCollectionsByPoet(poetId: Long): Flow<List<Collection>>

  fun observeCollectionSummariesByPoet(poetId: Long): Flow<List<CollectionSummary>>

  fun observeCollectionById(collectionId: Long): Flow<Collection?>

  suspend fun getCollectionById(collectionId: Long): Collection?

  // ---- Poems ----
  fun observePoemsByCollection(collectionId: Long): Flow<List<Poem>>

  fun observePoemsPageByCollection(collectionId: Long, limit: Int, offset: Int): Flow<List<Poem>>

  fun observePoemCountByCollection(collectionId: Long): Flow<Int>

  fun observePoemById(poemId: Long): Flow<Poem?>

  suspend fun getPoemById(poemId: Long): Poem?

  // ---- Bookmarks ----
  fun observeIsBookmarked(poemId: Long): Flow<Boolean>

  fun observeBookmarkedPoems(): Flow<List<Poem>>

  /** Bookmarked poems with collection/poet context from a single JOIN query. */
  fun observeBookmarkedPoemSummaries(): Flow<List<BookmarkSummary>>

  suspend fun addBookmark(poemId: Long)

  suspend fun removeBookmark(poemId: Long)

  // ---- Verses ----
  fun observeVersesByPoem(poemId: Long): Flow<List<Verse>>

  suspend fun getVersesByPoem(poemId: Long): List<Verse>

  // ---- Offline Search ----
  fun observeSearch(request: SearchRequest): Flow<SearchPage>

  // ---- Counts ----
  fun observePoetCount(): Flow<Int>

  fun observeCollectionCount(): Flow<Int>

  fun observePoemCount(): Flow<Int>

  fun observeVerseCount(): Flow<Int>

  fun observeLibraryStats(): Flow<LibraryStats>

  // ---- Writes & Transactional Import ----
  suspend fun insertPoet(poet: Poet): Long

  suspend fun insertCollection(collection: Collection): Long

  suspend fun insertPoem(poem: Poem): Long

  suspend fun insertVerses(verses: List<Verse>): List<Long>

  suspend fun deletePoet(poetId: Long): Boolean

  suspend fun deleteCollection(collectionId: Long): Boolean

  suspend fun deletePoem(poemId: Long): Boolean

  /**
   * Atomically imports or updates a complete poet hierarchy (poet -> collections -> poems -> verses)
   * inside a single database transaction. Any failure rolls back all changes cleanly.
   */
  suspend fun importPoetBundle(
    bundle: PoetImportBundle,
    onProgress: ((ImportProgress) -> Unit)? = null,
  ): ImportResult
}
