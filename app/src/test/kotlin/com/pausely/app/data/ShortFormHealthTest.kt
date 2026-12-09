package com.pausely.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * عدّاد صحة كشف الفيديو القصير: إمتى المشاهدة من غير منع تبقى إشارة تستاهل
 * تُسجَّل، وإمتى تبقى مجرد مشاهدة عادية.
 */
class ShortFormHealthTest {

  private val minute = 60_000L

  @Test
  fun `a visit that just started is not a miss`() {
    assertFalse(
      DigitalEnvironmentRules.uncoveredWorthReporting(
        seenSince = 0L,
        now = 10 * minute,
        lastBlockAt = 0L,
      )
    )
  }

  @Test
  fun `almost three minutes without a block is still not a miss`() {
    assertFalse(
      DigitalEnvironmentRules.uncoveredWorthReporting(
        seenSince = 1 * minute,
        now = 3 * minute + 59_999L,
        lastBlockAt = 0L,
      )
    )
  }

  @Test
  fun `three untouched minutes count as a missed detection`() {
    assertTrue(
      DigitalEnvironmentRules.uncoveredWorthReporting(
        seenSince = 1 * minute,
        now = 4 * minute,
        lastBlockAt = 0L,
      )
    )
  }

  @Test
  fun `a block inside the same window clears the miss`() {
    assertFalse(
      DigitalEnvironmentRules.uncoveredWorthReporting(
        seenSince = 1 * minute,
        now = 4 * minute,
        lastBlockAt = 3 * minute,
      )
    )
  }

  @Test
  fun `counting restarts after a report instead of firing every tick`() {
    // العد بيتصفّر بعد التسجيل، فأول تِك بعدها مش هيسجّل تاني.
    assertFalse(
      DigitalEnvironmentRules.uncoveredWorthReporting(
        seenSince = 5 * minute,
        now = 6 * minute,
        lastBlockAt = 1 * minute,
      )
    )
  }
}
