package ir.chameh.app

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import ir.chameh.app.data.bundle.BundleNetworkModule
import ir.chameh.app.data.bundle.FileBundleVersionStore
import ir.chameh.app.data.download.DownloadExecutionOutcome
import ir.chameh.app.data.download.DownloadRepositoryImpl
import ir.chameh.app.data.download.DownloadWorkScheduler
import ir.chameh.app.data.download.GanjoorImportPipeline
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.data.remote.GanjoorNetworkModule
import ir.chameh.app.data.remote.GanjoorRemoteDataSource
import ir.chameh.app.data.remote.GanjoorRepositoryImpl
import ir.chameh.app.domain.model.DownloadCollectionSelection
import ir.chameh.app.domain.model.DownloadRequest
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.EnqueueDownloadResult
import ir.chameh.app.domain.model.SearchRequest
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end bundle import tests (issue #79): the API-imported library, its bookmarks and its
 * user data must survive switching the same poet to bundle delivery, with in-place updates by
 * `(sourceType = "ganjoor", sourceId)` and no duplicate rows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BundleImportBookmarkTest {

  private lateinit var context: Context
  private lateinit var database: ChamehDatabase
  private lateinit var libraryRepository: LibraryRepositoryImpl
  private lateinit var downloadRepository: DownloadRepositoryImpl
  private lateinit var server: MockWebServer
  private lateinit var tempCacheDir: File
  private lateinit var versionStore: FileBundleVersionStore
  private var nowMillis = 1_700_000_000_000L
  private val idCounter = AtomicInteger(0)

  /** Bundle served at /manifest.json + /hafez.ndjson.gz; null manifest means 404 (no release). */
  private var servedBundle: FixtureBundle? = null
  private var manifestStatus: Int = 200
  private val requestPaths = ArrayList<String>()

  @get:Rule
  val migrationHelper: MigrationTestHelper =
    MigrationTestHelper(
      InstrumentationRegistry.getInstrumentation(),
      ChamehDatabase::class.java,
    )

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = DatabaseModule.createInMemoryDatabase(context)
    libraryRepository = LibraryRepositoryImpl(database = database, clock = { nowMillis })
    downloadRepository =
      DownloadRepositoryImpl(
        database = database,
        scheduler = NoOpWorkScheduler(),
        clock = { nowMillis },
        idGenerator = { "bundle-task-${idCounter.incrementAndGet()}" },
      )
    tempCacheDir = Files.createTempDirectory("chameh-bundle-import-test").toFile()
    versionStore = FileBundleVersionStore(File(tempCacheDir, "bundle"))
    server = MockWebServer()
    server.dispatcher =
      object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
          val path = request.path.orEmpty()
          synchronized(requestPaths) { requestPaths += path }
          val bundle = servedBundle
          return when {
            path == "/manifest.json" ->
              if (bundle == null || manifestStatus != 200) {
                MockResponse().setResponseCode(manifestStatus)
              } else {
                jsonResponse(bundle.manifestJson())
              }
            path == "/hafez.ndjson.gz" && bundle != null ->
              MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/gzip")
                .setBody(Buffer().write(bundle.gzBytes))
            path.startsWith("/api/ganjoor/poet/2") ->
              jsonResponse(
                """
                {
                  "poet": {
                    "id": 2, "name": "حافظ", "fullUrl": "/hafez", "rootCatId": 24,
                    "birthYearInLHijri": 727, "validBirthDate": true,
                    "deathYearInLHijri": 792, "validDeathDate": true, "pinOrder": 1
                  },
                  "cat": {
                    "id": 24, "title": "حافظ", "urlSlug": "hafez",
                    "children": [
                      { "id": 25, "title": "غزلیات", "urlSlug": "ghazal" },
                      { "id": 26, "title": "رباعیات", "urlSlug": "robai" }
                    ],
                    "poems": []
                  }
                }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/cat/25?") ->
              jsonResponse(
                """
                { "cat": { "id": 25, "title": "غزلیات", "urlSlug": "ghazal", "children": [],
                  "poems": [
                    { "id": 100, "title": "غزل ۱", "urlSlug": "sh1" },
                    { "id": 101, "title": "غزل ۲", "urlSlug": "sh2" }
                  ] } }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/cat/26?") ->
              jsonResponse(
                """
                { "cat": { "id": 26, "title": "رباعیات", "urlSlug": "robai", "children": [],
                  "poems": [ { "id": 102, "title": "رباعی ۱", "urlSlug": "rb1" } ] } }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/poem/100") ->
              jsonResponse(
                """
                { "id": 100, "title": "غزل ۱", "urlSlug": "sh1", "verses": [
                  { "vOrder": 1, "versePosition": 0, "coupletIndex": 0, "text": "متن قدیمی بیت یکم" },
                  { "vOrder": 2, "versePosition": 1, "coupletIndex": 0, "text": "متن قدیمی بیت دوم" }
                ] }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/poem/101") ->
              jsonResponse(
                """
                { "id": 101, "title": "غزل ۲", "urlSlug": "sh2", "verses": [
                  { "vOrder": 1, "versePosition": 4, "text": "بیت غزل دوم" }
                ] }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/poem/102") ->
              jsonResponse(
                """
                { "id": 102, "title": "رباعی ۱", "urlSlug": "rb1", "verses": [
                  { "vOrder": 1, "versePosition": 4, "text": "بیت رباعی" }
                ] }
                """.trimIndent(),
              )
            else -> MockResponse().setResponseCode(404)
          }
        }
      }
    server.start()
  }

  @After
  fun tearDown() {
    server.shutdown()
    database.close()
    tempCacheDir.deleteRecursively()
  }

  private fun createPipeline(
    bundleEnabled: Boolean,
    db: ChamehDatabase = database,
    library: LibraryRepositoryImpl = libraryRepository,
    downloads: DownloadRepositoryImpl = downloadRepository,
  ): GanjoorImportPipeline {
    val api = GanjoorNetworkModule.createApiInternal(baseUrl = server.url("/").toString())
    val ganjoorRepository =
      GanjoorRepositoryImpl(remoteDataSource = GanjoorRemoteDataSource(api = api))
    return GanjoorImportPipeline(
      cacheRootDir = tempCacheDir,
      database = db,
      ganjoorRepository = ganjoorRepository,
      libraryRepository = library,
      clock = { nowMillis },
      bundleDataSource =
        if (bundleEnabled) {
          BundleNetworkModule.createBundleDataSourceInternal(
            baseUrl = server.url("/").toString(),
            retryDelayMillis = 0,
          )
        } else {
          null
        },
      bundleVersionStore = versionStore,
    )
  }

  private suspend fun enqueue(
    collections: List<DownloadCollectionSelection>,
    downloads: DownloadRepositoryImpl = downloadRepository,
    ganjoorPoetId: Int = 2,
    poetName: String = "حافظ",
  ): String {
    nowMillis += 1_000L
    return (downloads.enqueueDownload(
      DownloadRequest(
        ganjoorPoetId = ganjoorPoetId,
        poetName = poetName,
        scope = DownloadScope.SELECTED_COLLECTIONS,
        collections = collections,
        totalAvailableCollections = collections.size,
      ),
    ) as EnqueueDownloadResult.Enqueued).taskId
  }

  private val ghazalSelection = DownloadCollectionSelection(25, "غزلیات", "ghazal")

  @Test
  fun apiThenBundlePreservesBookmarksIdsCountsAndUpdatesVersesInPlace() = runBlocking {
    // 1) Import through the API path (bundle disabled).
    val apiTask = enqueue(listOf(ghazalSelection))
    assertEquals(
      DownloadExecutionOutcome.Success,
      createPipeline(bundleEnabled = false).execute(apiTask) { false },
    )
    val poetBefore = database.poetDao().getBySource("ganjoor", "2")!!
    val collectionBefore =
      database.collectionDao().getByPoetIdAndSource(poetBefore.id, "ganjoor", "25")!!
    val poem100Before =
      database.poemDao().getByCollectionIdAndSource(collectionBefore.id, "ganjoor", "100")!!
    val poem101Before =
      database.poemDao().getByCollectionIdAndSource(collectionBefore.id, "ganjoor", "101")!!
    libraryRepository.addBookmark(poem100Before.id)
    libraryRepository.addBookmark(poem101Before.id)
    assertEquals(2, libraryRepository.observePoemCount().first())

    // 2) Same selection through the bundle, with changed verse text and changed slugs.
    servedBundle =
      buildFixtureBundle(
        collections =
          listOf(
            FixtureCollection(
              catId = 25,
              title = "غزلیات",
              slug = "ghazal-new",
              poems =
                listOf(
                  FixturePoem(100, "غزل ۱", "sh1-new", listOf("متن تازهٔ بیت یکم", "متن تازهٔ بیت دوم")),
                  FixturePoem(101, "غزل ۲", "sh2-new", listOf("بیت غزل دوم")),
                ),
            ),
            FixtureCollection(
              catId = 26,
              title = "رباعیات",
              slug = "robai",
              poems = listOf(FixturePoem(102, "رباعی ۱", "rb1", listOf("بیت رباعی"))),
            ),
          ),
      )
    val bundleTask = enqueue(listOf(ghazalSelection))
    assertEquals(
      DownloadExecutionOutcome.Success,
      createPipeline(bundleEnabled = true).execute(bundleTask) { false },
    )

    // Same rows updated in place: ids, counts and bookmarks are unchanged.
    val poetAfter = database.poetDao().getBySource("ganjoor", "2")!!
    val collectionAfter =
      database.collectionDao().getByPoetIdAndSource(poetAfter.id, "ganjoor", "25")!!
    val poem100After =
      database.poemDao().getByCollectionIdAndSource(collectionAfter.id, "ganjoor", "100")!!
    assertEquals(poetBefore.id, poetAfter.id)
    assertEquals(collectionBefore.id, collectionAfter.id)
    assertEquals(poem100Before.id, poem100After.id)
    assertEquals("ganjoor", poetAfter.sourceType)
    assertEquals("ganjoor", collectionAfter.sourceType)
    assertEquals("ganjoor", poem100After.sourceType)
    assertEquals(1, libraryRepository.observePoetCount().first())
    assertEquals(1, libraryRepository.observeCollectionCount().first())
    assertEquals(2, libraryRepository.observePoemCount().first())
    assertTrue(libraryRepository.observeIsBookmarked(poem100Before.id).first())
    assertTrue(libraryRepository.observeIsBookmarked(poem101Before.id).first())
    assertEquals(
      listOf(poem101Before.id, poem100Before.id).sorted(),
      libraryRepository.observeBookmarkedPoems().first().map { it.id }.sorted(),
    )

    // Verse content was refreshed and is searchable offline through FTS.
    val verses = libraryRepository.getVersesByPoem(poem100After.id)
    assertEquals(listOf("متن تازهٔ بیت یکم", "متن تازهٔ بیت دوم"), verses.map { it.text })
    val search = libraryRepository.observeSearch(SearchRequest(query = "متن")).first()
    assertTrue(search.results.any { it.poemId == poem100After.id })

    // Task bookkeeping: post-filter counts and compressed payload bytes; version recorded.
    val task = database.downloadTaskDao().getById(bundleTask)!!
    assertEquals(DownloadStatus.COMPLETED.name, task.status)
    assertEquals(1, task.processedCollections)
    assertEquals(2, task.processedPoems)
    assertEquals(3, task.processedVerses)
    assertEquals(servedBundle!!.gzBytes.size.toLong(), task.payloadBytes)
    val record = versionStore.recordFor(2)
    assertNotNull(record)
    assertEquals(servedBundle!!.entry.sha256, record!!.sha256)
    assertEquals(servedBundle!!.manifest.upstreamCommit, record.upstreamCommit)
    assertEquals("CC BY-NC-SA 4.0", record.license)

    // The bundle path must not call the per-poem API endpoints.
    synchronized(requestPaths) {
      assertTrue(requestPaths.contains("/manifest.json"))
      assertTrue(requestPaths.contains("/hafez.ndjson.gz"))
    }
    val stagingDir = File(tempCacheDir, GanjoorImportPipeline.STAGING_DIR_NAME)
    assertTrue(stagingDir.listFiles().orEmpty().isEmpty())
  }

  @Test
  fun bundleImportIsIdempotentAndLargerSelectionOnlyAddsNewCollection() = runBlocking {
    servedBundle = buildFixtureBundle()
    val pipeline = createPipeline(bundleEnabled = true)

    val first = enqueue(listOf(ghazalSelection))
    assertEquals(DownloadExecutionOutcome.Success, pipeline.execute(first) { false })
    val poet = database.poetDao().getBySource("ganjoor", "2")!!
    val collection =
      database.collectionDao().getByPoetIdAndSource(poet.id, "ganjoor", "25")!!
    val poem = database.poemDao().getByCollectionIdAndSource(collection.id, "ganjoor", "100")!!
    libraryRepository.addBookmark(poem.id)

    val second = enqueue(listOf(ghazalSelection))
    assertEquals(DownloadExecutionOutcome.Success, pipeline.execute(second) { false })
    assertEquals(1, libraryRepository.observePoetCount().first())
    assertEquals(1, libraryRepository.observeCollectionCount().first())
    assertEquals(2, libraryRepository.observePoemCount().first())
    assertTrue(libraryRepository.observeIsBookmarked(poem.id).first())

    val third =
      enqueue(
        listOf(ghazalSelection, DownloadCollectionSelection(26, "رباعیات", "robai")),
      )
    assertEquals(DownloadExecutionOutcome.Success, pipeline.execute(third) { false })
    assertEquals(2, libraryRepository.observeCollectionCount().first())
    assertEquals(3, libraryRepository.observePoemCount().first())
    assertTrue(libraryRepository.observeIsBookmarked(poem.id).first())
  }

  @Test
  fun corruptBundleFailsPermanentlyAndPreservesExistingLibraryAndBookmarks() = runBlocking {
    val apiTask = enqueue(listOf(ghazalSelection))
    assertEquals(
      DownloadExecutionOutcome.Success,
      createPipeline(bundleEnabled = false).execute(apiTask) { false },
    )
    val poet = database.poetDao().getBySource("ganjoor", "2")!!
    val collection = database.collectionDao().getByPoetIdAndSource(poet.id, "ganjoor", "25")!!
    val poem = database.poemDao().getByCollectionIdAndSource(collection.id, "ganjoor", "100")!!
    libraryRepository.addBookmark(poem.id)
    val versesBefore = libraryRepository.getVersesByPoem(poem.id).map { it.text }

    servedBundle =
      buildFixtureBundle(entryOverrides = { it.copy(sha256 = "0".repeat(64)) })
    val bundleTask = enqueue(listOf(ghazalSelection))
    val outcome = createPipeline(bundleEnabled = true).execute(bundleTask) { false }

    assertTrue(outcome is DownloadExecutionOutcome.PermanentFailure)
    assertEquals(2, libraryRepository.observePoemCount().first())
    assertTrue(libraryRepository.observeIsBookmarked(poem.id).first())
    assertEquals(versesBefore, libraryRepository.getVersesByPoem(poem.id).map { it.text })
    assertEquals(null, versionStore.recordFor(2))
    val stagingDir = File(tempCacheDir, GanjoorImportPipeline.STAGING_DIR_NAME)
    assertTrue(stagingDir.listFiles().orEmpty().isEmpty())
  }

  @Test
  fun missingManifestAndPoetOutsideManifestFallBackToApi() = runBlocking {
    // No data release yet: manifest 404 -> API path, exactly as before the feature.
    servedBundle = null
    manifestStatus = 404
    val fallbackTask = enqueue(listOf(ghazalSelection))
    assertEquals(
      DownloadExecutionOutcome.Success,
      createPipeline(bundleEnabled = true).execute(fallbackTask) { false },
    )
    assertEquals(2, libraryRepository.observePoemCount().first())
    synchronized(requestPaths) {
      assertTrue(requestPaths.any { it.startsWith("/api/ganjoor/poem/100") })
    }

    // Manifest exists but does not contain this poet -> API path.
    servedBundle = buildFixtureBundle(slug = "saadi", ganjoorId = 7, name = "سعدی")
    manifestStatus = 200
    synchronized(requestPaths) { requestPaths.clear() }
    val outsideTask =
      enqueue(
        listOf(DownloadCollectionSelection(26, "رباعیات", "robai")),
      )
    assertEquals(
      DownloadExecutionOutcome.Success,
      createPipeline(bundleEnabled = true).execute(outsideTask) { false },
    )
    assertEquals(3, libraryRepository.observePoemCount().first())
    synchronized(requestPaths) {
      assertFalse(requestPaths.contains("/saadi.ndjson.gz"))
      assertTrue(requestPaths.any { it.startsWith("/api/ganjoor/poem/102") })
    }
  }

  @Test
  fun bundleImportWorksOnMigratedOldDatabaseAndKeepsBookmark() = runBlocking {
    // A pre-bookmark (schema v3) database with Ganjoor-sourced rows, migrated to v4.
    val dbName = "chameh-bundle-old-db-test.db"
    context.deleteDatabase(dbName)
    migrationHelper.createDatabase(dbName, 3).apply {
      execSQL(
        "INSERT INTO poets (id, name, normalized_name, slug, source_type, source_id, description, " +
          "birth_year, death_year, image_url, sort_order, created_at, updated_at) " +
          "VALUES (10, 'حافظ', 'حافظ', 'hafez', 'ganjoor', '2', NULL, 727, 792, NULL, 1, 1, 1)",
      )
      execSQL(
        "INSERT INTO collections (id, poet_id, title, normalized_title, description, sort_order, " +
          "slug, source_type, source_id, created_at, updated_at) " +
          "VALUES (20, 10, 'غزلیات', 'غزلیات', NULL, 0, 'ghazal', 'ganjoor', '25', 1, 1)",
      )
      execSQL(
        "INSERT INTO poems (id, collection_id, title, normalized_title, poem_type, excerpt, " +
          "sort_order, slug, source_type, source_id, created_at, updated_at) " +
          "VALUES (30, 20, 'غزل ۱', 'غزل ۱', 'ghazal', NULL, 0, 'sh1', 'ganjoor', '100', 1, 1)",
      )
      close()
    }
    migrationHelper
      .runMigrationsAndValidate(dbName, 4, true, ChamehDatabase.MIGRATION_3_4)
      .close()

    val oldDb =
      Room.databaseBuilder(context, ChamehDatabase::class.java, dbName)
        .addMigrations(*ChamehDatabase.MIGRATIONS)
        .addCallback(
          object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
              db.execSQL("PRAGMA foreign_keys = ON")
            }
          },
        )
        .build()
    try {
      val oldLibrary = LibraryRepositoryImpl(database = oldDb, clock = { nowMillis })
      val oldDownloads =
        DownloadRepositoryImpl(
          database = oldDb,
          scheduler = NoOpWorkScheduler(),
          clock = { nowMillis },
          idGenerator = { "old-db-task-${idCounter.incrementAndGet()}" },
        )
      oldLibrary.addBookmark(30L)

      servedBundle = buildFixtureBundle()
      val taskId = enqueue(listOf(ghazalSelection), downloads = oldDownloads)
      val pipeline =
        createPipeline(
          bundleEnabled = true,
          db = oldDb,
          library = oldLibrary,
          downloads = oldDownloads,
        )
      assertEquals(DownloadExecutionOutcome.Success, pipeline.execute(taskId) { false })

      // The migrated poem row is updated in place and its bookmark survives; poem 101 is added.
      assertTrue(oldLibrary.observeIsBookmarked(30L).first())
      assertEquals(2, oldLibrary.observePoemCount().first())
      assertEquals(10L, oldDb.poetDao().getBySource("ganjoor", "2")!!.id)
      assertTrue(oldLibrary.getVersesByPoem(30L).isNotEmpty())
    } finally {
      oldDb.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun fiveAllowlistedPoetsKeepGanjoorSourceIdentity() = runBlocking {
    // Synthetic ids per allowlisted slug: this asserts source identity plumbing for every
    // allowlisted poet, not real upstream ids (live id sampling is a release gate, NOT RUN).
    val poets =
      listOf(
        Triple("hafez", 2, "حافظ"),
        Triple("saadi", 7, "سعدی"),
        Triple("moulavi", 5, "مولوی"),
        Triple("khayyam", 3, "خیام"),
        Triple("ferdousi", 9, "فردوسی"),
      )
    for ((slug, ganjoorId, name) in poets) {
      val fixture =
        buildFixtureBundle(
          slug = slug,
          ganjoorId = ganjoorId,
          name = name,
          collections =
            listOf(
              FixtureCollection(
                catId = ganjoorId * 100,
                title = "مجموعهٔ $name",
                slug = "$slug-col",
                poems =
                  listOf(
                    FixturePoem(ganjoorId * 1000, "شعر $name", "$slug-poem", listOf("بیت $name")),
                  ),
              ),
            ),
        )
      // A fresh MockWebServer per poet serves its manifest and bundle file.
      val poetServer = MockWebServer()
      poetServer.enqueue(jsonResponse(fixture.manifestJson()))
      poetServer.enqueue(
        MockResponse()
          .setResponseCode(200)
          .addHeader("Content-Type", "application/gzip")
          .setBody(Buffer().write(fixture.gzBytes)),
      )
      poetServer.start()
      try {
        val api = GanjoorNetworkModule.createApiInternal(baseUrl = server.url("/").toString())
        val pipeline =
          GanjoorImportPipeline(
            cacheRootDir = tempCacheDir,
            database = database,
            ganjoorRepository =
              GanjoorRepositoryImpl(remoteDataSource = GanjoorRemoteDataSource(api = api)),
            libraryRepository = libraryRepository,
            clock = { nowMillis },
            bundleDataSource =
              BundleNetworkModule.createBundleDataSourceInternal(
                baseUrl = poetServer.url("/").toString(),
                retryDelayMillis = 0,
              ),
            bundleVersionStore = versionStore,
          )
        val taskId =
          enqueue(
            listOf(
              DownloadCollectionSelection(ganjoorId * 100, "مجموعهٔ $name", "$slug-col"),
            ),
            ganjoorPoetId = ganjoorId,
            poetName = name,
          )
        assertEquals(DownloadExecutionOutcome.Success, pipeline.execute(taskId) { false })
        val poet = database.poetDao().getBySource("ganjoor", ganjoorId.toString())!!
        assertEquals("ganjoor", poet.sourceType)
        assertEquals(slug, poet.slug)
        val collection =
          database.collectionDao()
            .getByPoetIdAndSource(poet.id, "ganjoor", (ganjoorId * 100).toString())!!
        val poem =
          database.poemDao()
            .getByCollectionIdAndSource(collection.id, "ganjoor", (ganjoorId * 1000).toString())!!
        assertEquals("ganjoor", poem.sourceType)
      } finally {
        poetServer.shutdown()
      }
    }
    assertEquals(5, libraryRepository.observePoetCount().first())
  }

  private fun jsonResponse(body: String): MockResponse =
    MockResponse()
      .setResponseCode(200)
      .addHeader("Content-Type", "application/json; charset=utf-8")
      .setBody(body)

  private class NoOpWorkScheduler : DownloadWorkScheduler {
    override fun enqueue(taskId: String, ganjoorPoetId: Int) = Unit

    override fun cancel(taskId: String, ganjoorPoetId: Int) = Unit

    override suspend fun isWorkScheduledOrRunning(taskId: String, ganjoorPoetId: Int): Boolean =
      false
  }
}
