package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pausely.app.R
import com.pausely.app.data.SettingsRepository
import com.pausely.app.service.DetoxDnd
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import kotlinx.coroutines.launch

/**
 * الانضباط قسم مستقل في البار السفلي: الالتزام + الديتوكس + التركيز + التعافي
 * كتابات فوق، زي باقي الأقسام. اللون والظهور في البار السفلي هو اللي بيوصّله.
 */
@Composable
fun DisciplineHubRoute(onBack: () -> Unit, startAtRecovery: Boolean = false) {
  var tab by rememberSaveable { mutableStateOf(if (startAtRecovery) 3 else 0) }

  Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
    ScreenTopBar(
      title = stringResource(R.string.discipline_hub_title),
      subtitle = stringResource(R.string.discipline_hub_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    SectionTabs(labels = DISCIPLINE_TABS, selected = tab, onSelect = { tab = it })
    CompositionLocalProvider(LocalHideScreenTopBar provides true) {
      SectionPage(index = tab, modifier = Modifier.weight(1f)) { current ->
        when (current) {
          0 -> DisciplineRoute(onBack = onBack, onOpenRecovery = { tab = 3 })
          1 -> DetoxRoute(onBack = onBack)
          2 -> FocusRoute(onBack = onBack)
          else -> RelapseRecoveryRoute(onBack = onBack)
        }
      }
    }
  }
}

/** كارت «الديتوكس شغّال» مع الوقت الفاضل. */
@Composable
private fun DetoxActiveCard(remainingLabel: String) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = stringResource(R.string.detox_active, remainingLabel),
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
    )
  }
}

/** حالة تقليل الإزعاج: مسموحة أو محتاجة صلاحية من النظام. */
@Composable
private fun DetoxDndNote(dndAllowed: Boolean, onOpenSettings: () -> Unit) {
  if (!dndAllowed) {
    Text(
      text = stringResource(R.string.detox_dnd_off),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.detox_dnd_action))
    }
  } else {
    Text(
      text = stringResource(R.string.detox_dnd_on),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.primary,
    )
  }
}

/** إيقاف الديتوكس الشغّال أو بدء واحد جديد بمدة من القائمة. */
@Composable
private fun DetoxActions(active: Boolean, onStop: () -> Unit, onStart: (Int) -> Unit) {
  if (active) {
    OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.detox_stop))
    }
  } else {
    DETOX_DURATIONS.forEach { (labelRes, minutes) ->
      Button(onClick = { onStart(minutes) }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(labelRes))
      }
    }
  }
}

/** مدد الديتوكس المتاحة: نصف ساعة، ساعة، ٣ ساعات، يوم. */
private val DETOX_DURATIONS =
  listOf(
    R.string.detox_30 to 30,
    R.string.detox_hour to 60,
    R.string.detox_3h to 180,
    R.string.detox_day to 24 * 60,
  )

private val DISCIPLINE_TABS =
  listOf(
    R.string.discipline_shortcut,
    R.string.detox_shortcut,
    R.string.focus_title,
    R.string.recovery_shortcut,
  )

/** وضع الديتوكس كصفحة كاملة: نفس اختيار المدة والحالة اللي كان حوارًا في الرئيسية. */
@Composable
private fun DetoxRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val scope = rememberCoroutineScope()
  val endsAt by settings.detoxEndsAt.collectAsStateWithLifecycle(initialValue = 0L)
  var dndAllowed by remember { mutableStateOf(DetoxDnd.canReduce(context)) }

  // الإذن بيتدي من إعدادات النظام، فالرجوع لازم يعيد قراءته.
  LifecycleResumeEffect(Unit) {
    dndAllowed = DetoxDnd.canReduce(context)
    onPauseOrDispose {}
  }

  val remainingMinutes = ((endsAt - System.currentTimeMillis()) / 60_000L).toInt().coerceAtLeast(0)
  val active = remainingMinutes > 0
  val remainingLabel =
    if (remainingMinutes >= 60)
      stringResource(R.string.duration_hours_minutes, remainingMinutes / 60, remainingMinutes % 60)
    else stringResource(R.string.duration_minutes, remainingMinutes)

  Column(
    modifier =
      Modifier.fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.detox_title),
      subtitle = stringResource(R.string.detox_desc),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    Spacer(Modifier.height(10.dp))
    Column(
      modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // الوصف موجود في عنوان الشاشة؛ الكارت بيظهر بس لما الديتوكس شغّال بالوقت الفاضل.
      if (active) DetoxActiveCard(remainingLabel = remainingLabel)

      DetoxDndNote(
        dndAllowed = dndAllowed,
        onOpenSettings = { DetoxDnd.openPermissionSettings(context) },
      )

      DetoxActions(
        active = active,
        onStop = {
          scope.launch {
            settings.setDetoxEndsAt(0L)
            DetoxDnd.sync(context, false)
          }
        },
        onStart = { minutes ->
          scope.launch {
            settings.setDetoxEndsAt(System.currentTimeMillis() + minutes * 60_000L)
            if (DetoxDnd.canReduce(context)) DetoxDnd.sync(context, true)
          }
        },
      )
    }
  }
}
