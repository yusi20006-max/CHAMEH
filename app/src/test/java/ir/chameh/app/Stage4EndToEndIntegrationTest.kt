package ir.chameh.app

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.core.ui.theme.paletteFor
import ir.chameh.app.data.download.DownloadExecutionOutcome
import ir.chameh.app.data.download.DownloadRepositoryImpl
import ir.chameh.app.data.download.DownloadWorkScheduler
import ir.chameh.app.data.download.GanjoorImportPipeline
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.data.remote.GanjoorNetworkModule
import ir.chameh.app.data.remote.GanjoorRemoteDataSource
import ir.chameh.app.data.remote.GanjoorRepositoryImpl
import ir.chameh.app.domain.model.DownloadCollectionSelection
import ir.chameh.app.domain.model.DownloadRequest
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.EnqueueDownloadResult
import ir.chameh.app.domain.model.RemoteCategoryTree
import ir.chameh.app.domain.model.RemoteCollectionNode
import ir.chameh.app.domain.model.RemoteError
import ir.chameh.app.domain.model.RemotePoemDetail
import ir.chameh.app.domain.model.RemotePoetDetail
import ir.chameh.app.domain.model.RemotePoetSummary
import ir.chameh.app.domain.repository.GanjoorRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage4EndToEndIntegrationTest {

  private lateinit var context: Context
  private lateinit var tempDir: File
  private lateinit var tempDbName: String
  private var activeDb: ChamehDatabase? = null
  private val composeTestRule = createComposeRule()

  private val envRule =
    object : ExternalResource() {
      override fun before() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = Files.createTempDirectory("chameh-e2e").toFile()
        tempDbName = "chameh-e2e-${System.nanoTime()}.db"
      }

      override fun after() {
        activeDb?.close()
        activeDb = null
        context.deleteDatabase(tempDbName)
        tempDir.deleteRecursively()
      }
    }

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(envRule).around(composeTestRule)

  private fun awaitTag(tag: String, timeoutMillis: Long = 5_000L) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      composeTestRule.mainClock.advanceTimeBy(50L)
      if (composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
        composeTestRule.mainClock.advanceTimeBy(200L)
        shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()
        return
      }
      Thread.sleep(15)
    }
    shadowOf(Looper.getMainLooper()).idle()
    composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
  }

  @Test
  fun stage4NavigationAndAllFourThemesWithRtlWorkAcrossCatalogDetailAndDownloads() {
    val db =
      Room.inMemoryDatabaseBuilder(context, ChamehDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    activeDb = db
    val libRepo = LibraryRepositoryImpl(database = db)
    val dlRepo =
      DownloadRepositoryImpl(
        database = db,
        scheduler = NoOpScheduler(),
      )
    val fakeGanjoor =
      object : GanjoorRepository {
        override suspend fun fetchPoets(): Result<List<RemotePoetSummary>> =
          Result.success(listOf(RemotePoetSummary(ganjoorId = 2, name = "حافظ", rootCatId = 24)))

        override suspend fun fetchPoetDetail(ganjoorPoetId: Int): Result<RemotePoetDetail> =
          Result.success(
            RemotePoetDetail(
              poet = RemotePoetSummary(ganjoorId = 2, name = "حافظ", rootCatId = 24),
              collections = listOf(RemoteCollectionNode(ganjoorCatId = 25, title = "غزلیات", urlSlug = "ghazal")),
            ),
          )

        override suspend fun fetchCategory(ganjoorCatId: Int, includePoems: Boolean): Result<RemoteCategoryTree> =
          Result.failure(RemoteError.Unexpected())

        override suspend fun fetchPoem(ganjoorPoemId: Int): Result<RemotePoemDetail> =
          Result.failure(RemoteError.Unexpected())
      }

    var activeTheme by mutableStateOf(ThemeMode.MINIMAL_WHITE)
    var observedDirection: LayoutDirection? = null
    var observedBackground = paletteFor(ThemeMode.MINIMAL_WHITE).background

    composeTestRule.setContent {
      ChamehTheme(themeMode = activeTheme) {
        observedDirection = LocalLayoutDirection.current
        observedBackground = ChamehTheme.colors.background
        ChamehAppContent(
          selectedTheme = activeTheme,
          onSelectTheme = { activeTheme = it },
          libraryRepository = libRepo,
          ganjoorRepository = fakeGanjoor,
          downloadRepository = dlRepo,
        )
      }
    }
    composeTestRule.waitForIdle()
    assertEquals(LayoutDirection.Rtl, observedDirection)

    // Home -> Ganjoor Catalog
    composeTestRule.onNodeWithTag("home_open_catalog_button").performScrollTo().performClick()
    awaitTag("ganjoor_catalog_screen")
    awaitTag("catalog_poet_item_2")

    // Verify all 4 fixed themes update palette immediately on Catalog
    ThemeMode.entries.forEach { mode ->
      activeTheme = mode
      composeTestRule.waitForIdle()
      assertEquals(paletteFor(mode).background, observedBackground)
    }

    // Catalog -> Poet Download Detail
    composeTestRule.onNodeWithTag("catalog_poet_item_2").performClick()
    awaitTag("download_poet_detail_screen")

    // Back -> Catalog -> Top bar Downloads
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    awaitTag("ganjoor_catalog_screen")
    composeTestRule.onNodeWithTag("catalog_open_downloads_button").performClick()
    awaitTag("downloads_screen")

    // Empty downloads -> Catalog -> Back -> Home
    composeTestRule.onNodeWithTag("downloads_empty_catalog_button").performClick()
    awaitTag("ganjoor_catalog_screen")
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun endToEndGanjoorImportPersistsAcrossDatabaseReopenAndRendersInOfflineStage3Reader() {
    val server = MockWebServer()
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
                    "description": "لسان‌الغیب",
                    "fullUrl": "/hafez",
                    "rootCatId": 24,
                    "birthYearInLHijri": 727,
                    "validBirthDate": true,
                    "deathYearInLHijri": 792,
                    "validDeathDate": true
                  },
                  "cat": {
                    "id": 24,
                    "title": "حافظ",
                    "urlSlug": "hafez",
                    "children": [
                      { "id": 25, "title": "غزلیات", "urlSlug": "ghazal" }
                    ],
                    "poems": []
                  }
                }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/cat/25?") ->
              jsonResponse(
                """
                {
                  "cat": {
                    "id": 25,
                    "title": "غزلیات",
                    "urlSlug": "ghazal",
                    "children": [],
                    "poems": [
                      { "id": 100, "title": "غزل اول", "urlSlug": "sh1" },
                      { "id": 101, "title": "شعر نیمایی نمونه", "urlSlug": "sh2" }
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
                  "title": "غزل اول",
                  "urlSlug": "sh1",
                  "verses": [
                    { "vOrder": 1, "versePosition": 0, "coupletIndex": 0, "text": "الا یا ایها الساقی ادر کاسا و ناولها" },
                    { "vOrder": 2, "versePosition": 1, "coupletIndex": 0, "text": "که عشق آسان نمود اول ولی افتاد مشکل‌ها" }
                  ]
                }
                """.trimIndent(),
              )
            path.startsWith("/api/ganjoor/poem/101") ->
              jsonResponse(
                """
                {
                  "id": 101,
                  "title": "شعر نیمایی نمونه",
                  "urlSlug": "sh2",
                  "verses": [
                    { "vOrder": 1, "versePosition": 4, "text": "در کوچه\u200Cهایِ روشنِ شب" }
                  ]
                }
                """.trimIndent(),
              )
            else -> MockResponse().setResponseCode(404)
          }
        }
      }
    server.start()

    var localCollectionId = -1L
    var localPoemId = -1L
    try {
      // Phase 1: Real DB v2 creation + real MockWebServer Ganjoor import
      val db1 =
        Room.databaseBuilder(context, ChamehDatabase::class.java, tempDbName)
          .addMigrations(*ChamehDatabase.MIGRATIONS)
          .allowMainThreadQueries()
          .build()
      activeDb = db1

      val lib1 = LibraryRepositoryImpl(database = db1, clock = { 1_700_000_000_000L })
      val dl1 =
        DownloadRepositoryImpl(
          database = db1,
          scheduler = NoOpScheduler(),
          clock = { 1_700_000_000_000L },
          idGenerator = { "e2e-task-${AtomicInteger(1).get()}" },
        )
      val api = GanjoorNetworkModule.createApiInternal(baseUrl = server.url("/").toString())
      val ganjoorRepo = GanjoorRepositoryImpl(remoteDataSource = GanjoorRemoteDataSource(api))
      val pipeline =
        GanjoorImportPipeline(
          cacheRootDir = tempDir,
          database = db1,
          ganjoorRepository = ganjoorRepo,
          libraryRepository = lib1,
          clock = { 1_700_000_000_000L },
        )

      runBlocking {
        val taskId =
          (dl1.enqueueDownload(
            DownloadRequest(
              ganjoorPoetId = 2,
              poetName = "حافظ",
              scope = DownloadScope.ALL_COLLECTIONS,
              collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
            ),
          ) as EnqueueDownloadResult.Enqueued).taskId
        assertEquals(DownloadExecutionOutcome.Success, pipeline.execute(taskId) { false })
      }
      db1.close()
      activeDb = null
    } finally {
      // Completely shut down network before offline verification!
      server.shutdown()
    }

    // Phase 2: Reopen database from disk strictly OFFLINE and verify Stage 3 Reader flow
    val dbReopened =
      Room.databaseBuilder(context, ChamehDatabase::class.java, tempDbName)
        .addMigrations(*ChamehDatabase.MIGRATIONS)
        .allowMainThreadQueries()
        .build()
    activeDb = dbReopened
    val offlineLib = LibraryRepositoryImpl(database = dbReopened)
    val offlineDl = DownloadRepositoryImpl(database = dbReopened, scheduler = NoOpScheduler())

    val hafezId =
      runBlocking {
        val hafez = offlineLib.getPoetBySlug("hafez")!!
        val cols = offlineLib.observeCollectionsByPoet(hafez.id).first()
        localCollectionId = cols.single().id
        localPoemId = offlineLib.observePoemsByCollection(localCollectionId).first().first { it.slug == "sh1" }.id
        hafez.id
      }

    composeTestRule.setContent {
      ChamehAppContent(
        selectedTheme = ThemeMode.DARK_LAPIS,
        onSelectTheme = {},
        libraryRepository = offlineLib,
        ganjoorRepository = null, // No internet / remote repo needed for offline reading
        downloadRepository = offlineDl,
      )
    }

    awaitTag("home_library_ready_card")
    composeTestRule.onNodeWithTag("home_open_poets_button").performScrollTo().performClick()

    awaitTag("poet_item_$hafezId")
    composeTestRule.onNodeWithTag("poet_item_$hafezId").performClick()

    awaitTag("collection_item_$localCollectionId")
    composeTestRule.onNodeWithTag("collection_item_$localCollectionId").performClick()

    awaitTag("poem_item_$localPoemId")
    composeTestRule.onNodeWithTag("poem_item_$localPoemId").performClick()

    awaitTag("poem_reader_screen")
    awaitTag("verse_couplet_0")
    composeTestRule.onNodeWithTag("poem_reader_list").performScrollToNode(hasTestTag("verse_couplet_0"))
    composeTestRule.onNodeWithText("الا یا ایها الساقی ادر کاسا و ناولها", substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("که عشق آسان نمود اول ولی افتاد مشکل‌ها", substring = true).assertIsDisplayed()
  }

  private fun jsonResponse(body: String): MockResponse =
    MockResponse()
      .setResponseCode(200)
      .addHeader("Content-Type", "application/json; charset=utf-8")
      .setBody(body)

  private class NoOpScheduler : DownloadWorkScheduler {
    override fun enqueue(taskId: String, ganjoorPoetId: Int) = Unit

    override fun cancel(taskId: String, ganjoorPoetId: Int) = Unit

    override suspend fun isWorkScheduledOrRunning(taskId: String, ganjoorPoetId: Int): Boolean =
      false
  }
}
