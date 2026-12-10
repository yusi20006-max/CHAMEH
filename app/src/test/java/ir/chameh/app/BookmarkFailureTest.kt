package ir.chameh.app

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.core.settings.PoetryFontSize
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.features.poemreader.PoemReaderScreen
import ir.chameh.app.features.poemreader.PoemReaderUiState
import ir.chameh.app.features.poemreader.PoemReaderViewModel
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookmarkFailureTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var database: ChamehDatabase
  private lateinit var repository: LibraryRepositoryImpl

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database = DatabaseModule.createInMemoryDatabase(context)
    repository = LibraryRepositoryImpl(database = database, clock = { 1_700_000_000_000L })
  }

  @After
  fun tearDown() {
    database.close()
  }

  private fun awaitCondition(timeoutMillis: Long = 10_000L, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      if (condition()) return
      Thread.sleep(15)
    }
    shadowOf(Looper.getMainLooper()).idle()
    assertTrue("Timed out waiting for bookmarkFailed state", condition())
  }

  @Test
  fun failedWriteSetsFailureFlagAndKeepsPoemUnbookmarked() {
    val viewModel = PoemReaderViewModel(poemId = 404L, libraryRepository = repository)
    assertFalse(viewModel.bookmarkFailed.value)

    viewModel.toggleBookmark()
    awaitCondition { viewModel.bookmarkFailed.value }
    assertFalse(viewModel.isBookmarked.value)

    viewModel.consumeBookmarkFailure()
    assertFalse(viewModel.bookmarkFailed.value)
  }

  @Test
  fun failureMessageIsShownAndAcknowledged() {
    var acknowledged = false
    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        PoemReaderScreen(
          uiState = PoemReaderUiState.Loading,
          fontSize = PoetryFontSize.MEDIUM,
          onSelectFontSize = {},
          onRetry = {},
          onNavigateBack = {},
          bookmarkFailed = true,
          onBookmarkFailureShown = { acknowledged = true },
        )
      }
    }
    composeTestRule.onNodeWithText("ذخیره‌سازی انجام نشد. دوباره تلاش کنید.").assertIsDisplayed()
    composeTestRule.mainClock.advanceTimeBy(10_000L)
    composeTestRule.waitForIdle()
    assertTrue(acknowledged)
  }
}
