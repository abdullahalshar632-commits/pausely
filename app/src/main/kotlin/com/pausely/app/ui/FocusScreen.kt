package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.data.FocusRepository
import com.pausely.app.data.InstalledApp
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.service.FocusService
import java.time.LocalDate
import java.util.Locale
import com.pausely.app.data.AppLocale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DURATION_CHOICES = listOf(5, 15, 25, 45)

/** الأسبوع بصيغة حرف أول اليوم بلغة الواجهة: الاثنين ← الأحد. */
private fun dayInitials(): List<String> {
  val locale = AppLocale.current.locale
  return (1..7).map {
    java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.NARROW, locale)
  }
}

@Composable
fun FocusRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { FocusRepository(context) }
  val appsRepository = remember { InstalledAppsRepository(context) }
  val scope = rememberCoroutineScope()

  val active by repository.activeSession.collectAsStateWithLifecycle(initialValue = null)
  val storedGoal by repository.goal.collectAsStateWithLifecycle(initialValue = "")
  val storedMinutes by
    repository.sessionMinutes.collectAsStateWithLifecycle(initialValue = FocusRepository.DEFAULT_MINUTES)
  val blocked by repository.blockedApps.collectAsStateWithLifecycle(initialValue = emptySet())
  val history by repository.history.collectAsStateWithLifecycle(initialValue = emptyList())

  var apps by remember { mutableStateOf(emptyList<InstalledApp>()) }
  LaunchedEffect(Unit) {
    apps = withContext(Dispatchers.IO) { appsRepository.loadLaunchableApps() }
  }

  // المدخلات محلية لحد ما المستخدم يبدأ الجلسة، وبعدها بتتحفظ مع الجلسة نفسها.
  var goalInput by remember { mutableStateOf<String?>(null) }
  var minutesInput by remember { mutableStateOf<Int?>(null) }
  val goal = goalInput ?: storedGoal
  val minutes = minutesInput ?: storedMinutes

  // جلسة محفوظة معناها إن الخدمة لازم تكون شغالة (بعد إعادة فتح التطبيق أو قتل الخدمة)،
  // وجلسة عدّت وقتها بنسجّلها لو الخدمة ما لحقتش تسجّلها.
  LaunchedEffect(active) {
    val current = active ?: return@LaunchedEffect
    FocusService.start(context)
    if (System.currentTimeMillis() >= current.endMillis) repository.finish(completed = true)
  }

  FocusScreen(
    active = active,
    goal = goal,
    onGoalChange = { goalInput = it },
    minutes = minutes,
    onMinutesChange = { minutesInput = it },
    blocked = blocked,
    onToggleBlocked = { packageName, on ->
      scope.launch { repository.setBlocked(packageName, on) }
    },
    apps = apps,
    history = history,
    onStart = {
      scope.launch {
        repository.start(minutes, goal)
        FocusService.start(context)
      }
    },
    onStop = {
      scope.launch {
        repository.finish(completed = false)
        FocusService.stop(context)
      }
    },
    onBack = onBack,
  )
}

/** شاشة التركيز: Pomodoro وهدف الجلسة ومنع المشتتات وإحصاءات الأسبوع. */
@Composable
internal fun FocusScreen(
  active: FocusRepository.ActiveSession?,
  goal: String,
  onGoalChange: (String) -> Unit,
  minutes: Int,
  onMinutesChange: (Int) -> Unit,
  blocked: Set<String>,
  onToggleBlocked: (String, Boolean) -> Unit,
  apps: List<InstalledApp>,
  history: List<FocusRepository.SessionRecord>,
  onStart: () -> Unit,
  onStop: () -> Unit,
  onBack: () -> Unit,
) {
  // نبضة كل ثانية للعدّاد التنازلي فقط أثناء وجود جلسة.
  var now by remember { mutableStateOf(System.currentTimeMillis()) }
  LaunchedEffect(active?.startMillis) {
    while (active != null) {
      now = System.currentTimeMillis()
      delay(1_000)
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .safeDrawingPadding()
      .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.focus_title),
      subtitle = stringResource(R.string.focus_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    Spacer(Modifier.height(10.dp))
    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      if (active != null) {
        activeItems(active = active, now = now)
      } else {
        planItems(
          goal = goal,
          onGoalChange = onGoalChange,
          minutes = minutes,
          onMinutesChange = onMinutesChange,
        )
        statsItems(history = history)
        blockedItems(apps = apps, blocked = blocked, onToggleBlocked = onToggleBlocked)
      }
    }

    // زر البدء/الإيقاف ثابت تحت الشاشة: قائمة التطبيقات طويلة.
    Spacer(Modifier.height(PauselySpacing.Xs))
    FocusActionButton(active = active, minutes = minutes, onStart = onStart, onStop = onStop)
  }
}

/** الجلسة الشغالة: بطاقة العدّاد وهدف الجلسة لو مكتوب. */
private fun LazyListScope.activeItems(active: FocusRepository.ActiveSession, now: Long) {
  item(key = "active") { ActiveSessionCard(active = active, now = now) }
  if (active.goal.isNotBlank()) {
    item(key = "active_goal") {
      Text(
        text = stringResource(R.string.focus_goal_active, active.goal),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** الهدف والمدة قبل بدء الجلسة. */
private fun LazyListScope.planItems(
  goal: String,
  onGoalChange: (String) -> Unit,
  minutes: Int,
  onMinutesChange: (Int) -> Unit,
) {
  item(key = "goal") {
    OutlinedTextField(
      value = goal,
      onValueChange = onGoalChange,
      label = { Text(stringResource(R.string.focus_goal_label)) },
      placeholder = { Text(stringResource(R.string.focus_goal_hint)) },
      modifier = Modifier.fillMaxWidth(),
      maxLines = 2,
    )
  }
  item(key = "durations") {
    Column {
      Text(
        text = stringResource(R.string.focus_duration_label),
        style = MaterialTheme.typography.labelLarge,
      )
      Spacer(Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
        DURATION_CHOICES.forEach { choice ->
          FilterChip(
            selected = minutes == choice,
            onClick = { onMinutesChange(choice) },
            label = { Text(stringResource(R.string.focus_minutes, choice)) },
          )
        }
      }
    }
  }
}

/** إحصاءات الأسبوع. */
private fun LazyListScope.statsItems(history: List<FocusRepository.SessionRecord>) {
  item(key = "stats_header") {
    Text(
      text = stringResource(R.string.focus_stats_title),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(top = 6.dp),
    )
  }
  item(key = "stats") { WeeklyStatsCard(history = history) }
}

/** التطبيقات الممنوعة أثناء الجلسة. */
private fun LazyListScope.blockedItems(
  apps: List<InstalledApp>,
  blocked: Set<String>,
  onToggleBlocked: (String, Boolean) -> Unit,
) {
  item(key = "blocked_header") {
    Column {
      Text(
        text = stringResource(R.string.focus_blocked_label),
        style = MaterialTheme.typography.labelLarge,
      )
      Text(
        text = stringResource(R.string.focus_blocked_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
  items(apps, key = { "app_${it.packageName}" }) { app ->
    FocusAppRow(
      app = app,
      checked = app.packageName in blocked,
      onCheckedChange = { on -> onToggleBlocked(app.packageName, on) },
    )
  }
}

/** زر البدء أو الإيقاف حسب حالة الجلسة. */
@Composable
private fun FocusActionButton(
  active: FocusRepository.ActiveSession?,
  minutes: Int,
  onStart: () -> Unit,
  onStop: () -> Unit,
) {
  if (active != null) {
    OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.focus_stop))
    }
  } else {
    Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.focus_start, minutes))
    }
  }
}

@Composable
private fun ActiveSessionCard(active: FocusRepository.ActiveSession, now: Long) {
  val remaining = active.remainingMillis(now)
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = PauselySpacing.Md, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      Text(
        text = stringResource(R.string.focus_active_title),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = countdownText(remaining),
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
      )
      LinearProgressIndicator(
        progress = { active.progress(now) },
        modifier = Modifier.fillMaxWidth(),
      )
      Text(
        text = stringResource(
          R.string.focus_total_minutes,
          (active.durationMillis / 60_000L).toInt(),
        ),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun FocusAppRow(app: InstalledApp, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  val context = LocalContext.current
  val icon = remember(app.packageName) { AppIcons.icon(context, app.packageName) }
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Xs),
    ) {
      AppThumbnail(icon = icon, fallback = app.label, size = 34)
      Spacer(Modifier.width(PauselySpacing.Sm))
      Text(
        text = app.label,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.weight(1f),
      )
      PauselySwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier =
          Modifier.semantics {
            contentDescription = app.label
          },
      )
    }
  }
}

/** أرقام الأسبوع محسوبة مرة واحدة لكل تغيير في السجل. */
private class WeekStats(
  val completed: Int,
  val totalMinutes: Int,
  val todayCompleted: Int,
  val perDay: List<Pair<LocalDate, Int>>,
  val maxMinutes: Int,
)

/** آخر ٧ أيام: الجلسات، الدقايق، وجلسات النهارده، ودقايق كل يوم. */
private fun weekStats(history: List<FocusRepository.SessionRecord>): WeekStats {
  val today = LocalDate.now()
  val weekRecords = history.filter { !it.date.isBefore(today.minusDays(6)) }
  val perDay =
    (6 downTo 0).map { offset ->
      val day = today.minusDays(offset.toLong())
      day to weekRecords.filter { it.date == day }.sumOf { it.minutes }
    }
  return WeekStats(
    completed = weekRecords.count { it.completed },
    totalMinutes = weekRecords.sumOf { it.minutes },
    todayCompleted = weekRecords.count { it.date == today && it.completed },
    perDay = perDay,
    maxMinutes = perDay.maxOfOrNull { it.second } ?: 0,
  )
}

/** إحصاءات آخر ٧ أيام: عدد الجلسات، دقايق التركيز، وتوزيعها على أيام الأسبوع. */
@Composable
private fun WeeklyStatsCard(history: List<FocusRepository.SessionRecord>) {
  val stats = remember(history) { weekStats(history) }

  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Sm)) {
        StatBlock(
          label = stringResource(R.string.focus_stats_sessions),
          value = stats.completed.toString(),
          modifier = Modifier.weight(1f),
        )
        StatBlock(
          label = stringResource(R.string.focus_stats_minutes),
          value = durationText(stats.totalMinutes),
          modifier = Modifier.weight(1f),
        )
        StatBlock(
          label = stringResource(R.string.focus_stats_today),
          value = stats.todayCompleted.toString(),
          modifier = Modifier.weight(1f),
        )
      }
      WeekBars(perDay = stats.perDay, maxMinutes = stats.maxMinutes, today = LocalDate.now())
    }
  }
}

/** أعمدة الأسبوع السبعة: النهارده بلون الإشارة الكامل. */
@Composable
private fun WeekBars(perDay: List<Pair<LocalDate, Int>>, maxMinutes: Int, today: LocalDate) {
  if (maxMinutes <= 0) {
    Text(
      text = stringResource(R.string.focus_stats_empty),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }
  Row(
    horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    verticalAlignment = Alignment.Bottom,
    modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp),
  ) {
    perDay.forEach { (day, minutes) ->
      Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
      ) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height((4 + 48 * (minutes.toFloat() / maxMinutes)).dp)
              .clip(RoundedCornerShape(4.dp))
              .background(
                if (day == today) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
              )
        )
        Text(
          text = dayInitials()[day.dayOfWeek.value - 1],
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun StatBlock(label: String, value: String, modifier: Modifier = Modifier) {
  Column(modifier = modifier) {
    Text(
      text = value.arabicDigits(),
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Start,
    )
  }
}

/** mm:ss بالعدّاد التنازلي. */
private fun countdownText(millis: Long): String {
  val totalSeconds = ((millis + 999) / 1000).coerceAtLeast(0)
  val minutes = totalSeconds / 60
  val seconds = totalSeconds % 60
  // أرقام عربية زي باقي الواجهة، مش عدّاد لاتيني وسط نص عربي.
  return String.format(Locale.US, "%02d:%02d", minutes, seconds).arabicDigits()
}
