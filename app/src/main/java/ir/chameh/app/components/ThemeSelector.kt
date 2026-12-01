package ir.chameh.app.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ir.chameh.app.R
import ir.chameh.app.core.ui.theme.ChamehColorPalette
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.core.ui.theme.paletteFor

/**
 * Reusable theme picker displaying all four Chameh themes with live palette previews,
 * clear selected-state affordances, RTL layout support, and TalkBack radio semantics.
 */
@Composable
fun ThemeSelector(
  selectedTheme: ThemeMode,
  onSelectTheme: (ThemeMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .selectableGroup()
        .testTag("theme_selector"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    ThemeMode.entries.forEach { themeMode ->
      val isSelected = themeMode == selectedTheme
      ThemeOptionRow(
        themeMode = themeMode,
        previewPalette = paletteFor(themeMode),
        selected = isSelected,
        onClick = { onSelectTheme(themeMode) },
      )
    }
  }
}

@Composable
private fun ThemeOptionRow(
  themeMode: ThemeMode,
  previewPalette: ChamehColorPalette,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val shape = RoundedCornerShape(12.dp)

  val containerColor = if (selected) colors.selectedState else colors.surface
  val borderColor = if (selected) colors.primary else colors.border
  val borderWidth = if (selected) 1.5.dp else 1.dp

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .clip(shape)
        .selectable(
          selected = selected,
          role = Role.RadioButton,
          onClick = onClick,
        )
        .testTag("theme_option_${themeMode.id}"),
    shape = shape,
    color = containerColor,
    border = BorderStroke(borderWidth, borderColor),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ThemePaletteSwatch(
        previewPalette = previewPalette,
        outlineColor = colors.border,
      )

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(themeMode.titleRes),
          style = typography.titleMedium,
          color = if (selected) colors.onSelectedState else colors.mainText,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = stringResource(themeMode.descriptionRes),
          style = typography.bodySmall,
          color = colors.secondaryText,
        )
      }

      Spacer(modifier = Modifier.width(12.dp))

      SelectionIndicator(selected = selected)
    }
  }
}

@Composable
private fun ThemePaletteSwatch(
  previewPalette: ChamehColorPalette,
  outlineColor: androidx.compose.ui.graphics.Color,
) {
  Box(
    modifier =
      Modifier
        .size(40.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(previewPalette.background)
        .border(1.dp, outlineColor, RoundedCornerShape(10.dp)),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(previewPalette.primary),
      )
      Box(
        modifier =
          Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(previewPalette.accent),
      )
    }
  }
}

@Composable
private fun SelectionIndicator(selected: Boolean) {
  val colors = ChamehTheme.colors

  Box(
    modifier =
      Modifier
        .size(24.dp)
        .clip(CircleShape)
        .background(if (selected) colors.primary else colors.background)
        .border(
          width = 1.5.dp,
          color = if (selected) colors.primary else colors.border,
          shape = CircleShape,
        ),
    contentAlignment = Alignment.Center,
  ) {
    if (selected) {
      Icon(
        imageVector = Icons.Rounded.Check,
        contentDescription = stringResource(R.string.cd_theme_selected),
        tint = colors.onPrimary,
        modifier = Modifier.size(15.dp),
      )
    }
  }
}
