package ir.chameh.app.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import ir.chameh.app.core.ui.theme.ChamehTheme

private const val LRI = "\u2066"
private const val PDI = "\u2069"

/**
 * Wraps Latin or technical tokens (such as semantic version numbers or package names)
 * with Unicode Left-to-Right Isolate markers so they render cleanly inside Persian RTL text.
 */
fun String.ltrIsolate(): String = "$LRI$this$PDI"

/**
 * Displays left-to-right technical strings (versions, build numbers, package IDs)
 * safely inside an RTL Persian layout.
 */
@Composable
fun LtrText(
  text: String,
  modifier: Modifier = Modifier,
  style: TextStyle = ChamehTheme.typography.bodySmall,
  color: Color = ChamehTheme.colors.secondaryText,
  maxLines: Int = 1,
) {
  Text(
    text = text,
    modifier = modifier,
    style = style.copy(textDirection = TextDirection.Ltr),
    color = color,
    maxLines = maxLines,
  )
}
