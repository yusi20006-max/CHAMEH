package ir.chameh.app

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.chameh.app.data.bundle.BundleNetworkModule
import ir.chameh.app.data.bundle.BundleVersionStore
import ir.chameh.app.data.bundle.FileBundleVersionStore
import ir.chameh.app.data.bundle.OkHttpBundleDataSource
import ir.chameh.app.data.download.DownloadExecutionOutcome
import ir.chameh.app.data.download.DownloadRepositoryImpl
import ir.chameh.app.data.download.DownloadWorkScheduler
import ir.chameh.app.data.download.GanjoorImportPipeline
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.data.remote.GanjoorNetworkModule
import ir.chameh.app.domain.model.RemoteCategoryTree
import ir.chameh.app.domain.model.RemoteError
import ir.chameh.app.domain.model.RemotePoemDetail
import ir.chameh.app.domain.model.RemotePoetDetail
import ir.chameh.app.domain.model.RemotePoetSummary
import ir.chameh.app.domain.repository.GanjoorRepository
import ir.chameh.app.domain.model.DownloadCollectionSelection
import ir.chameh.app.domain.model.DownloadRequest
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.EnqueueDownloadResult
import ir.chameh.app.domain.model.SearchRequest
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator end-to-end bundle download (issue #79) against a local MockWebServer: no live
 * network. Imports a small poet bundle through the real pipeline and Room file, bookmarks a
 * poem, re-imports the bundle, and verifies bookmark preservation, Persian FTS search and
 * offline reading after the server is gone.
 */
@RunWith(AndroidJUnit4::class)
class BundleDownloadInstrumentedTest {

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val dbName = "chameh-bundle-device-test.db"
  private lateinit var server: MockWebServer
  private lateinit var handshakeCertificates: HandshakeCertificates
  private lateinit var database: ChamehDatabase

  @Before
  fun setUp() {
    context.deleteDatabase(dbName)
    // The app forbids cleartext traffic, so the local server speaks HTTPS with a self-signed
    // certificate that only this test's client trusts. No permissive network config is added.
    val heldCertificate =
      HeldCertificate.Builder()
        .commonName("localhost")
        .addSubjectAlternativeName("localhost")
        .build()
    handshakeCertificates =
      HandshakeCertificates.Builder()
        .heldCertificate(heldCertificate)
        .addTrustedCertificate(heldCertificate.certificate)
        .build()
    server = MockWebServer()
    server.useHttps(handshakeCertificates.sslSocketFactory(), false)
    server.start()
    database =
      Room.databaseBuilder(context, ChamehDatabase::class.java, dbName)
        .addMigrations(*ChamehDatabase.MIGRATIONS)
        .addCallback(
          object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
              ChamehDatabase.installVerseSearchTriggers(db)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
              db.execSQL("PRAGMA foreign_keys = ON")
            }
          },
        )
        .build()
  }

  @After
  fun tearDown() {
    database.close()
    try {
      server.shutdown()
    } catch (_: Exception) {
      // Already shut down inside the test to prove offline reading.
    }
    context.deleteDatabase(dbName)
  }

  @Test
  fun bundleDownloadBookmarksSearchAndOfflineReadOnDevice() = runBlocking {
    val ndjson =
      listOf(
        """{"type":"meta","ganjoorId":2,"name":"حافظ","slug":"hafez","description":"","birthYear":727,"deathYear":792,"imageUrl":"","sortOrder":1}""",
        """{"type":"collection","catId":25,"title":"غزلیات","slug":"ghazal","description":"","sortOrder":0}""",
        """{"type":"poem","catId":25,"poemId":100,"title":"غزل ۱","slug":"sh1","excerpt":"الا یا ایها الساقی","verses":[{"p":0,"t":"الا یا ایها الساقی ادر کاسا و ناولها","h1":"الا یا ایها الساقی","h2":"ادر کاسا و ناولها"}]}""",
        """{"type":"poem","catId":25,"poemId":101,"title":"غزل ۲","slug":"sh2","excerpt":"صلاح کار کجا","verses":[{"p":0,"t":"صلاح کار کجا و من خراب کجا","h1":"صلاح کار کجا","h2":"و من خراب کجا"}]}""",
      ).joinToString(separator = "\n", postfix = "\n")
    val gzOutput = ByteArrayOutputStream()
    GZIPOutputStream(gzOutput).use { it.write(ndjson.toByteArray(Charsets.UTF_8)) }
    val gz = gzOutput.toByteArray()
    val sha =
      MessageDigest.getInstance("SHA-256").digest(gz).joinToString("") { "%02x".format(it) }
    val manifest =
      JSONObject().apply {
        put("schemaVersion", 1)
        put("format", "chameh-ndjson-gz-1")
        put("upstream", "https://github.com/ganjoor/ganjoor-data")
        put("upstreamCommit", "0123456789abcdef0123456789abcdef01234567")
        put("license", "CC BY-NC-SA 4.0")
        put("attribution", "Ganjoor (گنجور), https://ganjoor.net")
        put(
          "poets",
          JSONArray().put(
            JSONObject().apply {
              put("slug", "hafez")
              put("ganjoorId", 2)
              put("name", "حافظ")
              put("file", "hafez.ndjson.gz")
              put("bytes", gz.size)
              put("uncompressedBytes", ndjson.toByteArray(Charsets.UTF_8).size)
              put("sha256", sha)
              put("collections", 1)
              put("poems", 2)
              put("verses", 2)
              put("skippedPoems", 0)
            },
          ),
        )
      }.toString()

    fun enqueueBundleResponses() {
      server.enqueue(
        MockResponse()
          .setResponseCode(200)
          .addHeader("Content-Type", "application/json; charset=utf-8")
          .setBody(manifest),
      )
      server.enqueue(
        MockResponse()
          .setResponseCode(200)
          .addHeader("Content-Type", "application/gzip")
          .setBody(Buffer().write(gz)),
      )
    }

    val library = LibraryRepositoryImpl(database = database)
    var taskCounter = 0
    val downloads =
      DownloadRepositoryImpl(
        database = database,
        scheduler =
          object : DownloadWorkScheduler {
            override fun enqueue(taskId: String, ganjoorPoetId: Int) = Unit

            override fun cancel(taskId: String, ganjoorPoetId: Int) = Unit

            override suspend fun isWorkScheduledOrRunning(
              taskId: String,
              ganjoorPoetId: Int,
            ): Boolean = false
          },
        idGenerator = { "device-bundle-task-${++taskCounter}" },
      )
    val versionStore: BundleVersionStore =
      FileBundleVersionStore(File(context.filesDir, "bundle-device-test"))
    // The API repository must not be needed on the bundle path; any call fails the test task.
    val apiRepository =
      object : GanjoorRepository {
        override suspend fun fetchPoets(): Result<List<RemotePoetSummary>> =
          Result.failure(RemoteError.Offline())

        override suspend fun fetchPoetDetail(ganjoorPoetId: Int): Result<RemotePoetDetail> =
          Result.failure(RemoteError.Offline())

        override suspend fun fetchCategory(
          ganjoorCatId: Int,
          includePoems: Boolean,
        ): Result<RemoteCategoryTree> = Result.failure(RemoteError.Offline())

        override suspend fun fetchPoem(ganjoorPoemId: Int): Result<RemotePoemDetail> =
          Result.failure(RemoteError.Offline())
      }
    val pipeline =
      GanjoorImportPipeline(
        cacheRootDir = context.cacheDir,
        database = database,
        ganjoorRepository = apiRepository,
        libraryRepository = library,
        bundleDataSource =
          OkHttpBundleDataSource(
            client =
              BundleNetworkModule.createOkHttpClient()
                .newBuilder()
                .sslSocketFactory(
                  handshakeCertificates.sslSocketFactory(),
                  handshakeCertificates.trustManager,
                )
                .hostnameVerifier(handshakeCertificates.hostnameVerifier())
                .build(),
            baseUrl = server.url("/").toString(),
            moshi = GanjoorNetworkModule.createMoshi(),
            retryDelayMillis = 0,
          ),
        bundleVersionStore = versionStore,
      )

    suspend fun runBundleTask(): DownloadExecutionOutcome {
      enqueueBundleResponses()
      val taskId =
        (downloads.enqueueDownload(
          DownloadRequest(
            ganjoorPoetId = 2,
            poetName = "حافظ",
            scope = DownloadScope.SELECTED_COLLECTIONS,
            collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
            totalAvailableCollections = 1,
          ),
        ) as EnqueueDownloadResult.Enqueued).taskId
      return pipeline.execute(taskId) { false }
    }

    assertEquals(DownloadExecutionOutcome.Success, runBundleTask())
    val poet = database.poetDao().getBySource("ganjoor", "2")!!
    val collection = database.collectionDao().getByPoetIdAndSource(poet.id, "ganjoor", "25")!!
    val poem = database.poemDao().getByCollectionIdAndSource(collection.id, "ganjoor", "100")!!
    library.addBookmark(poem.id)

    // Re-importing the same bundle updates in place and keeps the bookmark.
    assertEquals(DownloadExecutionOutcome.Success, runBundleTask())
    assertEquals(2, library.observePoemCount().first())
    assertTrue(library.observeIsBookmarked(poem.id).first())
    assertEquals(sha, versionStore.recordFor(2)?.sha256)

    // Persian FTS search over the imported bundle content.
    val search = library.observeSearch(SearchRequest(query = "الساقی")).first()
    assertTrue(search.results.any { it.poemId == poem.id })

    // Offline reading: server gone, content still readable from Room.
    server.shutdown()
    val verses = library.getVersesByPoem(poem.id)
    assertEquals("الا یا ایها الساقی ادر کاسا و ناولها", verses.single().text)
    assertEquals(
      listOf(poem.id),
      library.observeBookmarkedPoems().first().map { it.id },
    )
  }
}
