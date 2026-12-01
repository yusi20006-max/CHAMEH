package ir.chameh.app.features.poemreader

import androidx.compose.runtime.Immutable
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.domain.model.Verse

/**
 * Immutable UI state for [PoemReaderScreen].
 */
@Immutable
sealed interface PoemReaderUiState {
  data object Loading : PoemReaderUiState

  data object NotFound : PoemReaderUiState

  data class Error(val message: String? = null) : PoemReaderUiState

  data class Empty(
    val poem: Poem,
    val collection: Collection?,
    val poet: Poet?,
  ) : PoemReaderUiState

  data class Content(
    val poem: Poem,
    val collection: Collection?,
    val poet: Poet?,
    val verses: List<Verse>,
  ) : PoemReaderUiState
}
