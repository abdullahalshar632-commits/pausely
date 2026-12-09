package com.pausely.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pausely.app.R
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing

/**
 * حظر التطبيقات + الحماية المتقدمة في شاشة واحدة: المدخل فيه صفّين، وكل صف
 * بيفتح شاشته الكاملة، والرجوع بيرجّع للمدخل. صفحة الصلاحيات بتترجع لصفحتها.
 */
@Composable
fun ProtectionHubRoute(onBack: () -> Unit) {
  var tab by rememberSaveable { mutableStateOf(0) }
  // صفحة الصلاحيات بتتفتح فوق القسم، والرجوع بيرجّع للتاب اللي فتحها.
  var permissionsOpen by rememberSaveable { mutableStateOf(false) }

  if (permissionsOpen) {
    BackHandler(enabled = true) { permissionsOpen = false }
    PermissionsRoute(onBack = { permissionsOpen = false })
    return
  }

  Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
    ScreenTopBar(
      title = stringResource(R.string.protection_hub_title),
      subtitle = stringResource(R.string.protection_hub_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    SectionTabs(labels = PROTECTION_TABS, selected = tab, onSelect = { tab = it })
    androidx.compose.runtime.CompositionLocalProvider(LocalHideScreenTopBar provides true) {
      SectionPage(index = tab, modifier = Modifier.weight(1f)) { current ->
        when (current) {
          0 ->
            AppBlocklistRoute(
              onBack = onBack,
              onOpenPermissions = { permissionsOpen = true },
            )
          else ->
            AdvancedProtectionRoute(
              onBack = onBack,
              onOpenPermissions = { permissionsOpen = true },
            )
        }
      }
    }
  }
}

private val PROTECTION_TABS = listOf(R.string.app_block_title, R.string.advanced_title)

