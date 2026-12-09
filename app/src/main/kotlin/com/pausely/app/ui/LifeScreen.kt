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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Tune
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
 * المدرب الذكي + البيئة الرقمية + نمط الحياة في شاشة واحدة، كل واحد في تابة
 * فوق. «الانضباط» بقى قسم مستقل في البار السفلي بعد مركز الحياة.
 */
@Composable
fun LifeRoute(onBack: () -> Unit, onEditApps: () -> Unit = {}) {
  var tab by rememberSaveable { mutableStateOf(0) }
  // حد الفتح بيتفتح من جوه البيئة الرقمية كصفحة كاملة، والرجوع بيرجّعه للتاب.
  var openLimit by rememberSaveable { mutableStateOf(false) }

  if (openLimit) {
    BackHandler(enabled = true) { openLimit = false }
    OpenLimitRoute(onBack = { openLimit = false })
    return
  }

  Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
    ScreenTopBar(
      title = stringResource(R.string.life_title),
      subtitle = stringResource(R.string.life_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    SectionTabs(labels = LIFE_TABS, selected = tab, onSelect = { tab = it })
    androidx.compose.runtime.CompositionLocalProvider(LocalHideScreenTopBar provides true) {
      SectionPage(index = tab, modifier = Modifier.weight(1f)) { current ->
        when (current) {
          0 -> SmartCoachRoute(onBack = onBack)
          1 ->
            DigitalEnvironmentRoute(
              onBack = onBack,
              onOpenOpenLimit = { openLimit = true },
              onEditApps = onEditApps,
            )
          2 -> LifestyleRoute(onBack = onBack)
        }
      }
    }
  }
}

private val LIFE_TABS =
  listOf(
    R.string.coach_title,
    R.string.digital_env_title,
    R.string.lifestyle_title,
  )

