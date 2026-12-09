package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyRadius
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.data.CoachRepository
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.service.SiteCategory
import com.pausely.app.service.SiteCategorizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * المدرب الذكي: تحليل سلوك الأسبوع + نصائح مبنية على الأرقام، ومعاه مفاتيح
 * الحماية (القفل الذكي، حماية النوم، الفتح الطارئ، وحجب فئات المواقع).
 */
@Composable
fun SmartCoachRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { CoachRepository(context) }
  val settings = remember { SettingsRepository(context) }
  val security = remember { SecurityRepository(context) }
  val scope = rememberCoroutineScope()
  val pinSet by security.pinIsSet.collectAsState(initial = null as Boolean?)
  // تفعيل/إيقاف أي ميزة حماية بيعدي على الرقم السري الأول.
  val gate = rememberPinGate()

  var coach by remember { mutableStateOf<CoachRepository.Coach?>(null) }
  var loading by remember { mutableStateOf(true) }
  val listState = androidx.compose.foundation.lazy.rememberLazyListState()

  LaunchedEffect(Unit) {
    coach = withContext(Dispatchers.IO) { repository.load() }
    loading = false
  }

  // البيانات بتوصل بعد أول رسم، وLazyColumn بيثبّت أول عنصر ظاهر؛ من غير السطر ده
  // الشاشة كانت تفتح على نصيحة مقصوصة بدل ما تبدأ من أولها.
  LaunchedEffect(loading) {
    if (!loading) listState.scrollToItem(0)
  }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.coach_title),
      subtitle = stringResource(R.string.coach_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    Spacer(Modifier.height(PauselySpacing.Sm))

    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
      val data = coach
      if (data != null && data.hasData) coachTips(data) else if (!loading) coachEmptyNote()
      coachProtectionCard(settings = settings, gate = gate, pinSet = pinSet, scope = scope)
      coachCategoriesCard(settings = settings, gate = gate, pinSet = pinSet, scope = scope)
    }
  }

  PinGateHost(gate, pinSet, security, stringResource(R.string.lock_desc_features))
}

/** ملخّص الأسبوع + النصايح اللي طلعت من بيانات المستخدم. */
private fun LazyListScope.coachTips(data: CoachRepository.Coach) {
  coachWeekCard(data)
  coachTipCards(data.tips)
}

/** كارت الأسبوع: وقت الشاشة وعدد الفتحات ودقايق التركيز. */
private fun LazyListScope.coachWeekCard(data: CoachRepository.Coach) {
  item(key = "week") {
    Card(
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      shape = RoundedCornerShape(PauselyRadius.Button),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
      ) {
        Text(
          text = stringResource(R.string.coach_week_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            stringResource(
              R.string.coach_week_usage,
              coachDuration((data.report.screenMillis / 60_000L).toInt()),
            ),
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          text =
            stringResource(
              R.string.coach_week_opens_focus,
              data.report.opens,
              data.report.focusMinutes,
            ),
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
}

/** كارت لكل نصيحة، بلون مختلف لو كانت إيجابية. */
private fun LazyListScope.coachTipCards(tips: List<CoachRepository.Tip>) {
  items(tips, key = { it.titleRes }) { tip ->
    Card(
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      shape = RoundedCornerShape(PauselyRadius.Button),
      colors =
        CardDefaults.cardColors(
          containerColor =
            if (tip.positive) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        ),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = stringResource(tip.titleRes),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(text = tip.body, style = MaterialTheme.typography.bodySmall)
      }
    }
  }
}

/** لسه مفيش بيانات كفاية للمدرب. */
private fun LazyListScope.coachEmptyNote() {
  item(key = "empty") {
    Text(
      text = stringResource(R.string.coach_empty),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** مفاتيح الحماية الذكية (كل واحد بعد الرقم السري). */
private fun LazyListScope.coachProtectionCard(
  settings: SettingsRepository,
  gate: PinGate,
  pinSet: Boolean?,
  scope: CoroutineScope,
) {
  item(key = "protection") {
    val smartBlock by settings.smartBlockEnabled.collectAsState(initial = true)
    val sleepProtection by settings.sleepProtectionEnabled.collectAsState(initial = false)
    val adaptiveProtection by settings.adaptiveProtectionEnabled.collectAsState(initial = false)
    val emergency by settings.emergencyUnlockEnabled.collectAsState(initial = true)
    SectionCard(title = stringResource(R.string.protection_title)) {
      ToggleRow(
        title = stringResource(R.string.protection_smart_title),
        body = stringResource(R.string.protection_smart_body),
        checked = smartBlock,
        onChange = { value ->
          gate.request(pinSet) { scope.launch { settings.setSmartBlockEnabled(value) } }
        },
      )
      ToggleRow(
        title = stringResource(R.string.protection_sleep_title),
        body = stringResource(R.string.protection_sleep_body),
        checked = sleepProtection,
        onChange = { value ->
          gate.request(pinSet) { scope.launch { settings.setSleepProtectionEnabled(value) } }
        },
      )
      ToggleRow(
        title = stringResource(R.string.behavior_adaptive_label),
        body = stringResource(R.string.protection_adaptive_body),
        checked = adaptiveProtection,
        onChange = { value ->
          gate.request(pinSet) { scope.launch { settings.setAdaptiveProtectionEnabled(value) } }
        },
      )
      ToggleRow(
        title = stringResource(R.string.protection_emergency_title),
        body = stringResource(R.string.protection_emergency_body),
        checked = emergency,
        onChange = { value ->
          gate.request(pinSet) { scope.launch { settings.setEmergencyUnlockEnabled(value) } }
        },
      )
    }
  }
}

/** تصنيفات المواقع المحجوبة. */
private fun LazyListScope.coachCategoriesCard(
  settings: SettingsRepository,
  gate: PinGate,
  pinSet: Boolean?,
  scope: CoroutineScope,
) {
  item(key = "categories") {
    val blockedCategories by settings.blockedSiteCategories.collectAsState(initial = emptySet())
    SectionCard(title = stringResource(R.string.protection_categories_title)) {
      Text(
        text = stringResource(R.string.protection_categories_body),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      SiteCategorizer.blockable.forEach { category ->
        ToggleRow(
          title = stringResource(category.labelRes),
          body = stringResource(R.string.protection_category_hint),
          checked = category.id in blockedCategories,
          onChange = { checked ->
            gate.request(pinSet) {
              scope.launch { settings.setSiteCategoryBlocked(category.id, checked) }
            }
          },
        )
      }
    }
  }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Button),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      content()
    }
  }
}

@Composable
private fun ToggleRow(
  title: String,
  body: String,
  checked: Boolean,
  onChange: (Boolean) -> Unit,
) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, style = MaterialTheme.typography.bodyMedium)
      Text(
        text = body,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(Modifier.width(PauselySpacing.Xs))
    PauselySwitch(
      checked = checked,
      onCheckedChange = onChange,
      modifier =
        Modifier.semantics {
          contentDescription = title
        },
    )
  }
}

@Composable
private fun coachDuration(minutes: Int): String {
  val hours = minutes / 60
  val rest = minutes % 60
  return if (hours > 0) {
    stringResource(R.string.progress_unit_hours_minutes, hours, rest).arabicDigits()
  } else {
    stringResource(R.string.progress_unit_minutes, rest).arabicDigits()
  }
}
