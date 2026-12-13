package ir.chameh.app.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.chameh.app.R
import ir.chameh.app.core.ui.theme.ChamehTheme

/**
 * Minimal, flat, RTL-aware top bar used across Chameh screens.
 *
 * Uses a single hairline divider instead of elevation shadows to keep the visual
 * hierarchy quiet and text-focused.
 */
@Composable
fun AppTopBar(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  onNavigateBack: (() -> Unit)? = null,
  actions: @Composable RowScope.() -> Unit = {},
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .background(colors.background)
        .statusBarsPadding(),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 60.dp)
          .padding(horizontal = 8.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Start,
    ) {
      if (onNavigateBack != null) {
        IconButton(
          onClick = onNavigateBack,
          modifier =
            Modifier
              .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
              .testTag("top_bar_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.cd_navigate_back),
            tint = colors.mainText,
          )
        }
        Spacer(modifier = Modifier.width(4.dp))
      } else {
        Spacer(modifier = Modifier.width(12.dp))
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.Center,
      ) {
        Text(
          text = title,
          modifier = Modifier.semantics { heading() },
          style = typography.title,
          color = colors.mainText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = typography.bodySmall,
            color = colors.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        content = actions,
      )
    }

    HorizontalDivider(
      thickness = 1.dp,
      color = colors.divider,
    )
  }
}
