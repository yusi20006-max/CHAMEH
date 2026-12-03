package ir.chameh.app.features.catalog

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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextAlign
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private const val CATALOG_PREFETCH_THRESHOLD = 4

@Composable
fun GanjoorCatalogRoute(
  viewModel: GanjoorCatalogViewModel,
  onPoetClick: (Int) -> Unit,
  onOpenDownloads: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  GanjoorCatalogScreen(
    uiState = uiState,
    onQueryChange = viewModel::onSearchQueryChange,
    onClearSearch = viewModel::clearSearch,
    onPoetClick = onPoetClick,
    onLoadMore = viewModel::loadMore,
    onRetry = viewModel::retry,
    onOpenDownloads = onOpenDownloads,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
  )
}

@Composable
fun GanjoorCatalogScreen(
  uiState: GanjoorCatalogUiState,
  onQueryChange: (String) -> Unit,
  onClearSearch: () -> Unit,
  onPoetClick: (Int) -> Unit,
  onLoadMore: () -> Unit,
  onRetry: () -> Unit,
  onOpenDownloads: (() -> Unit)? = null,
  onNavigateBack: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  val subtitle =
    (uiState as? GanjoorCatalogUiState.Content)
      ?.takeIf { it.totalCatalogCount > 0 }
      ?.let { stringResource(R.string.catalog_subtitle, it.totalCatalogCount.toPersianDigits()) }

  val currentQuery =
    when (uiState) {
      is GanjoorCatalogUiState.Content -> uiState.query
      is GanjoorCatalogUiState.Empty -> uiState.query
      else -> ""
    }

  val showSearchBar = uiState is GanjoorCatalogUiState.Content || uiState is GanjoorCatalogUiState.Empty

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("ganjoor_catalog_screen"),
    containerColor = colors.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      AppTopBar(
        title = stringResource(R.string.catalog_title),
        subtitle = subtitle,
        onNavigateBack = onNavigateBack,
        actions = {
          if (onOpenDownloads != null) {
            IconButton(
              onClick = onOpenDownloads,
              modifier =
                Modifier
                  .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                  .testTag("catalog_open_downloads_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.DownloadForOffline,
                contentDescription = stringResource(R.string.action_open_downloads),
                tint = colors.mainText,
              )
            }
          }
        },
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
      Column(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
      ) {
        if (showSearchBar) {
          CatalogSearchField(
            query = currentQuery,
            onQueryChange = onQueryChange,
            onClearSearch = onClearSearch,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
          )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          when (uiState) {
            GanjoorCatalogUiState.Loading -> {
              LibraryLoadingState(testTag = "catalog_loading_state")
            }

            GanjoorCatalogUiState.Offline -> {
              LibraryEmptyState(
                icon = Icons.Outlined.CloudOff,
                title = stringResource(R.string.catalog_offline_title),
                body = stringResource(R.string.catalog_offline_body),
                actionLabel = stringResource(R.string.action_retry),
                onAction = onRetry,
                actionTestTag = "catalog_offline_retry_button",
                testTag = "catalog_offline_state",
              )
            }

            is GanjoorCatalogUiState.Error -> {
              LibraryErrorState(
                title = stringResource(R.string.catalog_error_title),
                message = uiState.message ?: stringResource(R.string.catalog_error_title),
                onRetry = onRetry,
                testTag = "catalog_error_state",
              )
            }

            is GanjoorCatalogUiState.Empty -> {
              val isSearchEmpty = uiState.query.isNotBlank()
              LibraryEmptyState(
                icon = Icons.Outlined.PersonOutline,
                title =
                  stringResource(
                    if (isSearchEmpty) {
                      R.string.catalog_search_empty_title
                    } else {
                      R.string.catalog_empty_title
                    },
                  ),
                body =
                  stringResource(
                    if (isSearchEmpty) {
                      R.string.catalog_search_empty_body
                    } else {
                      R.string.catalog_empty_body
                    },
                  ),
                actionLabel =
                  if (isSearchEmpty) stringResource(R.string.action_clear_search) else null,
                onAction = if (isSearchEmpty) onClearSearch else null,
                actionTestTag = "catalog_clear_search_empty_button",
                testTag = "catalog_empty_state",
              )
            }

            is GanjoorCatalogUiState.Content -> {
              CatalogPoetsList(
                state = uiState,
                onPoetClick = onPoetClick,
                onLoadMore = onLoadMore,
              )
            }
          }
        }

        if (uiState is GanjoorCatalogUiState.Content) {
          Text(
            text = stringResource(R.string.catalog_attribution),
            style = typography.labelSmall,
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("catalog_attribution"),
          )
        }
      }
    }
  }
}

@Composable
private fun CatalogSearchField(
  query: String,
  onQueryChange: (String) -> Unit,
  onClearSearch: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  OutlinedTextField(
    value = query,
    onValueChange = onQueryChange,
    singleLine = true,
    textStyle = typography.body.copy(color = colors.mainText),
    placeholder = {
      Text(
        text = stringResource(R.string.catalog_search_placeholder),
        style = typography.body,
        color = colors.secondaryText,
      )
    },
    leadingIcon = {
      Icon(
        imageVector = Icons.Outlined.Search,
        contentDescription = stringResource(R.string.cd_search_icon),
        tint = colors.secondaryText,
      )
    },
    trailingIcon = {
      if (query.isNotEmpty()) {
        IconButton(
          onClick = onClearSearch,
          modifier =
            Modifier
              .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
              .testTag("catalog_search_clear_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.cd_clear_search),
            tint = colors.secondaryText,
          )
        }
      }
    },
    shape = RoundedCornerShape(12.dp),
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.surface,
        unfocusedContainerColor = colors.surface,
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = colors.border,
        cursorColor = colors.primary,
      ),
    modifier = modifier.testTag("catalog_search_field"),
  )
}

@Composable
private fun CatalogPoetsList(
  state: GanjoorCatalogUiState.Content,
  onPoetClick: (Int) -> Unit,
  onLoadMore: () -> Unit,
) {
  val listState = rememberLazyListState()

  LaunchedEffect(listState, state.poets.size, state.hasMore, state.isLoadingMore) {
    if (!state.hasMore || state.isLoadingMore) return@LaunchedEffect
    snapshotFlow {
      val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
      val totalItems = listState.layoutInfo.totalItemsCount
      totalItems > 0 && lastVisibleIndex >= totalItems - 1 - CATALOG_PREFETCH_THRESHOLD
    }
      .distinctUntilChanged()
      .filter { it }
      .collect { onLoadMore() }
  }

  LazyColumn(
    state = listState,
    modifier = Modifier.fillMaxSize().testTag("catalog_poets_list"),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(
      items = state.poets,
      key = { item -> item.poet.ganjoorId },
      contentType = { "catalog_poet_row" },
    ) { item ->
      CatalogPoetRow(
        item = item,
        onClick = { onPoetClick(item.poet.ganjoorId) },
      )
    }

    if (state.hasMore) {
      item(key = "catalog_pagination_footer", contentType = "footer") {
        PaginationFooter(
          isLoadingMore = true,
          loadMoreError = false,
          onRetryLoadMore = onLoadMore,
        )
      }
    }
  }
}

@Composable
private fun CatalogPoetRow(
  item: CatalogPoetItem,
  onClick: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val shape = RoundedCornerShape(12.dp)
  val poet = item.poet

  val lifespan =
    formatPoetLifespan(
      birthYear = poet.birthYearInLHijri,
      deathYear = poet.deathYearInLHijri,
      bornPrefix = stringResource(R.string.poet_detail_born_prefix),
      diedPrefix = stringResource(R.string.poet_detail_died_prefix),
    )

  val nickname = poet.nickname?.takeIf { it.isNotBlank() && it != poet.name }
  val separator = stringResource(R.string.metric_separator)
  val metadataLine = listOfNotNull(nickname, lifespan).joinToString(separator)

  val badgeLabel =
    when (item.downloadState) {
      CatalogDownloadState.NOT_DOWNLOADED -> null
      CatalogDownloadState.DOWNLOADING -> stringResource(R.string.catalog_status_downloading)
      CatalogDownloadState.PARTIAL -> stringResource(R.string.catalog_status_partial)
      CatalogDownloadState.COMPLETE -> stringResource(R.string.catalog_status_complete)
      CatalogDownloadState.DOWNLOADED -> stringResource(R.string.catalog_status_downloaded)
    }

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .clip(shape)
        .clickable(role = Role.Button, onClick = onClick)
        .testTag("catalog_poet_item_${poet.ganjoorId}"),
    shape = shape,
    color = colors.surface,
    border = BorderStroke(1.dp, colors.border),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = poet.name,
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

      Spacer(modifier = Modifier.width(10.dp))

      if (badgeLabel != null) {
        val badgeBg =
          if (item.downloadState == CatalogDownloadState.DOWNLOADING) {
            colors.selectedState
          } else {
            colors.surfaceVariant
          }
        val badgeTextColor =
          if (item.downloadState == CatalogDownloadState.DOWNLOADING) {
            colors.primary
          } else {
            colors.accent
          }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = badgeBg,
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier.testTag("catalog_poet_badge_${poet.ganjoorId}"),
        ) {
          Text(
            text = badgeLabel,
            style = typography.labelSmall,
            color = badgeTextColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
      }

      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = stringResource(R.string.cd_open_item),
        tint = colors.secondaryText,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}
