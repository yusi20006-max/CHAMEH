package ir.chameh.app.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.chameh.app.R
import ir.chameh.app.core.ui.theme.ChamehTheme

/**
 * Calm centered loading state consistent with Chameh's four themes.
 */
@Composable
fun LibraryLoadingState(
  modifier: Modifier = Modifier,
  message: String = stringResource(R.string.state_loading),
  testTag: String = "library_loading_state",
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Box(
    modifier = modifier.fillMaxSize().testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(24.dp),
    ) {
      CircularProgressIndicator(
        color = colors.primary,
        trackColor = colors.divider,
        strokeWidth = 2.5.dp,
        modifier = Modifier.size(32.dp),
      )
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = message,
        style = typography.bodySmall,
        color = colors.secondaryText,
        textAlign = TextAlign.Center,
      )
    }
  }
}

/**
 * Quiet, text-focused Persian empty state for library browsing screens.
 */
@Composable
fun LibraryEmptyState(
  icon: ImageVector,
  title: String,
  body: String,
  modifier: Modifier = Modifier,
  testTag: String = "library_empty_state",
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  actionTestTag: String = "library_empty_action_button",
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Box(
    modifier = modifier.fillMaxSize().testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 420.dp)
          .padding(horizontal = 24.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = colors.accent,
        modifier = Modifier.size(38.dp),
      )
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = title,
        style = typography.headline,
        color = colors.mainText,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = body,
        style = typography.body,
        color = colors.secondaryText,
        textAlign = TextAlign.Center,
      )
      if (!actionLabel.isNullOrBlank() && onAction != null) {
        Spacer(modifier = Modifier.height(20.dp))
        OutlinedButton(
          onClick = onAction,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.border),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag(actionTestTag),
        ) {
          Text(
            text = actionLabel,
            style = typography.label,
          )
        }
      }
    }
  }
}

/**
 * Clear, non-alarming Persian error state with optional retry and back actions.
 */
@Composable
fun LibraryErrorState(
  title: String,
  message: String,
  modifier: Modifier = Modifier,
  testTag: String = "library_error_state",
  retryLabel: String? = stringResource(R.string.action_retry),
  onRetry: (() -> Unit)? = null,
  secondaryLabel: String? = null,
  onSecondaryAction: (() -> Unit)? = null,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Box(
    modifier = modifier.fillMaxSize().testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 420.dp)
          .padding(horizontal = 24.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = Icons.Outlined.ErrorOutline,
        contentDescription = null,
        tint = colors.error,
        modifier = Modifier.size(38.dp),
      )
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = title,
        style = typography.headline,
        color = colors.mainText,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = message,
        style = typography.body,
        color = colors.secondaryText,
        textAlign = TextAlign.Center,
      )
      if (!retryLabel.isNullOrBlank() && onRetry != null) {
        Spacer(modifier = Modifier.height(20.dp))
        OutlinedButton(
          onClick = onRetry,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.primary),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("${testTag}_retry"),
        ) {
          Text(text = retryLabel, style = typography.label)
        }
      }
      if (!secondaryLabel.isNullOrBlank() && onSecondaryAction != null) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onSecondaryAction,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.border),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.mainText),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("${testTag}_secondary"),
        ) {
          Text(text = secondaryLabel, style = typography.label)
        }
      }
    }
  }
}

/**
 * Subtle pagination footer shown at the end of paginated lists when loading more items
 * or recovering from a page-load error.
 */
@Composable
fun PaginationFooter(
  isLoadingMore: Boolean,
  loadMoreError: Boolean,
  onRetryLoadMore: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(vertical = 16.dp),
    contentAlignment = Alignment.Center,
  ) {
    when {
      isLoadingMore -> {
        CircularProgressIndicator(
          color = colors.primary,
          trackColor = colors.divider,
          strokeWidth = 2.dp,
          modifier = Modifier.size(24.dp).testTag("pagination_loading_indicator"),
        )
      }
      loadMoreError -> {
        OutlinedButton(
          onClick = onRetryLoadMore,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.border),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
          modifier = Modifier.heightIn(min = 48.dp).testTag("pagination_retry_button"),
        ) {
          Text(
            text = stringResource(R.string.action_retry_load_more),
            style = typography.label,
          )
        }
      }
    }
  }
}
