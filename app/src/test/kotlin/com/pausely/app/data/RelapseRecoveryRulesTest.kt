package com.pausely.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelapseRecoveryRulesTest {

  private val app = WatchedApp("com.instagram.android", 60)

  private fun day(date: LocalDate, minutes: Int): RecoveryDay =
    RelapseRecoveryRules.day(
      date = date,
      usageMillis = mapOf(app.packageName to minutes * 60_000L),
      watched = listOf(app),
    )

  @Test
  fun reachingTheLimitIsARelapse_notAUsageBasedGuess() {
    val under = day(LocalDate.of(2026, 11, 20), 59)
    val atLimit = day(LocalDate.of(2026, 11, 21), 60)
    val over = day(LocalDate.of(2026, 11, 22), 300)

    assertTrue(under.committed)
    assertFalse(under.isRelapse)
    assertFalse(atLimit.committed)
    assertTrue(atLimit.isRelapse)
    assertFalse(over.committed)
    assertTrue(over.isRelapse)
    assertEquals(300, RelapseRecoveryRules.topUsageMinutes(over))
    assertEquals(app.packageName, RelapseRecoveryRules.topUsagePackage(over))
  }

  @Test
  fun resilienceMeasuresDaysUntilTheNextCommittedDay() {
    val days =
      listOf(
        day(LocalDate.of(2026, 11, 1), 0),
        day(LocalDate.of(2026, 11, 2), 120),
        day(LocalDate.of(2026, 11, 3), 0),
        day(LocalDate.of(2026, 11, 4), 0),
        day(LocalDate.of(2026, 11, 5), 120),
      )
    val stats = RelapseRecoveryRules.resilience(days, LocalDate.of(2026, 11, 5))

    assertEquals(1, stats.returns.size)
    assertEquals(LocalDate.of(2026, 11, 2), stats.returns.single().relapseDate)
    assertEquals(LocalDate.of(2026, 11, 3), stats.returns.single().returnedDate)
    assertEquals(1, stats.returns.single().days)
    assertEquals(1.0, stats.averageReturnDays!!, 0.001)
    assertEquals(1, stats.lastReturnDays)
    assertEquals(3, stats.committedDays)
    assertEquals(5, stats.trackedDays)
    assertEquals(2, stats.relapseDates.size)
  }

  @Test
  fun anOpenRelapseIsReportedWithoutInventingARecovery() {
    val days =
      listOf(
        day(LocalDate.of(2026, 11, 1), 0),
        day(LocalDate.of(2026, 11, 2), 120),
        day(LocalDate.of(2026, 11, 3), 120),
      )
    val stats = RelapseRecoveryRules.resilience(days, LocalDate.of(2026, 11, 3))

    assertTrue(stats.returns.isEmpty())
    assertNull(stats.lastReturnDays)
    assertEquals(2, stats.ongoingRelapseDays)
  }

  @Test
  fun bestStreakAndCommittedDatesSurviveABadDay() {
    val committed =
      setOf(
        LocalDate.of(2026, 11, 1),
        LocalDate.of(2026, 11, 2),
        LocalDate.of(2026, 11, 3),
        LocalDate.of(2026, 11, 5),
      )

    assertEquals(3, RelapseRecoveryRules.bestStreak(committed))
    assertEquals(0, RelapseRecoveryRules.currentStreak(committed, LocalDate.of(2026, 11, 4)))
    assertEquals(1, RelapseRecoveryRules.currentStreak(committed, LocalDate.of(2026, 11, 5)))
  }

  @Test
  fun weeklyReflectionSeparatesCurrentAndPreviousWeek() {
    val today = LocalDate.of(2026, 11, 22) // الأحد
    val weekStart = LocalDate.of(2026, 11, 16)
    val previous = (9..15).map { day(LocalDate.of(2026, 11, it), 0) }
    val current =
      listOf(
        day(LocalDate.of(2026, 11, 16), 0),
        day(LocalDate.of(2026, 11, 17), 0),
        day(LocalDate.of(2026, 11, 18), 0),
        day(LocalDate.of(2026, 11, 19), 0),
        day(LocalDate.of(2026, 11, 20), 0),
        day(LocalDate.of(2026, 11, 21), 120),
        day(LocalDate.of(2026, 11, 22), 0),
      )
    val reasons =
      mapOf(
        LocalDate.of(2026, 11, 18) to setOf(RelapseReason.Boredom),
        LocalDate.of(2026, 11, 20) to setOf(RelapseReason.Stress),
        LocalDate.of(2026, 11, 21) to setOf(RelapseReason.Stress),
      )
    val weekly = RelapseRecoveryRules.weekly(previous + current, today, reasons)

    assertEquals(weekStart, weekly.weekStart)
    assertEquals(7, weekly.previousCommittedDays)
    assertEquals(6, weekly.committedDays)
    assertEquals(7, weekly.trackedDays)
    assertEquals(1, weekly.relapseDays)
    assertEquals(RelapseReason.Stress, weekly.topReason)
  }

  @Test
  fun protocolChangesWithTheReasonButAlwaysEndsWithReturn() {
    val stressed = RelapseRecoveryRules.protocol(RelapseReason.Stress)
    val generic = RelapseRecoveryRules.protocol(null)

    assertEquals(5, stressed.size)
    assertTrue("decompress" in stressed)
    assertEquals("return", stressed.last())
    assertTrue("restart" in generic)
    assertEquals("return", generic.last())
  }

  @Test
  fun unknownReasonIdsAreIgnored() {
    assertNull(RelapseReason.fromId("not-real"))
    assertEquals(RelapseReason.LateNight, RelapseReason.fromId("late_night"))
  }
}
