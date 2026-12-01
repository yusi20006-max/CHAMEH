package ir.chameh.app

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.core.settings.DataStoreSettingsRepository
import ir.chameh.app.core.settings.PoetryFontSize
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.CollectionImportBundle
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.PoemImportBundle
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.Verse
import ir.chameh.app.domain.model.VerseImportInput
import ir.chameh.app.domain.repository.LibraryRepository
import ir.chameh.app.features.poemreader.PoemReaderRoute
import ir.chameh.app.features.poemreader.PoemReaderUiState
import ir.chameh.app.features.poemreader.PoemReaderViewModel
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PoemReaderFeatureTest {

  @get:Rule val composeTestRule = createComposeRule()
  @get:Rule val tempFolder = TemporaryFolder()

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

  private fun awaitCondition(timeoutMillis: Long = 5_000L, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      if (condition()) return
      Thread.sleep(15)
    }
    shadowOf(Looper.getMainLooper()).idle()
    assertTrue("Timed out waiting for PoemReaderViewModel state", condition())
  }

  @Test
  fun classicalTwoHemistichPoemDisplaysCoupletsInAscendingPositionOrder() {
    val poemId =
      runBlocking {
        val result =
          repository.importPoetBundle(
            PoetImportBundle(
              name = "حافظ",
              slug = "hafez",
              collections =
                listOf(
                  CollectionImportBundle(
                    title = "غزلیات",
                    slug = "ghazaliat",
                    poems =
                      listOf(
                        PoemImportBundle(
                          title = "غزل شماره ۱",
                          slug = "ghazal-1",
                          verses =
                            listOf(
                              // Intentionally insert position 1 before position 0 to prove ORDER BY position ASC.
                              VerseImportInput(
                                position = 1,
                                text = "به بوی نافه‌ای کاخر صبا زان طره بگشاید / ز تاب جعد مشکینش چه خون افتاد در دل‌ها",
                                firstHemistich = "به بوی نافه‌ای کاخر صبا زان طره بگشاید",
                                secondHemistich = "ز تاب جعد مشکینش چه خون افتاد در دل‌ها",
                              ),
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
        repository.observePoemsByCollection(colId).first().single().id
      }

    val viewModel = PoemReaderViewModel(poemId = poemId, libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is PoemReaderUiState.Content }

    val state = viewModel.uiState.value as PoemReaderUiState.Content
    assertEquals(listOf(0, 1), state.verses.map { it.position })
    assertEquals("حافظ", state.poet?.name)
    assertEquals("غزلیات", state.collection?.title)

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        PoemReaderRoute(
          viewModel = viewModel,
          fontSize = PoetryFontSize.MEDIUM,
          onSelectFontSize = {},
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("poem_reader_poem_title").assertIsDisplayed()
    composeTestRule.onNodeWithTag("verse_couplet_0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("verse_first_0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("verse_second_0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("verse_couplet_1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("verse_free_0").assertDoesNotExist()
  }

  @Test
  fun freeFormNimaicPoemRendersVerseTextWithoutForcingTwoColumns() {
    val poemId =
      runBlocking {
        val result =
          repository.importPoetBundle(
            PoetImportBundle(
              name = "نیما یوشیج",
              slug = "nima",
              collections =
                listOf(
                  CollectionImportBundle(
                    title = "اشعار نیمایی",
                    slug = "nimaic",
                    poems =
                      listOf(
                        PoemImportBundle(
                          title = "آی آدم‌ها",
                          slug = "ay-adamha",
                          verses =
                            listOf(
                              VerseImportInput(
                                position = 0,
                                text = "آی آدم‌ها که بر ساحل نشسته شاد و خندانید",
                              ),
                              VerseImportInput(
                                position = 1,
                                text = "یک نفر در آب دارد می‌سپارد جان",
                              ),
                            ),
                        ),
                      ),
                  ),
                ),
            ),
          )
        val colId = repository.observeCollectionsByPoet(result.poetId).first().single().id
        repository.observePoemsByCollection(colId).first().single().id
      }

    val viewModel = PoemReaderViewModel(poemId = poemId, libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is PoemReaderUiState.Content }

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.DARK_LAPIS) {
        PoemReaderRoute(
          viewModel = viewModel,
          fontSize = PoetryFontSize.MEDIUM,
          onSelectFontSize = {},
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("verse_free_0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("verse_free_1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("verse_couplet_0").assertDoesNotExist()
    composeTestRule
      .onNodeWithText("آی آدم‌ها که بر ساحل نشسته شاد و خندانید")
      .assertIsDisplayed()
  }

  @Test
  fun emptyPoemAndMissingPoemShowClearPersianStates() {
    val emptyPoemId =
      runBlocking {
        val result =
          repository.importPoetBundle(
            PoetImportBundle(
              name = "رودکی",
              slug = "rudaki",
              collections =
                listOf(
                  CollectionImportBundle(
                    title = "دیوان",
                    slug = "divan",
                    poems = listOf(PoemImportBundle(title = "قطعه بدون متن", slug = "empty-poem")),
                  ),
                ),
            ),
          )
        val colId = repository.observeCollectionsByPoet(result.poetId).first().single().id
        repository.observePoemsByCollection(colId).first().single().id
      }

    val emptyVm = PoemReaderViewModel(poemId = emptyPoemId, libraryRepository = repository)
    awaitCondition { emptyVm.uiState.value is PoemReaderUiState.Empty }

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.DARK_GREEN) {
        PoemReaderRoute(
          viewModel = emptyVm,
          fontSize = PoetryFontSize.MEDIUM,
          onSelectFontSize = {},
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("poem_reader_empty_state").assertIsDisplayed()
    composeTestRule.onNodeWithText("متن شعر در دسترس نیست").assertIsDisplayed()

    val missingVm = PoemReaderViewModel(poemId = 888_888L, libraryRepository = repository)
    awaitCondition { missingVm.uiState.value is PoemReaderUiState.NotFound }
    assertEquals(PoemReaderUiState.NotFound, missingVm.uiState.value)
  }

  @Test
  fun fontSizeControlsApplyImmediatelyAcrossAllLevels() {
    val poemId =
      runBlocking {
        val result =
          repository.importPoetBundle(
            PoetImportBundle(
              name = "سهراب سپهری",
              slug = "sohrab",
              collections =
                listOf(
                  CollectionImportBundle(
                    title = "هشت کتاب",
                    slug = "hasht-ketab",
                    poems =
                      listOf(
                        PoemImportBundle(
                          title = "صدای پای آب",
                          slug = "sedaye-paye-ab",
                          verses = listOf(VerseImportInput(position = 0, text = "اهل کاشانم")),
                        ),
                      ),
                  ),
                ),
            ),
          )
        val colId = repository.observeCollectionsByPoet(result.poetId).first().single().id
        repository.observePoemsByCollection(colId).first().single().id
      }

    val viewModel = PoemReaderViewModel(poemId = poemId, libraryRepository = repository)
    awaitCondition { viewModel.uiState.value is PoemReaderUiState.Content }

    var selectedFontSize by mutableStateOf(PoetryFontSize.MEDIUM)

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.CHEERFUL_SOFT) {
        PoemReaderRoute(
          viewModel = viewModel,
          fontSize = selectedFontSize,
          onSelectFontSize = { selectedFontSize = it },
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    // Panel starts hidden to stay unobtrusive during reading.
    composeTestRule.onNodeWithTag("reader_font_size_panel").assertDoesNotExist()

    // Open font controls and switch through every supported preset.
    composeTestRule.onNodeWithTag("reader_font_size_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("reader_font_size_panel").assertIsDisplayed()

    PoetryFontSize.entries.forEach { preset ->
      composeTestRule.onNodeWithTag("font_size_option_${preset.id}").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("font_size_option_${preset.id}").assertIsSelected()
      assertEquals(preset, selectedFontSize)
    }
  }

  @Test
  fun poemReaderHandlesRepositoryErrorAndRetriesCleanly() {
    var shouldFail = true
    val failingRepo =
      object : LibraryRepository by repository {
        override fun observePoemById(poemId: Long): Flow<Poem?> = flow {
          if (shouldFail) throw IOException("simulated poem failure")
          emit(null)
        }

        override fun observeVersesByPoem(poemId: Long): Flow<List<Verse>> = flow {
          if (shouldFail) throw IOException("simulated verses failure")
          emit(emptyList())
        }
      }

    val viewModel = PoemReaderViewModel(poemId = 1L, libraryRepository = failingRepo)
    awaitCondition { viewModel.uiState.value is PoemReaderUiState.Error }

    composeTestRule.setContent {
      ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
        PoemReaderRoute(
          viewModel = viewModel,
          fontSize = PoetryFontSize.MEDIUM,
          onSelectFontSize = {},
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("poem_reader_error_state").assertIsDisplayed()
    composeTestRule.onNodeWithText("خطا در بارگذاری شعر").assertIsDisplayed()

    shouldFail = false
    composeTestRule.onNodeWithTag("poem_reader_error_state_retry").performClick()
    awaitCondition { viewModel.uiState.value is PoemReaderUiState.NotFound }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("poem_reader_not_found_state").assertIsDisplayed()
  }

  @Test
  fun poetryFontSizePersistsInDataStoreAcrossRestarts() = runTest {
    val file = File(tempFolder.newFolder(), "reader_font_settings.preferences_pb")

    val firstScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val ds1 = PreferenceDataStoreFactory.create(scope = firstScope, produceFile = { file })
      val repo1 = DataStoreSettingsRepository(ds1)
      assertEquals(PoetryFontSize.MEDIUM, repo1.settings.first().poetryFontSize)

      repo1.setPoetryFontSize(PoetryFontSize.LARGE)
      assertEquals(PoetryFontSize.LARGE, repo1.settings.first().poetryFontSize)
    } finally {
      firstScope.cancel()
      testScheduler.advanceUntilIdle()
    }

    val secondScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val ds2 = PreferenceDataStoreFactory.create(scope = secondScope, produceFile = { file })
      val repo2 = DataStoreSettingsRepository(ds2)
      assertEquals(PoetryFontSize.LARGE, repo2.settings.first().poetryFontSize)
    } finally {
      secondScope.cancel()
    }
  }
}
