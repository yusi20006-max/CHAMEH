package ir.chameh.app.features.bookmarks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ir.chameh.app.R
import ir.chameh.app.components.AppTopBar
import ir.chameh.app.components.LibraryEmptyState
import ir.chameh.app.components.LibraryErrorState
import ir.chameh.app.components.LibraryLoadingState
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class BookmarkItem(val poemId: Long, val title: String, val context: String)

sealed interface BookmarksUiState {
  data object Loading : BookmarksUiState

  data object Error : BookmarksUiState

  data class Content(val items: List<BookmarkItem>) : BookmarksUiState
}

class BookmarksViewModel(private val repository: LibraryRepository) : ViewModel() {

  val uiState: StateFlow<BookmarksUiState> =
    bookmarkStates()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BookmarksUiState.Loading)

  private fun bookmarkStates(): Flow<BookmarksUiState> =
    // Single JOIN query for poem + collection + poet context; no per-bookmark
    // follow-up queries, so cost stays flat as the bookmark list grows (issue #10).
    repository
      .observeBookmarkedPoemSummaries()
      .map<_, BookmarksUiState> { summaries ->
        BookmarksUiState.Content(
          summaries.map { summary ->
            BookmarkItem(
              poemId = summary.poem.id,
              title = summary.poem.title,
              context = "${summary.poetName} • ${summary.collectionTitle}",
            )
          },
        )
      }
      .catch { emit(BookmarksUiState.Error) }
}

@Composable
fun BookmarksRoute(
  viewModel: BookmarksViewModel,
  onOpenPoem: (Long) -> Unit,
  onNavigateBack: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  BookmarksScreen(uiState = uiState, onOpenPoem = onOpenPoem, onNavigateBack = onNavigateBack)
}

@Composable
fun BookmarksScreen(
  uiState: BookmarksUiState,
  onOpenPoem: (Long) -> Unit,
  onNavigateBack: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Scaffold(
    modifier = Modifier.fillMaxSize().testTag("bookmarks_screen"),
    containerColor = colors.background,
    topBar = {
      AppTopBar(title = stringResource(R.string.bookmarks_title), onNavigateBack = onNavigateBack)
    },
  ) { innerPadding ->
    val contentModifier = Modifier.padding(innerPadding)
    when (uiState) {
      BookmarksUiState.Loading -> LibraryLoadingState(modifier = contentModifier)
      BookmarksUiState.Error ->
        LibraryErrorState(
          title = stringResource(R.string.bookmarks_error_title),
          message = stringResource(R.string.bookmarks_error_body),
          modifier = contentModifier,
          retryLabel = stringResource(R.string.action_back),
          onRetry = onNavigateBack,
        )
      is BookmarksUiState.Content ->
        if (uiState.items.isEmpty()) {
          LibraryEmptyState(
            icon = Icons.Outlined.BookmarkBorder,
            title = stringResource(R.string.bookmarks_empty_title),
            body = stringResource(R.string.bookmarks_empty_body),
            modifier = contentModifier,
          )
        } else {
          LazyColumn(modifier = contentModifier.fillMaxSize()) {
            items(uiState.items, key = { it.poemId }) { item ->
              Column(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onOpenPoem(item.poemId) }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .testTag("bookmark_item_${item.poemId}"),
              ) {
                Text(text = item.title, style = typography.bodyLarge, color = colors.mainText)
                Text(text = item.context, style = typography.bodySmall, color = colors.mainText)
              }
              HorizontalDivider()
            }
          }
        }
    }
  }
}
