package ir.chameh.app.features.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.chameh.app.R
import ir.chameh.app.components.AppTopBar
import ir.chameh.app.components.LibraryErrorState
import ir.chameh.app.components.LibraryLoadingState
import ir.chameh.app.components.toPersianDigits
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.domain.model.SearchResult

@Composable
fun SearchRoute(
  viewModel: SearchViewModel,
  onOpenResult: (Long) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state = viewModel.uiState.collectAsStateWithLifecycle().value
  SearchScreen(
    uiState = state,
    onQueryChange = viewModel::onQueryChange,
    onClearQuery = { viewModel.onQueryChange("") },
    onRetry = viewModel::retry,
    onLoadMore = viewModel::loadNextPage,
    onOpenResult = onOpenResult,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
  )
}

@Composable
fun SearchScreen(
  uiState: SearchUiState,
  onQueryChange: (String) -> Unit,
  onClearQuery: () -> Unit,
  onRetry: () -> Unit,
  onLoadMore: () -> Unit,
  onOpenResult: (Long) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  Scaffold(
    modifier = modifier.fillMaxSize().testTag("search_screen"),
    containerColor = colors.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      AppTopBar(
        title = stringResource(R.string.search_title),
        onNavigateBack = onNavigateBack,
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      SearchInput(
        query = uiState.query,
        onQueryChange = onQueryChange,
        onClearQuery = onClearQuery,
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
      )
      when {
        uiState.isLoading && uiState.results.isEmpty() -> LibraryLoadingState(testTag = "search_loading")
        uiState.error != null && uiState.results.isEmpty() -> LibraryErrorState(
          title = stringResource(R.string.search_error_title),
          message = stringResource(R.string.search_error_body),
          onRetry = onRetry,
          testTag = "search_error",
        )
        uiState.query.isBlank() -> SearchHint()
        uiState.hasSearched && uiState.results.isEmpty() -> SearchEmptyState()
        else -> SearchResults(
          state = uiState,
          onLoadMore = onLoadMore,
          onOpenResult = onOpenResult,
        )
      }
    }
  }
}

@Composable
private fun SearchInput(
  query: String,
  onQueryChange: (String) -> Unit,
  onClearQuery: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val inputLabel = stringResource(R.string.search_title)
  Surface(
    modifier = modifier.heightIn(min = 54.dp).testTag("search_input_container"),
    shape = RoundedCornerShape(12.dp),
    color = colors.surface,
    border = BorderStroke(1.dp, colors.border),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.secondaryText)
      Spacer(Modifier.width(10.dp))
      Box(Modifier.weight(1f)) {
        if (query.isEmpty()) {
          Text(
            stringResource(R.string.search_placeholder),
            style = typography.body,
            color = colors.secondaryText,
          )
        }
        BasicTextField(
          value = query,
          onValueChange = onQueryChange,
          modifier = Modifier.fillMaxWidth().semantics { contentDescription = inputLabel }.testTag("search_query_input"),
          singleLine = true,
          textStyle = typography.body.copy(color = colors.mainText),
        )
      }
      if (query.isNotEmpty()) {
        IconButton(onClick = onClearQuery, modifier = Modifier.testTag("search_clear_button")) {
          Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_clear_search), tint = colors.secondaryText)
        }
      }
    }
  }
}

@Composable
private fun SearchHint() {
  val colors = ChamehTheme.colors
  Text(
    text = stringResource(R.string.search_hint),
    style = ChamehTheme.typography.body,
    color = colors.secondaryText,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 32.dp),
  )
}

@Composable
private fun SearchEmptyState() {
  val colors = ChamehTheme.colors
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 36.dp).testTag("search_empty_state"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(stringResource(R.string.search_empty_title), style = ChamehTheme.typography.title, color = colors.mainText)
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.search_empty_body), style = ChamehTheme.typography.body, color = colors.secondaryText)
  }
}

@Composable
private fun ColumnScope.SearchResults(
  state: SearchUiState,
  onLoadMore: () -> Unit,
  onOpenResult: (Long) -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxWidth().weight(1f).widthIn(max = 640.dp).testTag("search_results"),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(state.results, key = { it.verseId }) { result ->
      SearchResultCard(result = result, onClick = { onOpenResult(result.poemId) })
    }
    if (state.hasMore || state.isLoadingMore || state.loadMoreError) {
      item(key = "search_pagination") {
        when {
          state.loadMoreError -> TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_retry_load_more))
          }
          state.isLoadingMore -> Text(
            stringResource(R.string.state_loading),
            color = ChamehTheme.colors.secondaryText,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
          )
          else -> TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.search_load_more))
          }
        }
      }
    }
  }
}

@Composable
private fun SearchResultCard(result: SearchResult, onClick: () -> Unit) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  Surface(
    modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp)
      .clickable(role = Role.Button, onClick = onClick).testTag("search_result_${result.verseId}"),
    shape = RoundedCornerShape(12.dp),
    color = colors.surface,
    border = BorderStroke(1.dp, colors.border),
  ) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
      Text(
        result.poemTitle,
        style = typography.title,
        color = colors.mainText,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(3.dp))
      Text(
        stringResource(
          R.string.search_result_context,
          result.poetName,
          result.collectionTitle,
          (result.versePosition + 1).toPersianDigits(),
        ),
        style = typography.bodySmall,
        color = colors.secondaryText,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(8.dp))
      Text(
        text = highlightedSnippet(result),
        style = typography.body,
        color = colors.mainText,
      )
    }
  }
}

@Composable
private fun highlightedSnippet(result: SearchResult) = buildAnnotatedString {
  append(result.snippet)
  val start = result.highlightStart
  val end = result.highlightEnd
  if (start != null && end != null && start >= 0 && end > start && end <= result.snippet.length) {
    addStyle(
      SpanStyle(fontWeight = FontWeight.Bold, color = ChamehTheme.colors.primary),
      start,
      end,
    )
  }
}
