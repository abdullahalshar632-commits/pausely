package com.pausely.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قرار بطاقة الحماية: الشاشة كانت بتقول «الحماية واقفة» والمراقبة شغالة، وده
 * اختبار للقاعدة اللي بتقرر — مش للواجهة.
 */
class ProtectionStatusTest {

  private val now = 10_000_000L

  private fun state(running: Boolean, lastCheck: Long = 0L, blocked: Boolean = false) =
    ProtectionStatusRules.state(
      running = running,
      lastCheck = lastCheck,
      restartBlocked = blocked,
      now = now,
    )

  @Test
  fun `a service in its first seconds is starting, not broken`() {
    assertEquals(ProtectionState.Starting, state(running = true))
  }

  @Test
  fun `a recent heartbeat is the only healthy state`() {
    assertEquals(ProtectionState.Healthy, state(true, now - 60_000L))
  }

  @Test
  fun `a heartbeat exactly at the stale window is still alive`() {
    assertEquals(ProtectionState.Healthy, state(true, now - ProtectionStatusRules.STALE_MILLIS))
    assertEquals(
      ProtectionState.Stale,
      state(true, now - (ProtectionStatusRules.STALE_MILLIS + 1)),
    )
  }

  @Test
  fun `a stopped service the system refused to restart says so`() {
    assertEquals(
      ProtectionState.RestartBlocked,
      state(running = false, lastCheck = now - 60_000L, blocked = true),
    )
    assertEquals(ProtectionState.Stopped, state(false, now - 60_000L))
  }

  @Test
  fun `a heartbeat from before a reboot is starting, not a dead loop`() {
    // عدّاد الاستيقاظ بيبدأ من صفر بعد كل تشغيل، فالنبضة القديمة تبقى أحدث من
    // الوقت الحالي — تُقرأ «لسه بدأت» مش «الحلقة ماتت».
    assertEquals(ProtectionState.Starting, state(true, now + 5_000L))
    assertFalse(ProtectionStatusRules.checkedThisBoot(now + 5_000L, now))
    assertTrue(ProtectionStatusRules.checkedThisBoot(now, now))
    assertFalse(ProtectionStatusRules.checkedThisBoot(0L, now))
  }

  @Test
  fun `the shown age clamps at zero instead of going negative`() {
    assertEquals(0, ProtectionStatusRules.ageMinutes(now + 60_000L, now))
    assertEquals(4, ProtectionStatusRules.ageMinutes(now - 4 * 60_000L, now))
    assertEquals(0, ProtectionStatusRules.ageMinutes(now - 59_000L, now))
  }

  @Test
  fun `the stale window is six missed heartbeats`() {
    assertEquals(6, ProtectionStatusRules.STALE_MINUTES)
    assertEquals(6 * 60_000L, ProtectionStatusRules.STALE_MILLIS)
  }
}
