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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import ir.chameh.app.R
import ir.chameh.app.components.AppTopBar
import ir.chameh.app.components.LibraryEmptyState
import ir.chameh.app.components.LibraryErrorState
import ir.chameh.app.components.LibraryLoadingState
import ir.chameh.app.components.downloadStatusLabelRes
import ir.chameh.app.components.formatPoetLifespan
import ir.chameh.app.components.isValidImageUrl
import ir.chameh.app.components.toPersianDigits
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.DownloadTask
import ir.chameh.app.domain.model.RemotePoetSummary

@Composable
fun DownloadPoetDetailRoute(
  viewModel: DownloadPoetDetailViewModel,
  onOpenLocalPoet: (Long) -> Unit,
  onOpenDownloads: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val feedbackEvent by viewModel.feedbackEvent.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  val enqueuedMsg = stringResource(R.string.download_poet_enqueued_notice)
  val duplicateMsg = stringResource(R.string.download_poet_duplicate_notice)
  val selectAtLeastOneMsg = stringResource(R.string.download_poet_select_at_least_one)

  LaunchedEffect(feedbackEvent) {
    val event = feedbackEvent ?: return@LaunchedEffect
    val message =
      when (event) {
        DownloadPoetDetailViewModel.DownloadFeedbackEvent.Enqueued -> enqueuedMsg
        DownloadPoetDetailViewModel.DownloadFeedbackEvent.DuplicateActive -> duplicateMsg
        DownloadPoetDetailViewModel.DownloadFeedbackEvent.SelectAtLeastOne -> selectAtLeastOneMsg
        is DownloadPoetDetailViewModel.DownloadFeedbackEvent.Invalid -> event.message
      }
    snackbarHostState.currentSnackbarData?.dismiss()
    snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
    viewModel.consumeFeedbackEvent()
  }

  DownloadPoetDetailScreen(
    uiState = uiState,
    snackbarHostState = snackbarHostState,
    onToggleCollection = viewModel::toggleCollectionSelection,
    onSelectAll = viewModel::selectAllCollections,
    onClearSelection = viewModel::clearSelection,
    onDownloadSelected = viewModel::downloadSelected,
    onDownloadAll = viewModel::downloadAllCollections,
    onCancelTask = viewModel::cancelActiveDownload,
    onRetryTask = viewModel::retryTask,
    onOpenLocalPoet = onOpenLocalPoet,
    onOpenDownloads = onOpenDownloads,
    onRetryLoad = viewModel::retry,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
  )
}

@Composable
fun DownloadPoetDetailScreen(
  uiState: DownloadPoetDetailUiState,
  onToggleCollection: (Int) -> Unit,
  onSelectAll: () -> Unit,
  onClearSelection: () -> Unit,
  onDownloadSelected: () -> Unit,
  onDownloadAll: () -> Unit,
  onCancelTask: (String) -> Unit,
  onRetryTask: (String) -> Unit,
  onOpenLocalPoet: (Long) -> Unit,
  onOpenDownloads: () -> Unit,
  onRetryLoad: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
  val colors = ChamehTheme.colors
  val title =
    when (uiState) {
      is DownloadPoetDetailUiState.Content -> uiState.poet.name
      else -> stringResource(R.string.download_poet_title)
    }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("download_poet_detail_screen"),
    containerColor = colors.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { data ->
        Snackbar(
          snackbarData = data,
          containerColor = colors.surfaceVariant,
          contentColor = colors.mainText,
          shape = RoundedCornerShape(10.dp),
        )
      }
    },
    topBar = {
      AppTopBar(
        title = title,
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
        DownloadPoetDetailUiState.Loading -> {
          LibraryLoadingState(testTag = "download_poet_loading_state")
        }

        DownloadPoetDetailUiState.Offline -> {
          LibraryEmptyState(
            icon = Icons.Outlined.CloudOff,
            title = stringResource(R.string.catalog_offline_title),
            body = stringResource(R.string.catalog_offline_body),
            actionLabel = stringResource(R.string.action_retry),
            onAction = onRetryLoad,
            actionTestTag = "download_poet_offline_retry",
            testTag = "download_poet_offline_state",
          )
        }

        is DownloadPoetDetailUiState.Error -> {
          LibraryErrorState(
            title = stringResource(R.string.catalog_error_title),
            message = uiState.message ?: stringResource(R.string.catalog_error_title),
            onRetry = onRetryLoad,
            secondaryLabel = stringResource(R.string.action_back),
            onSecondaryAction = onNavigateBack,
            testTag = "download_poet_error_state",
          )
        }

        is DownloadPoetDetailUiState.Content -> {
          DownloadPoetDetailContent(
            state = uiState,
            onToggleCollection = onToggleCollection,
            onSelectAll = onSelectAll,
            onClearSelection = onClearSelection,
            onDownloadSelected = onDownloadSelected,
            onDownloadAll = onDownloadAll,
            onCancelTask = onCancelTask,
            onRetryTask = onRetryTask,
            onOpenLocalPoet = onOpenLocalPoet,
            onOpenDownloads = onOpenDownloads,
          )
        }
      }
    }
  }
}

@Composable
private fun DownloadPoetDetailContent(
  state: DownloadPoetDetailUiState.Content,
  onToggleCollection: (Int) -> Unit,
  onSelectAll: () -> Unit,
  onClearSelection: () -> Unit,
  onDownloadSelected: () -> Unit,
  onDownloadAll: () -> Unit,
  onCancelTask: (String) -> Unit,
  onRetryTask: (String) -> Unit,
  onOpenLocalPoet: (Long) -> Unit,
  onOpenDownloads: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .widthIn(max = 640.dp)
        .testTag("download_poet_detail_list"),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "poet_header", contentType = "header") {
      RemotePoetHeader(
        poet = state.poet,
        totalCollections = state.collections.size,
        downloadedCollections = state.downloadedCollectionsCount,
      )
    }

    val bio = state.poet.description?.trim()?.takeIf { it.isNotEmpty() }
    if (bio != null) {
      item(key = "poet_bio", contentType = "bio") {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("download_poet_bio"),
          shape = RoundedCornerShape(12.dp),
          color = colors.surface,
          border = BorderStroke(1.dp, colors.border),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
              text = stringResource(R.string.poet_detail_bio_section),
              modifier = Modifier.semantics { heading() },
              style = typography.label,
              color = colors.accent,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = bio,
              style = typography.body,
              color = colors.mainText,
            )
          }
        }
      }
    }

    val activeOrRecentTask = state.activeTask ?: state.latestTerminalTask
    if (activeOrRecentTask != null) {
      item(key = "poet_download_task_card", contentType = "task_card") {
        PoetDownloadStatusCard(
          task = activeOrRecentTask,
          onCancel = { onCancelTask(activeOrRecentTask.id) },
          onRetry = { onRetryTask(activeOrRecentTask.id) },
          onOpenDownloads = onOpenDownloads,
        )
      }
    }

    if (state.localPoetId != null && state.downloadedCollectionsCount > 0) {
      item(key = "open_local_poet_button", contentType = "open_local") {
        OutlinedButton(
          onClick = { onOpenLocalPoet(state.localPoetId) },
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.primary),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("download_poet_open_local_button"),
        ) {
          Text(
            text = stringResource(R.string.download_poet_open_local),
            style = typography.label,
          )
        }
      }
    }

    item(key = "collections_header", contentType = "collections_header") {
      Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        HorizontalDivider(thickness = 1.dp, color = colors.divider)
        Spacer(modifier = Modifier.height(14.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.download_poet_collections_header),
            modifier = Modifier.semantics { heading() },
            style = typography.label,
            color = colors.accent,
          )
          if (state.collections.isNotEmpty()) {
            TextButton(
              onClick = if (state.allSelected) onClearSelection else onSelectAll,
              modifier =
                Modifier
                  .heightIn(min = 48.dp)
                  .testTag("download_poet_toggle_all_button"),
            ) {
              Text(
                text =
                  stringResource(
                    if (state.allSelected) {
                      R.string.download_poet_deselect_all
                    } else {
                      R.string.download_poet_select_all
                    },
                  ),
                style = typography.label,
                color = colors.primary,
              )
            }
          }
        }
        Text(
          text = stringResource(R.string.download_poet_scope_note),
          style = typography.bodySmall,
          color = colors.secondaryText,
        )
      }
    }

    if (state.collections.isEmpty()) {
      item(key = "empty_remote_collections", contentType = "empty") {
        LibraryEmptyState(
          icon = Icons.Outlined.AutoStories,
          title = stringResource(R.string.download_poet_empty_collections_title),
          body = stringResource(R.string.download_poet_empty_collections_body),
          testTag = "download_poet_empty_collections",
        )
      }
    } else {
      items(
        items = state.collections,
        key = { item -> item.node.ganjoorCatId },
        contentType = { "selectable_collection" },
      ) { item ->
        SelectableCollectionRow(
          item = item,
          enabled = state.activeTask == null,
          onToggle = { onToggleCollection(item.node.ganjoorCatId) },
        )
      }

      item(key = "download_actions", contentType = "actions") {
        Spacer(modifier = Modifier.height(4.dp))
        val isDownloadActive = state.activeTask != null
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onDownloadSelected,
            enabled = !isDownloadActive && state.selectedCount > 0,
            shape = RoundedCornerShape(10.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
              ),
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("download_selected_button"),
          ) {
            Text(
              text =
                if (state.allSelected) {
                  stringResource(R.string.download_poet_start_all)
                } else {
                  stringResource(
                    R.string.download_poet_start_selected,
                    state.selectedCount.toPersianDigits(),
                  )
                },
              style = typography.label,
            )
          }

          if (!state.allSelected) {
            OutlinedButton(
              onClick = onDownloadAll,
              enabled = !isDownloadActive,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, colors.border),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("download_all_button"),
            ) {
              Text(
                text = stringResource(R.string.download_poet_start_all),
                style = typography.label,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RemotePoetHeader(
  poet: RemotePoetSummary,
  totalCollections: Int,
  downloadedCollections: Int,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  val validImageUrl = poet.imageUrl?.trim()?.takeIf { isValidImageUrl(it) }
  var imageLoadFailed by remember(validImageUrl) { mutableStateOf(false) }

  val lifespan =
    formatPoetLifespan(
      birthYear = poet.birthYearInLHijri,
      deathYear = poet.deathYearInLHijri,
      bornPrefix = stringResource(R.string.poet_detail_born_prefix),
      diedPrefix = stringResource(R.string.poet_detail_died_prefix),
    )

  Row(
    modifier = Modifier.fillMaxWidth().testTag("download_poet_header"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (validImageUrl != null && !imageLoadFailed) {
      AsyncImage(
        model =
          ImageRequest.Builder(LocalContext.current)
            .data(validImageUrl)
            .crossfade(true)
            .build(),
        contentDescription = stringResource(R.string.cd_poet_portrait, poet.name),
        contentScale = ContentScale.Crop,
        onError = { imageLoadFailed = true },
        modifier = Modifier.size(68.dp).clip(CircleShape),
      )
      Spacer(modifier = Modifier.width(16.dp))
    }

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = poet.name,
        style = typography.display,
        color = colors.mainText,
      )
      if (!lifespan.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = lifespan,
          style = typography.body,
          color = colors.secondaryText,
        )
      }
      if (totalCollections > 0 && downloadedCollections > 0) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text =
            stringResource(
              R.string.download_poet_downloaded_progress,
              downloadedCollections.toPersianDigits(),
              totalCollections.toPersianDigits(),
            ),
          style = typography.bodySmall,
          color = colors.accent,
        )
      }
    }
  }
}

@Composable
private fun SelectableCollectionRow(
  item: SelectableRemoteCollection,
  enabled: Boolean,
  onToggle: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val shape = RoundedCornerShape(12.dp)

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 58.dp)
        .clip(shape)
        .clickable(enabled = enabled, role = Role.Checkbox, onClick = onToggle)
        .testTag("download_collection_item_${item.node.ganjoorCatId}"),
    shape = shape,
    color = if (item.isSelected) colors.selectedState else colors.surface,
    border = BorderStroke(1.dp, if (item.isSelected) colors.primary else colors.border),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Checkbox(
        checked = item.isSelected,
        onCheckedChange = if (enabled) { _ -> onToggle() } else null,
        enabled = enabled,
        colors =
          CheckboxDefaults.colors(
            checkedColor = colors.primary,
            checkmarkColor = colors.onPrimary,
            uncheckedColor = colors.secondaryText,
          ),
        modifier = Modifier.testTag("download_collection_checkbox_${item.node.ganjoorCatId}"),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.node.title,
          style = typography.titleMedium,
          color = colors.mainText,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        val countHint = item.node.directPoemCountHint
        if (countHint != null && countHint > 0) {
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text =
              stringResource(
                R.string.download_poet_direct_poems_hint,
                countHint.toPersianDigits(),
              ),
            style = typography.labelSmall,
            color = colors.secondaryText,
          )
        }
      }
      if (item.isAlreadyDownloaded) {
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = colors.surfaceVariant,
          border = BorderStroke(1.dp, colors.border),
        ) {
          Text(
            text = stringResource(R.string.download_poet_collection_downloaded),
            style = typography.labelSmall,
            color = colors.accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun PoetDownloadStatusCard(
  task: DownloadTask,
  onCancel: () -> Unit,
  onRetry: () -> Unit,
  onOpenDownloads: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("download_poet_task_card"),
    shape = RoundedCornerShape(12.dp),
    color = colors.surface,
    border = BorderStroke(1.dp, colors.border),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(downloadStatusLabelRes(task.status)),
          style = typography.titleMedium,
          color =
            if (task.status == DownloadStatus.FAILED) colors.error else colors.primary,
        )
        TextButton(
          onClick = onOpenDownloads,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(
            text = stringResource(R.string.action_open_downloads),
            style = typography.label,
            color = colors.accent,
          )
        }
      }

      if (task.status.isActive) {
        Spacer(modifier = Modifier.height(8.dp))
        val fraction = task.realProgressFraction
        if (fraction != null) {
          LinearProgressIndicator(
            progress = { fraction },
            color = colors.primary,
            trackColor = colors.divider,
            modifier = Modifier.fillMaxWidth(),
          )
        } else {
          LinearProgressIndicator(
            color = colors.primary,
            trackColor = colors.divider,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        if (task.totalPoems > 0) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              stringResource(
                R.string.download_progress_poems,
                task.processedPoems.toPersianDigits(),
                task.totalPoems.toPersianDigits(),
              ),
            style = typography.bodySmall,
            color = colors.secondaryText,
          )
        }
      }

      val err = task.errorMessage?.takeIf { it.isNotBlank() }
      if (err != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = err,
          style = typography.bodySmall,
          color = colors.error,
        )
      }

      if (task.status.isActive) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onCancel,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier.heightIn(min = 48.dp).testTag("download_poet_cancel_button"),
        ) {
          Text(text = stringResource(R.string.download_action_cancel), style = typography.label)
        }
      } else if (task.status == DownloadStatus.FAILED || task.status == DownloadStatus.CANCELLED) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onRetry,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.primary),
          modifier = Modifier.heightIn(min = 48.dp).testTag("download_poet_retry_button"),
        ) {
          Text(text = stringResource(R.string.download_action_retry), style = typography.label)
        }
      }
    }
  }
}
