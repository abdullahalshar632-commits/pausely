package com.pausely.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** قرارات التنبيه والحجب التكيفي — اختبارات JVM سريعة تتكرر مع كل build. */
class AlertAdaptivePolicyTest {

  private fun risk(level: BehaviorRules.RiskLevel, score: Int = 0) =
    BehaviorRules.Risk(
      score = score,
      level = level,
      trendPercent = null,
      lateNightPercent = 0,
      highStreakDays = 0,
    )

  @Test
  fun riskAlert_firesOnlyForHighRiskWithoutAlertToday() {
    val high = risk(BehaviorRules.RiskLevel.High, score = 78)
    assertTrue(
      BehaviorRules.shouldSendRiskAlert(
        hasData = true,
        risk = high,
        lastAlertDate = null,
        today = "2026-11-21",
      )
    )
    assertFalse(
      BehaviorRules.shouldSendRiskAlert(
        hasData = true,
        risk = high,
        lastAlertDate = "2026-11-21",
        today = "2026-11-21",
      )
    )
  }

  @Test
  fun riskAlert_firesAgainOnNextDay() {
    assertTrue(
      BehaviorRules.shouldSendRiskAlert(
        hasData = true,
        risk = risk(BehaviorRules.RiskLevel.High, score = 70),
        lastAlertDate = "2026-11-20",
        today = "2026-11-21",
      )
    )
  }

  @Test
  fun riskAlert_doesNotFireForLowOrMediumRisk() {
    assertFalse(
      BehaviorRules.shouldSendRiskAlert(
        hasData = true,
        risk = risk(BehaviorRules.RiskLevel.Medium, score = 40),
        lastAlertDate = null,
        today = "2026-11-21",
      )
    )
    assertFalse(
      BehaviorRules.shouldSendRiskAlert(
        hasData = true,
        risk = risk(BehaviorRules.RiskLevel.Low, score = 9),
        lastAlertDate = null,
        today = "2026-11-21",
      )
    )
  }

  @Test
  fun riskAlert_requiresEnoughUsageData() {
    assertFalse(
      BehaviorRules.shouldSendRiskAlert(
        hasData = false,
        risk = risk(BehaviorRules.RiskLevel.High, score = 90),
        lastAlertDate = null,
        today = "2026-11-21",
      )
    )
  }

  @Test
  fun riskAlert_consumesTheActualRiskLevel() {
    val high =
      BehaviorRules.riskScore(
        recentDailyMillis = 90 * 60_000L,
        baselineDailyMillis = 40 * 60_000L,
        lateNightRatio = 0.7f,
        highStreakDays = 3,
        snoozeCount = 4,
      )
    assertTrue(high.level == BehaviorRules.RiskLevel.High)
    assertTrue(
      BehaviorRules.shouldSendRiskAlert(
        hasData = true,
        risk = high,
        lastAlertDate = "2026-11-19",
        today = "2026-11-21",
      )
    )
  }

  @Test
  fun adaptiveBlock_runsOnlyWhenEnabledInsideLearnedWindow() {
    val window = BehaviorRules.Window(1, 4)
    assertTrue(BehaviorRules.shouldBlockAdaptive(enabled = true, learnedWindow = window, hour = 2))
    assertFalse(BehaviorRules.shouldBlockAdaptive(enabled = false, learnedWindow = window, hour = 2))
    assertFalse(BehaviorRules.shouldBlockAdaptive(enabled = true, learnedWindow = window, hour = 5))
    assertFalse(BehaviorRules.shouldBlockAdaptive(enabled = true, learnedWindow = null, hour = 2))
  }

  @Test
  fun adaptiveBlock_handlesOvernightWindow() {
    val window = BehaviorRules.Window(23, 2)
    assertTrue(BehaviorRules.shouldBlockAdaptive(enabled = true, learnedWindow = window, hour = 23))
    assertTrue(BehaviorRules.shouldBlockAdaptive(enabled = true, learnedWindow = window, hour = 0))
    assertTrue(BehaviorRules.shouldBlockAdaptive(enabled = true, learnedWindow = window, hour = 1))
    assertFalse(BehaviorRules.shouldBlockAdaptive(enabled = true, learnedWindow = window, hour = 2))
  }
}
