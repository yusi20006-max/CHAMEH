package ir.chameh.app.features.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ir.chameh.app.R
import ir.chameh.app.components.AppTopBar
import ir.chameh.app.components.LtrText
import ir.chameh.app.components.ThemeSelector
import ir.chameh.app.core.settings.AppVersionInfo
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode

/**
 * Settings screen providing appearance customization (four themes) and app information.
 */
@Composable
fun SettingsScreen(
  selectedTheme: ThemeMode,
  onSelectTheme: (ThemeMode) -> Unit,
  onNavigateBack: () -> Unit,
  onOpenAbout: () -> Unit,
  versionInfo: AppVersionInfo = AppVersionInfo.current(),
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("settings_screen"),
    containerColor = colors.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      AppTopBar(
        title = stringResource(R.string.settings_title),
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
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
      ) {
        // Section 1: Appearance / Theme
        Text(
          text = stringResource(R.string.settings_section_appearance),
          modifier = Modifier.semantics { heading() },
          style = typography.label,
          color = colors.accent,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
          text = stringResource(R.string.settings_theme_title),
          style = typography.headline,
          color = colors.mainText,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
          text = stringResource(R.string.settings_theme_subtitle),
          style = typography.bodySmall,
          color = colors.secondaryText,
        )

        Spacer(modifier = Modifier.height(16.dp))

        ThemeSelector(
          selectedTheme = selectedTheme,
          onSelectTheme = onSelectTheme,
        )

        Spacer(modifier = Modifier.height(28.dp))

        HorizontalDivider(
          thickness = 1.dp,
          color = colors.divider,
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Section 2: About Chameh
        Text(
          text = stringResource(R.string.settings_section_about),
          modifier = Modifier.semantics { heading() },
          style = typography.label,
          color = colors.accent,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          color = colors.surface,
          border = BorderStroke(1.dp, colors.border),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
              Text(
                text = stringResource(R.string.app_name),
                style = typography.title,
                color = colors.mainText,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = stringResource(R.string.app_subtitle),
                style = typography.bodySmall,
                color = colors.secondaryText,
              )
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = stringResource(R.string.settings_about_summary),
                style = typography.body,
                color = colors.mainText,
              )
            }

            HorizontalDivider(thickness = 1.dp, color = colors.divider)

            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 14.dp)
                  .testTag("settings_version_row"),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.settings_version_label),
                style = typography.body,
                color = colors.mainText,
              )
              LtrText(
                text = "${versionInfo.versionName} (${versionInfo.versionCode})",
                style = typography.bodySmall,
                color = colors.secondaryText,
              )
            }

            HorizontalDivider(thickness = 1.dp, color = colors.divider)

            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(min = 56.dp)
                  .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                  .clickable(role = Role.Button, onClick = onOpenAbout)
                  .padding(horizontal = 16.dp, vertical = 14.dp)
                  .testTag("settings_about_row"),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.settings_about_page_label),
                  style = typography.titleMedium,
                  color = colors.mainText,
                )
                Text(
                  text = stringResource(R.string.settings_about_page_hint),
                  style = typography.bodySmall,
                  color = colors.secondaryText,
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(R.string.cd_open_about),
                tint = colors.secondaryText,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }
}
