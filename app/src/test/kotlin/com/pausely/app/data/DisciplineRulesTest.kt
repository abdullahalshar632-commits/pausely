package com.pausely.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** يغطي حساب السلسلة (بما فيها ٣٠ يوم) وكسر التحدّيات. */
class DisciplineRulesTest {

  private val today = LocalDate.of(2026, 11, 20)
  private val watched = listOf(WatchedApp("com.instagram.android", 30))
  private val limitMillis = 30 * 60_000L

  @Test
  fun `thirty consecutive committed days reach the 30-day milestone`() {
    val committed: (LocalDate) -> Boolean = { true }
    assertEquals(30, DisciplineRules.currentStreak(today, 30, committed))
    assertEquals(30, DisciplineRules.bestStreak(today, 30, committed))

    val milestones = DisciplineRules.milestoneStates(30).toMap()
    assertEquals(true, milestones[3])
    assertEquals(true, milestones[7])
    assertEquals(true, milestones[14])
    assertEquals(true, milestones[30])
  }

  @Test
  fun `streak stops on the first broken day`() {
    // آخر ١٠ أيام ملتزمة (today-9 .. today)، واليوم اللي قبلهم مكسور.
    val committed: (LocalDate) -> Boolean = { day -> !day.isBefore(today.minusDays(9)) }
    assertEquals(10, DisciplineRules.currentStreak(today, 30, committed))
    assertEquals(10, DisciplineRules.bestStreak(today, 30, committed))
  }

  @Test
  fun `today over the limit gives zero current streak but keeps best`() {
    val committed: (LocalDate) -> Boolean = { day -> day != today }
    assertEquals(0, DisciplineRules.currentStreak(today, 30, committed))
    assertEquals(29, DisciplineRules.bestStreak(today, 30, committed))
  }

  @Test
  fun `committed day uses the app limit as an inclusive ceiling`() {
    val under = mapOf("com.instagram.android" to limitMillis - 1)
    val exact = mapOf("com.instagram.android" to limitMillis)
    val over = mapOf("com.instagram.android" to limitMillis + 1)

    assertTrue(DisciplineRules.isCommitted(under, watched, focusMinutes = 0))
    assertFalse(DisciplineRules.isCommitted(exact, watched, focusMinutes = 0))
    assertFalse(DisciplineRules.isCommitted(over, watched, focusMinutes = 0))
  }

  @Test
  fun `without watched apps a focus session decides the day`() {
    assertFalse(DisciplineRules.isCommitted(emptyMap(), emptyList(), focusMinutes = 0))
    assertTrue(DisciplineRules.isCommitted(emptyMap(), emptyList(), focusMinutes = 5))
  }

  @Test
  fun `challenge stops before the broken day`() {
    val start = today.minusDays(5)
    val broken = start.plusDays(3)
    val progress =
      DisciplineRules.challengeProgress(start, today, totalDays = 7) { day -> day != broken }

    assertEquals(3, progress.passedDays)
    assertFalse(progress.violatedToday)
    assertFalse(progress.completed)
  }

  @Test
  fun `challenge broken today counts yesterday and flags today`() {
    val start = today.minusDays(2)
    val progress =
      DisciplineRules.challengeProgress(start, today, totalDays = 7) { day -> day != today }

    assertEquals(2, progress.passedDays)
    assertTrue(progress.violatedToday)
    assertFalse(progress.completed)
  }

  @Test
  fun `a thirty day challenge completes after thirty clean days`() {
    val start = today.minusDays(29)
    val progress =
      DisciplineRules.challengeProgress(start, today, totalDays = 30) { true }

    assertEquals(30, progress.passedDays)
    assertFalse(progress.violatedToday)
    assertTrue(progress.completed)
  }

  @Test
  fun `challenge does not overrun its total after the window`() {
    val start = today.minusDays(40)
    val progress =
      DisciplineRules.challengeProgress(start, today, totalDays = 7) { true }

    assertEquals(7, progress.passedDays)
    assertTrue(progress.completed)
  }
}
