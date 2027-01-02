package ir.chameh.app.data.local.repository

import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.entity.BookmarkEntity
import ir.chameh.app.data.local.entity.CollectionEntity
import ir.chameh.app.data.local.entity.PoemEntity
import ir.chameh.app.data.local.entity.PoetEntity
import ir.chameh.app.data.local.entity.VerseEntity
import ir.chameh.app.data.local.mapper.nullIfBlank
import ir.chameh.app.data.local.mapper.toDomain
import ir.chameh.app.data.local.mapper.toEntity
import ir.chameh.app.domain.model.BookmarkSummary
import ir.chameh.app.domain.model.Collection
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
import ir.chameh.app.domain.model.SearchResult
import ir.chameh.app.domain.model.Verse
import ir.chameh.app.domain.repository.LibraryRepository
import ir.chameh.app.domain.search.PersianSearchQueryBuilder
import ir.chameh.app.domain.search.PersianSearchSnippetBuilder
import ir.chameh.app.domain.text.PersianTextNormalizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Room-backed offline implementation of [LibraryRepository].
 *
 * Ensures predictable ordering, non-destructive Persian text normalization, batched bulk
 * verse writes, and atomic transactional imports with automatic rollback on failure.
 */
class LibraryRepositoryImpl(
  private val database: ChamehDatabase,
  private val clock: () -> Long = { System.currentTimeMillis() },
) : LibraryRepository {

  private val bookmarkDao = database.bookmarkDao()
  private val poetDao = database.poetDao()
  private val collectionDao = database.collectionDao()
  private val poemDao = database.poemDao()
  private val verseDao = database.verseDao()
  private val verseSearchDao = database.verseSearchDao()

  override fun observePoets(): Flow<List<Poet>> =
    poetDao.observeAll().map { entities -> entities.map { it.toDomain() } }

  override fun observePoetsPage(limit: Int, offset: Int): Flow<List<Poet>> {
    require(limit > 0) { "limit must be positive" }
    require(offset >= 0) { "offset must be non-negative" }
    return poetDao.observePage(limit = limit, offset = offset).map { entities ->
      entities.map { it.toDomain() }
    }
  }

  override fun observePoetSummariesPage(limit: Int, offset: Int): Flow<List<PoetSummary>> {
    require(limit > 0) { "limit must be positive" }
    require(offset >= 0) { "offset must be non-negative" }
    return poetDao.observePageWithCounts(limit = limit, offset = offset).map { rows ->
      rows.map { row ->
        PoetSummary(
          poet = row.poet.toDomain(),
          collectionCount = row.collectionCount,
          poemCount = row.poemCount,
        )
      }
    }
  }

  override fun observePoetById(poetId: Long): Flow<Poet?> =
    poetDao.observeById(poetId).map { it?.toDomain() }

  override suspend fun getPoetById(poetId: Long): Poet? = poetDao.getById(poetId)?.toDomain()

  override suspend fun getPoetBySlug(slug: String): Poet? = poetDao.getBySlug(slug)?.toDomain()

  override fun observeCollectionsByPoet(poetId: Long): Flow<List<Collection>> =
    collectionDao.observeByPoetId(poetId).map { entities -> entities.map { it.toDomain() } }

  override fun observeCollectionSummariesByPoet(poetId: Long): Flow<List<CollectionSummary>> =
    collectionDao.observeByPoetIdWithPoemCount(poetId).map { rows ->
      rows.map { row ->
        CollectionSummary(
          collection = row.collection.toDomain(),
          poemCount = row.poemCount,
        )
      }
    }

  override fun observeCollectionById(collectionId: Long): Flow<Collection?> =
    collectionDao.observeById(collectionId).map { it?.toDomain() }

  override suspend fun getCollectionById(collectionId: Long): Collection? =
    collectionDao.getById(collectionId)?.toDomain()

  override fun observePoemsByCollection(collectionId: Long): Flow<List<Poem>> =
    poemDao.observeByCollectionId(collectionId).map { entities -> entities.map { it.toDomain() } }

  override fun observePoemsPageByCollection(
    collectionId: Long,
    limit: Int,
    offset: Int,
  ): Flow<List<Poem>> {
    require(limit > 0) { "limit must be positive" }
    require(offset >= 0) { "offset must be non-negative" }
    return poemDao
      .observePageByCollectionId(collectionId = collectionId, limit = limit, offset = offset)
      .map { entities -> entities.map { it.toDomain() } }
  }

  override fun observePoemCountByCollection(collectionId: Long): Flow<Int> =
    poemDao.observeCountByCollectionId(collectionId)

  override fun observePoemById(poemId: Long): Flow<Poem?> =
    poemDao.observeById(poemId).map { it?.toDomain() }

  override suspend fun getPoemById(poemId: Long): Poem? = poemDao.getById(poemId)?.toDomain()

  override fun observeIsBookmarked(poemId: Long): Flow<Boolean> =
    bookmarkDao.observeIsBookmarked(poemId)

  override fun observeBookmarkedPoems(): Flow<List<Poem>> =
    bookmarkDao.observeBookmarkedPoems().map { entities -> entities.map { it.toDomain() } }

  override fun observeBookmarkedPoemSummaries(): Flow<List<BookmarkSummary>> =
    bookmarkDao.observeBookmarkedPoemRows().map { rows ->
      rows.map { row ->
        BookmarkSummary(
          poem = row.poem.toDomain(),
          collectionTitle = row.collectionTitle,
          poetName = row.poetName,
        )
      }
    }

  override suspend fun addBookmark(poemId: Long) {
    require(poemDao.getById(poemId) != null) { "Cannot bookmark a missing poem" }
    bookmarkDao.insert(BookmarkEntity(poemId = poemId, createdAt = clock()))
  }

  override suspend fun removeBookmark(poemId: Long) {
    bookmarkDao.deleteByPoemId(poemId)
  }

  override fun observeVersesByPoem(poemId: Long): Flow<List<Verse>> =
    verseDao.observeByPoemId(poemId).map { entities -> entities.map { it.toDomain() } }

  override suspend fun getVersesByPoem(poemId: Long): List<Verse> =
    verseDao.getByPoemId(poemId).map { it.toDomain() }


  override fun observeSearch(request: SearchRequest): Flow<SearchPage> {
    require(request.limit in 1..SearchRequest.MAX_PAGE_SIZE) {
      "limit must be between 1 and ${SearchRequest.MAX_PAGE_SIZE}"
    }
    require(request.offset >= 0) { "offset must be non-negative" }
    require(request.poetId == null || request.poetId > 0) { "poetId must be positive" }
    require(request.collectionId == null || request.collectionId > 0) { "collectionId must be positive" }

    val ftsExpression = PersianSearchQueryBuilder.build(request.query)
      ?: return kotlinx.coroutines.flow.flowOf(SearchPage(emptyList(), false, null))
    val phrase = PersianSearchQueryBuilder.normalizedPhrase(request.query)
    val query = SimpleSQLiteQuery(
      """
      SELECT
        v.id AS verse_id,
        p.id AS poem_id,
        c.id AS collection_id,
        poet.id AS poet_id,
        v.position AS verse_position,
        v.text AS verse_text,
        p.title AS poem_title,
        c.title AS collection_title,
        poet.name AS poet_name,
        CASE
          WHEN v.normalized_text = ? THEN 0
          WHEN p.normalized_title = ? THEN 1
          WHEN substr(v.normalized_text, 1, length(?)) = ? THEN 2
          WHEN instr(v.normalized_text, ?) > 0 THEN 3
          WHEN instr(p.normalized_title, ?) > 0 THEN 4
          ELSE 5
        END AS rank
      FROM verse_search
      INNER JOIN verses v ON v.id = verse_search.rowid
      INNER JOIN poems p ON p.id = v.poem_id
      INNER JOIN collections c ON c.id = p.collection_id
      INNER JOIN poets poet ON poet.id = c.poet_id
      WHERE verse_search MATCH ?
        AND (? IS NULL OR poet.id = ?)
        AND (? IS NULL OR c.id = ?)
      ORDER BY
        rank ASC,
        poet.sort_order ASC, poet.id ASC,
        c.sort_order ASC, c.id ASC,
        p.sort_order ASC, p.id ASC,
        v.position ASC, v.id ASC
      LIMIT ? OFFSET ?
      """.trimIndent(),
      arrayOf<Any?>(
        phrase, phrase, phrase, phrase, phrase, phrase,
        ftsExpression,
        request.poetId, request.poetId,
        request.collectionId, request.collectionId,
        request.limit + 1, request.offset,
      ),
    )
    return verseSearchDao.observeSearch(query).map { rows ->
      val hasMore = rows.size > request.limit
      val pageRows = if (hasMore) rows.take(request.limit) else rows
      val results = pageRows.map { row ->
        val snippet = PersianSearchSnippetBuilder.build(row.verseText, request.query)
        SearchResult(
          verseId = row.verseId,
          poemId = row.poemId,
          collectionId = row.collectionId,
          poetId = row.poetId,
          versePosition = row.versePosition,
          verseText = row.verseText,
          poemTitle = row.poemTitle,
          collectionTitle = row.collectionTitle,
          poetName = row.poetName,
          snippet = snippet.text,
          highlightStart = snippet.highlightStart,
          highlightEnd = snippet.highlightEnd,
          rank = row.rank,
        )
      }
      SearchPage(
        results = results,
        hasMore = hasMore,
        nextOffset = if (hasMore) request.offset + results.size else null,
      )
    }
  }

  override fun observePoetCount(): Flow<Int> = poetDao.observeCount()

  override fun observeCollectionCount(): Flow<Int> = collectionDao.observeCount()

  override fun observePoemCount(): Flow<Int> = poemDao.observeCount()

  override fun observeVerseCount(): Flow<Int> = verseDao.observeCount()

  override fun observeLibraryStats(): Flow<LibraryStats> =
    combine(
      poetDao.observeCount(),
      collectionDao.observeCount(),
      poemDao.observeCount(),
      verseDao.observeCount(),
    ) { poets, collections, poems, verses ->
      LibraryStats(
        poetCount = poets,
        collectionCount = collections,
        poemCount = poems,
        verseCount = verses,
      )
    }

  override suspend fun insertPoet(poet: Poet): Long {
    require(poet.slug.isNotBlank()) { "Poet slug must not be blank" }
    require(poet.name.isNotBlank()) { "Poet name must not be blank" }
    return poetDao.insert(poet.toEntity(nowMillis = clock()))
  }

  override suspend fun insertCollection(collection: Collection): Long {
    require(collection.slug.isNotBlank()) { "Collection slug must not be blank" }
    require(collection.title.isNotBlank()) { "Collection title must not be blank" }
    return collectionDao.insert(collection.toEntity(nowMillis = clock()))
  }

  override suspend fun insertPoem(poem: Poem): Long {
    require(poem.slug.isNotBlank()) { "Poem slug must not be blank" }
    require(poem.title.isNotBlank()) { "Poem title must not be blank" }
    return poemDao.insert(poem.toEntity(nowMillis = clock()))
  }

  override suspend fun insertVerses(verses: List<Verse>): List<Long> {
    if (verses.isEmpty()) return emptyList()
    verses.forEach { require(it.position >= 0) { "Verse position must be non-negative" } }
    val now = clock()
    return database.withTransaction {
      val insertedIds = ArrayList<Long>(verses.size)
      verses.chunked(VERSE_BATCH_SIZE).forEach { chunk ->
        insertedIds += verseDao.insertAll(chunk.map { it.toEntity(nowMillis = now) })
      }
      insertedIds
    }
  }

  override suspend fun deletePoet(poetId: Long): Boolean = poetDao.deleteById(poetId) > 0

  override suspend fun deleteCollection(collectionId: Long): Boolean =
    collectionDao.deleteById(collectionId) > 0

  override suspend fun deletePoem(poemId: Long): Boolean = poemDao.deleteById(poemId) > 0

  override suspend fun importPoetBundle(
    bundle: PoetImportBundle,
    onProgress: ((ImportProgress) -> Unit)?,
  ): ImportResult {
    val poetSlug = bundle.slug.trim()
    require(poetSlug.isNotEmpty()) { "Poet slug must not be blank" }
    require(bundle.name.isNotBlank()) { "Poet name must not be blank" }

    val poetSourceType = bundle.sourceType.nullIfBlank()
    val poetSourceId = bundle.sourceId.nullIfBlank()
    val totalCollections = bundle.collections.size
    val totalPoems = bundle.collections.sumOf { it.poems.size }
    val now = clock()

    return database.withTransaction {
      val existingPoetBySource =
        if (poetSourceType != null && poetSourceId != null) {
          poetDao.getBySource(sourceType = poetSourceType, sourceId = poetSourceId)
        } else {
          null
        }

      val existingPoetBySlug = poetDao.getBySlug(poetSlug)

      val existingPoet =
        when {
          existingPoetBySource != null -> existingPoetBySource
          existingPoetBySlug != null &&
            (existingPoetBySlug.sourceType == null || existingPoetBySlug.sourceType == poetSourceType) ->
            existingPoetBySlug
          else -> null
        }

      val resolvedPoetSlug =
        if (existingPoet == null && existingPoetBySlug != null) {
          var candidate = poetSlug
          var suffix = 2
          while (poetDao.getBySlug(candidate) != null) {
            candidate = "$poetSlug-$suffix"
            suffix++
          }
          candidate
        } else {
          poetSlug
        }

      val poetId =
        if (existingPoet != null) {
          poetDao.update(
            existingPoet.copy(
              name = bundle.name,
              normalizedName = PersianTextNormalizer.normalizePoetName(bundle.name),
              slug = resolvedPoetSlug,
              sourceType = poetSourceType,
              sourceId = poetSourceId,
              description = bundle.description,
              birthYear = bundle.birthYear,
              deathYear = bundle.deathYear,
              imageUrl = bundle.imageUrl,
              sortOrder = bundle.sortOrder,
              updatedAt = now,
            ),
          )
          existingPoet.id
        } else {
          poetDao.insert(
            PoetEntity(
              name = bundle.name,
              normalizedName = PersianTextNormalizer.normalizePoetName(bundle.name),
              slug = resolvedPoetSlug,
              sourceType = poetSourceType,
              sourceId = poetSourceId,
              description = bundle.description,
              birthYear = bundle.birthYear,
              deathYear = bundle.deathYear,
              imageUrl = bundle.imageUrl,
              sortOrder = bundle.sortOrder,
              createdAt = now,
              updatedAt = now,
            ),
          )
        }

      var processedCollections = 0
      var processedPoems = 0
      var totalVersesImported = 0

      for (collectionBundle in bundle.collections) {
        val collectionSlug = collectionBundle.slug.trim()
        require(collectionSlug.isNotEmpty()) { "Collection slug must not be blank" }
        require(collectionBundle.title.isNotBlank()) { "Collection title must not be blank" }

        val collectionSourceType = collectionBundle.sourceType.nullIfBlank() ?: poetSourceType
        val collectionSourceId = collectionBundle.sourceId.nullIfBlank()

        val existingCollectionBySource =
          if (collectionSourceType != null && collectionSourceId != null) {
            collectionDao.getByPoetIdAndSource(
              poetId = poetId,
              sourceType = collectionSourceType,
              sourceId = collectionSourceId,
            )
          } else {
            null
          }

        val existingCollectionBySlug =
          collectionDao.getByPoetIdAndSlug(poetId = poetId, slug = collectionSlug)

        val existingCollection =
          when {
            existingCollectionBySource != null -> existingCollectionBySource
            existingCollectionBySlug != null &&
              (existingCollectionBySlug.sourceType == null ||
                existingCollectionBySlug.sourceType == collectionSourceType) ->
              existingCollectionBySlug
            else -> null
          }

        val resolvedCollectionSlug =
          if (existingCollection == null && existingCollectionBySlug != null) {
            var candidate = collectionSlug
            var suffix = 2
            while (collectionDao.getByPoetIdAndSlug(poetId = poetId, slug = candidate) != null) {
              candidate = "$collectionSlug-$suffix"
              suffix++
            }
            candidate
          } else {
            collectionSlug
          }

        val collectionId =
          if (existingCollection != null) {
            collectionDao.update(
              existingCollection.copy(
                title = collectionBundle.title,
                normalizedTitle = PersianTextNormalizer.normalizeTitle(collectionBundle.title),
                description = collectionBundle.description,
                sortOrder = collectionBundle.sortOrder,
                slug = resolvedCollectionSlug,
                sourceType = collectionSourceType,
                sourceId = collectionSourceId,
                updatedAt = now,
              ),
            )
            existingCollection.id
          } else {
            collectionDao.insert(
              CollectionEntity(
                poetId = poetId,
                title = collectionBundle.title,
                normalizedTitle = PersianTextNormalizer.normalizeTitle(collectionBundle.title),
                description = collectionBundle.description,
                sortOrder = collectionBundle.sortOrder,
                slug = resolvedCollectionSlug,
                sourceType = collectionSourceType,
                sourceId = collectionSourceId,
                createdAt = now,
                updatedAt = now,
              ),
            )
          }

        for (poemBundle in collectionBundle.poems) {
          val poemSlug = poemBundle.slug.trim()
          require(poemSlug.isNotEmpty()) { "Poem slug must not be blank" }
          require(poemBundle.title.isNotBlank()) { "Poem title must not be blank" }

          val poemSourceType = poemBundle.sourceType.nullIfBlank() ?: collectionSourceType
          val poemSourceId = poemBundle.sourceId.nullIfBlank()

          val existingPoemBySource =
            if (poemSourceType != null && poemSourceId != null) {
              poemDao.getByCollectionIdAndSource(
                collectionId = collectionId,
                sourceType = poemSourceType,
                sourceId = poemSourceId,
              )
            } else {
              null
            }

          val existingPoemBySlug =
            poemDao.getByCollectionIdAndSlug(collectionId = collectionId, slug = poemSlug)

          val existingPoem =
            when {
              existingPoemBySource != null -> existingPoemBySource
              existingPoemBySlug != null &&
                (existingPoemBySlug.sourceType == null ||
                  existingPoemBySlug.sourceType == poemSourceType) ->
                existingPoemBySlug
              else -> null
            }

          val resolvedPoemSlug =
            if (existingPoem == null && existingPoemBySlug != null) {
              var candidate = poemSlug
              var suffix = 2
              while (poemDao.getByCollectionIdAndSlug(collectionId = collectionId, slug = candidate) != null) {
                candidate = "$poemSlug-$suffix"
                suffix++
              }
              candidate
            } else {
              poemSlug
            }

          val poemId =
            if (existingPoem != null) {
              poemDao.update(
                existingPoem.copy(
                  title = poemBundle.title,
                  normalizedTitle = PersianTextNormalizer.normalizeTitle(poemBundle.title),
                  poemType = poemBundle.poemType,
                  excerpt = poemBundle.excerpt,
                  sortOrder = poemBundle.sortOrder,
                  slug = resolvedPoemSlug,
                  sourceType = poemSourceType,
                  sourceId = poemSourceId,
                  updatedAt = now,
                ),
              )
              // Replace verses cleanly inside the same transaction.
              verseDao.deleteByPoemId(existingPoem.id)
              existingPoem.id
            } else {
              poemDao.insert(
                PoemEntity(
                  collectionId = collectionId,
                  title = poemBundle.title,
                  normalizedTitle = PersianTextNormalizer.normalizeTitle(poemBundle.title),
                  poemType = poemBundle.poemType,
                  excerpt = poemBundle.excerpt,
                  sortOrder = poemBundle.sortOrder,
                  slug = resolvedPoemSlug,
                  sourceType = poemSourceType,
                  sourceId = poemSourceId,
                  createdAt = now,
                  updatedAt = now,
                ),
              )
            }

          if (poemBundle.verses.isNotEmpty()) {
            poemBundle.verses.chunked(VERSE_BATCH_SIZE).forEach { verseChunk ->
              val entities =
                verseChunk.map { verse ->
                  require(verse.position >= 0) { "Verse position must be non-negative" }
                  VerseEntity(
                    poemId = poemId,
                    position = verse.position,
                    text = verse.text,
                    normalizedText = PersianTextNormalizer.normalizeVerseText(verse.text),
                    firstHemistich = verse.firstHemistich,
                    secondHemistich = verse.secondHemistich,
                    createdAt = now,
                  )
                }
              verseDao.insertAll(entities)
              totalVersesImported += entities.size
            }
          }

          processedPoems++
          onProgress?.invoke(
            ImportProgress(
              processedCollections = processedCollections,
              totalCollections = totalCollections,
              processedPoems = processedPoems,
              totalPoems = totalPoems,
            ),
          )
        }

        processedCollections++
        onProgress?.invoke(
          ImportProgress(
            processedCollections = processedCollections,
            totalCollections = totalCollections,
            processedPoems = processedPoems,
            totalPoems = totalPoems,
          ),
        )
      }

      ImportResult(
        poetId = poetId,
        collectionsImported = processedCollections,
        poemsImported = processedPoems,
        versesImported = totalVersesImported,
      )
    }
  }

  companion object {
    const val VERSE_BATCH_SIZE = 500
  }
}
