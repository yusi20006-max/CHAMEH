package ir.chameh.app

import ir.chameh.app.data.bundle.BundleException
import ir.chameh.app.data.bundle.BundleManifestValidator
import ir.chameh.app.data.bundle.BundleNetworkModule
import ir.chameh.app.data.bundle.BundleSkippedPoet
import ir.chameh.app.data.bundle.BundleSkippedRecord
import ir.chameh.app.data.bundle.BundleVersionRecord
import ir.chameh.app.data.bundle.FileBundleVersionStore
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BundleDataSourceTest {

  private lateinit var server: MockWebServer
  private lateinit var tempDir: File

  @Before
  fun setUp() {
    server = MockWebServer()
    server.start()
    tempDir = Files.createTempDirectory("chameh-bundle-test").toFile()
  }

  @After
  fun tearDown() {
    server.shutdown()
    tempDir.deleteRecursively()
  }

  private fun dataSource(maxAttempts: Int = 2, readTimeoutSeconds: Long = 60) =
    BundleNetworkModule.createBundleDataSourceInternal(
      baseUrl = server.url("/").toString(),
      okHttpClient =
        BundleNetworkModule.createOkHttpClient(
          readTimeoutSeconds = readTimeoutSeconds,
          callTimeoutSeconds = 10,
        ),
      maxAttempts = maxAttempts,
      retryDelayMillis = 0,
    )

  private fun jsonResponse(body: String, code: Int = 200): MockResponse =
    MockResponse()
      .setResponseCode(code)
      .addHeader("Content-Type", "application/json; charset=utf-8")
      .setBody(body)

  private fun gzipResponse(bytes: ByteArray): MockResponse =
    MockResponse()
      .setResponseCode(200)
      .addHeader("Content-Type", "application/gzip")
      .setBody(Buffer().write(bytes))

  private fun stagingFile(): File = File(tempDir, "task-1.ndjson")

  @Test
  fun validatorAcceptsWellFormedManifestAndRejectsIntegrityViolations() {
    val fixture = buildFixtureBundle()
    assertNull(BundleManifestValidator.validate(fixture.manifest))

    val entry = fixture.entry
    val invalidManifests =
      listOf(
        fixture.manifest.copy(schemaVersion = 3),
        fixture.manifest.copy(format = "other-format"),
        fixture.manifest.copy(upstream = "https://example.com/data"),
        fixture.manifest.copy(upstreamCommit = "not-a-commit!"),
        fixture.manifest.copy(license = "MIT"),
        fixture.manifest.copy(attribution = ""),
        fixture.manifest.copy(attribution = "someone else"),
        fixture.manifest.copy(poets = emptyList()),
        fixture.manifest.copy(poets = listOf(entry, entry)),
        fixture.manifest.copy(poets = listOf(entry.copy(file = "../hafez.ndjson.gz"))),
        fixture.manifest.copy(poets = listOf(entry.copy(file = "https://evil.example/x.gz"))),
        fixture.manifest.copy(poets = listOf(entry.copy(slug = "rumi", file = "rumi.ndjson.gz"))),
        fixture.manifest.copy(poets = listOf(entry.copy(sha256 = "XYZ"))),
        fixture.manifest.copy(poets = listOf(entry.copy(bytes = 0))),
        fixture.manifest.copy(
          poets = listOf(entry.copy(bytes = BundleManifestValidator.MAX_BUNDLE_BYTES + 1)),
        ),
        fixture.manifest.copy(
          poets =
            listOf(
              entry.copy(
                uncompressedBytes = BundleManifestValidator.MAX_UNCOMPRESSED_BYTES + 1,
              ),
            ),
        ),
        fixture.manifest.copy(
          poets = listOf(entry.copy(bytes = 10, uncompressedBytes = 100_000)),
        ),
        fixture.manifest.copy(poets = listOf(entry.copy(collections = 0))),
        fixture.manifest.copy(poets = listOf(entry.copy(poems = 0))),
        fixture.manifest.copy(poets = listOf(entry.copy(verses = entry.poems - 1))),
        fixture.manifest.copy(poets = listOf(entry.copy(skippedPoems = -1))),
        fixture.manifest.copy(poets = listOf(entry.copy(ganjoorId = 0))),
      )
    invalidManifests.forEach { manifest ->
      assertNotNull(
        "expected rejection for $manifest",
        BundleManifestValidator.validate(manifest),
      )
    }
  }

  @Test
  fun fetchManifestParsesValidManifest() = runBlocking {
    val fixture = buildFixtureBundle()
    server.enqueue(jsonResponse(fixture.manifestJson()))

    val manifest = dataSource().fetchManifest().getOrThrow()

    assertEquals(1, manifest.schemaVersion)
    assertEquals("CC BY-NC-SA 4.0", manifest.license)
    assertEquals(fixture.entry, manifest.poets.single())
    assertEquals("/manifest.json", server.takeRequest().path)
  }

  @Test
  fun validatorAcceptsSchemaV2ExclusionReportAndRejectsInconsistencies() {
    val fixture = buildFixtureBundle()
    val records =
      listOf(
        BundleSkippedRecord(900, "ghazal", "unapproved-source", "منبع نمونه"),
        BundleSkippedRecord(
          901,
          null,
          "unreachable-from-top-level-categories",
          "",
          "ghazal/sh901.json",
        ),
        BundleSkippedRecord(902, "ghazal", "duplicate", null),
        BundleSkippedRecord(903, "robai", "no-verses", "منبع نمونه"),
      )
    val byReason = records.groupingBy { it.reason }.eachCount()
    val entryV2 =
      fixture.entry.copy(
        poet = "hafez",
        skippedPoems = records.size,
        skippedByReason = byReason,
        skippedRecords = records,
      )
    val skippedPoet =
      BundleSkippedPoet(
        slug = "khayyam",
        poet = "khayyam",
        ganjoorId = 55,
        name = "خیام",
        reason = BundleManifestValidator.SKIPPED_POET_REASON,
        skippedPoems = 1,
        skippedByReason = mapOf("unapproved-source" to 1),
        skippedRecords = listOf(BundleSkippedRecord(950, "robai", "unapproved-source", "منبع")),
      )
    val manifestV2 =
      fixture.manifest.copy(
        schemaVersion = 2,
        poets = listOf(entryV2),
        skippedPoets = listOf(skippedPoet),
      )
    assertNull(BundleManifestValidator.validate(manifestV2))

    // A legacy v1 manifest carries only the skippedPoems counter and stays accepted, but a
    // report that is present must be consistent in either schema version.
    assertNull(
      BundleManifestValidator.validate(
        fixture.manifest.copy(poets = listOf(fixture.entry.copy(skippedPoems = 3))),
      ),
    )
    assertNotNull(
      BundleManifestValidator.validate(
        fixture.manifest.copy(
          poets =
            listOf(
              fixture.entry.copy(
                skippedPoems = 3,
                skippedByReason = mapOf("duplicate" to 3),
                skippedRecords = records,
              ),
            ),
        ),
      ),
    )

    val unknownReasonRecords =
      listOf(BundleSkippedRecord(900, "ghazal", "some-other-reason", "منبع نمونه"))
    val invalidManifests =
      listOf(
        manifestV2.copy(schemaVersion = 3),
        manifestV2.copy(poets = listOf(entryV2.copy(poet = null))),
        manifestV2.copy(poets = listOf(entryV2.copy(poet = "rumi"))),
        manifestV2.copy(poets = listOf(entryV2.copy(skippedPoems = records.size + 1))),
        manifestV2.copy(
          poets = listOf(entryV2.copy(skippedByReason = mapOf("duplicate" to records.size))),
        ),
        manifestV2.copy(
          poets =
            listOf(
              entryV2.copy(
                skippedPoems = 1,
                skippedByReason = mapOf("some-other-reason" to 1),
                skippedRecords = unknownReasonRecords,
              ),
            ),
        ),
        manifestV2.copy(
          poets =
            listOf(
              entryV2.copy(
                skippedPoems = 1,
                skippedByReason = mapOf("duplicate" to 1),
                skippedRecords =
                  listOf(BundleSkippedRecord(902, "ghazal", "duplicate", "منبع نمونه")),
              ),
            ),
        ),
        manifestV2.copy(
          poets =
            listOf(
              entryV2.copy(
                skippedPoems = 1,
                skippedByReason = mapOf("unreachable-from-top-level-categories" to 1),
                skippedRecords =
                  listOf(
                    BundleSkippedRecord(
                      901,
                      "ghazal",
                      "unreachable-from-top-level-categories",
                      "",
                      "ghazal/sh901.json",
                    ),
                  ),
              ),
            ),
        ),
        manifestV2.copy(
          poets =
            listOf(
              entryV2.copy(
                skippedPoems = 1,
                skippedByReason = mapOf("unreachable-from-top-level-categories" to 1),
                skippedRecords =
                  listOf(
                    BundleSkippedRecord(
                      901,
                      null,
                      "unreachable-from-top-level-categories",
                      "",
                    ),
                  ),
              ),
            ),
        ),
        manifestV2.copy(
          poets =
            listOf(
              entryV2.copy(
                skippedPoems = 1,
                skippedByReason = mapOf("no-verses" to 1),
                skippedRecords =
                  listOf(
                    BundleSkippedRecord(903, "robai", "no-verses", "منبع", "robai/sh903.json"),
                  ),
              ),
            ),
        ),
        manifestV2.copy(skippedPoets = listOf(skippedPoet.copy(poet = "hafez", slug = "hafez"))),
        manifestV2.copy(skippedPoets = listOf(skippedPoet.copy(ganjoorId = entryV2.ganjoorId))),
        manifestV2.copy(skippedPoets = listOf(skippedPoet.copy(reason = "other-reason"))),
        manifestV2.copy(skippedPoets = listOf(skippedPoet.copy(poet = "rumi", slug = "rumi"))),
        manifestV2.copy(skippedPoets = listOf(skippedPoet, skippedPoet)),
      )
    invalidManifests.forEach { manifest ->
      assertNotNull(
        "expected rejection for $manifest",
        BundleManifestValidator.validate(manifest),
      )
    }
  }

  @Test
  fun fetchManifestParsesSchemaV2AndLegacyV1WithoutReportFields() = runBlocking {
    val records =
      listOf(BundleSkippedRecord(900, "ghazal", "unapproved-source", "منبع نمونه"))
    val skippedPoet =
      BundleSkippedPoet(
        slug = "khayyam",
        poet = "khayyam",
        ganjoorId = 55,
        name = "خیام",
        reason = BundleManifestValidator.SKIPPED_POET_REASON,
        skippedPoems = 0,
      )
    val fixtureV2 =
      buildFixtureBundle(
        entryOverrides = {
          it.copy(
            poet = "hafez",
            skippedPoems = records.size,
            skippedByReason = mapOf("unapproved-source" to records.size),
            skippedRecords = records,
          )
        },
        manifestOverrides = {
          it.copy(schemaVersion = 2, skippedPoets = listOf(skippedPoet))
        },
      )
    server.enqueue(jsonResponse(fixtureV2.manifestJson()))

    val manifestV2 = dataSource().fetchManifest().getOrThrow()

    assertEquals(2, manifestV2.schemaVersion)
    assertEquals(fixtureV2.entry, manifestV2.poets.single())
    assertEquals(records, manifestV2.poets.single().skippedRecords)
    assertEquals(listOf(skippedPoet), manifestV2.skippedPoets)

    // Legacy v1 JSON without any of the v2 report fields still parses and validates.
    val legacy = buildFixtureBundle()
    val legacyJson =
      JSONObject(legacy.manifestJson()).apply {
        remove("skippedPoets")
        getJSONArray("poets").getJSONObject(0).apply {
          remove("skippedByReason")
          remove("skippedRecords")
        }
      }
    server.enqueue(jsonResponse(legacyJson.toString()))

    val manifestV1 = dataSource().fetchManifest().getOrThrow()

    assertEquals(1, manifestV1.schemaVersion)
    assertEquals(legacy.entry, manifestV1.poets.single())
    assertTrue(manifestV1.skippedPoets.isEmpty())
  }

  @Test
  fun fetchManifestMissingReleaseFallsBackAfterBoundedRetry() = runBlocking {
    server.enqueue(jsonResponse("not found", code = 404))
    server.enqueue(jsonResponse("not found", code = 404))

    val result = dataSource(maxAttempts = 2).fetchManifest()

    val error = result.exceptionOrNull() as BundleException
    assertEquals(BundleException.Kind.FALLBACK, error.kind)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun fetchManifestRetriesTransientServerErrorThenSucceeds() = runBlocking {
    val fixture = buildFixtureBundle()
    server.enqueue(jsonResponse("boom", code = 500))
    server.enqueue(jsonResponse(fixture.manifestJson()))

    val manifest = dataSource(maxAttempts = 2).fetchManifest().getOrThrow()

    assertEquals(fixture.entry.ganjoorId, manifest.poets.single().ganjoorId)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun fetchManifestMalformedOrUnlicensedIsPermanentWithoutRetry() = runBlocking {
    server.enqueue(jsonResponse("{not json"))
    val malformed = dataSource().fetchManifest().exceptionOrNull() as BundleException
    assertEquals(BundleException.Kind.PERMANENT, malformed.kind)
    assertEquals(1, server.requestCount)

    val unlicensed =
      buildFixtureBundle(manifestOverrides = { it.copy(license = "MIT") })
    server.enqueue(jsonResponse(unlicensed.manifestJson()))
    val error = dataSource().fetchManifest().exceptionOrNull() as BundleException
    assertEquals(BundleException.Kind.PERMANENT, error.kind)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun fetchManifestOversizedIsPermanent() = runBlocking {
    val oversized = "x".repeat((BundleManifestValidator.MAX_MANIFEST_BYTES + 1).toInt())
    server.enqueue(jsonResponse(oversized))

    val error = dataSource().fetchManifest().exceptionOrNull() as BundleException

    assertEquals(BundleException.Kind.PERMANENT, error.kind)
  }

  @Test
  fun stageFiltersSelectedCollectionsAndReportsPostFilterCounts() = runBlocking {
    val fixture = buildFixtureBundle()
    server.enqueue(gzipResponse(fixture.gzBytes))
    val staging = stagingFile()

    val staged =
      dataSource()
        .stagePoetBundle(fixture.entry, setOf(25, 27), staging, isCancelled = { false })
        .getOrThrow()

    assertEquals(2, staged.collections)
    assertEquals(3, staged.poems)
    assertEquals(4, staged.verses)
    assertEquals(fixture.gzBytes.size.toLong(), staged.downloadedBytes)
    val stagedText = staging.readText(Charsets.UTF_8)
    assertTrue(stagedText.contains("\"catId\":25"))
    assertTrue(stagedText.contains("\"catId\":27"))
    assertFalse(stagedText.contains("\"catId\":26"))
    assertFalse(stagedText.contains("رباعی ۱"))
    // No temp bundle file is left behind.
    assertEquals(listOf(staging.name), tempDir.listFiles().orEmpty().map { it.name })
  }

  @Test
  fun stageRejectsShaMismatchBeforeWritingStaging() = runBlocking {
    val fixture =
      buildFixtureBundle(entryOverrides = { it.copy(sha256 = "0".repeat(64)) })
    server.enqueue(gzipResponse(fixture.gzBytes))
    val staging = stagingFile()

    val error =
      dataSource()
        .stagePoetBundle(fixture.entry, setOf(25), staging, isCancelled = { false })
        .exceptionOrNull() as BundleException

    assertEquals(BundleException.Kind.PERMANENT, error.kind)
    assertTrue(error.message.orEmpty().contains("SHA-256"))
    assertFalse(staging.exists())
    assertTrue(tempDir.listFiles().orEmpty().isEmpty())
  }

  @Test
  fun stageRejectsTruncatedGzipAndCountMismatchAndUnknownRecord() = runBlocking {
    // Truncated gzip whose size/SHA in the manifest match the truncated bytes.
    val full = buildFixtureBundle()
    val truncated = full.gzBytes.copyOf(full.gzBytes.size / 2)
    val truncatedEntry =
      full.entry.copy(bytes = truncated.size.toLong(), sha256 = sha256Hex(truncated))
    server.enqueue(gzipResponse(truncated))
    var error =
      dataSource()
        .stagePoetBundle(truncatedEntry, setOf(25), stagingFile(), isCancelled = { false })
        .exceptionOrNull() as BundleException
    assertEquals(BundleException.Kind.PERMANENT, error.kind)
    assertFalse(stagingFile().exists())

    // Manifest count disagrees with the bundle content.
    val countMismatch =
      buildFixtureBundle(entryOverrides = { it.copy(poems = it.poems + 1) })
    server.enqueue(gzipResponse(countMismatch.gzBytes))
    error =
      dataSource()
        .stagePoetBundle(countMismatch.entry, setOf(25), stagingFile(), isCancelled = { false })
        .exceptionOrNull() as BundleException
    assertEquals(BundleException.Kind.PERMANENT, error.kind)

    // Unknown record type inside an otherwise well-formed bundle.
    val unknown =
      buildFixtureBundle(extraLines = listOf("""{"type":"summary","text":"خلاصه"}"""))
    server.enqueue(gzipResponse(unknown.gzBytes))
    error =
      dataSource()
        .stagePoetBundle(unknown.entry, setOf(25), stagingFile(), isCancelled = { false })
        .exceptionOrNull() as BundleException
    assertEquals(BundleException.Kind.PERMANENT, error.kind)
    assertTrue(tempDir.listFiles().orEmpty().isEmpty())
  }

  @Test
  fun stageRejectsMissingSelectionAndDuplicatePoemIds() = runBlocking {
    val fixture = buildFixtureBundle()
    server.enqueue(gzipResponse(fixture.gzBytes))
    var error =
      dataSource()
        .stagePoetBundle(fixture.entry, setOf(999), stagingFile(), isCancelled = { false })
        .exceptionOrNull() as BundleException
    assertEquals(BundleException.Kind.PERMANENT, error.kind)

    val duplicate =
      buildFixtureBundle(
        collections =
          listOf(
            FixtureCollection(25, "غزلیات", "ghazal", listOf(FixturePoem(100, "الف", "a", listOf("بیت")))),
            FixtureCollection(26, "رباعیات", "robai", listOf(FixturePoem(100, "ب", "b", listOf("بیت")))),
          ),
      )
    server.enqueue(gzipResponse(duplicate.gzBytes))
    error =
      dataSource()
        .stagePoetBundle(duplicate.entry, setOf(25, 26), stagingFile(), isCancelled = { false })
        .exceptionOrNull() as BundleException
    assertEquals(BundleException.Kind.PERMANENT, error.kind)
  }

  @Test
  fun stageRetriesBundle404ThenSucceedsAndExhaustsToTransient() = runBlocking {
    val fixture = buildFixtureBundle()
    server.enqueue(MockResponse().setResponseCode(404))
    server.enqueue(gzipResponse(fixture.gzBytes))

    val staged =
      dataSource(maxAttempts = 2)
        .stagePoetBundle(fixture.entry, setOf(25), stagingFile(), isCancelled = { false })
        .getOrThrow()
    assertEquals(2, staged.poems)
    assertEquals(2, server.requestCount)

    server.enqueue(MockResponse().setResponseCode(404))
    server.enqueue(MockResponse().setResponseCode(404))
    val error =
      dataSource(maxAttempts = 2)
        .stagePoetBundle(fixture.entry, setOf(25), stagingFile(), isCancelled = { false })
        .exceptionOrNull() as BundleException
    assertEquals(BundleException.Kind.TRANSIENT, error.kind)
    assertEquals(4, server.requestCount)
  }

  @Test
  fun stageTimesOutAsTransient() = runBlocking {
    val fixture = buildFixtureBundle()
    server.enqueue(
      gzipResponse(fixture.gzBytes).setBodyDelay(3, TimeUnit.SECONDS),
    )

    val error =
      dataSource(maxAttempts = 1, readTimeoutSeconds = 1)
        .stagePoetBundle(fixture.entry, setOf(25), stagingFile(), isCancelled = { false })
        .exceptionOrNull() as BundleException

    assertEquals(BundleException.Kind.TRANSIENT, error.kind)
    assertFalse(stagingFile().exists())
  }

  @Test
  fun stageCancellationCleansUpTempFiles() = runBlocking {
    val fixture = buildFixtureBundle()
    server.enqueue(gzipResponse(fixture.gzBytes))
    val checks = AtomicInteger(0)

    try {
      dataSource()
        .stagePoetBundle(
          fixture.entry,
          setOf(25),
          stagingFile(),
          // Allow the download checks, then cancel during filtering.
          isCancelled = { checks.incrementAndGet() > 3 },
        )
      fail("expected CancellationException")
    } catch (expected: CancellationException) {
      // expected
    }
    assertTrue(tempDir.listFiles().orEmpty().isEmpty())
  }

  @Test
  fun versionStoreRecordsReplacesAndSurvivesCorruption() {
    val store = FileBundleVersionStore(File(tempDir, "bundle"))
    val record =
      BundleVersionRecord(
        ganjoorPoetId = 2,
        slug = "hafez",
        schemaVersion = 1,
        format = "chameh-ndjson-gz-1",
        upstreamCommit = "0123456789abcdef0123456789abcdef01234567",
        license = "CC BY-NC-SA 4.0",
        attribution = "Ganjoor, https://ganjoor.net",
        sha256 = "a".repeat(64),
        downloadedBytes = 1234L,
        importedAtMillis = 42L,
      )
    assertNull(store.recordFor(2))
    store.record(record)
    assertEquals(record, store.recordFor(2))

    val newer = record.copy(sha256 = "b".repeat(64), importedAtMillis = 43L)
    store.record(newer)
    assertEquals(newer, store.recordFor(2))

    File(tempDir, "bundle/${FileBundleVersionStore.FILE_NAME}").writeText("corrupt")
    assertNull(store.recordFor(2))
    store.record(record)
    assertEquals(record, store.recordFor(2))
  }
}
