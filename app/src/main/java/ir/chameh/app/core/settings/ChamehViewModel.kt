package ir.chameh.app.core.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.chameh.app.core.ui.theme.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Holds reactive application settings state across configuration changes and delegates
 * theme updates to [SettingsRepository].
 */
class ChamehViewModel(
  private val settingsRepository: SettingsRepository,
) : ViewModel() {

  val settings: StateFlow<AppSettings> =
    settingsRepository.settings.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
      initialValue = AppSettings(),
    )

  fun selectTheme(themeMode: ThemeMode) {
    viewModelScope.launch {
      settingsRepository.setThemeMode(themeMode)
    }
  }

  fun selectPoetryFontSize(fontSize: PoetryFontSize) {
    viewModelScope.launch {
      settingsRepository.setPoetryFontSize(fontSize)
    }
  }

  fun selectLineSpacing(lineSpacing: LineSpacing) {
    viewModelScope.launch { settingsRepository.setLineSpacing(lineSpacing) }
  }

  fun selectVerseSpacing(verseSpacing: VerseSpacing) {
    viewModelScope.launch { settingsRepository.setVerseSpacing(verseSpacing) }
  }

  fun setShowVerseNumbers(show: Boolean) {
    viewModelScope.launch { settingsRepository.setShowVerseNumbers(show) }
  }

  class Factory(
    private val settingsRepository: SettingsRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(ChamehViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return ChamehViewModel(settingsRepository = settingsRepository) as T
    }
  }
}
