package ir.chameh.app.features.downloads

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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.chameh.app.R
import ir.chameh.app.components.AppTopBar
import ir.chameh.app.components.LibraryEmptyState
import ir.chameh.app.components.LibraryErrorState
import ir.chameh.app.components.LibraryLoadingState
import ir.chameh.app.components.downloadStatusLabelRes
import ir.chameh.app.components.formatByteSizeLabel
import ir.chameh.app.components.formatDownloadTimestamp
import ir.chameh.app.components.toPersianDigits
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.DownloadTask
import ir.chameh.app.domain.model.DownloadedCollectionInfo
import ir.chameh.app.domain.model.DownloadedPoetSummary

private sealed interface DeleteTarget {
  data class Poet(val poetId: Long, val poetName: String) : DeleteTarget

  data class Collection(val collectionId: Long, val collectionTitle: String) : DeleteTarget
}

@Composable
fun DownloadsRoute(
  viewModel: DownloadsViewModel,
  onOpenCatalog: () -> Unit,
  onOpenPoet: (Long) -> Unit,
  onOpenCollection: (Long) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val feedbackEvent by viewModel.feedbackEvent.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  val deleteSuccessMsg = stringResource(R.string.downloads_delete_success)
  val deleteErrorMsg = stringResource(R.string.downloads_delete_error)

  LaunchedEffect(feedbackEvent) {
    val event = feedbackEvent ?: return@LaunchedEffect
    val message =
      when (event) {
        DownloadsFeedbackEvent.Deleted -> deleteSuccessMsg
        DownloadsFeedbackEvent.DeleteError -> deleteErrorMsg
      }
    snackbarHostState.currentSnackbarData?.dismiss()
    snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
    viewModel.consumeFeedbackEvent()
  }

  DownloadsScreen(
    uiState = uiState,
    snackbarHostState = snackbarHostState,
    onCancelTask = viewModel::cancelTask,
    onRetryTask = viewModel::retryTask,
    onDeletePoet = viewModel::deletePoet,
    onDeleteCollection = viewModel::deleteCollection,
    onOpenCatalog = onOpenCatalog,
    onOpenPoet = onOpenPoet,
    onOpenCollection = onOpenCollection,
    onRetryObserve = viewModel::retryObserve,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
  )
}

@Composable
fun DownloadsScreen(
  uiState: DownloadsUiState,
  onCancelTask: (String) -> Unit,
  onRetryTask: (String) -> Unit,
  onDeletePoet: (Long) -> Unit,
  onDeleteCollection: (Long) -> Unit,
  onOpenCatalog: () -> Unit,
  onOpenPoet: (Long) -> Unit,
  onOpenCollection: (Long) -> Unit,
  onRetryObserve: () -> Unit,
  onNavigateBack: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
  snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
  val colors = ChamehTheme.colors
  var pendingDelete by remember { mutableStateOf<DeleteTarget?>(null) }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("downloads_screen"),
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
        title = stringResource(R.string.downloads_title),
        onNavigateBack = onNavigateBack,
        actions = {
          IconButton(
            onClick = onOpenCatalog,
            modifier =
              Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("downloads_open_catalog_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.CloudDownload,
              contentDescription = stringResource(R.string.action_open_catalog),
              tint = colors.mainText,
            )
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
      when (uiState) {
        DownloadsUiState.Loading -> {
          LibraryLoadingState(testTag = "downloads_loading_state")
        }

        DownloadsUiState.Empty -> {
          LibraryEmptyState(
            icon = Icons.Outlined.DownloadForOffline,
            title = stringResource(R.string.downloads_empty_title),
            body = stringResource(R.string.downloads_empty_body),
            actionLabel = stringResource(R.string.action_open_catalog),
            onAction = onOpenCatalog,
            actionTestTag = "downloads_empty_catalog_button",
            testTag = "downloads_empty_state",
          )
        }

        is DownloadsUiState.Error -> {
          LibraryErrorState(
            title = stringResource(R.string.downloads_error_title),
            message = uiState.message ?: stringResource(R.string.downloads_error_body),
            onRetry = onRetryObserve,
            testTag = "downloads_error_state",
          )
        }

        is DownloadsUiState.Content -> {
          DownloadsContentList(
            state = uiState,
            onCancelTask = onCancelTask,
            onRetryTask = onRetryTask,
            onOpenPoet = onOpenPoet,
            onOpenCollection = onOpenCollection,
            onRequestDeletePoet = { poetId, poetName ->
              pendingDelete = DeleteTarget.Poet(poetId = poetId, poetName = poetName)
            },
            onRequestDeleteCollection = { collectionId, title ->
              pendingDelete = DeleteTarget.Collection(collectionId = collectionId, collectionTitle = title)
            },
          )
        }
      }
    }
  }

  val target = pendingDelete
  if (target != null) {
    DeleteConfirmationDialog(
      target = target,
      onConfirm = {
        when (target) {
          is DeleteTarget.Poet -> onDeletePoet(target.poetId)
          is DeleteTarget.Collection -> onDeleteCollection(target.collectionId)
        }
        pendingDelete = null
      },
      onDismiss = { pendingDelete = null },
    )
  }
}

@Composable
private fun DownloadsContentList(
  state: DownloadsUiState.Content,
  onCancelTask: (String) -> Unit,
  onRetryTask: (String) -> Unit,
  onOpenPoet: (Long) -> Unit,
  onOpenCollection: (Long) -> Unit,
  onRequestDeletePoet: (Long, String) -> Unit,
  onRequestDeleteCollection: (Long, String) -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .widthIn(max = 640.dp)
        .testTag("downloads_content_list"),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (state.tasks.isNotEmpty()) {
      item(key = "section_tasks", contentType = "section_header") {
        Text(
          text = stringResource(R.string.downloads_section_active),
          modifier = Modifier.semantics { heading() },
          style = typography.label,
          color = colors.accent,
        )
      }

      items(
        items = state.tasks,
        key = { "task_${it.id}" },
        contentType = { "download_task" },
      ) { task ->
        DownloadTaskCard(
          task = task,
          onCancel = { onCancelTask(task.id) },
          onRetry = { onRetryTask(task.id) },
        )
      }
    }

    if (state.downloadedPoets.isNotEmpty()) {
      item(key = "section_offline", contentType = "section_header") {
        if (state.tasks.isNotEmpty()) {
          Spacer(modifier = Modifier.height(6.dp))
        }
        Text(
          text = stringResource(R.string.downloads_section_offline),
          modifier = Modifier.semantics { heading() },
          style = typography.label,
          color = colors.accent,
        )
      }

      items(
        items = state.downloadedPoets,
        key = { "downloaded_poet_${it.poet.id}" },
        contentType = { "downloaded_poet" },
      ) { summary ->
        DownloadedPoetCard(
          summary = summary,
          onOpenPoet = { onOpenPoet(summary.poet.id) },
          onOpenCollection = onOpenCollection,
          onDeletePoet = { onRequestDeletePoet(summary.poet.id, summary.poet.name) },
          onDeleteCollection = onRequestDeleteCollection,
        )
      }
    }
  }
}

@Composable
private fun DownloadTaskCard(
  task: DownloadTask,
  onCancel: () -> Unit,
  onRetry: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("downloads_task_item_${task.id}"),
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
          text = task.poetName,
          style = typography.title,
          color = colors.mainText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (task.status.isActive) colors.selectedState else colors.surfaceVariant,
          border = BorderStroke(1.dp, colors.border),
        ) {
          Text(
            text = stringResource(downloadStatusLabelRes(task.status)),
            style = typography.labelSmall,
            color =
              when (task.status) {
                DownloadStatus.FAILED -> colors.error
                DownloadStatus.COMPLETED -> colors.accent
                else -> colors.primary
              },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      if (task.selectedCollectionsLabel.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = task.selectedCollectionsLabel,
          style = typography.bodySmall,
          color = colors.secondaryText,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (task.status.isActive) {
        Spacer(modifier = Modifier.height(10.dp))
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

        val metrics = buildList {
          if (task.totalPoems > 0) {
            add(
              stringResource(
                R.string.download_progress_poems,
                task.processedPoems.toPersianDigits(),
                task.totalPoems.toPersianDigits(),
              ),
            )
          }
          if (task.totalCollections > 0) {
            add(
              stringResource(
                R.string.download_progress_collections,
                task.processedCollections.toPersianDigits(),
                task.totalCollections.toPersianDigits(),
              ),
            )
          }
          if (task.processedVerses > 0) {
            add(
              stringResource(
                R.string.download_progress_verses,
                task.processedVerses.toPersianDigits(),
              ),
            )
          }
        }
        if (metrics.isNotEmpty()) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = metrics.joinToString(stringResource(R.string.metric_separator)),
            style = typography.bodySmall,
            color = colors.secondaryText,
          )
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onCancel,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.border),
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .testTag("downloads_cancel_button_${task.id}"),
        ) {
          Text(
            text = stringResource(R.string.download_action_cancel),
            style = typography.label,
          )
        }
      } else if (task.status == DownloadStatus.COMPLETED) {
        val separator = stringResource(R.string.metric_separator)
        val byteLabel =
          formatByteSizeLabel(task.payloadBytes)?.let { (resId, formatted) ->
            stringResource(resId, formatted)
          }
        val dateLabel =
          task.completedAt?.let { millis ->
            formatDownloadTimestamp(millis)?.let { formatted ->
              stringResource(R.string.download_date_label, formatted)
            }
          }
        val details =
          listOfNotNull(
            if (task.processedPoems > 0) {
              stringResource(R.string.metric_poems_count, task.processedPoems.toPersianDigits())
            } else {
              null
            },
            if (task.processedVerses > 0) {
              stringResource(R.string.metric_verses_count, task.processedVerses.toPersianDigits())
            } else {
              null
            },
            byteLabel,
            dateLabel,
          ).joinToString(separator)

        if (details.isNotEmpty()) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = details,
            style = typography.labelSmall,
            color = colors.secondaryText,
          )
        }
      } else {
        val err = task.errorMessage?.takeIf { it.isNotBlank() }
        if (err != null) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = err,
            style = typography.bodySmall,
            color = colors.error,
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onRetry,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.primary),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .testTag("downloads_retry_button_${task.id}"),
        ) {
          Text(
            text = stringResource(R.string.download_action_retry),
            style = typography.label,
          )
        }
      }
    }
  }
}

@Composable
private fun DownloadedPoetCard(
  summary: DownloadedPoetSummary,
  onOpenPoet: () -> Unit,
  onOpenCollection: (Long) -> Unit,
  onDeletePoet: () -> Unit,
  onDeleteCollection: (Long, String) -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val separator = stringResource(R.string.metric_separator)

  val byteLabel =
    formatByteSizeLabel(summary.totalPayloadBytes)?.let { (resId, formatted) ->
      stringResource(resId, formatted)
    }
  val dateLabel =
    formatDownloadTimestamp(summary.latestDownloadedAt)?.let { formatted ->
      stringResource(R.string.download_date_label, formatted)
    }
  val summaryMetrics =
    listOfNotNull(
      stringResource(R.string.metric_collections_count, summary.collections.size.toPersianDigits()),
      stringResource(R.string.metric_poems_count, summary.totalPoems.toPersianDigits()),
      stringResource(R.string.metric_verses_count, summary.totalVerses.toPersianDigits()),
      byteLabel,
      dateLabel,
    ).joinToString(separator)

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("downloads_poet_card_${summary.poet.id}"),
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
          text = summary.poet.name,
          style = typography.title,
          color = colors.mainText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = colors.surfaceVariant,
          border = BorderStroke(1.dp, colors.border),
        ) {
          Text(
            text = stringResource(R.string.download_offline_badge),
            style = typography.labelSmall,
            color = colors.accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = summaryMetrics,
        style = typography.bodySmall,
        color = colors.secondaryText,
      )

      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onOpenPoet,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.primary),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("downloads_open_poet_button_${summary.poet.id}"),
        ) {
          Text(
            text = stringResource(R.string.download_action_open_poet),
            style = typography.label,
          )
        }
        OutlinedButton(
          onClick = onDeletePoet,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.error),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("downloads_delete_poet_button_${summary.poet.id}"),
        ) {
          Text(
            text = stringResource(R.string.download_action_delete_poet),
            style = typography.label,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      HorizontalDivider(thickness = 1.dp, color = colors.divider)

      summary.collections.forEach { info ->
        DownloadedCollectionRow(
          info = info,
          onOpen = { onOpenCollection(info.collection.id) },
          onDelete = { onDeleteCollection(info.collection.id, info.collection.title) },
        )
      }
    }
  }
}

@Composable
private fun DownloadedCollectionRow(
  info: DownloadedCollectionInfo,
  onOpen: () -> Unit,
  onDelete: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val separator = stringResource(R.string.metric_separator)
  val metrics =
    listOf(
      stringResource(R.string.metric_poems_count, info.poemCount.toPersianDigits()),
      stringResource(R.string.metric_verses_count, info.verseCount.toPersianDigits()),
    ).joinToString(separator)

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .clip(RoundedCornerShape(8.dp))
        .clickable(role = Role.Button, onClick = onOpen)
        .padding(vertical = 8.dp, horizontal = 4.dp)
        .testTag("downloads_open_collection_${info.collection.id}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = info.collection.title,
        style = typography.body,
        color = colors.mainText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = metrics,
        style = typography.labelSmall,
        color = colors.secondaryText,
      )
    }
    IconButton(
      onClick = onDelete,
      modifier =
        Modifier
          .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
          .testTag("downloads_delete_collection_button_${info.collection.id}"),
    ) {
      Icon(
        imageVector = Icons.Outlined.DeleteOutline,
        contentDescription = stringResource(R.string.download_action_delete_collection),
        tint = colors.error,
      )
    }
  }
}

@Composable
private fun DeleteConfirmationDialog(
  target: DeleteTarget,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  val title =
    when (target) {
      is DeleteTarget.Poet -> stringResource(R.string.delete_poet_confirm_title)
      is DeleteTarget.Collection -> stringResource(R.string.delete_collection_confirm_title)
    }
  val body =
    when (target) {
      is DeleteTarget.Poet -> stringResource(R.string.delete_poet_confirm_body, target.poetName)
      is DeleteTarget.Collection ->
        stringResource(R.string.delete_collection_confirm_body, target.collectionTitle)
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.surface,
    titleContentColor = colors.mainText,
    textContentColor = colors.secondaryText,
    title = {
      Text(text = title, style = typography.title)
    },
    text = {
      Text(text = body, style = typography.body)
    },
    confirmButton = {
      TextButton(
        onClick = onConfirm,
        modifier = Modifier.heightIn(min = 48.dp).testTag("downloads_confirm_delete_button"),
      ) {
        Text(
          text = stringResource(R.string.action_confirm_delete),
          style = typography.label,
          color = colors.error,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp).testTag("downloads_cancel_delete_button"),
      ) {
        Text(
          text = stringResource(R.string.action_cancel_dialog),
          style = typography.label,
          color = colors.primary,
        )
      }
    },
  )
}
