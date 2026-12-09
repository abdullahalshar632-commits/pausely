package com.pausely.app.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionRulesTest {

  private val zone = ZoneId.of("Africa/Cairo")

  private fun at(hour: Int, minute: Int = 0, dayOffset: Long = 0): Long =
    LocalDate.of(2026, 11, 20)
      .plusDays(dayOffset)
      .atTime(LocalTime.of(hour, minute))
      .atZone(zone)
      .toInstant()
      .toEpochMilli()

  @Test
  fun smartLock_needsThreeSnoozesAndEnabled() {
    assertFalse(ProtectionRules.shouldSmartLock(enabled = true, snoozesToday = 2))
    assertTrue(ProtectionRules.shouldSmartLock(enabled = true, snoozesToday = 3))
    assertTrue(ProtectionRules.shouldSmartLock(enabled = true, snoozesToday = 5))
    assertFalse(ProtectionRules.shouldSmartLock(enabled = false, snoozesToday = 9))
  }

  @Test
  fun sleepWindow_startsAtTenAndEndsNextMorning() {
    val end = ProtectionRules.sleepEnd(at(23, 30), zone)
    assertEquals(at(7, dayOffset = 1), end)
  }

  @Test
  fun sleepWindow_afterMidnightEndsSameMorning() {
    val end = ProtectionRules.sleepEnd(at(3, 15), zone)
    assertEquals(at(7), end)
  }

  @Test
  fun sleepWindow_outsideWindowIsNull() {
    assertNull(ProtectionRules.sleepEnd(at(12), zone))
    assertNull(ProtectionRules.sleepEnd(at(21, 59), zone))
    // ٧ الصبح بالظبط برّا النافذة.
    assertNull(ProtectionRules.sleepEnd(at(7), zone))
  }

  @Test
  fun guardSignature_rebuildsOnAppOrEndChange() {
    val current = ProtectionRules.GuardSignature("com.instagram.android", 1, 100L)
    assertFalse(ProtectionRules.needsNewGuard(current, current.copy()))
    // تطبيق تاني: لازم شاشة جديدة باسمه هو، مش اسم التطبيق القديم.
    assertTrue(ProtectionRules.needsNewGuard(current, current.copy(packageName = "com.facebook.katana")))
    // تمديد القفل: الوقت الفاضل لازم يتحدّث.
    assertTrue(ProtectionRules.needsNewGuard(current, current.copy(endsAt = 200L)))
    // تغيير السبب (نوم ↔ قفل ذكي).
    assertTrue(ProtectionRules.needsNewGuard(current, current.copy(titleRes = 2)))
    // لا قفل ظاهر حاليًا: ننشئ واحدًا.
    assertTrue(ProtectionRules.needsNewGuard(null, current))
  }

  @Test
  fun sleepWindow_boundaries() {
    assertEquals(at(7, dayOffset = 1), ProtectionRules.sleepEnd(at(22), zone))
    assertEquals(at(7), ProtectionRules.sleepEnd(at(6, 59), zone))
  }
}
