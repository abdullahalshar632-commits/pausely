package com.pausely.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrgeReasonsTest {

  private val today = LocalDate.of(2026, 12, 6)

  @Test
  fun `stats count only the requested window`() {
    val entries =
      listOf(
        today.minusDays(1) to UrgeReason.Boredom,
        today to UrgeReason.Boredom,
        today to UrgeReason.Habit,
        today.minusDays(9) to UrgeReason.Escape,
      )

    val stats = UrgeReasonStats.of(entries, from = today.minusDays(6), to = today)

    assertEquals(3, stats.total)
    assertEquals(UrgeReason.Boredom, stats.top)
    assertEquals(2, stats.topCount)
  }

  @Test
  fun `ties favour the earliest reason in the enum order`() {
    val entries = listOf(today to UrgeReason.Other, today to UrgeReason.Habit)

    val stats = UrgeReasonStats.of(entries, from = today, to = today)

    assertEquals(UrgeReason.Habit, stats.top)
  }

  @Test
  fun `empty window has no top reason`() {
    assertNull(UrgeReasonStats.of(emptyList(), from = today, to = today).top)
  }

  @Test
  fun `log survives a round trip and skips broken lines`() {
    val entries = listOf(today to UrgeReason.Escape, today.minusDays(2) to UrgeReason.Habit)

    val decoded = UrgeReasonLog.decodeAll(UrgeReasonLog.encodeAll(entries) + "\n2026-13-01|nope\nwatch")

    assertEquals(entries, decoded)
  }
}
