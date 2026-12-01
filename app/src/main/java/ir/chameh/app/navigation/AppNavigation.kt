package ir.chameh.app.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ir.chameh.app.core.settings.AppVersionInfo
import ir.chameh.app.core.settings.PoetryFontSize
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.domain.model.LibraryStats
import ir.chameh.app.domain.repository.LibraryRepository
import ir.chameh.app.features.about.AboutScreen
import ir.chameh.app.features.collectionpoems.CollectionPoemsRoute
import ir.chameh.app.features.collectionpoems.CollectionPoemsScreen
import ir.chameh.app.features.collectionpoems.CollectionPoemsUiState
import ir.chameh.app.features.collectionpoems.CollectionPoemsViewModel
import ir.chameh.app.features.home.HomeScreen
import ir.chameh.app.features.poetdetail.PoetDetailRoute
import ir.chameh.app.features.poetdetail.PoetDetailScreen
import ir.chameh.app.features.poetdetail.PoetDetailUiState
import ir.chameh.app.features.poetdetail.PoetDetailViewModel
import ir.chameh.app.features.poemreader.PoemReaderRoute
import ir.chameh.app.features.poemreader.PoemReaderScreen
import ir.chameh.app.features.poemreader.PoemReaderUiState
import ir.chameh.app.features.poemreader.PoemReaderViewModel
import ir.chameh.app.features.poets.PoetsRoute
import ir.chameh.app.features.poets.PoetsScreen
import ir.chameh.app.features.poets.PoetsUiState
import ir.chameh.app.features.poets.PoetsViewModel
import ir.chameh.app.features.settings.SettingsScreen

/**
 * Navigation destination routes for Chameh.
 */
object ChamehRoute {
  const val HOME = "home"
  const val POETS = "poets"
  const val POET_ID_ARG = "poetId"
  const val POET_DETAIL = "poet/{$POET_ID_ARG}"
  const val COLLECTION_ID_ARG = "collectionId"
  const val COLLECTION_POEMS = "collection/{$COLLECTION_ID_ARG}"
  const val POEM_ID_ARG = "poemId"
  const val POEM_READER = "poem/{$POEM_ID_ARG}"
  const val SETTINGS = "settings"
  const val ABOUT = "about"

  fun poetDetail(poetId: Long): String = "poet/$poetId"

  fun collectionPoems(collectionId: Long): String = "collection/$collectionId"

  fun poemReader(poemId: Long): String = "poem/$poemId"
}

private const val TRANSITION_DURATION_MS = 160

/**
 * Root navigation graph for Chameh.
 *
 * Uses stable Long database IDs for library destinations and single-top navigation
 * where appropriate to keep the Android back stack predictable.
 */
@Composable
fun AppNavigation(
  selectedTheme: ThemeMode,
  onSelectTheme: (ThemeMode) -> Unit,
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
  versionInfo: AppVersionInfo = AppVersionInfo.current(),
  libraryRepository: LibraryRepository? = null,
  poetryFontSize: PoetryFontSize = PoetryFontSize.DEFAULT,
  onSelectPoetryFontSize: (PoetryFontSize) -> Unit = {},
  startDestination: String = ChamehRoute.HOME,
) {
  NavHost(
    navController = navController,
    startDestination = startDestination,
    modifier = modifier,
    enterTransition = { fadeIn(animationSpec = tween(TRANSITION_DURATION_MS)) },
    exitTransition = { fadeOut(animationSpec = tween(TRANSITION_DURATION_MS)) },
    popEnterTransition = { EnterTransition.None },
    popExitTransition = { ExitTransition.None },
  ) {
    composable(route = ChamehRoute.HOME) {
      val stats =
        if (libraryRepository != null) {
          val collected by
            libraryRepository
              .observeLibraryStats()
              .collectAsStateWithLifecycle(initialValue = LibraryStats())
          collected
        } else {
          LibraryStats()
        }

      HomeScreen(
        libraryStats = stats,
        onOpenPoets = {
          navController.navigate(ChamehRoute.POETS) {
            launchSingleTop = true
          }
        },
        onOpenSettings = {
          navController.navigate(ChamehRoute.SETTINGS) {
            launchSingleTop = true
          }
        },
      )
    }

    composable(route = ChamehRoute.POETS) {
      if (libraryRepository != null) {
        val poetsViewModel: PoetsViewModel =
          viewModel(factory = PoetsViewModel.Factory(libraryRepository = libraryRepository))
        PoetsRoute(
          viewModel = poetsViewModel,
          onPoetClick = { poetId ->
            navController.navigate(ChamehRoute.poetDetail(poetId)) {
              launchSingleTop = true
            }
          },
          onNavigateBack = { navController.popBackStack() },
        )
      } else {
        PoetsScreen(
          uiState = PoetsUiState.Empty,
          onPoetClick = {},
          onLoadMore = {},
          onRetry = {},
          onNavigateBack = { navController.popBackStack() },
        )
      }
    }

    composable(
      route = ChamehRoute.POET_DETAIL,
      arguments = listOf(navArgument(ChamehRoute.POET_ID_ARG) { type = NavType.LongType }),
    ) { backStackEntry ->
      val poetId = backStackEntry.arguments?.getLong(ChamehRoute.POET_ID_ARG) ?: -1L
      if (libraryRepository != null) {
        val poetDetailViewModel: PoetDetailViewModel =
          viewModel(
            key = "poet_detail_$poetId",
            factory =
              PoetDetailViewModel.Factory(
                poetId = poetId,
                libraryRepository = libraryRepository,
              ),
          )
        PoetDetailRoute(
          viewModel = poetDetailViewModel,
          onCollectionClick = { collectionId ->
            navController.navigate(ChamehRoute.collectionPoems(collectionId)) {
              launchSingleTop = true
            }
          },
          onNavigateBack = { navController.popBackStack() },
        )
      } else {
        PoetDetailScreen(
          uiState = PoetDetailUiState.NotFound,
          onCollectionClick = {},
          onRetry = {},
          onNavigateBack = { navController.popBackStack() },
        )
      }
    }

    composable(
      route = ChamehRoute.COLLECTION_POEMS,
      arguments = listOf(navArgument(ChamehRoute.COLLECTION_ID_ARG) { type = NavType.LongType }),
    ) { backStackEntry ->
      val collectionId = backStackEntry.arguments?.getLong(ChamehRoute.COLLECTION_ID_ARG) ?: -1L
      if (libraryRepository != null) {
        val collectionPoemsViewModel: CollectionPoemsViewModel =
          viewModel(
            key = "collection_poems_$collectionId",
            factory =
              CollectionPoemsViewModel.Factory(
                collectionId = collectionId,
                libraryRepository = libraryRepository,
              ),
          )
        CollectionPoemsRoute(
          viewModel = collectionPoemsViewModel,
          onPoemClick = { poemId ->
            navController.navigate(ChamehRoute.poemReader(poemId)) {
              launchSingleTop = true
            }
          },
          onNavigateBack = { navController.popBackStack() },
        )
      } else {
        CollectionPoemsScreen(
          uiState = CollectionPoemsUiState.NotFound,
          onPoemClick = {},
          onLoadMore = {},
          onRetry = {},
          onNavigateBack = { navController.popBackStack() },
        )
      }
    }

    composable(
      route = ChamehRoute.POEM_READER,
      arguments = listOf(navArgument(ChamehRoute.POEM_ID_ARG) { type = NavType.LongType }),
    ) { backStackEntry ->
      val poemId = backStackEntry.arguments?.getLong(ChamehRoute.POEM_ID_ARG) ?: -1L
      if (libraryRepository != null) {
        val poemReaderViewModel: PoemReaderViewModel =
          viewModel(
            key = "poem_reader_$poemId",
            factory =
              PoemReaderViewModel.Factory(
                poemId = poemId,
                libraryRepository = libraryRepository,
              ),
          )
        PoemReaderRoute(
          viewModel = poemReaderViewModel,
          fontSize = poetryFontSize,
          onSelectFontSize = onSelectPoetryFontSize,
          onNavigateBack = { navController.popBackStack() },
        )
      } else {
        PoemReaderScreen(
          uiState = PoemReaderUiState.NotFound,
          fontSize = poetryFontSize,
          onSelectFontSize = onSelectPoetryFontSize,
          onRetry = {},
          onNavigateBack = { navController.popBackStack() },
        )
      }
    }

    composable(route = ChamehRoute.SETTINGS) {
      SettingsScreen(
        selectedTheme = selectedTheme,
        onSelectTheme = onSelectTheme,
        onNavigateBack = { navController.popBackStack() },
        onOpenAbout = {
          navController.navigate(ChamehRoute.ABOUT) {
            launchSingleTop = true
          }
        },
        versionInfo = versionInfo,
      )
    }

    composable(route = ChamehRoute.ABOUT) {
      AboutScreen(
        onNavigateBack = { navController.popBackStack() },
        versionInfo = versionInfo,
      )
    }
  }
}
