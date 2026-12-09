package com.pausely.app.data

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressRepositoryTest {

  private val zone = ZoneId.of("Africa/Cairo")
  private val day = LocalDate.of(2026, 11, 23)

  private fun at(hour: Int, minute: Int): Long =
    day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

  private fun opening(packageName: String, minute: Int) =
    AppOpening(packageName = packageName, at = at(minute / 60, minute % 60))

  @Test
  fun screenTimeDropIsMarkedAsImprovement() {
    val comparison =
      ProgressRepository.MetricComparison(
        metric = ProgressRepository.Metric.ScreenTime,
        baseline = 480.0,
        after = 300.0,
        baselineDays = 7,
        afterDays = 7,
      )

    assertEquals(-37, comparison.percentChange)
    assertTrue(comparison.improved == true)
  }

  @Test
  fun moreFocusSessionsAreBetter() {
    val comparison =
      ProgressRepository.MetricComparison(
        metric = ProgressRepository.Metric.FocusSessions,
        baseline = 0.0,
        after = 3.0,
        baselineDays = 7,
        afterDays = 7,
      )

    assertNull(comparison.percentChange)
    assertTrue(comparison.improved == true)
  }

  @Test
  fun repeatedResumesInsideOneAppCountAsOneOpening() {
    val counts =
      countAppOpenings(
        opens =
          listOf(
            opening("com.whatsapp", 10 * 60),
            opening("com.whatsapp", 10 * 60 + 2),
            opening("com.instagram.android", 10 * 60 + 6),
            opening("com.whatsapp", 10 * 60 + 10),
          ),
        startDate = day,
        endDate = day,
        zone = zone,
        ignoredPackages = emptySet(),
      )

    assertEquals(3, counts[day])
  }

  @Test
  fun notificationShadeDoesNotCreateAnExtraOpening() {
    val counts =
      countAppOpenings(
        opens =
          listOf(
            opening("com.whatsapp", 10 * 60),
            opening("com.android.systemui", 10 * 60 + 1),
            opening("com.whatsapp", 10 * 60 + 2),
          ),
        startDate = day,
        endDate = day,
        zone = zone,
        ignoredPackages = setOf("com.android.systemui"),
      )

    assertEquals(1, counts[day])
  }

  @Test
  fun goingHomeAndReopeningCountsAsANewOpening() {
    val counts =
      countAppOpenings(
        opens =
          listOf(
            opening("com.whatsapp", 10 * 60),
            opening("com.sec.android.app.launcher", 10 * 60 + 1),
            opening("com.whatsapp", 10 * 60 + 2),
          ),
        startDate = day,
        endDate = day,
        zone = zone,
        ignoredPackages = SYSTEM_UI_PACKAGES,
      )

    assertEquals(2, counts[day])
  }

  /** قاعدة العدّ واحدة: مجموع فتحات اليوم = مجموع فتحات التطبيقات. */
  @Test
  fun dailyOpeningsAndPackageOpeningsUseTheSameRule() {
    val opens =
      listOf(
        opening("com.whatsapp", 10 * 60),
        opening("com.android.systemui", 10 * 60 + 1),
        opening("com.whatsapp", 10 * 60 + 2),
        opening("com.sec.android.app.launcher", 10 * 60 + 3),
        opening("com.whatsapp", 10 * 60 + 4),
        opening("com.instagram.android", 10 * 60 + 5),
      )

    val perDay =
      countAppOpenings(
        opens = opens,
        startDate = day,
        endDate = day,
        zone = zone,
        ignoredPackages = SYSTEM_UI_PACKAGES,
      )
    val perPackage = countOpensByPackage(opens = opens, ignoredPackages = SYSTEM_UI_PACKAGES)

    assertEquals(perPackage.values.sum(), perDay[day])
    assertEquals(2, perPackage["com.whatsapp"])
  }

  @Test
  fun sameValueHasNoDirection() {
    val comparison =
      ProgressRepository.MetricComparison(
        metric = ProgressRepository.Metric.AppOpenings,
        baseline = 120.0,
        after = 120.0,
        baselineDays = 7,
        afterDays = 7,
      )

    assertEquals(0, comparison.percentChange)
    assertNull(comparison.improved)
  }
}
