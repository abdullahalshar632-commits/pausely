package com.pausely.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** يغطي قاعدة «بلوغ الحد = تجاوز» وحواف الحدود غير الصالحة. */
class UsageLimitRulesTest {

  private val limit = 30
  private val limitMillis = 30 * 60_000L

  @Test
  fun `reaching the limit counts as reached`() {
    assertFalse(UsageLimitRules.isReached(limitMillis - 1, limit))
    assertEquals(true, UsageLimitRules.isReached(limitMillis, limit))
    assertEquals(true, UsageLimitRules.isReached(limitMillis + 1, limit))
  }

  @Test
  fun `a missing or invalid limit is never reached`() {
    assertFalse(UsageLimitRules.isReached(0L, 0))
    assertFalse(UsageLimitRules.isReached(10 * 60_000L, 0))
    assertFalse(UsageLimitRules.isReached(10 * 60_000L, -5))
    assertEquals(0L, UsageLimitRules.limitMillis(-5))
  }

  @Test
  fun `progress is clamped to zero and one`() {
    assertEquals(0f, UsageLimitRules.progress(0L, limit))
    assertEquals(0.5f, UsageLimitRules.progress(15 * 60_000L, limit))
    assertEquals(1f, UsageLimitRules.progress(limitMillis, limit))
    assertEquals(1f, UsageLimitRules.progress(3 * limitMillis, limit))
    assertEquals(0f, UsageLimitRules.progress(10 * 60_000L, 0))
  }

  @Test
  fun `compliance ratio stays full until the limit then decays`() {
    assertEquals(1.0, UsageLimitRules.complianceRatio(10 * 60_000L, limit), 0.0001)
    assertEquals(1.0, UsageLimitRules.complianceRatio(limitMillis, limit), 0.0001)
    assertEquals(0.5, UsageLimitRules.complianceRatio(2 * limitMillis, limit), 0.0001)
    assertEquals(0.0, UsageLimitRules.complianceRatio(10 * 60_000L, 0), 0.0001)
  }

  @Test
  fun `remaining minutes round up and stop at zero`() {
    assertEquals(30, UsageLimitRules.remainingMinutes(0L, limit))
    assertEquals(1, UsageLimitRules.remainingMinutes(limitMillis - 1, limit))
    assertEquals(0, UsageLimitRules.remainingMinutes(limitMillis, limit))
    assertEquals(0, UsageLimitRules.remainingMinutes(limitMillis * 2, limit))
    assertEquals(0, UsageLimitRules.remainingMinutes(0L, 0))
  }

  @Test
  fun `used minutes truncate partial minutes`() {
    assertEquals(0, UsageLimitRules.usedMinutes(59_999L))
    assertEquals(1, UsageLimitRules.usedMinutes(60_000L))
    assertEquals(29, UsageLimitRules.usedMinutes(limitMillis - 1))
  }

  @Test
  fun `over-limit packages keep the watched order and include the exact limit`() {
    val watched =
      listOf(
        WatchedApp("a.exact", 30),
        WatchedApp("b.under", 30),
        WatchedApp("c.over", 30),
        WatchedApp("d.missing", 30),
      )
    val usage =
      mapOf(
        "a.exact" to limitMillis,
        "b.under" to limitMillis - 1,
        "c.over" to limitMillis * 3,
      )

    assertEquals(listOf("a.exact", "c.over"), UsageLimitRules.overLimitPackages(usage, watched))
  }
}
