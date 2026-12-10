package ir.chameh.app.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ir.chameh.app.core.ui.theme.ThemeMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private const val SETTINGS_DATASTORE_NAME = "chameh_settings"

val Context.chamehSettingsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = SETTINGS_DATASTORE_NAME)

interface SettingsRepository {
  val settings: Flow<AppSettings>

  suspend fun setThemeMode(themeMode: ThemeMode)

  suspend fun setPoetryFontSize(fontSize: PoetryFontSize) {}

  suspend fun setLineSpacing(lineSpacing: LineSpacing) {}

  suspend fun setVerseSpacing(verseSpacing: VerseSpacing) {}

  suspend fun setShowVerseNumbers(show: Boolean) {}
}

/**
 * DataStore Preferences-backed implementation of [SettingsRepository].
 *
 * Safely falls back to [ThemeMode.DEFAULT] if no preference has been saved yet,
 * if a stored value is unrecognized, or if an [IOException] occurs while reading.
 */
class DataStoreSettingsRepository(
  private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

  override val settings: Flow<AppSettings> =
    dataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { preferences ->
        val savedThemeId = preferences[KEY_THEME_MODE]
        val savedFontSizeId = preferences[KEY_POETRY_FONT_SIZE]
        AppSettings(
          themeMode = ThemeMode.fromId(savedThemeId),
          poetryFontSize = PoetryFontSize.fromId(savedFontSizeId),
          lineSpacing = LineSpacing.fromId(preferences[KEY_LINE_SPACING]),
          verseSpacing = VerseSpacing.fromId(preferences[KEY_VERSE_SPACING]),
          showVerseNumbers = preferences[KEY_SHOW_VERSE_NUMBERS] ?: false,
        )
      }

  override suspend fun setThemeMode(themeMode: ThemeMode) {
    dataStore.edit { preferences ->
      preferences[KEY_THEME_MODE] = themeMode.id
    }
  }

  override suspend fun setPoetryFontSize(fontSize: PoetryFontSize) {
    dataStore.edit { preferences ->
      preferences[KEY_POETRY_FONT_SIZE] = fontSize.id
    }
  }

  override suspend fun setLineSpacing(lineSpacing: LineSpacing) {
    dataStore.edit { preferences -> preferences[KEY_LINE_SPACING] = lineSpacing.id }
  }

  override suspend fun setVerseSpacing(verseSpacing: VerseSpacing) {
    dataStore.edit { preferences -> preferences[KEY_VERSE_SPACING] = verseSpacing.id }
  }

  override suspend fun setShowVerseNumbers(show: Boolean) {
    dataStore.edit { preferences -> preferences[KEY_SHOW_VERSE_NUMBERS] = show }
  }

  companion object {
    val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    val KEY_POETRY_FONT_SIZE = stringPreferencesKey("poetry_font_size")
    val KEY_LINE_SPACING = stringPreferencesKey("poetry_line_spacing")
    val KEY_VERSE_SPACING = stringPreferencesKey("poetry_verse_spacing")
    val KEY_SHOW_VERSE_NUMBERS = booleanPreferencesKey("poetry_show_verse_numbers")
  }
}
