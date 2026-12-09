package com.pausely.app.service

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * حساب الوقت على الموقع. الأخطاء هنا بتظهر على الجهاز الحقيقي بس: شاشة مطفية،
 * اختلاف بين آخر حدث والنبضة، أو المستخدم واقف على شاشة الحجب.
 */
class SessionClockTest {

  @Test
  fun countsTheGapBetweenTwoTicks() {
    assertEquals(
      5_000L,
      SessionClock.delta(now = 15_000, lastTick = 10_000, domain = "a.com", blockedDomain = null),
    )
  }

  @Test
  fun firstTickNeverCountsTime() {
    assertEquals(0L, SessionClock.delta(now = 9_999, lastTick = 0, domain = "a.com", blockedDomain = null))
  }

  @Test
  fun screenOffGapIsCappedInsteadOfInflatingTheSite() {
    // الأحداث بتقف والشاشة مطفية: الفارق ممكن يبقى ساعة، والسقف بيمنعه.
    assertEquals(
      SessionClock.MAX_GAP_MILLIS,
      SessionClock.delta(now = 3_600_000, lastTick = 1, domain = "a.com", blockedDomain = null),
    )
  }

  @Test
  fun timeOnTheBlockScreenIsNotCharged() {
    assertEquals(
      0L,
      SessionClock.delta(now = 20_000, lastTick = 10_000, domain = "a.com", blockedDomain = "a.com"),
    )
  }

  @Test
  fun otherSitesKeepCountingWhileOneIsBlocked() {
    assertEquals(
      10_000L,
      SessionClock.delta(now = 20_000, lastTick = 10_000, domain = "b.com", blockedDomain = "a.com"),
    )
  }

  @Test
  fun noSessionMeansNoTime() {
    assertEquals(0L, SessionClock.delta(now = 20_000, lastTick = 10_000, domain = null, blockedDomain = null))
  }

  @Test
  fun clockGoingBackwardsCountsNothing() {
    // المستخدم ظبّط ساعة الجهاز لورا: ما ينفعش نخصم وقت.
    assertEquals(
      0L,
      SessionClock.delta(now = 5_000, lastTick = 10_000, domain = "a.com", blockedDomain = null),
    )
  }
}
