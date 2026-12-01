package ir.chameh.app.features.collectionpoems

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.chameh.app.R
import ir.chameh.app.components.AppTopBar
import ir.chameh.app.components.LibraryEmptyState
import ir.chameh.app.components.LibraryErrorState
import ir.chameh.app.components.LibraryLoadingState
import ir.chameh.app.components.PaginationFooter
import ir.chameh.app.components.toPersianDigits
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.domain.model.Poem
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private const val POEMS_PREFETCH_THRESHOLD = 6

/**
 * Stateful route connecting [CollectionPoemsViewModel] to [CollectionPoemsScreen].
 */
@Composable
fun CollectionPoemsRoute(
  viewModel: CollectionPoemsViewModel,
  onPoemClick: (Long) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  CollectionPoemsScreen(
    uiState = uiState,
    onPoemClick = onPoemClick,
    onLoadMore = viewModel::loadNextPage,
    onRetry = viewModel::retry,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
  )
}

/**
 * Paginated poems list screen for a single collection / Divan.
 */
@Composable
fun CollectionPoemsScreen(
  uiState: CollectionPoemsUiState,
  onPoemClick: (Long) -> Unit,
  onLoadMore: () -> Unit,
  onRetry: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val separator = stringResource(R.string.metric_separator)

  val topBarTitle =
    when (uiState) {
      is CollectionPoemsUiState.Content -> uiState.collection.title
      is CollectionPoemsUiState.Empty -> uiState.collection.title
      else -> stringResource(R.string.collection_poems_title)
    }

  val topBarSubtitle =
    when (uiState) {
      is CollectionPoemsUiState.Content ->
        buildList {
          uiState.poet?.name?.takeIf { it.isNotBlank() }?.let { add(it) }
          if (uiState.totalCount > 0) {
            add(stringResource(R.string.metric_poems_count, uiState.totalCount.toPersianDigits()))
          }
        }.joinToString(separator).takeIf { it.isNotEmpty() }
      is CollectionPoemsUiState.Empty -> uiState.poet?.name?.takeIf { it.isNotBlank() }
      else -> null
    }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("collection_poems_screen"),
    containerColor = colors.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      AppTopBar(
        title = topBarTitle,
        subtitle = topBarSubtitle,
        onNavigateBack = onNavigateBack,
      )
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      when (uiState) {
        CollectionPoemsUiState.Loading -> {
          LibraryLoadingState(testTag = "collection_poems_loading_state")
        }

        CollectionPoemsUiState.NotFound -> {
          LibraryErrorState(
            title = stringResource(R.string.collection_poems_not_found_title),
            message = stringResource(R.string.collection_poems_not_found_body),
            retryLabel = stringResource(R.string.action_back),
            onRetry = onNavigateBack,
            testTag = "collection_poems_not_found_state",
          )
        }

        is CollectionPoemsUiState.Error -> {
          LibraryErrorState(
            title = stringResource(R.string.collection_poems_error_title),
            message = stringResource(R.string.collection_poems_error_body),
            onRetry = onRetry,
            secondaryLabel = stringResource(R.string.action_back),
            onSecondaryAction = onNavigateBack,
            testTag = "collection_poems_error_state",
          )
        }

        is CollectionPoemsUiState.Empty -> {
          LibraryEmptyState(
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            title = stringResource(R.string.collection_poems_empty_title),
            body = stringResource(R.string.collection_poems_empty_body),
            testTag = "collection_poems_empty_state",
          )
        }

        is CollectionPoemsUiState.Content -> {
          CollectionPoemsListContent(
            state = uiState,
            onPoemClick = onPoemClick,
            onLoadMore = onLoadMore,
          )
        }
      }
    }
  }
}

@Composable
private fun CollectionPoemsListContent(
  state: CollectionPoemsUiState.Content,
  onPoemClick: (Long) -> Unit,
  onLoadMore: () -> Unit,
) {
  val listState = rememberLazyListState()

  LaunchedEffect(listState, state.poems.size, state.hasMore, state.isLoadingMore) {
    if (!state.hasMore || state.isLoadingMore) return@LaunchedEffect
    snapshotFlow {
      val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
      val totalItems = listState.layoutInfo.totalItemsCount
      totalItems > 0 && lastVisibleIndex >= totalItems - 1 - POEMS_PREFETCH_THRESHOLD
    }
      .distinctUntilChanged()
      .filter { it }
      .collect { onLoadMore() }
  }

  LazyColumn(
    state = listState,
    modifier =
      Modifier
        .fillMaxSize()
        .widthIn(max = 640.dp)
        .testTag("collection_poems_list"),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(
      items = state.poems,
      key = { poem -> poem.id },
      contentType = { "poem_row" },
    ) { poem ->
      PoemListItem(
        poem = poem,
        onClick = { onPoemClick(poem.id) },
      )
    }

    if (state.isLoadingMore || state.loadMoreError) {
      item(key = "collection_poems_pagination_footer", contentType = "footer") {
        PaginationFooter(
          isLoadingMore = state.isLoadingMore,
          loadMoreError = state.loadMoreError,
          onRetryLoadMore = onLoadMore,
        )
      }
    }
  }
}

@Composable
private fun PoemListItem(
  poem: Poem,
  onClick: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val shape = RoundedCornerShape(12.dp)
  val excerpt = poem.excerpt?.trim()?.takeIf { it.isNotEmpty() }

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 58.dp)
        .clip(shape)
        .clickable(role = Role.Button, onClick = onClick)
        .testTag("poem_item_${poem.id}"),
    shape = shape,
    color = colors.surface,
    border = BorderStroke(1.dp, colors.border),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = poem.title,
          style = typography.titleMedium,
          color = colors.mainText,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        if (excerpt != null) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = excerpt,
            style = typography.bodySmall,
            color = colors.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = stringResource(R.string.cd_open_item),
        tint = colors.secondaryText,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}
