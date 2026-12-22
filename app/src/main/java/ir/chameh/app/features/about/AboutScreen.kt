package ir.chameh.app.features.about

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ir.chameh.app.R
import ir.chameh.app.components.AppTopBar
import ir.chameh.app.components.LtrText
import ir.chameh.app.core.settings.AppVersionInfo
import ir.chameh.app.core.ui.theme.ChamehTheme

/**
 * Clean, minimal About screen describing Chameh's purpose and displaying live version metadata.
 */
@Composable
fun AboutScreen(
  onNavigateBack: () -> Unit,
  versionInfo: AppVersionInfo = AppVersionInfo.current(),
  modifier: Modifier = Modifier,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography
  val uriHandler = LocalUriHandler.current

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("about_screen"),
    containerColor = colors.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      AppTopBar(
        title = stringResource(R.string.about_title),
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
            .padding(horizontal = 20.dp, vertical = 24.dp),
      ) {
        Text(
          text = stringResource(R.string.app_name),
          style = typography.display,
          color = colors.mainText,
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
          text = stringResource(R.string.app_subtitle),
          style = typography.titleMedium,
          color = colors.secondaryText,
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
          text = stringResource(R.string.about_paragraph_1),
          style = typography.bodyLarge,
          color = colors.mainText,
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
          text = stringResource(R.string.about_paragraph_2),
          style = typography.body,
          color = colors.secondaryText,
        )

        Spacer(modifier = Modifier.height(28.dp))

        HorizontalDivider(thickness = 1.dp, color = colors.divider)

        Spacer(modifier = Modifier.height(20.dp))

        Text(
          text = stringResource(R.string.about_principles_title),
          modifier = Modifier.semantics { heading() },
          style = typography.label,
          color = colors.accent,
        )

        Spacer(modifier = Modifier.height(12.dp))

        val principles =
          listOf(
            stringResource(R.string.about_principle_text_focus),
            stringResource(R.string.about_principle_offline),
            stringResource(R.string.about_principle_privacy),
          )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          principles.forEach { principle ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Text(
                text = "•",
                style = typography.body,
                color = colors.primary,
              )
              Text(
                text = principle,
                style = typography.body,
                color = colors.mainText,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(28.dp))

        HorizontalDivider(thickness = 1.dp, color = colors.divider)

        Spacer(modifier = Modifier.height(20.dp))

        Text(
          text = "منبع محتوا و حقوق استفاده",
          style = typography.label,
          color = colors.accent,
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
          text = "اشعار این برنامه از گنجور (ganjoor.net) دریافت می‌شود. پایگاه داده‌ی گنجور با مجوز CC BY-NC-SA 4.0 منتشر شده است. چامه برنامه‌ای غیرتجاری است و برای آن هیچ هزینه‌ای دریافت نمی‌شود.",
          style = typography.body,
          color = colors.mainText,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = "مخزن داده‌های گنجور: github.com/ganjoor/ganjoor-data",
          style = typography.body,
          color = colors.primary,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clickable(role = Role.Button) {
                uriHandler.openUri("https://github.com/ganjoor/ganjoor-data")
              }
              .testTag("about_ganjoor_link"),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = "مجوز نرم‌افزار GanjoorService (GPL-3.0) به‌معنای مجوز یکسان برای متن شعرها نیست. حقوق و شرایط بازنشر هر اثر، به‌ویژه آثار معاصر، باید جداگانه بررسی شود.",
          style = typography.bodySmall,
          color = colors.secondaryText,
        )

        Spacer(modifier = Modifier.height(28.dp))

        Text(
          text = stringResource(R.string.about_version_title),
          modifier = Modifier.semantics { heading() },
          style = typography.label,
          color = colors.accent,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
          modifier = Modifier.fillMaxWidth().testTag("about_version_card"),
          shape = RoundedCornerShape(12.dp),
          color = colors.surface,
          border = BorderStroke(1.dp, colors.border),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            MetadataRow(
              label = stringResource(R.string.about_version_name_label),
              value = versionInfo.versionName,
            )
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            MetadataRow(
              label = stringResource(R.string.about_version_code_label),
              value = versionInfo.versionCode.toString(),
            )
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            MetadataRow(
              label = stringResource(R.string.about_package_label),
              value = versionInfo.applicationId,
            )
          }
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }
}

@Composable
private fun MetadataRow(
  label: String,
  value: String,
) {
  val colors = ChamehTheme.colors
  val typography = ChamehTheme.typography

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = typography.body,
      color = colors.mainText,
    )
    LtrText(
      text = value,
      style = typography.bodySmall,
      color = colors.secondaryText,
    )
  }
}
