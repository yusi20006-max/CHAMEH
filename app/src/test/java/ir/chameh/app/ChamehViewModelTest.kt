package ir.chameh.app

import ir.chameh.app.core.settings.AppSettings
import ir.chameh.app.core.settings.ChamehViewModel
import ir.chameh.app.core.settings.SettingsRepository
import ir.chameh.app.core.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChamehViewModelTest {

  private val testDispatcher = UnconfinedTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun selectThemeUpdatesStateFlowAndPersistsToRepository() = runTest(testDispatcher) {
    val fakeRepository = FakeSettingsRepository()
    val viewModel = ChamehViewModel(fakeRepository)

    val collectorJob = backgroundScope.launch { viewModel.settings.collect {} }

    assertEquals(ThemeMode.MINIMAL_WHITE, viewModel.settings.value.themeMode)

    ThemeMode.entries.forEach { mode ->
      viewModel.selectTheme(mode)
      assertEquals(mode, viewModel.settings.value.themeMode)
      assertEquals(mode, fakeRepository.lastSavedTheme)
    }

    collectorJob.cancel()
  }

  private class FakeSettingsRepository : SettingsRepository {
    private val state = MutableStateFlow(AppSettings())
    var lastSavedTheme: ThemeMode = ThemeMode.DEFAULT
      private set

    override val settings: Flow<AppSettings> = state.asStateFlow()

    override suspend fun setThemeMode(themeMode: ThemeMode) {
      lastSavedTheme = themeMode
      state.value = AppSettings(themeMode = themeMode)
    }
  }
}
