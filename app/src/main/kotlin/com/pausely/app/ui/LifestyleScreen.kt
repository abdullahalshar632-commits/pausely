package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.pausely.app.ui.theme.MinTouchTarget
import com.pausely.app.ui.theme.PauselyRadius
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.data.LifestyleDay
import com.pausely.app.data.LifestyleRepository
import com.pausely.app.data.LifestyleRules
import com.pausely.app.data.LifestyleTracker
import com.pausely.app.data.MorningAction
import com.pausely.app.data.SleepRoutineAction
import com.pausely.app.data.SleepTargets
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LifestyleRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { LifestyleRepository(context) }
  val scope = rememberCoroutineScope()
  var snapshot by remember { mutableStateOf<LifestyleRepository.Snapshot?>(null) }
  var loading by remember { mutableStateOf(true) }
  var refreshKey by remember { mutableStateOf(0) }

  LifecycleResumeEffect(Unit) {
    refreshKey++
    onPauseOrDispose {}
  }

  LaunchedEffect(refreshKey) {
    loading = true
    snapshot = withContext(Dispatchers.IO) { repository.load() }
    loading = false
  }

  fun reload() {
    scope.launch {
      snapshot = withContext(Dispatchers.IO) { repository.load() }
    }
  }

  LifestyleScreen(
    snapshot = snapshot,
    loading = loading,
    onBack = onBack,
    onAdd = { tracker, amount ->
      scope.launch {
        repository.add(tracker, amount)
        reload()
      }
    },
    onToggleMorning = { action, done ->
      scope.launch {
        repository.toggleMorning(action, done)
        reload()
      }
    },
    onSetSleepTime = { bedtime, minutes ->
      scope.launch {
        repository.setSleepTime(bedtime, minutes)
        reload()
      }
    },
    onToggleSleepAction = { action, done ->
      scope.launch {
        repository.toggleSleepAction(action, done)
        reload()
      }
    },
    onSaveGoals = { goals ->
      scope.launch {
        goals.forEach { (tracker, target) -> repository.setGoal(tracker, target) }
        reload()
      }
    },
    onSaveSleepTargets = { bedtime, wake ->
      scope.launch {
        repository.setSleepTargets(bedtime, wake)
        reload()
      }
    },
  )
}

@Composable
internal fun LifestyleScreen(
  snapshot: LifestyleRepository.Snapshot?,
  loading: Boolean,
  onBack: () -> Unit,
  onAdd: (LifestyleTracker, Int) -> Unit,
  onToggleMorning: (MorningAction, Boolean) -> Unit,
  onSetSleepTime: (Boolean, Int) -> Unit,
  onToggleSleepAction: (SleepRoutineAction, Boolean) -> Unit,
  onSaveGoals: (Map<LifestyleTracker, Int>) -> Unit,
  onSaveSleepTargets: (Int, Int) -> Unit,
) {
  var showGoals by remember { mutableStateOf(false) }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.lifestyle_title),
      subtitle = stringResource(R.string.lifestyle_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    Spacer(Modifier.height(PauselySpacing.Sm))
    when {
      loading && snapshot == null -> LoadingHint()
      snapshot == null -> LoadingHint()
      else ->
        LifestyleList(
          data = snapshot,
          onAdd = onAdd,
          onToggleMorning = onToggleMorning,
          onSetSleepTime = onSetSleepTime,
          onToggleSleepAction = onToggleSleepAction,
          onShowGoals = { showGoals = true },
        )
    }
  }

  if (showGoals && snapshot != null) {
    GoalsDialog(
      goals = snapshot.goals,
      sleepTargets = snapshot.sleepTargets,
      onDismiss = { showGoals = false },
      onSave = { goals, sleepTargets ->
        onSaveGoals(goals)
        onSaveSleepTargets(sleepTargets.bedtimeMinutes, sleepTargets.wakeMinutes)
        showGoals = false
      },
    )
  }
}

/** جسم الشاشة: البطل، زر الأهداف، النوم، الصباح، وبطاقات المدة. */
@Composable
private fun LifestyleList(
  data: LifestyleRepository.Snapshot,
  onAdd: (LifestyleTracker, Int) -> Unit,
  onToggleMorning: (MorningAction, Boolean) -> Unit,
  onSetSleepTime: (Boolean, Int) -> Unit,
  onToggleSleepAction: (SleepRoutineAction, Boolean) -> Unit,
  onShowGoals: () -> Unit,
) {
  LazyColumn(
    verticalArrangement = Arrangement.spacedBy(10.dp),
    contentPadding = PaddingValues(bottom = 18.dp),
  ) {
    item(key = "hero") { LifestyleHero(data) }
    item(key = "goals") { GoalsButton(onClick = onShowGoals) }
    item(key = "sleep") {
      SleepTrackerCard(
        data = data,
        onSetTime = onSetSleepTime,
        onToggleAction = onToggleSleepAction,
      )
    }
    item(key = "morning") { MorningTrackerCard(data = data, onToggle = onToggleMorning) }
    item(key = "activity") {
      DurationTrackerCard(
        data = data,
        tracker = LifestyleTracker.Activity,
        icon = Icons.Rounded.DirectionsRun,
        title = stringResource(R.string.lifestyle_activity_title),
        description = stringResource(R.string.lifestyle_activity_desc),
        onAdd = onAdd,
      )
    }
    item(key = "reading") {
      DurationTrackerCard(
        data = data,
        tracker = LifestyleTracker.Reading,
        icon = Icons.Rounded.MenuBook,
        title = stringResource(R.string.lifestyle_reading_title),
        description = stringResource(R.string.lifestyle_reading_desc),
        onAdd = onAdd,
      )
    }
    item(key = "outdoor") {
      DurationTrackerCard(
        data = data,
        tracker = LifestyleTracker.Outdoor,
        icon = Icons.Rounded.WbSunny,
        title = stringResource(R.string.lifestyle_outdoor_title),
        description = stringResource(R.string.lifestyle_outdoor_desc),
        onAdd = onAdd,
      )
    }
    item(key = "social") { SocialTrackerCard(data = data, onAdd = onAdd) }
  }
}

/** زر فتح حوار الأهداف. */
@Composable
private fun GoalsButton(onClick: () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    OutlinedButton(onClick = onClick) {
      Icon(
        imageVector = Icons.Rounded.Flag,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(PauselySpacing.Xs))
      Text(stringResource(R.string.lifestyle_goals_button))
    }
  }
}

@Composable
private fun LifestyleHero(data: LifestyleRepository.Snapshot) {
  val today = data.days.last()
  val completed = LifestyleRules.completedCount(today, data.goals, data.sleepTargets)
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = PauselySpacing.Md, vertical = 15.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      HeroHeader(completed = completed)
      StepProgress(
        progress = completed.toFloat() / LifestyleTracker.entries.size,
        modifier = Modifier.padding(top = 2.dp),
      )
      if (completed == LifestyleTracker.entries.size) {
        Text(
          text = stringResource(R.string.lifestyle_all_done),
          style = MaterialTheme.typography.bodySmall,
        )
      } else {
        Text(
          text = stringResource(R.string.lifestyle_today_body),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
    }
  }
}

/** رأس بطاقة البطل: الرمز، والعنوان، والتقدّم الكبير. */
@Composable
private fun HeroHeader(completed: Int) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier =
        Modifier.clip(RoundedCornerShape(PauselyRadius.Chip))
          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
          .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Spa,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
    }
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.lifestyle_today_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = stringResource(R.string.lifestyle_today_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
      )
    }
    Text(
      text =
        stringResource(R.string.lifestyle_today_progress, completed, LifestyleTracker.entries.size),
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.primary,
    )
  }
}

@Composable
private fun DurationTrackerCard(
  data: LifestyleRepository.Snapshot,
  tracker: LifestyleTracker,
  icon: ImageVector,
  title: String,
  description: String,
  onAdd: (LifestyleTracker, Int) -> Unit,
) {
  val today = data.days.last()
  val target = data.goals[tracker] ?: tracker.defaultTarget
  val value = today.value(tracker)
  TrackerCard(
    data = data,
    tracker = tracker,
    icon = icon,
    title = title,
    description = description,
    valueText =
      "${durationLabel(value)} / ${durationLabel(target)}",
    progress = value.toFloat() / target.coerceAtLeast(1),
    addLabel = stringResource(R.string.lifestyle_plus_minutes, tracker.step),
    subtractLabel = stringResource(R.string.lifestyle_minus_minutes, tracker.step),
    onAdd = { onAdd(tracker, tracker.step) },
    onSubtract = { onAdd(tracker, -tracker.step) },
    canSubtract = value > 0,
  )
}

@Composable
private fun SocialTrackerCard(
  data: LifestyleRepository.Snapshot,
  onAdd: (LifestyleTracker, Int) -> Unit,
) {
  val tracker = LifestyleTracker.Social
  val today = data.days.last()
  val target = data.goals[tracker] ?: tracker.defaultTarget
  val value = today.value(tracker)
  TrackerCard(
    data = data,
    tracker = tracker,
    icon = Icons.Rounded.Groups,
    title = stringResource(R.string.lifestyle_social_title),
    description = stringResource(R.string.lifestyle_social_desc),
    valueText = "${stringResource(R.string.lifestyle_social_value, value)} / " +
      stringResource(R.string.lifestyle_social_value, target),
    progress = value.toFloat() / target.coerceAtLeast(1),
    addLabel = stringResource(R.string.lifestyle_plus_interaction),
    subtractLabel = stringResource(R.string.lifestyle_minus_interaction),
    onAdd = { onAdd(tracker, 1) },
    onSubtract = { onAdd(tracker, -1) },
    canSubtract = value > 0,
  )
}

@Composable
private fun TrackerCard(
  data: LifestyleRepository.Snapshot,
  tracker: LifestyleTracker,
  icon: ImageVector,
  title: String,
  description: String,
  valueText: String,
  progress: Float,
  addLabel: String,
  subtractLabel: String,
  onAdd: () -> Unit,
  onSubtract: () -> Unit,
  canSubtract: Boolean,
) {
  val target = data.goals[tracker] ?: tracker.defaultTarget
  val weekDone = LifestyleRules.weekCompletions(data.days, tracker, target, data.sleepTargets)
  val streak = LifestyleRules.currentStreak(data.days, tracker, target, data.today, data.sleepTargets)
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      TrackerHeader(
        icon = icon,
        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
        title = title,
        description = description,
        valueText = valueText,
      )

      LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)),
      )

      TrackerStepper(
        addLabel = addLabel,
        subtractLabel = subtractLabel,
        onAdd = onAdd,
        onSubtract = onSubtract,
        canSubtract = canSubtract,
        weekDone = weekDone,
      )

      WeekDots(data = data, tracker = tracker, target = target, sleepTargets = data.sleepTargets)
      StreakLine(streak = streak)
    }
  }
}

@Composable
private fun SleepTrackerCard(
  data: LifestyleRepository.Snapshot,
  onSetTime: (Boolean, Int) -> Unit,
  onToggleAction: (SleepRoutineAction, Boolean) -> Unit,
) {
  val tracker = LifestyleTracker.Sleep
  val today = data.days.last()
  val target = data.goals[tracker] ?: tracker.defaultTarget
  val targets = data.sleepTargets
  val bedtime = today.sleepBedtimeMinutes ?: targets.bedtimeMinutes
  val wake = today.sleepWakeMinutes ?: targets.wakeMinutes
  val duration = today.sleepDurationMinutes
  val weekDone = LifestyleRules.weekCompletions(data.days, tracker, target, targets)
  val streak = LifestyleRules.currentStreak(data.days, tracker, target, data.today, targets)
  val bedtimeDeviation = today.bedtimeDeviation(targets)
  val wakeDeviation = today.wakeDeviation(targets)
  val hasSchedule = today.sleepBedtimeMinutes != null && today.sleepWakeMinutes != null

  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      TrackerHeader(
        icon = Icons.Rounded.DarkMode,
        iconTint = MaterialTheme.colorScheme.secondary,
        title = stringResource(R.string.lifestyle_sleep_title),
        description = stringResource(R.string.lifestyle_sleep_desc),
        valueText =
          if (hasSchedule) durationLabel(duration ?: 0)
          else stringResource(R.string.lifestyle_sleep_not_logged),
      )

      SleepClockRows(bedtime = bedtime, wake = wake, onSetTime = onSetTime)

      LinearProgressIndicator(
        progress = { ((duration ?: 0).toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)),
      )
      SleepProgressLine(
        hasSchedule = hasSchedule,
        duration = duration,
        target = target,
        weekDone = weekDone,
      )
      SleepDeviationLine(
        bedtimeDeviation = bedtimeDeviation,
        wakeDeviation = wakeDeviation,
        toleranceMinutes = targets.toleranceMinutes,
      )

      Text(
        text = stringResource(R.string.lifestyle_sleep_routine),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      SleepRoutineChips(actions = today.sleepActions, onToggleAction = onToggleAction)

      WeekDots(data = data, tracker = tracker, target = target, sleepTargets = targets)
      StreakLine(streak = streak)
    }
  }
}

/** رأس بطاقة متتبَّع: رمز دائري، عنوان ووصف، وقيمة على الشمال. */
@Composable
private fun TrackerHeader(
  icon: ImageVector,
  iconTint: androidx.compose.ui.graphics.Color,
  title: String,
  description: String,
  valueText: String,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier =
        Modifier.size(42.dp).clip(CircleShape)
          .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(21.dp),
      )
    }
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Text(
      text = valueText,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.primary,
      textAlign = TextAlign.End,
    )
  }
}

/** أزرار الزيادة/النقصان، وعدد أيام الأسبوع المتحقّق. */
@Composable
private fun TrackerStepper(
  addLabel: String,
  subtractLabel: String,
  onAdd: () -> Unit,
  onSubtract: () -> Unit,
  canSubtract: Boolean,
  weekDone: Int,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
  ) {
    OutlinedButton(onClick = onSubtract, enabled = canSubtract) {
      Text(subtractLabel)
    }
    Button(onClick = onAdd) {
      Text(addLabel)
    }
    Spacer(Modifier.weight(1f))
    Text(
      text = stringResource(R.string.lifestyle_week_days, weekDone),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** سطر السلسلة: «ابدأ النهارده» أو عدد الأيام. */
@Composable
private fun StreakLine(streak: Int) {
  Text(
    text =
      if (streak == 0) stringResource(R.string.lifestyle_start_today)
      else stringResource(R.string.lifestyle_streak, streak),
    style = MaterialTheme.typography.labelSmall,
    color =
      if (streak == 0) MaterialTheme.colorScheme.onSurfaceVariant
      else MaterialTheme.colorScheme.primary,
  )
}

@Composable
private fun SleepClockRow(
  label: String,
  value: Int,
  onMinus: () -> Unit,
  onPlus: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      modifier = Modifier.weight(1f),
    )
    OutlinedButton(
      onClick = onMinus,
      contentPadding = PaddingValues(horizontal = 6.dp),
    ) {
      Text(stringResource(R.string.lifestyle_minus_minutes, 15))
    }
    Text(
      text = timeLabel(value),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
      modifier = Modifier.width(52.dp),
    )
    OutlinedButton(
      onClick = onPlus,
      contentPadding = PaddingValues(horizontal = 6.dp),
    ) {
      Text(stringResource(R.string.lifestyle_plus_minutes, 15))
    }
  }
}

/** سطر المدة مقابل الهدف وعدد أيام الأسبوع. */
@Composable
private fun SleepProgressLine(
  hasSchedule: Boolean,
  duration: Int?,
  target: Int,
  weekDone: Int,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
      text =
        if (hasSchedule) {
          stringResource(
            R.string.lifestyle_sleep_duration_value,
            durationLabel(duration ?: 0),
            durationLabel(target),
          )
        } else {
          stringResource(R.string.lifestyle_sleep_duration_empty)
        },
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.weight(1f))
    Text(
      text = stringResource(R.string.lifestyle_week_days, weekDone),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** انحراف مواعيد النوم عن الهدف، أو تلميح لو مفيش جدول مسجّل. */
@Composable
private fun SleepDeviationLine(
  bedtimeDeviation: Int?,
  wakeDeviation: Int?,
  toleranceMinutes: Int,
) {
  val offSchedule =
    bedtimeDeviation != null &&
      wakeDeviation != null &&
      (bedtimeDeviation > toleranceMinutes || wakeDeviation > toleranceMinutes)
  Text(
    text =
      when {
        bedtimeDeviation == null || wakeDeviation == null ->
          stringResource(R.string.lifestyle_sleep_schedule_hint)
        bedtimeDeviation > toleranceMinutes ->
          stringResource(R.string.lifestyle_sleep_bedtime_deviation, bedtimeDeviation)
        wakeDeviation > toleranceMinutes ->
          stringResource(R.string.lifestyle_sleep_wake_deviation, wakeDeviation)
        else -> stringResource(R.string.lifestyle_sleep_consistent)
      },
    style = MaterialTheme.typography.labelSmall,
    color =
      if (offSchedule) MaterialTheme.colorScheme.error
      else MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** سطرا النوم والاستيقاظ، كل واحد بيعدّل ربع ساعة. */
@Composable
private fun SleepClockRows(bedtime: Int, wake: Int, onSetTime: (Boolean, Int) -> Unit) {
  SleepClockRow(
    label = stringResource(R.string.lifestyle_sleep_bedtime),
    value = bedtime,
    onMinus = { onSetTime(true, adjustClock(bedtime, -15)) },
    onPlus = { onSetTime(true, adjustClock(bedtime, 15)) },
  )
  SleepClockRow(
    label = stringResource(R.string.lifestyle_sleep_wake),
    value = wake,
    onMinus = { onSetTime(false, adjustClock(wake, -15)) },
    onPlus = { onSetTime(false, adjustClock(wake, 15)) },
  )
}

/** خطوات روتين النوم، كل واحدة شيب قابل للتبديل. */
@Composable
private fun SleepRoutineChips(
  actions: Set<SleepRoutineAction>,
  onToggleAction: (SleepRoutineAction, Boolean) -> Unit,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
  ) {
    SleepRoutineAction.entries.forEach { action ->
      FilterChip(
        selected = action in actions,
        onClick = { onToggleAction(action, action !in actions) },
        label = { Text(stringResource(sleepActionLabel(action))) },
      )
    }
  }
}

/** خطوات الصباح، كل واحدة شيب قابل للتبديل. */
@Composable
private fun MorningChips(
  actions: Set<MorningAction>,
  onToggle: (MorningAction, Boolean) -> Unit,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
  ) {
    MorningAction.entries.forEach { action ->
      FilterChip(
        selected = action in actions,
        onClick = { onToggle(action, action !in actions) },
        label = { Text(stringResource(actionLabel(action))) },
      )
    }
  }
}

@Composable
internal fun ClockGoalRow(
  label: String,
  value: Int,
  onMinus: () -> Unit,
  onPlus: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
    OutlinedButton(onClick = onMinus) { Text("−") }
    Text(
      text = timeLabel(value),
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
      modifier = Modifier.width(76.dp),
    )
    OutlinedButton(onClick = onPlus) { Text("+") }
  }
}

@Composable
private fun MorningTrackerCard(
  data: LifestyleRepository.Snapshot,
  onToggle: (MorningAction, Boolean) -> Unit,
) {
  val tracker = LifestyleTracker.Morning
  val today = data.days.last()
  val target = data.goals[tracker] ?: tracker.defaultTarget
  val actions = today.morningActions
  val weekDone = LifestyleRules.weekCompletions(data.days, tracker, target, data.sleepTargets)
  val streak = LifestyleRules.currentStreak(data.days, tracker, target, data.today, data.sleepTargets)
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      TrackerHeader(
        icon = Icons.Rounded.LightMode,
        iconTint = MaterialTheme.colorScheme.tertiary,
        title = stringResource(R.string.lifestyle_morning_title),
        description = stringResource(R.string.lifestyle_morning_desc),
        valueText = stringResource(R.string.lifestyle_morning_progress, actions.size),
      )

      LinearProgressIndicator(
        progress = { actions.size.toFloat() / target.coerceAtLeast(1) },
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)),
      )

      MorningChips(actions = actions, onToggle = onToggle)

      Row(verticalAlignment = Alignment.CenterVertically) {
        WeekDots(
          data = data,
          tracker = tracker,
          target = target,
          sleepTargets = data.sleepTargets,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(PauselySpacing.Xs))
        Text(
          text = stringResource(R.string.lifestyle_week_days, weekDone),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      StreakLine(streak = streak)
    }
  }
}
