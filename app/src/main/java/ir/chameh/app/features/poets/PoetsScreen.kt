package ir.chameh.app.features.poets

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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PersonOutline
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
import ir.chameh.app.components.formatPoetLifespan
import ir.chameh.app.components.toPersianDigits
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.domain.model.PoetSummary
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private const val PAGINATION_PREFETCH_THRESHOLD = 4

/**
 * Stateful entry point for the Poets list screen connected to [PoetsViewModel].
 */
@Composable
fun PoetsRoute(
  viewModel: PoetsViewModel,
  onPoetClick: (Long) -> Unit,
  onNavigateBack: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  PoetsScreen(
    uiState = uiState,
    onPoetClick = onPoetClick,
    onLoadMore = viewModel::loadNextPage,
    onRetry = viewModel::retry,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
  )
}

/**
 * Minimal, RTL-first Persian Poets browsing screen supporting pagination and all four themes.
 */
@Composable
fun PoetsScreen(
  uiState: PoetsUiState,
  onPoetClick: (Long) -> Unit,
  onLoadMore: () -> Unit,
  onRetry: () -> Unit,
  onNavigateBack: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val subtitle =
    (uiState as? PoetsUiState.Content)
      ?.takeIf { it.totalCount > 0 }
      ?.let { stringResource(R.string.poets_count_subtitle, it.totalCount.toPersianDigits()) }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("poets_screen"),
    containerColor = colors.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      AppTopBar(
        title = stringResource(R.string.poets_title),
        subtitle = subtitle,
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
        PoetsUiState.Loading -> {
          LibraryLoadingState(testTag = "poets_loading_state")
        }

        PoetsUiState.Empty -> {
          LibraryEmptyState(
            icon = Icons.Outlined.PersonOutline,
            title = stringResource(R.string.poets_empty_title),
            body = stringResource(R.string.poets_empty_body),
            testTag = "poets_empty_state",
          )
        }

        is PoetsUiState.Error -> {
          LibraryErrorState(
            title = stringResource(R.string.poets_error_title),
            message = stringResource(R.string.poets_error_body),
            onRetry = onRetry,
            testTag = "poets_error_state",
          )
        }

        is PoetsUiState.Content -> {
          PoetsListContent(
            state = uiState,
            onPoetClick = onPoetClick,
            onLoadMore = onLoadMore,
          )
        }
      }
    }
  }
}

@Composable
private fun PoetsListContent(
  state: PoetsUiState.Content,
  onPoetClick: (Long) -> Unit,
  onLoadMore: () -> Unit,
) {
  val listState = rememberLazyListState()

  LaunchedEffect(listState, state.poets.size, state.hasMore, state.isLoadingMore) {
    if (!state.hasMore || state.isLoadingMore) return@LaunchedEffect
    snapshotFlow {
      val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
      val totalItems = listState.layoutInfo.totalItemsCount
      totalItems > 0 && lastVisibleIndex >= totalItems - 1 - PAGINATION_PREFETCH_THRESHOLD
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
        .testTag("poets_list"),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(
      items = state.poets,
      key = { summary -> summary.poet.id },
      contentType = { "poet_row" },
    ) { summary ->
      PoetListItem(
        summary = summary,
        onClick = { onPoetClick(summary.poet.id) },
      )
    }

    if (state.isLoadingMore || state.loadMoreError) {
      item(key = "poets_pagination_footer", contentType = "footer") {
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
private fun PoetListItem(
  summary: PoetSummary,
  onClick: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val shape = RoundedCornerShape(12.dp)

  val lifespan =
    formatPoetLifespan(
      birthYear = summary.poet.birthYear,
      deathYear = summary.poet.deathYear,
      bornPrefix = stringResource(R.string.poet_detail_born_prefix),
      diedPrefix = stringResource(R.string.poet_detail_died_prefix),
    )

  val metricsParts = buildList {
    if (summary.collectionCount > 0) {
      add(
        stringResource(
          R.string.metric_collections_count,
          summary.collectionCount.toPersianDigits(),
        ),
      )
    }
    if (summary.poemCount > 0) {
      add(
        stringResource(
          R.string.metric_poems_count,
          summary.poemCount.toPersianDigits(),
        ),
      )
    }
  }
  val separator = stringResource(R.string.metric_separator)
  val metadataLine =
    buildList {
      if (metricsParts.isNotEmpty()) add(metricsParts.joinToString(separator))
      if (!lifespan.isNullOrBlank()) add(lifespan)
    }.joinToString(separator)

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .clip(shape)
        .clickable(role = Role.Button, onClick = onClick)
        .testTag("poet_item_${summary.poet.id}"),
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
          text = summary.poet.name,
          style = typography.title,
          color = colors.mainText,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        if (metadataLine.isNotEmpty()) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = metadataLine,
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
