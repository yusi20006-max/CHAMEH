package ir.chameh.app

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import ir.chameh.app.core.settings.DataStoreSettingsRepository
import ir.chameh.app.core.ui.theme.ThemeMode
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsRepositoryTest {

  @get:Rule val tempFolder = TemporaryFolder()

  @Test
  fun emitsDefaultThemeWhenPreferenceStoreIsEmpty() = runTest {
    val dataStoreScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val file = File(tempFolder.newFolder(), "empty_settings.preferences_pb")
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = dataStoreScope,
          produceFile = { file },
        )
      val repository = DataStoreSettingsRepository(dataStore)

      val settings = repository.settings.first()
      assertEquals(ThemeMode.MINIMAL_WHITE, settings.themeMode)
    } finally {
      dataStoreScope.cancel()
    }
  }

  @Test
  fun savesAndReadsEverySupportedTheme() = runTest {
    val dataStoreScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val file = File(tempFolder.newFolder(), "all_themes.preferences_pb")
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = dataStoreScope,
          produceFile = { file },
        )
      val repository = DataStoreSettingsRepository(dataStore)

      ThemeMode.entries.forEach { expectedTheme ->
        repository.setThemeMode(expectedTheme)
        val persisted = repository.settings.first()
        assertEquals(expectedTheme, persisted.themeMode)
      }
    } finally {
      dataStoreScope.cancel()
    }
  }

  @Test
  fun persistsThemeAcrossSimulatedAppRestart() = runTest {
    val storeDir = tempFolder.newFolder()
    val file = File(storeDir, "restart_settings.preferences_pb")

    // First app session: user selects Dark Lapis.
    val firstScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val firstDataStore =
        PreferenceDataStoreFactory.create(
          scope = firstScope,
          produceFile = { file },
        )
      val firstRepo = DataStoreSettingsRepository(firstDataStore)
      firstRepo.setThemeMode(ThemeMode.DARK_LAPIS)
      assertEquals(ThemeMode.DARK_LAPIS, firstRepo.settings.first().themeMode)
    } finally {
      firstScope.cancel()
      testScheduler.advanceUntilIdle()
    }

    // Second app session: fresh DataStore instance reading the same file on disk.
    val secondScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val secondDataStore =
        PreferenceDataStoreFactory.create(
          scope = secondScope,
          produceFile = { file },
        )
      val secondRepo = DataStoreSettingsRepository(secondDataStore)
      assertEquals(ThemeMode.DARK_LAPIS, secondRepo.settings.first().themeMode)
    } finally {
      secondScope.cancel()
    }
  }

  @Test
  fun fallsBackToMinimalWhiteWhenUnknownThemeIdIsStored() = runTest {
    val dataStoreScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val file = File(tempFolder.newFolder(), "corrupted_theme.preferences_pb")
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = dataStoreScope,
          produceFile = { file },
        )
      dataStore.edit { prefs ->
        prefs[DataStoreSettingsRepository.KEY_THEME_MODE] = "legacy_invalid_id"
      }

      val repository = DataStoreSettingsRepository(dataStore)
      assertEquals(ThemeMode.MINIMAL_WHITE, repository.settings.first().themeMode)
    } finally {
      dataStoreScope.cancel()
    }
  }
}
