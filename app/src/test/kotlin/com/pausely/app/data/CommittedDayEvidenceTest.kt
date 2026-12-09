package com.pausely.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * حماية القاعدة اللي كانت بتفتح الإنجازات من غير ما المستخدم يعمل حاجة:
 * يوم مافيهوش أحداث استخدام مسجّلة = مجهول، مش «ملتزم».
 */
class CommittedDayEvidenceTest {

  private val watched = listOf(WatchedApp("com.instagram.android", 30))

  @Test
  fun `a day without usage data is not committed even under every limit`() {
    assertFalse(
      DisciplineRules.isCommitted(
        dayUsageMillis = emptyMap(),
        watched = watched,
        focusMinutes = 0,
        hasData = false,
      )
    )
    // نفس اليوم بالدليل (استخدام مسجّل تحت الحد) = ملتزم.
    assertTrue(
      DisciplineRules.isCommitted(
        dayUsageMillis = mapOf("com.instagram.android" to 1_000L),
        watched = watched,
        focusMinutes = 0,
        hasData = true,
      )
    )
  }

  @Test
  fun `a day without data does not extend the streak`() {
    val today = LocalDate.of(2026, 12, 5)
    val evidenced = setOf(today, today.minusDays(1), today.minusDays(3), today.minusDays(4))
    val committed: (LocalDate) -> Boolean = { day ->
      DisciplineRules.isCommitted(
        dayUsageMillis = mapOf("com.instagram.android" to 1_000L),
        watched = watched,
        focusMinutes = 0,
        hasData = day in evidenced,
      )
    }
    assertEquals(2, DisciplineRules.currentStreak(today, 30, committed))
    assertEquals(2, DisciplineRules.bestStreak(today, 30, committed))
  }

  @Test
  fun `a day without data is never a relapse nor a committed day in recovery`() {
    val date = LocalDate.of(2026, 12, 4)
    val unknown = RelapseRecoveryRules.day(date, emptyMap(), watched, hasData = false)
    val evidenced = RelapseRecoveryRules.day(date, mapOf("com.instagram.android" to 1_000L), watched)

    assertFalse(unknown.committed)
    assertFalse(unknown.isRelapse)
    assertTrue(evidenced.committed)

    val stats =
      RelapseRecoveryRules.resilience(listOf(unknown, evidenced), date.plusDays(1))
    assertEquals(1, stats.committedDays)
    assertEquals(0, stats.relapseDates.size)
  }

  @Test
  fun `without watched apps a focus session decides an evidenced day`() {
    assertFalse(DisciplineRules.isCommitted(emptyMap(), emptyList(), focusMinutes = 1, hasData = false))
    assertTrue(DisciplineRules.isCommitted(emptyMap(), emptyList(), focusMinutes = 1))
  }
}
