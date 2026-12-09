package com.pausely.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pausely.app.R
import com.pausely.app.data.AppLocale
import com.pausely.app.data.LifestyleRepository
import com.pausely.app.data.LifestyleRules
import com.pausely.app.data.LifestyleTracker
import com.pausely.app.data.MorningAction
import com.pausely.app.data.SleepRoutineAction
import com.pausely.app.data.SleepTargets
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.util.arabicDigits
import java.time.LocalDate
import java.util.Locale

/**
 * أجزاء «نمط الحياة» اللي مش بتحتاج حالة الشاشة: نقاط الأسبوع، وحوار الأهداف،
 * ومساعدات التسمية والوقت. مفصولة عن الشاشة عشان الملفين يفضلوا مقروءين.
 */

@Composable
internal fun WeekDots(
  data: LifestyleRepository.Snapshot,
  tracker: LifestyleTracker,
  target: Int,
  sleepTargets: SleepTargets,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    data.days.forEach { day ->
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
          modifier =
            Modifier.size(11.dp).clip(CircleShape).background(
              if (LifestyleRules.isComplete(day, tracker, target, sleepTargets))
                MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
        Text(
          text = dayInitial(day.date),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
internal fun GoalsDialog(
  goals: Map<LifestyleTracker, Int>,
  sleepTargets: SleepTargets,
  onDismiss: () -> Unit,
  onSave: (Map<LifestyleTracker, Int>, SleepTargets) -> Unit,
) {
  var draft by remember(goals) { mutableStateOf(goals) }
  var sleepDraft by remember(sleepTargets) { mutableStateOf(sleepTargets) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.lifestyle_goals_title)) },
    text = {
      Column(
        modifier = Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
      ) {
        Text(
          text = stringResource(R.string.lifestyle_goals_hint),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LifestyleTracker.entries.forEach { tracker ->
          val target = draft[tracker] ?: tracker.defaultTarget
          TrackerGoalRow(
            tracker = tracker,
            target = target,
            onTarget = { next ->
              draft = draft + (tracker to LifestyleRules.normalizedGoal(tracker, next))
            },
          )
        }

        Text(
          text = stringResource(R.string.lifestyle_sleep_targets_hint),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 6.dp),
        )
        SleepTargetsSection(sleep = sleepDraft, onChange = { sleepDraft = it })
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          onSave(draft, sleepDraft)
          onDismiss()
        },
      ) {
        Text(stringResource(R.string.lifestyle_goals_save))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.lifestyle_goals_cancel))
      }
    },
  )
}

/** صف هدف واحد: الاسم، زر −، القيمة، زر +. */
@Composable
private fun TrackerGoalRow(tracker: LifestyleTracker, target: Int, onTarget: (Int) -> Unit) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = stringResource(goalLabel(tracker)),
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
    OutlinedButton(onClick = { onTarget(target - tracker.step) }) {
      Text("−")
    }
    Text(
      text = goalValueText(tracker, target),
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
      modifier = Modifier.width(76.dp),
    )
    OutlinedButton(onClick = { onTarget(target + tracker.step) }) {
      Text("+")
    }
  }
}

/** هدفا النوم: وقت السرير ووقت الصحيان بخطوات ١٥ دقيقة. */
@Composable
private fun SleepTargetsSection(sleep: SleepTargets, onChange: (SleepTargets) -> Unit) {
  ClockGoalRow(
    label = stringResource(R.string.lifestyle_goal_sleep_bed),
    value = sleep.bedtimeMinutes,
    onMinus = { onChange(sleep.copy(bedtimeMinutes = adjustClock(sleep.bedtimeMinutes, -15))) },
    onPlus = { onChange(sleep.copy(bedtimeMinutes = adjustClock(sleep.bedtimeMinutes, 15))) },
  )
  ClockGoalRow(
    label = stringResource(R.string.lifestyle_goal_sleep_wake),
    value = sleep.wakeMinutes,
    onMinus = { onChange(sleep.copy(wakeMinutes = adjustClock(sleep.wakeMinutes, -15))) },
    onPlus = { onChange(sleep.copy(wakeMinutes = adjustClock(sleep.wakeMinutes, 15))) },
  )
}

@Composable
private fun goalValueText(tracker: LifestyleTracker, value: Int): String =
  when (tracker) {
    LifestyleTracker.Sleep -> durationLabel(value)
    LifestyleTracker.Morning -> stringResource(R.string.lifestyle_morning_progress, value)
    LifestyleTracker.Activity,
    LifestyleTracker.Reading,
    LifestyleTracker.Outdoor -> stringResource(R.string.lifestyle_minutes_short, value)
    LifestyleTracker.Social -> stringResource(R.string.lifestyle_social_value, value)
  }

@Composable
internal fun durationLabel(minutes: Int): String {
  val hours = minutes / 60
  val rest = minutes % 60
  return when {
    hours > 0 && rest > 0 -> stringResource(R.string.lifestyle_hours_minutes, hours, rest)
    hours > 0 -> stringResource(R.string.lifestyle_hours, hours)
    else -> stringResource(R.string.lifestyle_minutes_short, rest)
  }
}

private fun goalLabel(tracker: LifestyleTracker): Int =
  when (tracker) {
    LifestyleTracker.Sleep -> R.string.lifestyle_goal_sleep
    LifestyleTracker.Morning -> R.string.lifestyle_goal_morning
    LifestyleTracker.Activity -> R.string.lifestyle_goal_activity
    LifestyleTracker.Reading -> R.string.lifestyle_goal_reading
    LifestyleTracker.Outdoor -> R.string.lifestyle_goal_outdoor
    LifestyleTracker.Social -> R.string.lifestyle_goal_social
  }

internal fun actionLabel(action: MorningAction): Int =
  when (action) {
    MorningAction.MakeBed -> R.string.lifestyle_action_bed
    MorningAction.Water -> R.string.lifestyle_action_water
    MorningAction.Sunlight -> R.string.lifestyle_action_sun
  }

internal fun sleepActionLabel(action: SleepRoutineAction): Int =
  when (action) {
    SleepRoutineAction.ScreenOff -> R.string.lifestyle_sleep_action_screen_off
    SleepRoutineAction.WindDown -> R.string.lifestyle_sleep_action_wind_down
  }

internal fun adjustClock(minutes: Int, delta: Int): Int = Math.floorMod(minutes + delta, 24 * 60)

internal fun timeLabel(minutes: Int): String {
  val normalized = Math.floorMod(minutes, 24 * 60)
  return String.format(Locale.US, "%02d:%02d", normalized / 60, normalized % 60).arabicDigits()
}

private fun dayInitial(date: LocalDate): String =
  date.dayOfWeek.getDisplayName(
    java.time.format.TextStyle.NARROW,
    com.pausely.app.data.AppLocale.current.locale,
  )
