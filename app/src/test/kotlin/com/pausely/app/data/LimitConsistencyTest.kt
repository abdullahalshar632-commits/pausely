package com.pausely.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * يثبّت القاعدة المشتركة بين الميزات: «بلوغ الحد = تجاوز».
 * لو اتغيّرت في مكان واحد بس، الاختبار ده هيفشل ويوضّح التعارض.
 */
class LimitConsistencyTest {

  private val app = WatchedApp("com.tiktok", 30)
  private val limitMillis = 30 * 60_000L
  private val today = LocalDate.of(2026, 11, 24)

  @Test
  fun `one millisecond under the limit is still compliant everywhere`() {
    val usage = mapOf(app.packageName to limitMillis - 1)

    assertFalse(UsageLimitRules.isReached(usage.getValue(app.packageName), app.limitMinutes))
    assertTrue(DisciplineRules.isCommitted(usage, listOf(app), focusMinutes = 0))
    assertTrue(UsageLimitRules.overLimitPackages(usage, listOf(app)).isEmpty())
    assertFalse(RelapseRecoveryRules.day(today, usage, listOf(app)).isRelapse)
  }

  @Test
  fun `the exact limit is a violation everywhere`() {
    val usage = mapOf(app.packageName to limitMillis)

    assertTrue(UsageLimitRules.isReached(usage.getValue(app.packageName), app.limitMinutes))
    assertFalse(DisciplineRules.isCommitted(usage, listOf(app), focusMinutes = 0))
    assertEquals(listOf(app.packageName), UsageLimitRules.overLimitPackages(usage, listOf(app)))
    assertTrue(RelapseRecoveryRules.day(today, usage, listOf(app)).isRelapse)
  }

  @Test
  fun `a day over the limit is never a committed day even with focus`() {
    val usage = mapOf(app.packageName to limitMillis * 2)

    assertFalse(DisciplineRules.isCommitted(usage, listOf(app), focusMinutes = 45))
    assertFalse(RelapseRecoveryRules.day(today, usage, listOf(app)).committed)
  }

  @Test
  fun `relapse needs an actual over-limit app not just an uncommitted day`() {
    val watched = listOf(app, WatchedApp("com.instagram", 60))
    val usage =
      mapOf(
        app.packageName to limitMillis - 1,
        "com.instagram" to 10 * 60_000L,
      )

    val day = RelapseRecoveryRules.day(today, usage, watched)
    assertTrue(day.committed)
    assertTrue(day.overLimitPackages.isEmpty())
    assertFalse(day.isRelapse)
  }
}
