package ir.chameh.app

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Poet
import kotlinx.coroutines.runBlocking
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
class BookmarksNavigationTest {

  private val composeTestRule = createComposeRule()

  private lateinit var database: ChamehDatabase
  private lateinit var repository: LibraryRepositoryImpl
  private var poemId = 0L

  // The database rule is the outer rule, so Room is closed only after the Compose tree is gone.
  private val databaseRule =
    object : ExternalResource() {
      override fun before() = setUp()

      override fun after() = database.close()
    }

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(databaseRule).around(composeTestRule)

  private fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database = DatabaseModule.createInMemoryDatabase(context)
    repository = LibraryRepositoryImpl(database = database, clock = { 1_700_000_000_000L })
    runBlocking {
      val poetId =
        repository.insertPoet(Poet(name = "حافظ", normalizedName = "", slug = "nav-poet", sortOrder = 1))
      val collectionId =
        repository.insertCollection(
          Collection(poetId = poetId, title = "غزلیات", normalizedTitle = "", sortOrder = 1, slug = "nav-col"),
        )
      poemId =
        repository.insertPoem(
          Poem(collectionId = collectionId, title = "غزل ۱", normalizedTitle = "", sortOrder = 1, slug = "nav-poem"),
        )
      repository.addBookmark(poemId)
    }
  }

  private fun awaitTag(tag: String, timeoutMillis: Long = 10_000L) {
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
  fun homeToSavedPoemsToReaderAndBackReflectsRemovedBookmark() {
    composeTestRule.setContent {
      ChamehAppContent(
        selectedTheme = ThemeMode.MINIMAL_WHITE,
        onSelectTheme = {},
        libraryRepository = repository,
      )
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_bookmarks_button").performClick()
    awaitTag("bookmarks_screen")
    awaitTag("bookmark_item_$poemId")

    composeTestRule.onNodeWithTag("bookmark_item_$poemId").performClick()
    awaitTag("poem_reader_screen")
    awaitTag("reader_bookmark_button")

    // Remove the bookmark from the reader, then return to the saved-poems list.
    composeTestRule.onNodeWithTag("reader_bookmark_button").performClick()
    awaitTag("top_bar_back_button")
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    awaitTag("bookmarks_screen")
    composeTestRule.onNodeWithText("هنوز شعری ذخیره نشده است").assertIsDisplayed()

    // Back to Home.
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    awaitTag("home_screen")
  }
}
