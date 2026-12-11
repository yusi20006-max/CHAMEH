package ir.chameh.app.features.poemreader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.chameh.app.R
import ir.chameh.app.components.AppTopBar
import ir.chameh.app.components.LibraryEmptyState
import ir.chameh.app.components.LibraryErrorState
import ir.chameh.app.components.LibraryLoadingState
import ir.chameh.app.core.settings.LineSpacing
import ir.chameh.app.core.settings.PoetryFontSize
import ir.chameh.app.core.settings.ReadingLayout
import ir.chameh.app.core.settings.ReadingLayoutActions
import ir.chameh.app.core.settings.VerseSpacing
import ir.chameh.app.core.settings.labelResId
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.domain.model.Verse

private val TWO_COLUMN_COUPLET_BREAKPOINT = 560.dp

/**
 * Stateful route connecting [PoemReaderViewModel] to [PoemReaderScreen].
 */
@Composable
fun PoemReaderRoute(
  viewModel: PoemReaderViewModel,
  fontSize: PoetryFontSize,
  onSelectFontSize: (PoetryFontSize) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  readingLayout: ReadingLayout = ReadingLayout(),
  readingLayoutActions: ReadingLayoutActions = ReadingLayoutActions(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val isBookmarked by viewModel.isBookmarked.collectAsStateWithLifecycle()
  val bookmarkFailed by viewModel.bookmarkFailed.collectAsStateWithLifecycle()

  PoemReaderScreen(
    uiState = uiState,
    fontSize = fontSize,
    onSelectFontSize = onSelectFontSize,
    onRetry = viewModel::retry,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
    isBookmarked = isBookmarked,
    onToggleBookmark = viewModel::toggleBookmark,
    bookmarkFailed = bookmarkFailed,
    onBookmarkFailureShown = viewModel::consumeBookmarkFailure,
    readingLayout = readingLayout,
    readingLayoutActions = readingLayoutActions,
  )
}

/**
 * Distraction-free Persian poetry reading screen supporting both classical two-hemistich
 * couplets and free-form / Nimaic verses across all four Chameh themes.
 */
@Composable
fun PoemReaderScreen(
  uiState: PoemReaderUiState,
  fontSize: PoetryFontSize,
  onSelectFontSize: (PoetryFontSize) -> Unit,
  onRetry: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  isBookmarked: Boolean = false,
  onToggleBookmark: () -> Unit = {},
  bookmarkFailed: Boolean = false,
  onBookmarkFailureShown: () -> Unit = {},
  readingLayout: ReadingLayout = ReadingLayout(),
  readingLayoutActions: ReadingLayoutActions = ReadingLayoutActions(),
) {
  val colors = ChamehTheme.colors
  val snackbarHostState = remember { SnackbarHostState() }
  val bookmarkFailureMessage = stringResource(R.string.bookmark_save_failed)
  LaunchedEffect(bookmarkFailed) {
    if (bookmarkFailed) {
      snackbarHostState.showSnackbar(bookmarkFailureMessage)
      onBookmarkFailureShown()
    }
  }
  val separator = stringResource(R.string.metric_separator)
  var isFontControlsVisible by rememberSaveable { mutableStateOf(false) }

  val topBarTitle =
    when (uiState) {
      is PoemReaderUiState.Content -> uiState.poem.title
      is PoemReaderUiState.Empty -> uiState.poem.title
      else -> stringResource(R.string.poem_reader_title)
    }

  val topBarSubtitle =
    when (uiState) {
      is PoemReaderUiState.Content ->
        listOfNotNull(
            uiState.poet?.name?.takeIf { it.isNotBlank() },
            uiState.collection?.title?.takeIf { it.isNotBlank() },
          )
          .joinToString(separator)
          .takeIf { it.isNotEmpty() }
      is PoemReaderUiState.Empty ->
        listOfNotNull(
            uiState.poet?.name?.takeIf { it.isNotBlank() },
            uiState.collection?.title?.takeIf { it.isNotBlank() },
          )
          .joinToString(separator)
          .takeIf { it.isNotEmpty() }
      else -> null
    }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("poem_reader_screen"),
    containerColor = colors.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      Column(modifier = Modifier.fillMaxWidth()) {
        AppTopBar(
          title = topBarTitle,
          subtitle = topBarSubtitle,
          onNavigateBack = onNavigateBack,
          actions = {
            if (uiState is PoemReaderUiState.Content || uiState is PoemReaderUiState.Empty) {
              IconButton(
                onClick = onToggleBookmark,
                modifier =
                  Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("reader_bookmark_button"),
              ) {
                Icon(
                  imageVector =
                    if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                  contentDescription =
                    stringResource(
                      if (isBookmarked) R.string.cd_reader_remove_bookmark
                      else R.string.cd_reader_add_bookmark,
                    ),
                  tint = if (isBookmarked) colors.primary else colors.mainText,
                )
              }
            }
            if (uiState is PoemReaderUiState.Content) {
              IconButton(
                onClick = { isFontControlsVisible = !isFontControlsVisible },
                modifier =
                  Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("reader_font_size_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.FormatSize,
                  contentDescription = stringResource(R.string.cd_reader_font_size),
                  tint = if (isFontControlsVisible) colors.primary else colors.mainText,
                )
              }
            }
          },
        )

        AnimatedVisibility(
          visible = isFontControlsVisible && uiState is PoemReaderUiState.Content,
          enter = expandVertically() + fadeIn(),
          exit = shrinkVertically() + fadeOut(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            ReaderFontSizeBar(
              selectedSize = fontSize,
              onSelectSize = onSelectFontSize,
            )
            ReaderLayoutPanel(
              layout = readingLayout,
              actions = readingLayoutActions,
            )
          }
        }
      }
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
        PoemReaderUiState.Loading -> {
          LibraryLoadingState(testTag = "poem_reader_loading_state")
        }

        PoemReaderUiState.NotFound -> {
          LibraryErrorState(
            title = stringResource(R.string.poem_reader_not_found_title),
            message = stringResource(R.string.poem_reader_not_found_body),
            retryLabel = stringResource(R.string.action_back),
            onRetry = onNavigateBack,
            testTag = "poem_reader_not_found_state",
          )
        }

        is PoemReaderUiState.Error -> {
          LibraryErrorState(
            title = stringResource(R.string.poem_reader_error_title),
            message = stringResource(R.string.poem_reader_error_body),
            onRetry = onRetry,
            secondaryLabel = stringResource(R.string.action_back),
            onSecondaryAction = onNavigateBack,
            testTag = "poem_reader_error_state",
          )
        }

        is PoemReaderUiState.Empty -> {
          LibraryEmptyState(
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            title = stringResource(R.string.poem_reader_empty_title),
            body = stringResource(R.string.poem_reader_empty_body),
            testTag = "poem_reader_empty_state",
          )
        }

        is PoemReaderUiState.Content -> {
          PoemReaderContent(
            state = uiState,
            fontSize = fontSize,
            layout = readingLayout,
          )
        }
      }
    }
  }
}

@Composable
private fun ReaderLayoutPanel(
  layout: ReadingLayout,
  actions: ReadingLayoutActions,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(colors.surface)
        .testTag("reader_layout_panel"),
  ) {
    Box(
      modifier = Modifier.fillMaxWidth(),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
      ) {
        ReaderOptionRow(
          title = R.string.reader_line_spacing_title,
          options = LineSpacing.entries,
          selected = layout.lineSpacing,
          labelRes = { it.labelResId() },
          tag = { "line_spacing_option_${it.id}" },
          onSelect = actions.onSelectLineSpacing,
        )
        Spacer(modifier = Modifier.height(12.dp))
        ReaderOptionRow(
          title = R.string.reader_verse_spacing_title,
          options = VerseSpacing.entries,
          selected = layout.verseSpacing,
          labelRes = { it.labelResId() },
          tag = { "verse_spacing_option_${it.id}" },
          onSelect = actions.onSelectVerseSpacing,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .toggleable(
                value = layout.showVerseNumbers,
                role = Role.Switch,
                onValueChange = actions.onSetShowVerseNumbers,
              )
              .testTag("verse_numbers_toggle"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.reader_verse_numbers_title),
            style = typography.label,
            color = colors.mainText,
          )
          Switch(checked = layout.showVerseNumbers, onCheckedChange = null)
        }
      }
    }
    HorizontalDivider(thickness = 1.dp, color = colors.divider)
  }
}

@Composable
private fun <T> ReaderOptionRow(
  title: Int,
  options: List<T>,
  selected: T,
  labelRes: (T) -> Int,
  tag: (T) -> String,
  onSelect: (T) -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Text(
    text = stringResource(title),
    style = typography.labelSmall,
    color = colors.secondaryText,
  )
  Spacer(modifier = Modifier.height(8.dp))
  Row(
    modifier = Modifier.fillMaxWidth().selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    options.forEach { option ->
      val isSelected = option == selected
      val shape = RoundedCornerShape(10.dp)
      Surface(
        modifier =
          Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(shape)
            .selectable(
              selected = isSelected,
              role = Role.RadioButton,
              onClick = { onSelect(option) },
            )
            .testTag(tag(option)),
        shape = shape,
        color = if (isSelected) colors.selectedState else colors.background,
        border =
          BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) colors.primary else colors.border,
          ),
      ) {
        Box(
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(labelRes(option)),
            style = typography.label,
            color = if (isSelected) colors.onSelectedState else colors.mainText,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun ReaderFontSizeBar(
  selectedSize: PoetryFontSize,
  onSelectSize: (PoetryFontSize) -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(colors.surface)
        .testTag("reader_font_size_panel"),
  ) {
    Box(
      modifier = Modifier.fillMaxWidth(),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
      ) {
        Text(
          text = stringResource(R.string.reader_font_size_title),
          style = typography.labelSmall,
          color = colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth().selectableGroup(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PoetryFontSize.entries.forEach { preset ->
            val isSelected = preset == selectedSize
            val shape = RoundedCornerShape(10.dp)
            Surface(
              modifier =
                Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .clip(shape)
                  .selectable(
                    selected = isSelected,
                    role = Role.RadioButton,
                    onClick = { onSelectSize(preset) },
                  )
                  .testTag("font_size_option_${preset.id}"),
              shape = shape,
              color = if (isSelected) colors.selectedState else colors.background,
              border =
                BorderStroke(
                  width = if (isSelected) 1.5.dp else 1.dp,
                  color = if (isSelected) colors.primary else colors.border,
                ),
            ) {
              Box(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = stringResource(preset.labelRes),
                  style = typography.label,
                  color = if (isSelected) colors.onSelectedState else colors.mainText,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }
    }
    HorizontalDivider(thickness = 1.dp, color = colors.divider)
  }
}

@Composable
private fun PoemReaderContent(
  state: PoemReaderUiState.Content,
  fontSize: PoetryFontSize,
  layout: ReadingLayout,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val separator = stringResource(R.string.metric_separator)

  val poetryStyle =
    typography.poetryText.copy(
      fontSize = fontSize.fontSize,
      lineHeight = fontSize.lineHeight * layout.lineSpacing.multiplier,
    )

  val subtitleLine =
    listOfNotNull(
        state.poet?.name?.takeIf { it.isNotBlank() },
        state.collection?.title?.takeIf { it.isNotBlank() },
      )
      .joinToString(separator)
      .takeIf { it.isNotEmpty() }

  BoxWithConstraints(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val useTwoColumnCouplet = maxWidth >= TWO_COLUMN_COUPLET_BREAKPOINT

    LazyColumn(
      modifier =
        Modifier
          .fillMaxSize()
          .widthIn(max = 720.dp)
          .testTag("poem_reader_list"),
      contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
    ) {
      item(key = "poem_header", contentType = "poem_header") {
        Column(
          modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
          horizontalAlignment = Alignment.Start,
        ) {
          Text(
            text = state.poem.title,
            style = typography.headline,
            color = colors.mainText,
            modifier = Modifier.testTag("poem_reader_poem_title"),
          )
          if (subtitleLine != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = subtitleLine,
              style = typography.bodySmall,
              color = colors.secondaryText,
              modifier = Modifier.testTag("poem_reader_meta"),
            )
          }
          Spacer(modifier = Modifier.height(18.dp))
          HorizontalDivider(thickness = 1.dp, color = colors.divider)
        }
      }

      items(
        items = state.verses,
        key = { verse -> verse.id },
        contentType = { verse ->
          if (verse.isTwoHemistichCouplet()) "classical_couplet" else "free_verse"
        },
      ) { verse ->
        val gapScale = layout.verseSpacing.multiplier
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
        ) {
          if (layout.showVerseNumbers) {
            Text(
              text = String.format(Locale("fa"), "%d", verse.position + 1),
              style = typography.labelSmall,
              color = colors.secondaryText,
              modifier =
                Modifier
                  .widthIn(min = 32.dp)
                  .padding(end = 4.dp)
                  .testTag("verse_number_${verse.position}"),
            )
          }
          Box(modifier = Modifier.weight(1f)) {
            if (verse.isTwoHemistichCouplet()) {
              ClassicalCoupletItem(
                verse = verse,
                poetryStyle = poetryStyle,
                useTwoColumns = useTwoColumnCouplet,
                gapScale = gapScale,
              )
            } else {
              FreeFormVerseItem(
                verse = verse,
                poetryStyle = poetryStyle,
                gapScale = gapScale,
              )
            }
          }
        }
      }

      item(key = "poem_bottom_spacer", contentType = "spacer") {
        Spacer(modifier = Modifier.height(40.dp))
      }
    }
  }
}

private fun Verse.isTwoHemistichCouplet(): Boolean =
  !firstHemistich.isNullOrBlank() && !secondHemistich.isNullOrBlank()

@Composable
private fun ClassicalCoupletItem(
  verse: Verse,
  poetryStyle: TextStyle,
  useTwoColumns: Boolean,
  gapScale: Float = 1f,
) {
  val colors = ChamehTheme.colors
  val first = verse.firstHemistich.orEmpty()
  val second = verse.secondHemistich.orEmpty()

  if (useTwoColumns) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(bottom = (20 * gapScale).dp)
          .testTag("verse_couplet_${verse.position}"),
      horizontalArrangement = Arrangement.spacedBy(28.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Text(
        text = first,
        style = poetryStyle,
        color = colors.mainText,
        textAlign = TextAlign.Start,
        modifier = Modifier.weight(1f).testTag("verse_first_${verse.position}"),
      )
      Text(
        text = second,
        style = poetryStyle,
        color = colors.mainText,
        textAlign = TextAlign.Start,
        modifier = Modifier.weight(1f).testTag("verse_second_${verse.position}"),
      )
    }
  } else {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(bottom = (22 * gapScale).dp)
          .testTag("verse_couplet_${verse.position}"),
    ) {
      Text(
        text = first,
        style = poetryStyle,
        color = colors.mainText,
        textAlign = TextAlign.Start,
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(end = 12.dp)
            .testTag("verse_first_${verse.position}"),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = second,
        style = poetryStyle,
        color = colors.mainText,
        textAlign = TextAlign.Start,
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(start = 24.dp)
            .testTag("verse_second_${verse.position}"),
      )
    }
  }
}

@Composable
private fun FreeFormVerseItem(
  verse: Verse,
  poetryStyle: TextStyle,
  gapScale: Float = 1f,
) {
  val colors = ChamehTheme.colors

  Text(
    text = verse.text,
    style = poetryStyle,
    color = colors.mainText,
    textAlign = TextAlign.Start,
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(bottom = (12 * gapScale).dp)
        .testTag("verse_free_${verse.position}"),
  )
}
