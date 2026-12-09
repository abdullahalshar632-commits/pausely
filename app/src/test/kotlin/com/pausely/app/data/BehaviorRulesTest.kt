package com.pausely.app.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BehaviorRulesTest {

  private val zone = ZoneId.of("Africa/Cairo")

  private fun at(hour: Int, minute: Int = 0, dayOffset: Long = 0): Long =
    LocalDate.of(2026, 11, 20)
      .plusDays(dayOffset)
      .atTime(LocalTime.of(hour, minute))
      .atZone(zone)
      .toInstant()
      .toEpochMilli()

  @Test
  fun window_containsAcrossMidnight() {
    val window = BehaviorRules.Window(23, 2)
    assertTrue(window.contains(23))
    assertTrue(window.contains(0))
    assertTrue(window.contains(1))
    assertTrue(!window.contains(2))
    assertTrue(!window.contains(22))
  }

  @Test
  fun window_endAfter_handlesOvernightAndSameDay() {
    // ١١:٣٠ بالليل ونافذة ٢٣–٠٢: النهاية بكرة ٢ الصبح.
    assertEquals(at(2, dayOffset = 1), BehaviorRules.Window(23, 2).endAfter(at(23, 30), zone))
    // ٣:٠٠ الفجر ونافذة ٢٢–٠٧: النهاية النهارده ٧.
    assertEquals(at(7), BehaviorRules.Window(22, 7).endAfter(at(3), zone))
    // ٨:٠٠ الصبح ونافذة ٢٢–٠٧: النهاية بكرة ٧.
    assertEquals(at(7, dayOffset = 1), BehaviorRules.Window(22, 7).endAfter(at(8), zone))
  }

  @Test
  fun lateNightWindow_needsRecurringLateSessions() {
    assertNull(BehaviorRules.lateNightWindow(listOf(23, 23), 90))
    val window = BehaviorRules.lateNightWindow(listOf(0, 0, 0, 23), 90)
    assertEquals(0, window?.startHour)
    assertEquals(2, window?.endHour)
  }

  @Test
  fun riskScore_highForSurgeAndLateNight() {
    val risk =
      BehaviorRules.riskScore(
        recentDailyMillis = 90 * 60_000L,
        baselineDailyMillis = 40 * 60_000L,
        lateNightRatio = 0.7f,
        highStreakDays = 3,
        snoozeCount = 4,
      )
    assertEquals(BehaviorRules.RiskLevel.High, risk.level)
    assertTrue(risk.score >= 60)
    assertEquals(125, risk.trendPercent)
  }

  @Test
  fun riskScore_lowForStableUsage() {
    val risk =
      BehaviorRules.riskScore(
        recentDailyMillis = 40 * 60_000L,
        baselineDailyMillis = 40 * 60_000L,
        lateNightRatio = 0f,
        highStreakDays = 0,
        snoozeCount = 0,
      )
    assertEquals(BehaviorRules.RiskLevel.Low, risk.level)
    assertEquals(0, risk.score)
  }

  @Test
  fun highStreak_countsOnlyEndingRun() {
    val baseline = 60L
    assertEquals(2, BehaviorRules.highStreak(listOf(100, 10, 100, 100), baseline))
    assertEquals(0, BehaviorRules.highStreak(listOf(100, 100, 10), baseline))
  }

  @Test
  fun averageOfLast_dividesByWindow() {
    assertEquals(35, BehaviorRules.averageOfLast(listOf(10, 20, 30, 40), 2))
  }

  @Test
  fun triggerKind_classifiesHours() {
    assertEquals(BehaviorRules.TriggerKind.LateNight, BehaviorRules.triggerKind(0))
    assertEquals(BehaviorRules.TriggerKind.LateNight, BehaviorRules.triggerKind(23))
    assertEquals(BehaviorRules.TriggerKind.Morning, BehaviorRules.triggerKind(8))
    assertEquals(BehaviorRules.TriggerKind.Afternoon, BehaviorRules.triggerKind(14))
    assertEquals(BehaviorRules.TriggerKind.Evening, BehaviorRules.triggerKind(20))
  }
}
