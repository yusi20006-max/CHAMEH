package ir.chameh.app

import android.app.Application
import androidx.work.WorkManager
import ir.chameh.app.core.settings.DataStoreSettingsRepository
import ir.chameh.app.core.settings.SettingsRepository
import ir.chameh.app.core.settings.chamehSettingsDataStore
import ir.chameh.app.data.bundle.BundleNetworkModule
import ir.chameh.app.data.bundle.FileBundleVersionStore
import ir.chameh.app.data.download.DownloadRepositoryImpl
import ir.chameh.app.data.download.DownloadTaskExecutor
import ir.chameh.app.data.download.DownloadWorkerDependencyProvider
import ir.chameh.app.data.download.GanjoorImportPipeline
import ir.chameh.app.data.download.WorkManagerDownloadScheduler
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.remote.GanjoorNetworkModule
import ir.chameh.app.domain.repository.DownloadRepository
import ir.chameh.app.domain.repository.GanjoorRepository
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import kotlinx.coroutines.launch

/**
 * Application entry point holding the lightweight offline dependency graph.
 *
 * Uses lazy manual construction instead of Hilt to keep the offline foundation small,
 * transparent, and free of extra annotation-processing complexity.
 */
class ChamehApplication : Application(), DownloadWorkerDependencyProvider {

  private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val settingsRepository: SettingsRepository by lazy {
    DataStoreSettingsRepository(dataStore = applicationContext.chamehSettingsDataStore)
  }

  override val libraryDatabase: ChamehDatabase by lazy {
    DatabaseModule.getDatabase(applicationContext)
  }

  val libraryRepository: LibraryRepository by lazy {
    DatabaseModule.provideLibraryRepository(applicationContext)
  }

  val ganjoorRepository: GanjoorRepository by lazy {
    GanjoorNetworkModule.provideGanjoorRepository(applicationContext)
  }

  override val downloadTaskExecutor: DownloadTaskExecutor by lazy {
    GanjoorImportPipeline(
      cacheRootDir = applicationContext.cacheDir,
      database = libraryDatabase,
      ganjoorRepository = ganjoorRepository,
      libraryRepository = libraryRepository,
      // Null while CHAMEH_BUNDLE_DATA_ENABLED is false (default until the chameh-data release
      // is published and verified and activation is approved; issue #79). The Ganjoor API
      // remains the download source and fallback either way.
      bundleDataSource = BundleNetworkModule.provideBundleDataSource(),
      bundleVersionStore =
        FileBundleVersionStore(File(applicationContext.filesDir, "bundle")),
    )
  }

  val downloadRepository: DownloadRepository by lazy {
    DownloadRepositoryImpl(
      database = libraryDatabase,
      scheduler = WorkManagerDownloadScheduler(WorkManager.getInstance(applicationContext)),
    )
  }

  override fun onCreate() {
    super.onCreate()
    applicationScope.launch {
      try {
        downloadRepository.recoverInterruptedTasks()
      } catch (_: Exception) {
        // Non-fatal recovery check; database/WorkManager remain consistent.
      }
    }
  }
}
