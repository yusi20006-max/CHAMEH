package ir.chameh.app

import android.app.Application
import ir.chameh.app.core.settings.DataStoreSettingsRepository
import ir.chameh.app.core.settings.SettingsRepository
import ir.chameh.app.core.settings.chamehSettingsDataStore
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.domain.repository.LibraryRepository

/**
 * Application entry point holding the lightweight offline dependency graph.
 *
 * Uses lazy manual construction instead of Hilt to keep the offline foundation small,
 * transparent, and free of extra annotation-processing complexity.
 */
class ChamehApplication : Application() {
  val settingsRepository: SettingsRepository by lazy {
    DataStoreSettingsRepository(dataStore = applicationContext.chamehSettingsDataStore)
  }

  val libraryDatabase: ChamehDatabase by lazy {
    DatabaseModule.getDatabase(applicationContext)
  }

  val libraryRepository: LibraryRepository by lazy {
    DatabaseModule.provideLibraryRepository(applicationContext)
  }
}
