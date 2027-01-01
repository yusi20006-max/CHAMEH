package ir.chameh.app

import ir.chameh.app.data.remote.GanjoorMappers
import ir.chameh.app.data.remote.GanjoorNetworkModule
import ir.chameh.app.data.remote.GanjoorRemoteDataSource
import ir.chameh.app.data.remote.GanjoorRepositoryImpl
import ir.chameh.app.data.remote.NetworkConnectivityChecker
import ir.chameh.app.domain.model.RemoteError
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GanjoorRemoteDataTest {

  private lateinit var server: MockWebServer

  @Before
  fun setUp() {
    server = MockWebServer()
    server.start()
  }

  @After
  fun tearDown() {
    server.shutdown()
  }

  private fun createRepository(
    connectivity: NetworkConnectivityChecker = NetworkConnectivityChecker { true },
    readTimeoutSeconds: Long = 2L,
  ): GanjoorRepositoryImpl {
    val client =
      GanjoorNetworkModule.createOkHttpClient(
        connectTimeoutSeconds = 1L,
        readTimeoutSeconds = readTimeoutSeconds,
        writeTimeoutSeconds = 1L,
        callTimeoutSeconds = 3L,
      )
    val api =
      GanjoorNetworkModule.createApiInternal(
        baseUrl = server.url("/").toString(),
        okHttpClient = client,
      )
    return GanjoorRepositoryImpl(
      remoteDataSource =
        GanjoorRemoteDataSource(
          api = api,
          connectivityChecker = connectivity,
        ),
    )
  }

  @Test
  fun productionBaseUrlRequiresHttps() {
    var thrown = false
    try {
      GanjoorNetworkModule.createGanjoorApi(baseUrl = "http://api.ganjoor.net/")
    } catch (_: IllegalArgumentException) {
      thrown = true
    }
    assertTrue(thrown)
  }

  @Test
  fun parsesPoetsCatalogWithOptionalFieldsInvalidIdsAndRelativeImages() = runTest {
    server.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setBody(
          """
          [
            {
              "id": 2,
              "name": "حافظ",
              "description": null,
              "fullUrl": "/hafez",
              "rootCatId": 24,
              "nickname": "حافظ شیرازی",
              "published": true,
              "imageUrl": "/api/ganjoor/poet/image/hafez.gif",
              "birthYearInLHijri": 727,
              "validBirthDate": true,
              "deathYearInLHijri": 792,
              "validDeathDate": true,
              "pinOrder": 1
            },
            {
              "id": 28,
              "name": "نیما یوشیج",
              "fullUrl": "/nima",
              "rootCatId": 500,
              "published": true,
              "birthYearInLHijri": 0,
              "validBirthDate": false,
              "deathYearInLHijri": 0,
              "validDeathDate": false
            },
            {
              "id": -1,
              "name": "نامعتبر",
              "rootCatId": 10,
              "published": true
            },
            {
              "id": 99,
              "name": "منتشرنشده",
              "rootCatId": 99,
              "published": false
            }
          ]
          """.trimIndent(),
        ),
    )

    val result = createRepository().fetchPoets()
    assertTrue(result.isSuccess)
    val poets = result.getOrThrow()
    assertEquals(2, poets.size)

    val hafez = poets[0]
    assertEquals(2, hafez.ganjoorId)
    assertEquals("حافظ", hafez.name)
    assertEquals(24, hafez.rootCatId)
    assertEquals("https://api.ganjoor.net/api/ganjoor/poet/image/hafez.gif", hafez.imageUrl)
    assertEquals(727, hafez.birthYearInLHijri)
    assertEquals(792, hafez.deathYearInLHijri)
    assertNull(hafez.description)

    val nima = poets[1]
    assertEquals("نیما یوشیج", nima.name)
    assertNull(nima.birthYearInLHijri)
    assertNull(nima.deathYearInLHijri)
    assertNull(nima.imageUrl)
  }

  @Test
  fun parsesPoetDetailWithCollectionsAndDirectRootPoems() = runTest {
    server.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setBody(
          """
          {
            "poet": {
              "id": 2,
              "name": "حافظ",
              "description": "خواجه شمس‌الدین محمد حافظ شیرازی",
              "fullUrl": "/hafez",
              "rootCatId": 24,
              "published": true,
              "birthYearInLHijri": 727,
              "validBirthDate": true,
              "deathYearInLHijri": 792,
              "validDeathDate": true
            },
            "cat": {
              "id": 24,
              "title": "دیوان حافظ",
              "fullUrl": "/hafez",
              "children": [
                { "id": 25, "title": "غزلیات", "urlSlug": "ghazal", "fullUrl": "/hafez/ghazal" },
                { "id": 26, "title": "رباعیات", "urlSlug": "robaee", "fullUrl": "/hafez/robaee" }
              ],
              "poems": [
                { "id": 9001, "title": "ساقی‌نامه", "urlSlug": "saghi", "fullUrl": "/hafez/saghi" }
              ]
            }
          }
          """.trimIndent(),
        ),
    )

    val detail = createRepository().fetchPoetDetail(2).getOrThrow()
    assertEquals("حافظ", detail.poet.name)
    assertEquals(3, detail.collections.size)
    assertEquals("غزلیات", detail.collections[0].title)
    assertEquals(25, detail.collections[0].ganjoorCatId)
    assertEquals("رباعیات", detail.collections[1].title)
    assertEquals(24, detail.collections[2].ganjoorCatId)
    assertTrue(detail.collections[2].isDirectRootPoems)
    assertEquals(1, detail.collections[2].directPoemCountHint)
  }

  @Test
  fun parsesCategoryBothWrappedAndUnwrappedAndRejectsInvalidIds() = runTest {
    server.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setBody(
          """
          {
            "id": 25,
            "title": "غزلیات",
            "urlSlug": "ghazal",
            "children": [],
            "poems": [
              { "id": 2130, "title": "غزل ۱", "urlSlug": "sh1", "excerpt": "الا یا ایها الساقی" }
            ]
          }
          """.trimIndent(),
        ),
    )

    val tree = createRepository().fetchCategory(25).getOrThrow()
    assertEquals(25, tree.ganjoorCatId)
    assertEquals("غزلیات", tree.title)
    assertEquals(1, tree.poems.size)
    assertEquals(2130, tree.poems.single().ganjoorId)

    val invalidResult = createRepository().fetchCategory(0)
    assertTrue(invalidResult.isFailure)
    assertTrue(invalidResult.exceptionOrNull() is RemoteError.MalformedPayload)
  }

  @Test
  fun parsesPersianPoemWithZwnjAndPairsClassicalVsFreeFormVerses() = runTest {
    val poemJson =
      """
      {
        "id": 2130,
        "title": "غزل ۱",
        "urlSlug": "sh1",
        "fullUrl": "/hafez/ghazal/sh1",
        "verses": [
          { "vOrder": 1, "versePosition": 0, "coupletIndex": 0, "text": "می‌خواهمت که از دل و جان" },
          { "vOrder": 2, "versePosition": 1, "coupletIndex": 0, "text": "در خاطرم همیشه بمانی" },
          { "vOrder": 3, "versePosition": 4, "coupletIndex": 1, "text": "تو را من چشم در راهم شباهنگام" }
        ]
      }
      """.trimIndent()
    server.enqueue(MockResponse().setResponseCode(200).setBody(poemJson))

    val poem = createRepository().fetchPoem(2130).getOrThrow()
    assertEquals(3, poem.verses.size)
    assertTrue(poem.verses[0].text.contains('\u200C'))

    val mapped = GanjoorMappers.mapVersesToImportInputs(poem.verses)
    assertEquals(2, mapped.size)
    assertEquals("می‌خواهمت که از دل و جان", mapped[0].firstHemistich)
    assertEquals("در خاطرم همیشه بمانی", mapped[0].secondHemistich)
    assertNull(mapped[1].firstHemistich)
    assertNull(mapped[1].secondHemistich)
    assertEquals("تو را من چشم در راهم شباهنگام", mapped[1].text)
  }

  @Test
  fun mapsMalformedJsonHttpErrorsTimeoutAndOfflineStatesCleanly() = runTest {
    // 1. Malformed JSON
    server.enqueue(MockResponse().setResponseCode(200).setBody("{bad json"))
    val malformed = createRepository().fetchPoets()
    assertTrue(malformed.exceptionOrNull() is RemoteError.MalformedPayload)

    // 2. HTTP 500
    server.enqueue(MockResponse().setResponseCode(500))
    val httpErr = createRepository().fetchPoets()
    val err = httpErr.exceptionOrNull() as RemoteError.HttpError
    assertEquals(500, err.code)

    // 3. Timeout
    server.enqueue(
      MockResponse()
        .setBody("[]")
        .setBodyDelay(3, TimeUnit.SECONDS),
    )
    val timeout = createRepository(readTimeoutSeconds = 1L).fetchPoets()
    assertTrue(timeout.exceptionOrNull() is RemoteError.Timeout)

    // 4. Incomplete truncated stream
    server.enqueue(
      MockResponse()
        .setBody("[{\"id\":1")
        .setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST),
    )
    val incomplete = createRepository().fetchPoets()
    assertTrue(incomplete.isFailure)

    // 5. Offline connectivity check
    val offline = createRepository(connectivity = NetworkConnectivityChecker { false }).fetchPoets()
    assertTrue(offline.exceptionOrNull() is RemoteError.Offline)
    assertEquals(4, server.requestCount)
  }

  @Test
  fun imageUrlsRequireHttpsOrUseTheTrustedRelativeApiPath() {
    assertEquals(
      "https://api.ganjoor.net/api/ganjoor/poet/image/hafez.gif",
      GanjoorMappers.resolveImageUrl("/api/ganjoor/poet/image/hafez.gif"),
    )
    assertEquals(
      "https://cdn.ganjoor.net/images/hafez.jpg",
      GanjoorMappers.resolveImageUrl("https://cdn.ganjoor.net/images/hafez.jpg"),
    )
    assertNull(GanjoorMappers.resolveImageUrl("http://cdn.ganjoor.net/images/hafez.jpg"))
    assertNull(GanjoorMappers.resolveImageUrl("ftp://cdn.ganjoor.net/images/hafez.jpg"))
    assertNull(GanjoorMappers.resolveImageUrl("javascript:alert(1)"))
    assertNull(GanjoorMappers.resolveImageUrl("https:///missing-host/image.jpg"))
  }

}
