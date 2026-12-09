package com.pausely.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrictionOutcomesTest {

  private val day = LocalDate.of(2026, 12, 5)

  private fun event(
    packageName: String = "com.instagram.android",
    outcome: FrictionOutcome = FrictionOutcome.Shown,
    date: LocalDate = day,
    at: Long = 1_000L,
  ) = FrictionEvent(
    date = date,
    packageName = packageName,
    outcome = outcome,
    usedMinutes = 61,
    limitMinutes = 60,
    atMillis = at,
  )

  @Test
  fun `codec roundtrips every outcome`() {
    for (outcome in FrictionOutcome.entries) {
      val decoded = FrictionEventCodec.decode(FrictionEventCodec.encode(event(outcome = outcome)))
      assertEquals(event(outcome = outcome), decoded)
    }
  }

  @Test
  fun `codec skips broken lines but keeps the rest`() {
    val good = FrictionEventCodec.encode(event())
    val raw = "garbage\n\n$good\n2026-13-45|pkg|S|1|1|1\npkg|S|1|1|1|1|extra"
    val decoded = FrictionEventCodec.decodeAll(raw)
    assertEquals(1, decoded.size)
    assertEquals(event(), decoded.first())
  }

  @Test
  fun `unknown outcome code is rejected`() {
    assertNull(FrictionEventCodec.decode("2026-12-05|com.x|Z|1|1|1"))
  }

  @Test
  fun `compliance rate counts locks against shows`() {
    val events =
      listOf(
        event(outcome = FrictionOutcome.Shown, at = 1),
        event(outcome = FrictionOutcome.Locked, at = 2),
        event(outcome = FrictionOutcome.Shown, at = 3),
        event(outcome = FrictionOutcome.Continued, at = 4),
        event(outcome = FrictionOutcome.Shown, at = 5),
        event(outcome = FrictionOutcome.Locked, at = 6),
        event(outcome = FrictionOutcome.Shown, at = 7),
        event(outcome = FrictionOutcome.Alternative, at = 8),
      )
    val stats = ComplianceStats.of(events, day, day)
    assertEquals(4, stats.shown)
    assertEquals(2, stats.locked)
    assertEquals(1, stats.continued)
    assertEquals(1, stats.alternatives)
    assertEquals(50, stats.ratePercent)
    assertTrue(stats.hasData)
  }

  @Test
  fun `empty window has no rate`() {
    val stats = ComplianceStats.of(emptyList(), day, day)
    assertNull(stats.ratePercent)
    assertEquals(false, stats.hasData)
    assertNull(stats.bestDay)
  }

  @Test
  fun `events outside the window are ignored`() {
    val events =
      listOf(
        event(outcome = FrictionOutcome.Shown, date = day.minusDays(10)),
        event(outcome = FrictionOutcome.Locked, date = day.minusDays(10)),
        event(outcome = FrictionOutcome.Shown, date = day),
        event(outcome = FrictionOutcome.Locked, date = day),
      )
    val stats = ComplianceStats.of(events, day.minusDays(1), day)
    assertEquals(1, stats.shown)
    assertEquals(1, stats.locked)
    assertEquals(100, stats.ratePercent)
  }

  @Test
  fun `apps are ordered by how often the wall appeared`() {
    val events =
      listOf(
        event(packageName = "a", outcome = FrictionOutcome.Shown, at = 1),
        event(packageName = "b", outcome = FrictionOutcome.Shown, at = 2),
        event(packageName = "b", outcome = FrictionOutcome.Shown, at = 3),
        event(packageName = "b", outcome = FrictionOutcome.Locked, at = 4),
        event(packageName = "c", outcome = FrictionOutcome.Shown, at = 5),
        event(packageName = "d", outcome = FrictionOutcome.Shown, at = 6),
      )
    val stats = ComplianceStats.of(events, day, day)
    assertEquals("b", stats.topApp?.packageName)
    assertEquals(2, stats.topApp?.shown)
    assertEquals(50, stats.topApp?.ratePercent)
    assertEquals(ComplianceStats.MAX_APPS, stats.apps.size)
  }

  @Test
  fun `locks without a matching show cannot exceed one hundred percent`() {
    val events =
      listOf(
        event(outcome = FrictionOutcome.Shown, at = 1),
        event(outcome = FrictionOutcome.Locked, at = 2),
        event(outcome = FrictionOutcome.Locked, at = 3),
      )
    val stats = ComplianceStats.of(events, day, day)
    assertEquals(1, stats.shown)
    assertEquals(2, stats.locked)
    assertEquals(100, stats.ratePercent)
    assertEquals(100, AppCompliance("x", shown = 1, locked = 3).ratePercent)
  }

  @Test
  fun `best day is the highest lock rate`() {
    val yesterday = day.minusDays(1)
    val events =
      listOf(
        event(outcome = FrictionOutcome.Shown, date = yesterday, at = 1),
        event(outcome = FrictionOutcome.Continued, date = yesterday, at = 2),
        event(outcome = FrictionOutcome.Shown, date = day, at = 3),
        event(outcome = FrictionOutcome.Locked, date = day, at = 4),
      )
    val stats = ComplianceStats.of(events, yesterday, day)
    assertEquals(day, stats.bestDay)
    assertEquals(100, stats.bestDayPercent)
  }
}
