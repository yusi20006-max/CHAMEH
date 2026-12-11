package ir.chameh.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import ir.chameh.app.core.settings.AppVersionInfo
import ir.chameh.app.core.settings.ChamehViewModel
import ir.chameh.app.core.settings.PoetryFontSize
import ir.chameh.app.core.settings.ReadingLayout
import ir.chameh.app.core.settings.ReadingLayoutActions
import ir.chameh.app.core.settings.SettingsRepository
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.domain.repository.DownloadRepository
import ir.chameh.app.domain.repository.GanjoorRepository
import ir.chameh.app.domain.repository.LibraryRepository
import ir.chameh.app.navigation.AppNavigation
import ir.chameh.app.navigation.ChamehRoute

/**
 * Stateful root composable backed by [ChamehViewModel], [SettingsRepository], and
 * library/Ganjoor/download repositories.
 */
@Composable
fun ChamehApp(
  settingsRepository: SettingsRepository,
  libraryRepository: LibraryRepository? = null,
  ganjoorRepository: GanjoorRepository? = null,
  downloadRepository: DownloadRepository? = null,
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
  versionInfo: AppVersionInfo = AppVersionInfo.current(),
  startDestination: String = ChamehRoute.HOME,
) {
  val viewModel: ChamehViewModel =
    viewModel(factory = ChamehViewModel.Factory(settingsRepository = settingsRepository))
  val settings by viewModel.settings.collectAsStateWithLifecycle()

  ChamehAppContent(
    selectedTheme = settings.themeMode,
    onSelectTheme = viewModel::selectTheme,
    poetryFontSize = settings.poetryFontSize,
    onSelectPoetryFontSize = viewModel::selectPoetryFontSize,
    readingLayout =
      ReadingLayout(
        lineSpacing = settings.lineSpacing,
        verseSpacing = settings.verseSpacing,
        showVerseNumbers = settings.showVerseNumbers,
      ),
    readingLayoutActions =
      ReadingLayoutActions(
        onSelectLineSpacing = viewModel::selectLineSpacing,
        onSelectVerseSpacing = viewModel::selectVerseSpacing,
        onSetShowVerseNumbers = viewModel::setShowVerseNumbers,
      ),
    libraryRepository = libraryRepository,
    ganjoorRepository = ganjoorRepository,
    downloadRepository = downloadRepository,
    modifier = modifier,
    navController = navController,
    versionInfo = versionInfo,
    startDestination = startDestination,
  )
}

/**
 * Stateless root composable suitable for previews and deterministic UI tests.
 */
@Composable
fun ChamehAppContent(
  selectedTheme: ThemeMode,
  onSelectTheme: (ThemeMode) -> Unit,
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
  versionInfo: AppVersionInfo = AppVersionInfo.current(),
  libraryRepository: LibraryRepository? = null,
  ganjoorRepository: GanjoorRepository? = null,
  downloadRepository: DownloadRepository? = null,
  poetryFontSize: PoetryFontSize = PoetryFontSize.DEFAULT,
  onSelectPoetryFontSize: (PoetryFontSize) -> Unit = {},
  readingLayout: ReadingLayout = ReadingLayout(),
  readingLayoutActions: ReadingLayoutActions = ReadingLayoutActions(),
  startDestination: String = ChamehRoute.HOME,
) {
  ChamehTheme(themeMode = selectedTheme) {
    AppNavigation(
      selectedTheme = selectedTheme,
      onSelectTheme = onSelectTheme,
      modifier = modifier.fillMaxSize(),
      navController = navController,
      versionInfo = versionInfo,
      libraryRepository = libraryRepository,
      ganjoorRepository = ganjoorRepository,
      downloadRepository = downloadRepository,
      poetryFontSize = poetryFontSize,
      onSelectPoetryFontSize = onSelectPoetryFontSize,
      readingLayout = readingLayout,
      readingLayoutActions = readingLayoutActions,
      startDestination = startDestination,
    )
  }
}
