package ir.chameh.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ir.chameh.app.core.settings.DataStoreSettingsRepository
import ir.chameh.app.core.settings.SettingsRepository
import ir.chameh.app.core.settings.chamehSettingsDataStore
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.domain.repository.LibraryRepository

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val chamehApp = application as? ChamehApplication
    val settingsRepository: SettingsRepository =
      chamehApp?.settingsRepository
        ?: DataStoreSettingsRepository(applicationContext.chamehSettingsDataStore)
    val libraryRepository: LibraryRepository =
      chamehApp?.libraryRepository
        ?: DatabaseModule.provideLibraryRepository(applicationContext)

    val ganjoorRepository = chamehApp?.ganjoorRepository
    val downloadRepository = chamehApp?.downloadRepository

    setContent {
      ChamehApp(
        settingsRepository = settingsRepository,
        libraryRepository = libraryRepository,
        ganjoorRepository = ganjoorRepository,
        downloadRepository = downloadRepository,
      )
    }
  }
}
