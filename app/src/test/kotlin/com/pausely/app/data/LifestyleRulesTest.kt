package com.pausely.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LifestyleRulesTest {

  private val today = LocalDate.of(2026, 11, 22)

  private fun day(
    offset: Long,
    values: Map<LifestyleTracker, Int> = emptyMap(),
    morning: Set<MorningAction> = emptySet(),
    bedtime: Int? = null,
    wake: Int? = null,
    sleepActions: Set<SleepRoutineAction> = emptySet(),
  ) = LifestyleDay(
    date = today.minusDays(offset),
    values = values,
    morningActions = morning,
    sleepBedtimeMinutes = bedtime,
    sleepWakeMinutes = wake,
    sleepActions = sleepActions,
  )

  @Test
  fun completedCountUsesEachGoalAndMorningActions() {
    val goals = LifestyleRules.defaultGoals()
    val full =
      LifestyleDay(
        today,
        values =
          mapOf(
            LifestyleTracker.Activity to 30,
            LifestyleTracker.Reading to 20,
            LifestyleTracker.Outdoor to 20,
            LifestyleTracker.Social to 1,
          ),
        morningActions = MorningAction.entries.toSet(),
        sleepBedtimeMinutes = 23 * 60,
        sleepWakeMinutes = 7 * 60,
        sleepActions = SleepRoutineAction.entries.toSet(),
      )
    val partial = LifestyleDay(today, mapOf(LifestyleTracker.Activity to 10))

    assertEquals(6, LifestyleRules.completedCount(full, goals))
    assertEquals(0, LifestyleRules.completedCount(partial, goals))
    assertTrue(
      LifestyleRules.isComplete(
        full,
        LifestyleTracker.Sleep,
        goals.getValue(LifestyleTracker.Sleep),
      )
    )
    assertFalse(partial.complete(LifestyleTracker.Activity, goals.getValue(LifestyleTracker.Activity)))
  }

  @Test
  fun weeklyCountsAndSummaryAreBasedOnSevenDisplayedDays() {
    val goals = LifestyleRules.defaultGoals()
    val days =
      listOf(
        day(6, mapOf(LifestyleTracker.Activity to 30)),
        day(5, mapOf(LifestyleTracker.Activity to 20)),
        day(4, mapOf(LifestyleTracker.Activity to 30)),
        day(3, mapOf(LifestyleTracker.Activity to 40)),
        day(2),
        day(1, mapOf(LifestyleTracker.Activity to 30)),
        day(0, mapOf(LifestyleTracker.Activity to 25)),
      )

    val summary = LifestyleRules.weeklySummary(days, goals)
    assertEquals(4, LifestyleRules.weekCompletions(days, LifestyleTracker.Activity, 30))
    assertEquals(4, summary.getValue(LifestyleTracker.Activity))
    assertEquals(6, summary.size)
  }

  @Test
  fun currentStreakCountsOnlyTheTrailingRun() {
    val days =
      listOf(
        day(3, mapOf(LifestyleTracker.Reading to 20)),
        day(2, mapOf(LifestyleTracker.Reading to 20)),
        day(1, mapOf(LifestyleTracker.Reading to 20)),
        day(0, mapOf(LifestyleTracker.Reading to 0)),
      )

    assertEquals(
      0,
      LifestyleRules.currentStreak(days, LifestyleTracker.Reading, 20, today),
    )
    assertEquals(
      3,
      LifestyleRules.currentStreak(
        days.dropLast(1),
        LifestyleTracker.Reading,
        20,
        today.minusDays(1),
      ),
    )
  }

  @Test
  fun morningActionsAreTheMorningValueAndCanBeEmpty() {
    val morning = LifestyleDay(today, morningActions = setOf(MorningAction.Water, MorningAction.Sunlight))
    val empty = LifestyleDay(today)

    assertEquals(2, morning.value(LifestyleTracker.Morning))
    assertEquals(0, empty.value(LifestyleTracker.Morning))
    assertFalse(empty.complete(LifestyleTracker.Morning, 3))
  }

  @Test
  fun goalsClampToTheirOwnRanges() {
    assertEquals(240, LifestyleRules.normalizedGoal(LifestyleTracker.Sleep, 1))
    assertEquals(720, LifestyleRules.normalizedGoal(LifestyleTracker.Sleep, 10_000))
    assertEquals(3, LifestyleRules.normalizedGoal(LifestyleTracker.Morning, 99))
    assertEquals(1, LifestyleRules.normalizedGoal(LifestyleTracker.Social, 0))
  }

  @Test
  fun sleepDurationHandlesOvernightAndSameClockTimes() {
    assertEquals(480, LifestyleRules.sleepDuration(23 * 60, 7 * 60))
    assertEquals(450, LifestyleRules.sleepDuration(23 * 60 + 30, 7 * 60))
    assertEquals(0, LifestyleRules.sleepDuration(7 * 60, 7 * 60))
    assertEquals(120, LifestyleRules.sleepDuration(60, 3 * 60))
  }

  @Test
  fun sleepNeedsScheduleHabitAndWindDownRoutineNotJustHours() {
    val targets = SleepTargets(bedtimeMinutes = 23 * 60, wakeMinutes = 7 * 60)
    val complete =
      day(
        0,
        bedtime = 23 * 60 + 15,
        wake = 7 * 60 + 10,
        sleepActions = SleepRoutineAction.entries.toSet(),
      )
    val missingRoutine = complete.copy(sleepActions = setOf(SleepRoutineAction.ScreenOff))
    val lateBedtime = complete.copy(sleepBedtimeMinutes = 60)
    val lateWake = complete.copy(sleepWakeMinutes = 9 * 60)
    val tooShort = complete.copy(sleepWakeMinutes = 5 * 60)

    assertTrue(LifestyleRules.sleepComplete(complete, 450, targets))
    assertFalse(LifestyleRules.sleepComplete(missingRoutine, 450, targets))
    assertFalse(LifestyleRules.sleepComplete(lateBedtime, 450, targets))
    assertFalse(LifestyleRules.sleepComplete(lateWake, 450, targets))
    assertFalse(LifestyleRules.sleepComplete(tooShort, 450, targets))
  }

  @Test
  fun bedtimeConsistencyWrapsAroundMidnight() {
    val targets = SleepTargets(bedtimeMinutes = 10, wakeMinutes = 7 * 60)
    val day =
      day(
        0,
        bedtime = 23 * 60 + 50,
        wake = 7 * 60,
        sleepActions = SleepRoutineAction.entries.toSet(),
      )

    assertEquals(20, day.bedtimeDeviation(targets))
    assertTrue(LifestyleRules.sleepComplete(day, 420, targets))
  }

  @Test
  fun defaultGoalsCoverAllSixTrackers() {
    val goals = LifestyleRules.defaultGoals()
    assertEquals(6, goals.size)
    assertTrue(LifestyleTracker.entries.all { goals.containsKey(it) })
    assertEquals(450, goals.getValue(LifestyleTracker.Sleep))
    assertEquals(1, goals.getValue(LifestyleTracker.Social))
  }
}
