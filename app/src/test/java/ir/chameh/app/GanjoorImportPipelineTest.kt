package ir.chameh.app

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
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
import ir.chameh.app.domain.model.CollectionImportBundle
import ir.chameh.app.domain.model.DownloadCollectionSelection
import ir.chameh.app.domain.model.DownloadRequest
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.EnqueueDownloadResult
import ir.chameh.app.domain.model.ImportProgress
import ir.chameh.app.domain.model.ImportResult
import ir.chameh.app.domain.model.PoemImportBundle
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.VerseImportInput
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GanjoorImportPipelineTest {

  private lateinit var context: Context
  private lateinit var database: ChamehDatabase
  private lateinit var libraryRepository: LibraryRepositoryImpl
  private lateinit var downloadRepository: DownloadRepositoryImpl
  private lateinit var server: MockWebServer
  private lateinit var tempCacheDir: File
  private var nowMillis = 1_700_000_000_000L
  private val idCounter = AtomicInteger(0)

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
        idGenerator = { "pipe-task-${idCounter.incrementAndGet()}" },
      )
    tempCacheDir = Files.createTempDirectory("chameh-pipeline-test").toFile()
    server = MockWebServer()
    server.start()
  }

  @After
  fun tearDown() {
    server.shutdown()
    database.close()
    tempCacheDir.deleteRecursively()
  }

  private fun createPipeline(
    libraryRepo: LibraryRepository = libraryRepository,
  ): GanjoorImportPipeline {
    val api =
      GanjoorNetworkModule.createApiInternal(
        baseUrl = server.url("/").toString(),
      )
    val remoteDataSource = GanjoorRemoteDataSource(api = api)
    val ganjoorRepository = GanjoorRepositoryImpl(remoteDataSource = remoteDataSource)
    return GanjoorImportPipeline(
      cacheRootDir = tempCacheDir,
      database = database,
      ganjoorRepository = ganjoorRepository,
      libraryRepository = libraryRepo,
      clock = { nowMillis },
    )
  }

  @Test
  fun executesFullStagedImportAcrossRecursiveCyclicCategoriesPreservesPersianAndStagingCleansUp() = runBlocking {
    // Seed a non-Ganjoor poet that must stay untouched (source isolation)
    val manualImport =
      libraryRepository.importPoetBundle(
        PoetImportBundle(
          name = "شاعر مستقل",
          slug = "manual-local",
          sourceType = "manual",
          sourceId = "m1",
          collections =
            listOf(
              CollectionImportBundle(
                title = "مجموعهٔ مستقل",
                slug = "m-col",
                sourceType = "manual",
                sourceId = "mc1",
                poems =
                  listOf(
                    PoemImportBundle(
                      title = "شعر مستقل",
                      slug = "mp1",
                      verses = listOf(VerseImportInput(0, "مصراع آزمایشی")),
                    ),
                  ),
              ),
            ),
        ),
      )

    server.dispatcher =
      object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
          val path = request.path.orEmpty()
          return when {
            path.startsWith("/api/ganjoor/poet/2") ->
              jsonResponse(
                """
                {
                  "poet": {
                    "id": 2,
                    "name": "حافظ",
                    "description": "خواجه شمس‌الدین محمد",
                    "fullUrl": "/hafez",
                    "rootCatId": 24,
                    "birthYearInLHijri": 727,
                    "validBirthDate": true,
                    "deathYearInLHijri": 792,
                    "validDeathDate": true,
                    "pinOrder": 1
                  },
                  "cat": {
                    "id": 24,
                    "title": "حافظ",
                    "urlSlug": "hafez",
                    "children": [
                      { "id": 25, "title": "غزلیات", "urlSlug": "ghazal" },
                      { "id": 26, "title": "اشعار آزاد و میراث", "urlSlug": "azad" }
                    ],
                    "poems": []
                  }
                }
                """.trimIndent(),
              )

            // Category 25 contains child subcategory 250 + poem 100
            path.startsWith("/api/ganjoor/cat/25?") ->
              jsonResponse(
                """
                {
                  "cat": {
                    "id": 25,
                    "title": "غزلیات",
                    "urlSlug": "ghazal",
                    "children": [
                      { "id": 250, "title": "زیربخش نخست", "urlSlug": "sub1" }
                    ],
                    "poems": [
                      { "id": 100, "title": "غزل ۱", "urlSlug": "sh1" }
                    ]
                  }
                }
                """.trimIndent(),
              )

            // Subcategory 250 intentionally loops back to 25 (cycle!) + duplicates poem 100 + adds poem 101
            path.startsWith("/api/ganjoor/cat/250?") ->
              jsonResponse(
                """
                {
                  "cat": {
                    "id": 250,
                    "title": "زیربخش نخست",
                    "urlSlug": "sub1",
                    "children": [
                      { "id": 25, "title": "غزلیات", "urlSlug": "ghazal" }
                    ],
                    "poems": [
                      { "id": 100, "title": "غزل ۱", "urlSlug": "sh1" },
                      { "id": 101, "title": "غزل ۲", "urlSlug": "sh2" }
                    ]
                  }
                }
                """.trimIndent(),
              )

            path.startsWith("/api/ganjoor/cat/26?") ->
              jsonResponse(
                """
                {
                  "cat": {
                    "id": 26,
                    "title": "اشعار آزاد و میراث",
                    "urlSlug": "azad",
                    "children": [],
                    "poems": [
                      { "id": 102, "title": "میراث نمی‌دانم", "urlSlug": "nimai-1" }
                    ]
                  }
                }
                """.trimIndent(),
              )

            path.startsWith("/api/ganjoor/poem/100") ->
              jsonResponse(
                """
                {
                  "id": 100,
                  "title": "غزل ۱",
                  "urlSlug": "sh1",
                  "verses": [
                    { "vOrder": 1, "versePosition": 0, "coupletIndex": 0, "text": "الا یا ایها الساقی" },
                    { "vOrder": 2, "versePosition": 1, "coupletIndex": 0, "text": "ادر کاسا و ناولها" }
                  ]
                }
                """.trimIndent(),
              )

            path.startsWith("/api/ganjoor/poem/101") ->
              jsonResponse(
                """
                {
                  "id": 101,
                  "title": "غزل ۲",
                  "urlSlug": "sh2",
                  "verses": [
                    { "vOrder": 1, "versePosition": 0, "coupletIndex": 0, "text": "صلاح کار کجا و من خراب کجا" },
                    { "vOrder": 2, "versePosition": 1, "coupletIndex": 0, "text": "ببین تفاوت ره کز کجاست تا به کجا" }
                  ]
                }
                """.trimIndent(),
              )

            path.startsWith("/api/ganjoor/poem/102") ->
              jsonResponse(
                """
                {
                  "id": 102,
                  "title": "شعر بی‌وزن با نیم‌فاصله",
                  "urlSlug": "nimai-1",
                  "verses": [
                    { "vOrder": 1, "versePosition": 4, "text": "می‌روم در شبِ بی‌انتهایِ می‌خانه" },
                    { "vOrder": 2, "versePosition": -1, "text": "در سکوتِ کوچه\u200Cهایِ شهر" }
                  ]
                }
                """.trimIndent(),
              )

            else -> MockResponse().setResponseCode(404)
          }
        }
      }

    // Step 1: Import ONLY collection 25 selectively first
    val task1 =
      (downloadRepository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
          totalAvailableCollections = 2,
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    val pipeline = createPipeline()
    assertEquals(DownloadExecutionOutcome.Success, pipeline.execute(task1) { false })

    val completed1 = database.downloadTaskDao().getById(task1)!!
    assertEquals(DownloadStatus.COMPLETED.name, completed1.status)
    assertEquals(1, completed1.processedCollections)
    assertEquals(2, completed1.processedPoems) // deduped poem 100 + poem 101
    assertEquals(2, completed1.processedVerses)
    assertTrue(completed1.payloadBytes > 0L)
    assertNotNull(completed1.localPoetId)

    val stagingDir = File(tempCacheDir, GanjoorImportPipeline.STAGING_DIR_NAME)
    assertTrue(stagingDir.listFiles().orEmpty().isEmpty())

    // Step 2: Selectively import collection 26 for the SAME poet -> collection 25 must remain intact!
    nowMillis += 1_000L
    val task2 =
      (downloadRepository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(26, "اشعار آزاد و میراث", "azad")),
          totalAvailableCollections = 2,
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    assertEquals(DownloadExecutionOutcome.Success, pipeline.execute(task2) { false })

    val localPoet = libraryRepository.getPoetBySlug("hafez")!!
    val collections = libraryRepository.observeCollectionsByPoet(localPoet.id).first()
    assertEquals(2, collections.size)

    // Verify ZWNJ preservation on poem 102
    val col26 = collections.first { it.sourceId == "26" }
    val freePoem = libraryRepository.observePoemsByCollection(col26.id).first().single()
    val freeVerses = libraryRepository.getVersesByPoem(freePoem.id)
    assertEquals(2, freeVerses.size)
    assertEquals("در سکوتِ کوچه\u200Cهایِ شهر", freeVerses[1].text)
    assertEquals(null, freeVerses[1].firstHemistich)

    // Step 3: Re-run same import -> idempotent (no duplicates, manual poet untouched)
    nowMillis += 1_000L
    val task3 =
      (downloadRepository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
          totalAvailableCollections = 2,
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId
    assertEquals(DownloadExecutionOutcome.Success, pipeline.execute(task3) { false })

    assertEquals(2, libraryRepository.observeCollectionsByPoet(localPoet.id).first().size)
    assertNotNull(libraryRepository.getPoetById(manualImport.poetId))
    assertTrue(stagingDir.listFiles().orEmpty().isEmpty())
  }

  @Test
  fun rollsBackCleanlyOnValidationOrTransactionFailureAndPreservesExistingLibrary() = runBlocking {
    // Existing manual library content that must NEVER be harmed by a failed Ganjoor import
    libraryRepository.importPoetBundle(
      PoetImportBundle(
        name = "محتوای موجود",
        slug = "existing-manual",
        sourceType = "manual",
        sourceId = "m1",
        collections =
          listOf(
            CollectionImportBundle(
              title = "دفتر موجود",
              slug = "ex-col",
              sourceType = "manual",
              sourceId = "mc1",
              poems =
                listOf(
                  PoemImportBundle(
                    title = "شعر موجود",
                    slug = "ex-p1",
                    verses = listOf(VerseImportInput(0, "بیت سالم")),
                  ),
                ),
            ),
          ),
      ),
    )

    server.dispatcher =
      object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
          val path = request.path.orEmpty()
          return when {
            path.startsWith("/api/ganjoor/poet/7") ->
              jsonResponse(
                """
                {
                  "poet": { "id": 7, "name": "سعدی", "fullUrl": "/saadi", "rootCatId": 70 },
                  "cat": {
                    "id": 70,
                    "title": "سعدی",
                    "urlSlug": "saadi",
                    "children": [ { "id": 71, "title": "بوستان", "urlSlug": "boostan" } ],
                    "poems": []
                  }
                }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/cat/71?") ->
              jsonResponse(
                """
                {
                  "cat": {
                    "id": 71,
                    "title": "بوستان",
                    "urlSlug": "boostan",
                    "children": [],
                    "poems": [
                      { "id": 701, "title": "باب اول", "urlSlug": "b1" },
                      { "id": 702, "title": "شعر ناقص", "urlSlug": "b2" }
                    ]
                  }
                }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/poem/701") ->
              jsonResponse(
                """
                {
                  "id": 701,
                  "title": "باب اول",
                  "urlSlug": "b1",
                  "verses": [ { "vOrder": 1, "versePosition": 4, "text": "به نام خداوند جان آفرین" } ]
                }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/poem/702") ->
              // Empty verses -> fails validation BEFORE Room import
              jsonResponse(
                """
                {
                  "id": 702,
                  "title": "شعر ناقص",
                  "urlSlug": "b2",
                  "verses": []
                }
                """.trimIndent(),
              )
            else -> MockResponse().setResponseCode(404)
          }
        }
      }

    val failTask =
      (downloadRepository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 7,
          poetName = "سعدی",
          scope = DownloadScope.ALL_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(71, "بوستان", "boostan")),
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    val failingPipeline = createPipeline()
    val outcome = failingPipeline.execute(failTask) { false }
    assertTrue(outcome is DownloadExecutionOutcome.PermanentFailure)
    database.downloadTaskDao().markFailed(failTask, DownloadStatus.FAILED.name, "failed", nowMillis)

    // Verify zero partial Saadi records exist and staging dir is empty
    assertEquals(null, libraryRepository.getPoetBySlug("saadi"))
    assertEquals(1, libraryRepository.observePoetCount().first())
    val stagingDir = File(tempCacheDir, GanjoorImportPipeline.STAGING_DIR_NAME)
    assertTrue(stagingDir.listFiles().orEmpty().isEmpty())

    // Now test REAL atomic Room transaction rollback mid-commit when server payload IS valid
    val abortingRepo =
      object : LibraryRepository by libraryRepository {
        override suspend fun importPoetBundle(
          bundle: PoetImportBundle,
          onProgress: ((ImportProgress) -> Unit)?,
        ): ImportResult {
          database.withTransaction {
            libraryRepository.importPoetBundle(bundle, onProgress)
            throw IllegalStateException("خطای شبیه‌سازی‌شدهٔ تراکنش")
          }
        }
      }

    server.dispatcher =
      object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
          val path = request.path.orEmpty()
          return when {
            path.startsWith("/api/ganjoor/poet/7") ->
              jsonResponse(
                """
                {
                  "poet": { "id": 7, "name": "سعدی", "fullUrl": "/saadi", "rootCatId": 70 },
                  "cat": {
                    "id": 70, "title": "سعدی", "urlSlug": "saadi",
                    "children": [ { "id": 71, "title": "بوستان", "urlSlug": "boostan" } ],
                    "poems": []
                  }
                }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/cat/71?") ->
              jsonResponse(
                """
                {
                  "cat": {
                    "id": 71, "title": "بوستان", "urlSlug": "boostan",
                    "children": [],
                    "poems": [ { "id": 701, "title": "باب اول", "urlSlug": "b1" } ]
                  }
                }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/poem/701") ->
              jsonResponse(
                """
                {
                  "id": 701, "title": "باب اول", "urlSlug": "b1",
                  "verses": [ { "vOrder": 1, "versePosition": 4, "text": "به نام خداوند جان آفرین" } ]
                }
                """.trimIndent(),
              )
            else -> MockResponse().setResponseCode(404)
          }
        }
      }

    val txTask =
      (downloadRepository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 7,
          poetName = "سعدی",
          scope = DownloadScope.ALL_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(71, "بوستان", "boostan")),
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    val txOutcome = createPipeline(libraryRepo = abortingRepo).execute(txTask) { false }
    assertTrue(txOutcome is DownloadExecutionOutcome.TransientFailure)
    assertEquals(1, libraryRepository.observePoetCount().first())
    assertTrue(stagingDir.listFiles().orEmpty().isEmpty())
  }

  @Test
  fun importsMultiHundredVerseBatchesInExactSequentialOrder() = runBlocking {
    val versesJson =
      (0 until 650).joinToString(separator = ",") { idx ->
        """{"vOrder": ${idx + 1}, "versePosition": 4, "text": "مصراع شمارهٔ ${idx + 1}"}"""
      }

    server.dispatcher =
      object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
          val path = request.path.orEmpty()
          return when {
            path.startsWith("/api/ganjoor/poet/9") ->
              jsonResponse(
                """
                {
                  "poet": { "id": 9, "name": "فردوسی", "fullUrl": "/ferdowsi", "rootCatId": 90 },
                  "cat": {
                    "id": 90, "title": "شاهنامه", "urlSlug": "shahname",
                    "children": [ { "id": 91, "title": "پادشاهی", "urlSlug": "padeshahi" } ],
                    "poems": []
                  }
                }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/cat/91?") ->
              jsonResponse(
                """
                {
                  "cat": {
                    "id": 91, "title": "پادشاهی", "urlSlug": "padeshahi",
                    "children": [],
                    "poems": [ { "id": 901, "title": "آغاز داستان", "urlSlug": "start" } ]
                  }
                }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/poem/901") ->
              jsonResponse(
                """
                {
                  "id": 901,
                  "title": "آغاز داستان",
                  "urlSlug": "start",
                  "verses": [$versesJson]
                }
                """.trimIndent(),
              )
            else -> MockResponse().setResponseCode(404)
          }
        }
      }

    val taskId =
      (downloadRepository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 9,
          poetName = "فردوسی",
          scope = DownloadScope.ALL_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(91, "پادشاهی", "padeshahi")),
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    assertEquals(DownloadExecutionOutcome.Success, createPipeline().execute(taskId) { false })

    val ferdowsi = libraryRepository.getPoetBySlug("ferdowsi")!!
    val col = libraryRepository.observeCollectionsByPoet(ferdowsi.id).first().single()
    val poem = libraryRepository.observePoemsByCollection(col.id).first().single()
    val persistedVerses = libraryRepository.getVersesByPoem(poem.id)
    assertEquals(650, persistedVerses.size)
    assertEquals(0, persistedVerses.first().position)
    assertEquals("مصراع شمارهٔ 1", persistedVerses.first().text)
    assertEquals(649, persistedVerses.last().position)
    assertEquals("مصراع شمارهٔ 650", persistedVerses.last().text)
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
