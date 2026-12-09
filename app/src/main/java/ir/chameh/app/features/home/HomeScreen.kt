package ir.chameh.app.features.home

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.chameh.app.R
import ir.chameh.app.components.toPersianDigits
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.domain.model.LibraryStats
import kotlinx.coroutines.launch

enum class HomeSection(
  @param:StringRes val labelRes: Int,
  @param:StringRes val emptyTitleRes: Int,
  @param:StringRes val emptyBodyRes: Int,
) {
  LIBRARY(
    labelRes = R.string.home_section_library,
    emptyTitleRes = R.string.home_empty_library_title,
    emptyBodyRes = R.string.home_empty_library_body,
  ),
  POETS(
    labelRes = R.string.home_section_poets,
    emptyTitleRes = R.string.home_empty_poets_title,
    emptyBodyRes = R.string.home_empty_poets_body,
  ),
  DOWNLOADS(
    labelRes = R.string.home_section_downloads,
    emptyTitleRes = R.string.home_empty_downloads_title,
    emptyBodyRes = R.string.home_empty_downloads_body,
  ),
}

/**
 * Minimal, text-focused Persian home screen for the Chameh v0.1.0 foundation.
 *
 * Intentionally avoids placeholder poetry datasets and presents clear, calm Persian
 * empty states for Library, Poets, and Downloads until content modules are added.
 */
@Composable
fun HomeScreen(
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
  libraryStats: LibraryStats = LibraryStats(),
  activeDownloadCount: Int = 0,
  downloadedPoetCount: Int = 0,
  onOpenPoets: (() -> Unit)? = null,
  onOpenCatalog: (() -> Unit)? = null,
  onOpenDownloads: (() -> Unit)? = null,
  onOpenSearch: (() -> Unit)? = null,
  onOpenBookmarks: (() -> Unit)? = null,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  var selectedSection by rememberSaveable { mutableStateOf(HomeSection.LIBRARY) }
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()
  val searchNotReadyMessage = stringResource(R.string.home_search_not_ready)

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("home_screen"),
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
  ) { innerPadding ->
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
      ) {
        HomeHeader(
          onOpenSettings = onOpenSettings,
          onOpenDownloads = onOpenDownloads,
          onOpenBookmarks = onOpenBookmarks,
        )

        Spacer(modifier = Modifier.height(24.dp))

        InitialSearchBar(
          onClick = {
            if (onOpenSearch != null) {
              onOpenSearch()
            } else {
              coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                  message = searchNotReadyMessage,
                  duration = SnackbarDuration.Short,
                )
              }
            }
          },
        )

        Spacer(modifier = Modifier.height(24.dp))

        HomeSectionTabs(
          selectedSection = selectedSection,
          onSelectSection = { selectedSection = it },
        )

        HorizontalDivider(
          thickness = 1.dp,
          color = colors.divider,
        )

        Spacer(modifier = Modifier.height(32.dp))

        when {
          libraryStats.poetCount > 0 && selectedSection != HomeSection.DOWNLOADS -> {
            HomeLibraryReadyCard(
              stats = libraryStats,
              onOpenPoets = onOpenPoets,
              onOpenCatalog = onOpenCatalog,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          selectedSection == HomeSection.DOWNLOADS &&
            (activeDownloadCount > 0 || downloadedPoetCount > 0) -> {
            HomeDownloadsSummaryCard(
              activeDownloadCount = activeDownloadCount,
              downloadedPoetCount = downloadedPoetCount,
              onOpenDownloads = onOpenDownloads,
              onOpenCatalog = onOpenCatalog,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          else -> {
            HomeEmptyState(
              section = selectedSection,
              onOpenPoets = if (selectedSection != HomeSection.DOWNLOADS) onOpenPoets else null,
              onOpenCatalog = onOpenCatalog,
              onOpenDownloads = if (selectedSection == HomeSection.DOWNLOADS) onOpenDownloads else null,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }

        Spacer(modifier = Modifier.weight(1f, fill = true))
        Spacer(modifier = Modifier.height(32.dp))

        Text(
          text = stringResource(R.string.home_footer_note),
          style = typography.labelSmall,
          color = colors.secondaryText,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
      }
    }
  }
}

@Composable
private fun HomeHeader(
  onOpenSettings: () -> Unit,
  onOpenDownloads: (() -> Unit)? = null,
  onOpenBookmarks: (() -> Unit)? = null,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.app_name),
        style = typography.display,
        color = colors.mainText,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = stringResource(R.string.app_subtitle),
        style = typography.bodySmall,
        color = colors.secondaryText,
      )
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      if (onOpenBookmarks != null) {
        IconButton(
          onClick = onOpenBookmarks,
          modifier =
            Modifier
              .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
              .testTag("home_bookmarks_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.BookmarkBorder,
            contentDescription = stringResource(R.string.bookmarks_title),
            tint = colors.mainText,
          )
        }
      }

      if (onOpenDownloads != null) {
        IconButton(
          onClick = onOpenDownloads,
          modifier =
            Modifier
              .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
              .testTag("home_downloads_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.DownloadForOffline,
            contentDescription = stringResource(R.string.action_open_downloads),
            tint = colors.mainText,
          )
        }
      }

      IconButton(
        onClick = onOpenSettings,
        modifier =
          Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("home_settings_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Settings,
          contentDescription = stringResource(R.string.cd_open_settings),
          tint = colors.mainText,
        )
      }
    }
  }
}

@Composable
private fun InitialSearchBar(
  onClick: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val shape = RoundedCornerShape(12.dp)

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .clip(shape)
        .clickable(role = Role.Button, onClick = onClick)
        .testTag("home_search_bar"),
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
    ) {
      Icon(
        imageVector = Icons.Outlined.Search,
        contentDescription = stringResource(R.string.cd_search_icon),
        tint = colors.secondaryText,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = stringResource(R.string.home_search_placeholder),
        style = typography.body,
        color = colors.secondaryText,
      )
    }
  }
}

@Composable
private fun HomeSectionTabs(
  selectedSection: HomeSection,
  onSelectSection: (HomeSection) -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .selectableGroup()
        .testTag("home_section_tabs"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    HomeSection.entries.forEach { section ->
      val isSelected = section == selectedSection
      val shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)

      Column(
        modifier =
          Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (isSelected) colors.selectedState else colors.background)
            .selectable(
              selected = isSelected,
              role = Role.Tab,
              onClick = { onSelectSection(section) },
            )
            .testTag("home_section_${section.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Box(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(section.labelRes),
            style = typography.label,
            color = if (isSelected) colors.onSelectedState else colors.secondaryText,
            maxLines = 1,
          )
        }
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(2.dp)
              .background(if (isSelected) colors.primary else colors.background),
        )
      }
    }
  }
}

@Composable
private fun HomeLibraryReadyCard(
  stats: LibraryStats,
  onOpenPoets: (() -> Unit)?,
  onOpenCatalog: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Surface(
    modifier = modifier.testTag("home_library_ready_card"),
    shape = RoundedCornerShape(14.dp),
    color = colors.surface,
    border = BorderStroke(1.dp, colors.border),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = Icons.Outlined.AutoStories,
        contentDescription = null,
        tint = colors.primary,
        modifier = Modifier.size(34.dp),
      )
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = stringResource(R.string.home_library_ready_title),
        style = typography.headline,
        color = colors.mainText,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text =
          stringResource(
            R.string.home_library_stats_summary,
            stats.poetCount.toPersianDigits(),
            stats.collectionCount.toPersianDigits(),
            stats.poemCount.toPersianDigits(),
          ),
        style = typography.body,
        color = colors.secondaryText,
        textAlign = TextAlign.Center,
      )
      if (onOpenPoets != null) {
        Spacer(modifier = Modifier.height(18.dp))
        OutlinedButton(
          onClick = onOpenPoets,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.primary),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("home_open_poets_button"),
        ) {
          Text(
            text = stringResource(R.string.action_browse_poets),
            style = typography.label,
          )
        }
      }
      if (onOpenCatalog != null) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onOpenCatalog,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.border),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("home_open_catalog_button"),
        ) {
          Text(
            text = stringResource(R.string.action_open_catalog),
            style = typography.label,
          )
        }
      }
    }
  }
}

@Composable
private fun HomeDownloadsSummaryCard(
  activeDownloadCount: Int,
  downloadedPoetCount: Int,
  onOpenDownloads: (() -> Unit)?,
  onOpenCatalog: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Surface(
    modifier = modifier.testTag("home_downloads_ready_card"),
    shape = RoundedCornerShape(14.dp),
    color = colors.surface,
    border = BorderStroke(1.dp, colors.border),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = Icons.Outlined.DownloadForOffline,
        contentDescription = null,
        tint = colors.primary,
        modifier = Modifier.size(34.dp),
      )
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = stringResource(R.string.downloads_section_offline),
        style = typography.headline,
        color = colors.mainText,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      val summaryParts = buildList {
        if (downloadedPoetCount > 0) {
          add(stringResource(R.string.metric_poets_count, downloadedPoetCount.toPersianDigits()))
        }
        if (activeDownloadCount > 0) {
          add(
            stringResource(
              R.string.home_downloads_active_summary,
              activeDownloadCount.toPersianDigits(),
            ),
          )
        }
      }
      if (summaryParts.isNotEmpty()) {
        Text(
          text = summaryParts.joinToString(stringResource(R.string.metric_separator)),
          style = typography.body,
          color = colors.secondaryText,
          textAlign = TextAlign.Center,
        )
      }
      if (onOpenDownloads != null) {
        Spacer(modifier = Modifier.height(18.dp))
        OutlinedButton(
          onClick = onOpenDownloads,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.primary),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("home_open_downloads_button"),
        ) {
          Text(
            text = stringResource(R.string.action_open_downloads),
            style = typography.label,
          )
        }
      }
      if (onOpenCatalog != null) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onOpenCatalog,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.border),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("home_open_catalog_button"),
        ) {
          Text(
            text = stringResource(R.string.action_open_catalog),
            style = typography.label,
          )
        }
      }
    }
  }
}

@Composable
private fun HomeEmptyState(
  section: HomeSection,
  onOpenPoets: (() -> Unit)? = null,
  onOpenCatalog: (() -> Unit)? = null,
  onOpenDownloads: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  val icon: ImageVector =
    when (section) {
      HomeSection.LIBRARY -> Icons.Outlined.AutoStories
      HomeSection.POETS -> Icons.Outlined.PersonOutline
      HomeSection.DOWNLOADS -> Icons.Outlined.DownloadForOffline
    }

  Column(
    modifier =
      modifier
        .padding(horizontal = 16.dp, vertical = 28.dp)
        .testTag("home_empty_state_${section.name.lowercase()}"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = colors.accent,
      modifier = Modifier.size(36.dp),
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = stringResource(section.emptyTitleRes),
      style = typography.headline,
      color = colors.mainText,
      textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(10.dp))

    Text(
      text = stringResource(section.emptyBodyRes),
      style = typography.body,
      color = colors.secondaryText,
      textAlign = TextAlign.Center,
      modifier = Modifier.widthIn(max = 360.dp),
    )

    if (onOpenCatalog != null) {
      Spacer(modifier = Modifier.height(20.dp))
      OutlinedButton(
        onClick = onOpenCatalog,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.primary),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("home_open_catalog_button"),
      ) {
        Text(
          text = stringResource(R.string.action_open_catalog),
          style = typography.label,
        )
      }
    }

    if (onOpenPoets != null) {
      Spacer(modifier = Modifier.height(if (onOpenCatalog != null) 10.dp else 20.dp))
      OutlinedButton(
        onClick = onOpenPoets,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("home_open_poets_button"),
      ) {
        Text(
          text = stringResource(R.string.home_open_poets_empty_hint),
          style = typography.label,
        )
      }
    }

    if (onOpenDownloads != null) {
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedButton(
        onClick = onOpenDownloads,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.secondaryText),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("home_open_downloads_button"),
      ) {
        Text(
          text = stringResource(R.string.action_open_downloads),
          style = typography.label,
        )
      }
    }
  }
}
