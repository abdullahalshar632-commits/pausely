package com.pausely.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionPauseGateTest {

  private val minute = 60_000L

  @Test
  fun timeAccumulatesOnlyWhileTheAppIsForeground() {
    val gate = SessionPauseGate()

    gate.track("com.google.android.youtube", 0, applies = true)
    gate.track("com.google.android.youtube", 2 * minute, applies = true)
    gate.track("com.whatsapp", 5 * minute, applies = false)
    gate.track("com.google.android.youtube", 30 * minute, applies = true)

    // الوقت وهو بره التطبيق مش بيتحسب، والرجوع بعد ٢٥ دقيقة بيبدأ جلسة جديدة.
    assertEquals(0L, gate.usedMillis)

    gate.track("com.google.android.youtube", 32 * minute, applies = true)
    assertEquals(2 * minute, gate.usedMillis)
  }

  @Test
  fun quickReturnContinuesTheSameSitting() {
    val gate = SessionPauseGate()

    gate.track("com.instagram.android", 0, applies = true)
    gate.track("com.instagram.android", 4 * minute, applies = true)
    gate.track("com.whatsapp", 4 * minute, applies = false)
    gate.track("com.instagram.android", 5 * minute, applies = true)
    gate.track("com.instagram.android", 6 * minute, applies = true)

    assertEquals(5 * minute, gate.usedMillis)
  }

  @Test
  fun pauseStaysBoundToTheAppAndBlocksReentry() {
    val gate = SessionPauseGate()
    val app = "com.zhiliaoapp.musically"

    gate.track(app, 0, applies = true)
    gate.track(app, 8 * minute, applies = true)
    val endsAt = gate.pause(app, 8 * minute, minute)

    assertTrue(gate.isPaused(app, 8 * minute + 10_000))
    assertTrue(gate.isPaused(app, endsAt - 1))
    assertFalse(gate.isPaused(app, endsAt))
    assertFalse(gate.isPaused("com.whatsapp", 8 * minute + 10_000))

    // الخروج للرئيسية والرجوع في وسط الوقفة: لسه محجوب، والعدّاد من الصفر.
    gate.track("com.sec.android.app.launcher", 8 * minute + 20_000, applies = false)
    gate.track(app, 8 * minute + 30_000, applies = true)
    assertTrue(gate.isPaused(app, 8 * minute + 30_000))
    assertEquals(0L, gate.usedMillis)
  }

  @Test
  fun pausingAgainWhileActiveDoesNotExtendTheWindow() {
    val gate = SessionPauseGate()
    val app = "com.facebook.katana"

    gate.track(app, 0, applies = true)
    val first = gate.pause(app, 10 * minute, minute)
    val second = gate.pause(app, 10 * minute + 30_000, minute)

    assertEquals(first, second)
  }

  @Test
  fun resetCounterKeepsAccruingFromTheNewPoint() {
    val gate = SessionPauseGate()
    val app = "com.google.android.youtube"

    gate.track(app, 0, applies = true)
    gate.track(app, 9 * minute, applies = true)
    gate.resetCounter(9 * minute)
    gate.track(app, 10 * minute, applies = true)

    assertEquals(minute, gate.usedMillis)
  }

  @Test
  fun resetCounterDoesNotDropAnActivePause() {
    val gate = SessionPauseGate()
    val app = "com.google.android.youtube"

    gate.pause(app, 0, minute)
    gate.resetCounter(10_000)

    assertTrue(gate.isPaused(app, 10_000))
  }

  @Test
  fun resetClearsCounterAndPause() {
    val gate = SessionPauseGate()
    val app = "com.snapchat.android"

    gate.track(app, 0, applies = true)
    gate.pause(app, 5 * minute, minute)
    gate.reset()

    assertEquals(0L, gate.usedMillis)
    assertFalse(gate.isPaused(app, 5 * minute + 1_000))
  }
}
