package ir.chameh.app.features.poetdetail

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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import ir.chameh.app.R
import ir.chameh.app.components.AppTopBar
import ir.chameh.app.components.LibraryErrorState
import ir.chameh.app.components.LibraryLoadingState
import ir.chameh.app.components.formatPoetLifespan
import ir.chameh.app.components.isValidImageUrl
import ir.chameh.app.components.toPersianDigits
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.domain.model.CollectionSummary
import ir.chameh.app.domain.model.Poet

/**
 * Stateful route connecting [PoetDetailViewModel] to [PoetDetailScreen].
 */
@Composable
fun PoetDetailRoute(
  viewModel: PoetDetailViewModel,
  onCollectionClick: (Long) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  PoetDetailScreen(
    uiState = uiState,
    onCollectionClick = onCollectionClick,
    onRetry = viewModel::retry,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
  )
}

/**
 * Poet profile and collections screen.
 *
 * Strictly hides absent optional metadata (portrait, lifespan, biography, counts)
 * rather than rendering placeholder or synthetic values.
 */
@Composable
fun PoetDetailScreen(
  uiState: PoetDetailUiState,
  onCollectionClick: (Long) -> Unit,
  onRetry: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val topBarTitle =
    when (uiState) {
      is PoetDetailUiState.Content -> uiState.poet.name
      else -> stringResource(R.string.poet_detail_title)
    }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("poet_detail_screen"),
    containerColor = colors.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      AppTopBar(
        title = topBarTitle,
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
        PoetDetailUiState.Loading -> {
          LibraryLoadingState(testTag = "poet_detail_loading_state")
        }

        PoetDetailUiState.NotFound -> {
          LibraryErrorState(
            title = stringResource(R.string.poet_detail_not_found_title),
            message = stringResource(R.string.poet_detail_not_found_body),
            retryLabel = stringResource(R.string.action_back),
            onRetry = onNavigateBack,
            testTag = "poet_detail_not_found_state",
          )
        }

        is PoetDetailUiState.Error -> {
          LibraryErrorState(
            title = stringResource(R.string.poet_detail_error_title),
            message = stringResource(R.string.poet_detail_error_body),
            onRetry = onRetry,
            secondaryLabel = stringResource(R.string.action_back),
            onSecondaryAction = onNavigateBack,
            testTag = "poet_detail_error_state",
          )
        }

        is PoetDetailUiState.Content -> {
          PoetDetailContent(
            state = uiState,
            onCollectionClick = onCollectionClick,
          )
        }
      }
    }
  }
}

@Composable
private fun PoetDetailContent(
  state: PoetDetailUiState.Content,
  onCollectionClick: (Long) -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .widthIn(max = 640.dp)
        .testTag("poet_detail_list"),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "poet_header", contentType = "header") {
      PoetHeaderBlock(
        poet = state.poet,
        collectionCount = state.collections.size,
        totalPoemCount = state.totalPoemCount,
      )
    }

    val bio = state.poet.description?.trim()?.takeIf { it.isNotEmpty() }
    if (bio != null) {
      item(key = "poet_bio", contentType = "bio") {
        PoetBioSection(bio = bio)
      }
    }

    item(key = "collections_section_header", contentType = "section_header") {
      Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        HorizontalDivider(thickness = 1.dp, color = colors.divider)
        Spacer(modifier = Modifier.height(18.dp))
        Text(
          text = stringResource(R.string.poet_detail_collections_section),
          modifier = Modifier.semantics { heading() },
          style = typography.label,
          color = colors.accent,
        )
      }
    }

    if (state.collections.isEmpty()) {
      item(key = "poet_collections_empty", contentType = "empty") {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("poet_detail_empty_collections"),
          shape = RoundedCornerShape(12.dp),
          color = colors.surface,
          border = BorderStroke(1.dp, colors.border),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(
              imageVector = Icons.Outlined.AutoStories,
              contentDescription = null,
              tint = colors.accent,
              modifier = Modifier.size(30.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = stringResource(R.string.poet_detail_empty_collections_title),
              style = typography.titleMedium,
              color = colors.mainText,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.poet_detail_empty_collections_body),
              style = typography.bodySmall,
              color = colors.secondaryText,
              textAlign = TextAlign.Center,
            )
          }
        }
      }
    } else {
      items(
        items = state.collections,
        key = { summary -> summary.collection.id },
        contentType = { "collection_row" },
      ) { summary ->
        CollectionRow(
          summary = summary,
          onClick = { onCollectionClick(summary.collection.id) },
        )
      }
    }
  }
}

@Composable
private fun PoetHeaderBlock(
  poet: Poet,
  collectionCount: Int,
  totalPoemCount: Int,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  val validImageUrl = poet.imageUrl?.trim()?.takeIf { isValidImageUrl(it) }
  var imageLoadFailed by remember(validImageUrl) { mutableStateOf(false) }

  val lifespan =
    formatPoetLifespan(
      birthYear = poet.birthYear,
      deathYear = poet.deathYear,
      bornPrefix = stringResource(R.string.poet_detail_born_prefix),
      diedPrefix = stringResource(R.string.poet_detail_died_prefix),
    )

  val separator = stringResource(R.string.metric_separator)
  val metrics =
    buildList {
      if (collectionCount > 0) {
        add(stringResource(R.string.metric_collections_count, collectionCount.toPersianDigits()))
      }
      if (totalPoemCount > 0) {
        add(stringResource(R.string.metric_poems_count, totalPoemCount.toPersianDigits()))
      }
    }.joinToString(separator)

  Row(
    modifier = Modifier.fillMaxWidth().testTag("poet_detail_header"),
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
        modifier =
          Modifier
            .size(68.dp)
            .clip(CircleShape)
            .testTag("poet_detail_portrait"),
      )
      Spacer(modifier = Modifier.width(16.dp))
    }

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = poet.name,
        style = typography.display,
        color = colors.mainText,
        modifier = Modifier.testTag("poet_detail_name"),
      )
      if (!lifespan.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = lifespan,
          style = typography.body,
          color = colors.secondaryText,
          modifier = Modifier.testTag("poet_detail_lifespan"),
        )
      }
      if (metrics.isNotEmpty()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = metrics,
          style = typography.bodySmall,
          color = colors.accent,
          modifier = Modifier.testTag("poet_detail_metrics"),
        )
      }
    }
  }
}

@Composable
private fun PoetBioSection(bio: String) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("poet_detail_bio"),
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

@Composable
private fun CollectionRow(
  summary: CollectionSummary,
  onClick: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val shape = RoundedCornerShape(12.dp)

  val description = summary.collection.description?.trim()?.takeIf { it.isNotEmpty() }

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .clip(shape)
        .clickable(role = Role.Button, onClick = onClick)
        .testTag("collection_item_${summary.collection.id}"),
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
          text = summary.collection.title,
          style = typography.titleMedium,
          color = colors.mainText,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        if (description != null) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = description,
            style = typography.bodySmall,
            color = colors.secondaryText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (summary.poemCount > 0) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text =
              stringResource(
                R.string.metric_poems_count,
                summary.poemCount.toPersianDigits(),
              ),
            style = typography.labelSmall,
            color = colors.accent,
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
