package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.data.SecurityRepository
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.util.hourOfDayLabel
import com.pausely.app.data.AddictionReportRepository
import com.pausely.app.data.AddictionReportRepository.HabitKind
import com.pausely.app.data.BehaviorInsightsRepository
import com.pausely.app.data.BehaviorRules
import com.pausely.app.data.ScreenTimeInsightsRepository
import com.pausely.app.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * التقرير الأسبوعي للإدمان الرقمي: مقارنة الأسبوع الحالي باللي قبله في
 * وقت الشاشة وعدد الفتحات ودقايق التركيز، وأكثر العادات المسببة للتشتت.
 */
@Composable
fun AddictionInsightsRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { AddictionReportRepository(context) }
  val behaviorRepository = remember { BehaviorInsightsRepository(context) }
  val settings = remember { SettingsRepository(context) }
  val security = remember { SecurityRepository(context) }
  val scope = rememberCoroutineScope()
  val pinSet by security.pinIsSet.collectAsState(initial = null as Boolean?)
  // تشغيل/إيقاف الميزة من التقرير محتاج الرقم السري.
  val gate = rememberPinGate()
  var report by remember { mutableStateOf<AddictionReportRepository.Report?>(null) }
  var behavior by remember { mutableStateOf<BehaviorInsightsRepository.Insight?>(null) }
  var loading by remember { mutableStateOf(true) }

  val adaptive by settings.adaptiveProtectionEnabled.collectAsState(initial = false)
  val sleepProtection by settings.sleepProtectionEnabled.collectAsState(initial = false)

  LaunchedEffect(Unit) {
    coroutineScope {
      launch { report = withContext(Dispatchers.IO) { repository.load() } }
      launch { behavior = withContext(Dispatchers.IO) { behaviorRepository.load() } }
    }
    loading = false
  }

  AddictionInsightsScreen(
    report = report,
    behavior = behavior,
    adaptiveProtection = adaptive,
    sleepProtection = sleepProtection,
    onToggleAdaptive = { enabled ->
      gate.request(pinSet) { scope.launch { settings.setAdaptiveProtectionEnabled(enabled) } }
    },
    onEnableSleep = { gate.request(pinSet) { scope.launch { settings.setSleepProtectionEnabled(true) } } },
    loading = loading,
    onBack = onBack,
  )

  PinGateHost(gate, pinSet, security, stringResource(R.string.lock_desc_features))
}

@Composable
internal fun AddictionInsightsScreen(
  report: AddictionReportRepository.Report?,
  behavior: BehaviorInsightsRepository.Insight?,
  adaptiveProtection: Boolean,
  sleepProtection: Boolean,
  onToggleAdaptive: (Boolean) -> Unit,
  onEnableSleep: () -> Unit,
  loading: Boolean,
  onBack: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.addiction_title),
      subtitle = stringResource(R.string.addiction_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    Spacer(Modifier.height(PauselySpacing.Sm))
    when {
      loading -> LoadingHint()
      report == null || !report.hasData ->
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = stringResource(R.string.addiction_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      else ->
        AddictionInsightsList(
          report = report,
          behavior = behavior,
          adaptiveProtection = adaptiveProtection,
          sleepProtection = sleepProtection,
          onToggleAdaptive = onToggleAdaptive,
          onEnableSleep = onEnableSleep,
        )
    }
  }
}

/** جسم التقرير: السلوك، الأسبوع، العادات، وأكثر التطبيقات. */
@Composable
private fun AddictionInsightsList(
  report: AddictionReportRepository.Report,
  behavior: BehaviorInsightsRepository.Insight?,
  adaptiveProtection: Boolean,
  sleepProtection: Boolean,
  onToggleAdaptive: (Boolean) -> Unit,
  onEnableSleep: () -> Unit,
) {
  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    behaviorSection(behavior, adaptiveProtection, sleepProtection, onToggleAdaptive, onEnableSleep)
    weeklySection(report)
    habitsSection(report)
    topAppsSection(report)
  }
}

/** بطاقات السلوك: المخاطرة، المحفّز، الحلقة، والأنماط المتعلّمة. */
private fun LazyListScope.behaviorSection(
  behavior: BehaviorInsightsRepository.Insight?,
  adaptiveProtection: Boolean,
  sleepProtection: Boolean,
  onToggleAdaptive: (Boolean) -> Unit,
  onEnableSleep: () -> Unit,
) {
  if (behavior == null || !behavior.hasData) {
    item(key = "behavior_empty") {
      SectionCard(title = stringResource(R.string.behavior_risk_title)) {
        Text(
          text = stringResource(R.string.behavior_empty),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    return
  }
  item(key = "behavior_risk") { BehaviorRiskCard(behavior) }
  item(key = "behavior_trigger") {
    BehaviorTriggerCard(
      insight = behavior,
      adaptiveProtection = adaptiveProtection,
      sleepProtection = sleepProtection,
      onToggleAdaptive = onToggleAdaptive,
      onEnableSleep = onEnableSleep,
    )
  }
  behavior.loop?.let { loop -> item(key = "behavior_loop") { HabitLoopCard(loop) } }
  item(key = "behavior_patterns") { LearnedPatternsCard(behavior) }
}

/** مقارنة الأسبوع: وقت الشاشة، الفتحات، والتركيز. */
private fun LazyListScope.weeklySection(data: AddictionReportRepository.Report) {
  item(key = "weekly_header") {
    Text(
      text = stringResource(R.string.behavior_weekly_title),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(top = 6.dp),
    )
  }
  item(key = "screen_time") {
    ReportCard(
      question = stringResource(R.string.addiction_usage_q),
      verdict = changeVerdict(data.screenChangePercent),
      detail =
        stringResource(
          R.string.addiction_screen_detail,
          durationText((data.screenMillis / 60_000L).toInt()),
        ),
      improved = data.screenChangePercent != null && data.screenChangePercent < -3,
    )
  }
  item(key = "opens") {
    ReportCard(
      question = stringResource(R.string.addiction_opens_q),
      verdict = changeVerdict(data.opensChangePercent),
      detail = stringResource(R.string.addiction_opens_detail, data.opens),
      improved = data.opensChangePercent != null && data.opensChangePercent < -3,
    )
  }
  item(key = "focus") {
    val delta = data.focusMinutes - data.focusMinutesBefore
    ReportCard(
      question = stringResource(R.string.addiction_focus_q),
      verdict = focusVerdict(data.focusMinutes, data.focusMinutesBefore, delta),
      detail =
        stringResource(R.string.addiction_focus_detail, data.focusMinutes, data.focusMinutesBefore),
      improved = delta > 0,
    )
  }
}

/** حكم فرق دقايق التركيز: مفيش جلسات، أو زيادة، أو نقصان، أو زي ما هو. */
@Composable
private fun focusVerdict(minutes: Int, minutesBefore: Int, delta: Int): String =
  when {
    minutes == 0 && minutesBefore == 0 -> stringResource(R.string.addiction_focus_none)
    delta > 0 -> stringResource(R.string.addiction_focus_up, delta)
    delta < 0 -> stringResource(R.string.addiction_focus_down, -delta)
    else -> stringResource(R.string.addiction_focus_same)
  }

/** أشهر العادات المسببة للتشتت. */
private fun LazyListScope.habitsSection(data: AddictionReportRepository.Report) {
  item(key = "habits") {
    SectionCard(title = stringResource(R.string.addiction_habits_title)) {
      if (data.habits.isEmpty()) {
        Text(
          text = stringResource(R.string.addiction_habits_empty),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      data.habits.forEach { habit -> HabitLine(habit = habit) }
    }
  }
}

/** سطر عادة واحدة، بصياغة على حسب نوعها. */
@Composable
private fun HabitLine(habit: AddictionReportRepository.Habit) {
  Text(
    text =
      when (habit.kind) {
        HabitKind.TopTime ->
          stringResource(
            R.string.addiction_habit_time,
            habit.appLabel,
            durationText((habit.millis / 60_000L).toInt()),
          )
        HabitKind.TopOpens ->
          stringResource(R.string.addiction_habit_opens, habit.appLabel, habit.opens)
        HabitKind.PeakHour ->
          stringResource(R.string.addiction_habit_peak, peakHourLabel(habit.hour ?: 0))
        HabitKind.QuickReopen ->
          stringResource(R.string.addiction_habit_quick, habit.appLabel, habit.opens)
      },
    style = MaterialTheme.typography.bodyMedium,
    modifier = Modifier.fillMaxWidth(),
  )
}

/** أكثر التطبيقات استهلاكًا، لو فيه بيانات. */
private fun LazyListScope.topAppsSection(data: AddictionReportRepository.Report) {
  if (data.topApps.isEmpty()) return
  item(key = "top_apps_header") {
    Text(
      text = stringResource(R.string.addiction_top_apps),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(top = PauselySpacing.Xxs),
    )
  }
  items(data.topApps, key = { it.packageName }) { app -> TopAppRow(app = app) }
}

/** صف تطبيق: الاسم وعدد الفتحات، والوقت على الشمال. */
@Composable
private fun TopAppRow(app: ScreenTimeInsightsRepository.AppInsight) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = app.label,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(R.string.addiction_app_opens, app.opens),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(Modifier.width(PauselySpacing.Xs))
      Text(
        text = durationText((app.millis / 60_000L).toInt()),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun changeVerdict(percent: Int?): String =
  when {
    percent == null -> stringResource(R.string.addiction_no_history)
    percent < -3 -> stringResource(R.string.addiction_better, -percent)
    percent > 3 -> stringResource(R.string.addiction_worse, percent)
    else -> stringResource(R.string.addiction_same)
  }

/** بطاقة سؤال واحد بإجابة واضحة (أحسن/زاد) وتفصيل رقمي تحتها. */
@Composable
private fun ReportCard(
  question: String,
  verdict: String,
  detail: String,
  improved: Boolean,
) {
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
        text = question,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = verdict,
        style = MaterialTheme.typography.bodyLarge,
        color =
          if (improved) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = detail,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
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
private fun BehaviorRiskCard(insight: BehaviorInsightsRepository.Insight) {
  val risk = insight.risk
  val color = riskColor(risk.level)
  SectionCard(title = stringResource(R.string.behavior_risk_title)) {
    RiskScoreHeader(levelRes = riskLevelRes(risk.level), score = risk.score, color = color)
    RiskBar(score = risk.score, color = color)
    riskReasons(risk = risk, insight = insight).take(3).forEach { reason ->
      Text(
        text = "• $reason",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Text(
      text = stringResource(R.string.behavior_risk_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
    )
  }
}

/** لون مستوى المخاطرة: خطأ للأعلى، ثالثي للمتوسط، إشارة للضعيف. */
@Composable
private fun riskColor(level: BehaviorRules.RiskLevel) =
  when (level) {
    BehaviorRules.RiskLevel.High -> MaterialTheme.colorScheme.error
    BehaviorRules.RiskLevel.Medium -> MaterialTheme.colorScheme.tertiary
    BehaviorRules.RiskLevel.Low -> MaterialTheme.colorScheme.primary
  }

/** نص مستوى المخاطرة. */
private fun riskLevelRes(level: BehaviorRules.RiskLevel): Int =
  when (level) {
    BehaviorRules.RiskLevel.High -> R.string.behavior_risk_high
    BehaviorRules.RiskLevel.Medium -> R.string.behavior_risk_medium
    BehaviorRules.RiskLevel.Low -> R.string.behavior_risk_low
  }

/** الأسباب اللي بتبني الدرجة — ولو مفيش سبب، بنقول إنها مستقرة. */
@Composable
private fun riskReasons(
  risk: BehaviorRules.Risk,
  insight: BehaviorInsightsRepository.Insight,
): List<String> =
  buildList {
    risk.trendPercent?.takeIf { it > 10 }?.let {
      add(stringResource(R.string.behavior_risk_trend_up, it))
    }
    if (risk.lateNightPercent >= 30) {
      add(stringResource(R.string.behavior_risk_late, risk.lateNightPercent))
    }
    if (risk.highStreakDays >= 2) {
      add(stringResource(R.string.behavior_risk_streak, risk.highStreakDays))
    }
    if (insight.snoozeCount > 0) {
      add(stringResource(R.string.behavior_risk_snooze, insight.snoozeCount))
    }
    if (isEmpty()) add(stringResource(R.string.behavior_risk_stable))
  }

/** المستوى على اليمين والدرجة على الشمال. */
@Composable
private fun RiskScoreHeader(
  levelRes: Int,
  score: Int,
  color: androidx.compose.ui.graphics.Color,
) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Text(
      text = stringResource(levelRes),
      style = MaterialTheme.typography.titleMedium,
      color = color,
      fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.weight(1f))
    Text(
      text = stringResource(R.string.behavior_risk_score, score),
      style = MaterialTheme.typography.headlineSmall,
      color = color,
      fontWeight = FontWeight.Bold,
    )
  }
}

/** شريط الدرجة من ١٠٠. */
@Composable
private fun RiskBar(score: Int, color: androidx.compose.ui.graphics.Color) {
  Box(
    Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
      .background(MaterialTheme.colorScheme.surfaceContainerHighest)
  ) {
    Box(
      Modifier.fillMaxWidth((score / 100f).coerceIn(0f, 1f)).height(7.dp)
        .clip(RoundedCornerShape(4.dp)).background(color)
    )
  }
}

@Composable
private fun BehaviorTriggerCard(
  insight: BehaviorInsightsRepository.Insight,
  adaptiveProtection: Boolean,
  sleepProtection: Boolean,
  onToggleAdaptive: (Boolean) -> Unit,
  onEnableSleep: () -> Unit,
) {
  val trigger = insight.trigger
  SectionCard(title = stringResource(R.string.behavior_trigger_title)) {
    if (trigger == null) {
      Text(
        text = stringResource(R.string.behavior_trigger_none),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      return@SectionCard
    }

    TriggerSentence(trigger = trigger)
    SuggestionBox(
      trigger = trigger,
      adaptiveProtection = adaptiveProtection,
      sleepProtection = sleepProtection,
      onToggleAdaptive = onToggleAdaptive,
      onEnableSleep = onEnableSleep,
    )
  }
}

/** سطر المحفّز وتفاصيله: التطبيق والساعة ومتوسط الدقايق. */
@Composable
private fun TriggerSentence(trigger: BehaviorInsightsRepository.Trigger) {
  val time = peakHourLabel(trigger.window.startHour)
  Text(
    text =
      if (trigger.kind == BehaviorRules.TriggerKind.LateNight) {
        stringResource(R.string.behavior_trigger_late, trigger.appLabel, time, trigger.avgMinutes)
      } else {
        stringResource(
          R.string.behavior_trigger_recurring,
          trigger.appLabel,
          time,
          trigger.avgMinutes,
        )
      },
    style = MaterialTheme.typography.bodyMedium,
  )
  Text(
    text = stringResource(R.string.behavior_trigger_meta, trigger.occurrences, trigger.dayCount),
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** صياغة الاقتراح حسب نوع المحفّز. */
@Composable
private fun suggestionSentence(trigger: BehaviorInsightsRepository.Trigger): String =
  if (trigger.kind == BehaviorRules.TriggerKind.LateNight) {
    stringResource(
      R.string.behavior_suggestion_sleep,
      trigger.appLabel,
      peakHourLabel((trigger.window.startHour + 23) % 24),
    )
  } else {
    stringResource(R.string.behavior_suggestion_adaptive, trigger.appLabel)
  }

/** صندوق الاقتراح: النص، وحالة حماية النوم، ومفتاح الحماية التكيّفية. */
@Composable
private fun SuggestionBox(
  trigger: BehaviorInsightsRepository.Trigger,
  adaptiveProtection: Boolean,
  sleepProtection: Boolean,
  onToggleAdaptive: (Boolean) -> Unit,
  onEnableSleep: () -> Unit,
) {
  Column(
    modifier =
      Modifier.fillMaxWidth().clip(RoundedCornerShape(PauselyRadius.Button))
        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
        .padding(PauselySpacing.Sm),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = stringResource(R.string.behavior_suggestion_title),
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.primary,
    )
    Text(text = suggestionSentence(trigger), style = MaterialTheme.typography.bodySmall)
    if (trigger.kind == BehaviorRules.TriggerKind.LateNight) {
      SleepProtectionRow(sleepProtection = sleepProtection, onEnableSleep = onEnableSleep)
    }
    AdaptiveProtectionRow(
      adaptiveProtection = adaptiveProtection,
      onToggleAdaptive = onToggleAdaptive,
    )
    Text(
      text = stringResource(R.string.behavior_adaptive_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** حماية النوم: شغالة، أو زر تشغيلها. */
@Composable
private fun SleepProtectionRow(sleepProtection: Boolean, onEnableSleep: () -> Unit) {
  if (sleepProtection) {
    Text(
      text = stringResource(R.string.behavior_sleep_on),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.primary,
    )
  } else {
    Button(onClick = onEnableSleep, shape = RoundedCornerShape(PauselyRadius.Chip)) {
      Text(stringResource(R.string.behavior_enable_sleep))
    }
  }
}

/** مفتاح الحماية التكيّفية وحالته. */
@Composable
private fun AdaptiveProtectionRow(
  adaptiveProtection: Boolean,
  onToggleAdaptive: (Boolean) -> Unit,
) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.behavior_adaptive_label),
        style = MaterialTheme.typography.labelMedium,
      )
      Text(
        text = stringResource(
          if (adaptiveProtection) R.string.behavior_adaptive_on
          else R.string.behavior_adaptive_off
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(Modifier.width(PauselySpacing.Xs))
    PauselySwitch(checked = adaptiveProtection, onCheckedChange = onToggleAdaptive)
  }
}

@Composable
private fun HabitLoopCard(loop: BehaviorInsightsRepository.HabitLoop) {
  val trigger = loop.trigger
  val time = peakHourLabel(trigger.window.startHour)
  SectionCard(title = stringResource(R.string.behavior_loop_title)) {
    Text(
      text = stringResource(R.string.behavior_loop_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LoopStep(
      number = "1".arabicDigits(),
      label = stringResource(R.string.behavior_loop_cue),
      text =
        stringResource(
          if (trigger.kind == BehaviorRules.TriggerKind.LateNight) R.string.behavior_loop_cue_late
          else R.string.behavior_loop_cue_generic,
          time,
        ),
    )
    LoopStep(
      number = "2".arabicDigits(),
      label = stringResource(R.string.behavior_loop_routine),
      text =
        stringResource(
          R.string.behavior_loop_routine_text,
          trigger.appLabel,
          trigger.avgMinutes,
          loop.opensPerDay,
        ),
    )
    LoopStep(
      number = "3".arabicDigits(),
      label = stringResource(R.string.behavior_loop_reward),
      text =
        stringResource(
          when (loop.reward) {
            BehaviorInsightsRepository.RewardKind.WindDown -> R.string.behavior_loop_reward_winddown
            BehaviorInsightsRepository.RewardKind.Novelty -> R.string.behavior_loop_reward_novelty
            BehaviorInsightsRepository.RewardKind.Entertainment ->
              R.string.behavior_loop_reward_entertainment
          }
        ),
    )
  }
}

@Composable
private fun LoopStep(number: String, label: String, text: String) {
  Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
    Box(
      modifier =
        Modifier.size(26.dp).clip(RoundedCornerShape(9.dp))
          .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = number,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
    Spacer(Modifier.width(9.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(text = text, style = MaterialTheme.typography.bodySmall)
    }
  }
}

@Composable
private fun LearnedPatternsCard(insight: BehaviorInsightsRepository.Insight) {
  SectionCard(title = stringResource(R.string.behavior_pattern_title)) {
    Text(
      text = stringResource(R.string.behavior_pattern_learned, insight.learnedDays),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (insight.patterns.isEmpty()) {
      Text(
        text = stringResource(R.string.behavior_pattern_none),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    insight.patterns.take(3).forEach { pattern ->
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text =
            stringResource(
              R.string.behavior_pattern_row,
              pattern.label,
              pattern.opens,
              (pattern.avgSessionMillis / 60_000L).toInt().coerceAtLeast(1),
            ),
          style = MaterialTheme.typography.bodyMedium,
        )
        val peak = pattern.peakHour
        if (peak != null) {
          Text(
            text = stringResource(R.string.behavior_pattern_peak, peakHourLabel(peak)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

/** نفس صيغة ساعة الذروة في شاشة التحليلات (١٢ ساعة + ص/م، أو 24 ساعة في الفرنسي). */
@Composable
private fun peakHourLabel(hour: Int): String = hourOfDayLabel(LocalContext.current, hour)
