package ir.chameh.app

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import ir.chameh.app.core.settings.DataStoreSettingsRepository
import ir.chameh.app.core.settings.LineSpacing
import ir.chameh.app.core.settings.VerseSpacing
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReadingPreferencesTest {

  @get:Rule val tempFolder = TemporaryFolder()

  private fun dataStore(scope: CoroutineScope, name: String, folder: File = tempFolder.newFolder()) =
    PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(folder, name) })

  @Test
  fun defaultsKeepTheExistingReaderLayout() = runTest {
    val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val settings = DataStoreSettingsRepository(dataStore(scope, "defaults.preferences_pb")).settings.first()
      assertEquals(LineSpacing.NORMAL, settings.lineSpacing)
      assertEquals(VerseSpacing.NORMAL, settings.verseSpacing)
      assertFalse(settings.showVerseNumbers)
      assertEquals(1.0f, settings.lineSpacing.multiplier)
      assertEquals(1.0f, settings.verseSpacing.multiplier)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun everyPresetIsSavedAndReadBack() = runTest {
    val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val repository = DataStoreSettingsRepository(dataStore(scope, "presets.preferences_pb"))
      LineSpacing.entries.forEach {
        repository.setLineSpacing(it)
        assertEquals(it, repository.settings.first().lineSpacing)
      }
      VerseSpacing.entries.forEach {
        repository.setVerseSpacing(it)
        assertEquals(it, repository.settings.first().verseSpacing)
      }
      repository.setShowVerseNumbers(true)
      assertTrue(repository.settings.first().showVerseNumbers)
      repository.setShowVerseNumbers(false)
      assertFalse(repository.settings.first().showVerseNumbers)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun settingsSurviveANewRepositoryOnTheSameFile() = runTest {
    val folder = tempFolder.newFolder()
    val firstScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val repository = DataStoreSettingsRepository(dataStore(firstScope, "restart.preferences_pb", folder))
      repository.setLineSpacing(LineSpacing.RELAXED)
      repository.setVerseSpacing(VerseSpacing.WIDE)
      repository.setShowVerseNumbers(true)
    } finally {
      firstScope.cancel()
    }

    val secondScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val reopened = DataStoreSettingsRepository(dataStore(secondScope, "restart.preferences_pb", folder))
      val settings = reopened.settings.first()
      assertEquals(LineSpacing.RELAXED, settings.lineSpacing)
      assertEquals(VerseSpacing.WIDE, settings.verseSpacing)
      assertTrue(settings.showVerseNumbers)
    } finally {
      secondScope.cancel()
    }
  }

  @Test
  fun unknownStoredValuesFallBackToDefaults() = runTest {
    val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
    try {
      val store = dataStore(scope, "unknown.preferences_pb")
      store.edit {
        it[DataStoreSettingsRepository.KEY_LINE_SPACING] = "not-a-preset"
        it[DataStoreSettingsRepository.KEY_VERSE_SPACING] = ""
      }
      val settings = DataStoreSettingsRepository(store).settings.first()
      assertEquals(LineSpacing.DEFAULT, settings.lineSpacing)
      assertEquals(VerseSpacing.DEFAULT, settings.verseSpacing)
    } finally {
      scope.cancel()
    }
  }
}
