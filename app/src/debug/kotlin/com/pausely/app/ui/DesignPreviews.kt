package com.pausely.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.ui.theme.ScrollFrictionTheme

/**
 * معاينات المكوّنات في Android Studio (نسخة debug بس، مش بتدخل التطبيق).
 * الوضعين + الحالة المعطّلة + حالة الخطأ — عشان أي تعديل يتشاف قبل المحاكي.
 */

@Preview(name = "Brand · dark", widthDp = 180, heightDp = 180, showBackground = true)
@Composable
fun PreviewBrandDark() = PreviewBoard(dark = true) { BrandMark(size = 72.dp) }

@Preview(name = "Brand · light", widthDp = 180, heightDp = 180, showBackground = true)
@Composable
fun PreviewBrandLight() = PreviewBoard(dark = false) { BrandMark(size = 72.dp) }

@Preview(name = "Actions · dark", widthDp = 360, heightDp = 220, showBackground = true)
@Composable
fun PreviewActionsDark() = PreviewBoard(dark = true) { PreviewActions() }

@Preview(name = "Actions · light", widthDp = 360, heightDp = 220, showBackground = true)
@Composable
fun PreviewActionsLight() = PreviewBoard(dark = false) { PreviewActions() }

@Preview(name = "Tiles · dark", widthDp = 360, heightDp = 300, showBackground = true)
@Composable
fun PreviewTilesDark() = PreviewBoard(dark = true) { PreviewTiles() }

@Preview(name = "Tiles · light", widthDp = 360, heightDp = 300, showBackground = true)
@Composable
fun PreviewTilesLight() = PreviewBoard(dark = false) { PreviewTiles() }

@Preview(name = "App lock · dark", widthDp = 360, heightDp = 620, showBackground = true)
@Composable
fun PreviewAppLockDark() =
  PreviewBoard(dark = true) { AppLockScreen(onSubmit = {}, onBiometric = null, errorText = null) }

@Preview(name = "App lock · light", widthDp = 360, heightDp = 620, showBackground = true)
@Composable
fun PreviewAppLockLight() =
  PreviewBoard(dark = false) { AppLockScreen(onSubmit = {}, onBiometric = null, errorText = null) }

@Preview(name = "App lock · error", widthDp = 360, heightDp = 620, showBackground = true)
@Composable
fun PreviewAppLockError() =
  PreviewBoard(dark = true) {
    AppLockScreen(onSubmit = {}, onBiometric = null, errorText = "الرقم السري غير صحيح.")
  }

@Composable
private fun PreviewActions() {
  Column(
    verticalArrangement = Arrangement.spacedBy(PauselySpacing.Sm),
    modifier = Modifier.fillMaxWidth().padding(PauselySpacing.Md),
  ) {
    PrimaryAction(
      label = "يلا نبدأ",
      onClick = {},
      icon = Icons.AutoMirrored.Rounded.ArrowForward,
      modifier = Modifier.fillMaxWidth(),
    )
    PrimaryAction(label = "مقفول", onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth())
  }
}

@Composable
private fun PreviewTiles() {
  Column(
    verticalArrangement = Arrangement.spacedBy(PauselySpacing.Sm),
    modifier = Modifier.fillMaxWidth().padding(PauselySpacing.Md),
  ) {
    MetricScale(progress = 0.62f)
    StatChip(
      icon = Icons.Rounded.Insights,
      title = "النهارده",
      value = "٣ س ٢٠ د",
      tint = MaterialTheme.colorScheme.primary,
    )
    FeatureTile(
      icon = Icons.Rounded.Insights,
      label = "تحليلات",
      onClick = {},
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun PreviewBoard(dark: Boolean, content: @Composable () -> Unit) {
  ScrollFrictionTheme(darkTheme = dark) {
    AppBackground {
      Box(
        modifier = Modifier.fillMaxSize().padding(PauselySpacing.Md),
        contentAlignment = Alignment.Center,
      ) {
        content()
      }
    }
  }
}
