package ir.chameh.app

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.components.formatPoetLifespan
import ir.chameh.app.components.isValidImageUrl
import ir.chameh.app.components.toPersianDigits
import ir.chameh.app.core.settings.PoetryFontSize
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.core.ui.theme.paletteFor
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.CollectionImportBundle
import ir.chameh.app.domain.model.PoemImportBundle
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.VerseImportInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage3NavigationAndThemeTest {

  private lateinit var database: ChamehDatabase
  private lateinit var repository: LibraryRepositoryImpl

  private val composeTestRule = createComposeRule()

  // Outer database rule guarantees Compose disposes and cancels Room Flow collectors
  // before database.close() runs.
  private val databaseRule =
    object : ExternalResource() {
      override fun before() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = DatabaseModule.createInMemoryDatabase(context)
        repository = LibraryRepositoryImpl(database = database, clock = { 1_700_000_000_000L })
      }

      override fun after() {
        database.close()
      }
    }

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(databaseRule).around(composeTestRule)

  private fun awaitTag(tag: String, timeoutMillis: Long = 5_000L) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      composeTestRule.mainClock.advanceTimeBy(50L)
      if (composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
        composeTestRule.mainClock.advanceTimeBy(250L)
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
  fun fullEndToEndNavigationFromHomeToReaderAndBackPreservesBackStack() {
    val ids =
      runBlocking {
        val result =
          repository.importPoetBundle(
            PoetImportBundle(
              name = "حافظ",
              slug = "hafez",
              birthYear = 726,
              deathYear = 792,
              collections =
                listOf(
                  CollectionImportBundle(
                    title = "غزلیات",
                    slug = "ghazaliat",
                    poems =
                      listOf(
                        PoemImportBundle(
                          title = "غزل اول",
                          slug = "ghazal-1",
                          verses =
                            listOf(
                              VerseImportInput(
                                position = 0,
                                text = "الا یا ایها الساقی ادر کاسا و ناولها / که عشق آسان نمود اول ولی افتاد مشکل‌ها",
                                firstHemistich = "الا یا ایها الساقی ادر کاسا و ناولها",
                                secondHemistich = "که عشق آسان نمود اول ولی افتاد مشکل‌ها",
                              ),
                            ),
                        ),
                      ),
                  ),
                ),
            ),
          )
        val colId = repository.observeCollectionsByPoet(result.poetId).first().single().id
        val poemId = repository.observePoemsByCollection(colId).first().single().id
        Triple(result.poetId, colId, poemId)
      }
    val (poetId, collectionId, poemId) = ids

    var fontSize by mutableStateOf(PoetryFontSize.DEFAULT)

    composeTestRule.setContent {
      ChamehAppContent(
        selectedTheme = ThemeMode.DEFAULT,
        onSelectTheme = {},
        libraryRepository = repository,
        poetryFontSize = fontSize,
        onSelectPoetryFontSize = { fontSize = it },
      )
    }

    // 1. Home shows live library stats and opens Poets.
    awaitTag("home_library_ready_card")
    composeTestRule.onNodeWithText("۱ شاعر • ۱ مجموعه • ۱ شعر").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_open_poets_button").performScrollTo().performClick()

    // 2. Poets -> Poet Detail
    awaitTag("poet_item_$poetId")
    composeTestRule.onNodeWithTag("poet_item_$poetId").performClick()

    // 3. Poet Detail -> Collection Poems
    awaitTag("collection_item_$collectionId")
    composeTestRule.onNodeWithTag("collection_item_$collectionId").performClick()

    // 4. Collection Poems -> Poem Reader
    awaitTag("poem_item_$poemId")
    composeTestRule.onNodeWithTag("poem_item_$poemId").performClick()

    // 5. Poem Reader shows classical couplet
    awaitTag("verse_couplet_0")
    composeTestRule.onNodeWithText("الا یا ایها الساقی ادر کاسا و ناولها").assertIsDisplayed()

    // 6. Back -> Collection Poems
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    awaitTag("collection_poems_screen")
    composeTestRule.onNodeWithTag("poem_item_$poemId").assertIsDisplayed()

    // 7. Back -> Poet Detail
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    awaitTag("poet_detail_screen")
    composeTestRule.onNodeWithTag("collection_item_$collectionId").assertIsDisplayed()

    // 8. Back -> Poets
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    awaitTag("poets_screen")
    composeTestRule.onNodeWithTag("poet_item_$poetId").assertIsDisplayed()

    // 9. Back -> Home
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    awaitTag("home_screen")
  }

  @Test
  fun allFourThemesAndRtlApplyConsistentlyOnPoetsScreen() {
    var activeTheme by mutableStateOf(ThemeMode.MINIMAL_WHITE)
    var observedDirection: LayoutDirection? = null
    var observedBackground = paletteFor(ThemeMode.MINIMAL_WHITE).background

    composeTestRule.setContent {
      ChamehAppContent(
        selectedTheme = activeTheme,
        onSelectTheme = { activeTheme = it },
        libraryRepository = repository,
      )
      ChamehTheme(themeMode = activeTheme) {
        observedDirection = LocalLayoutDirection.current
        observedBackground = ChamehTheme.colors.background
      }
    }

    ThemeMode.entries.forEach { mode ->
      activeTheme = mode
      composeTestRule.waitForIdle()
      assertEquals(LayoutDirection.Rtl, observedDirection)
      assertEquals(paletteFor(mode).background, observedBackground)
    }
  }

  @Test
  fun persianFormattersAndImageUrlValidationHandleEdgeCases() {
    assertEquals("۱۳۹۵", 1395.toPersianDigits())
    assertEquals("غزل ۱۲", "غزل 12".toPersianDigits())

    assertEquals("۷۲۶ – ۷۹۲", formatPoetLifespan(726, 792, "زادهٔ", "درگذشت"))
    assertEquals("زادهٔ ۵۳۵", formatPoetLifespan(535, null, "زادهٔ", "درگذشت"))
    assertEquals("درگذشت ۶۷۲", formatPoetLifespan(null, 672, "زادهٔ", "درگذشت"))
    assertNull(formatPoetLifespan(null, null, "زادهٔ", "درگذشت"))

    assertTrue(isValidImageUrl("https://example.com/hafez.jpg"))
    assertTrue(isValidImageUrl("http://cdn.example.ir/poet.png"))
    assertTrue(isValidImageUrl("file:///storage/emulated/0/poet.jpg"))
    assertFalse(isValidImageUrl(null))
    assertFalse(isValidImageUrl("   "))
    assertFalse(isValidImageUrl("not-a-url"))
    assertFalse(isValidImageUrl("javascript:alert(1)"))
  }
}
