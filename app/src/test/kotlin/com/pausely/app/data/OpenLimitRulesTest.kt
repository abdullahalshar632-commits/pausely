package com.pausely.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenLimitRulesTest {

  private val defaults = OpenLimitSettings(initialSeconds = 10, multiplier = 2.0, maxSeconds = 300)

  @Test
  fun `default delay doubles from ten seconds and stops at the ceiling`() {
    val delays = (1..6).map { OpenLimitRules.delaySeconds(defaults, it) }
    assertEquals(listOf(10, 20, 40, 80, 160, 300), delays)
  }

  @Test
  fun `multiplier 1_5 grows slower than doubling`() {
    val settings = defaults.copy(multiplier = 1.5)
    val delays = (1..4).map { OpenLimitRules.delaySeconds(settings, it) }
    assertEquals(listOf(10, 15, 23, 34), delays)
  }

  @Test
  fun `switching progressive off keeps the first wait only`() {
    val settings = defaults.copy(progressive = false)
    val delays = (1..4).map { OpenLimitRules.delaySeconds(settings, it) }
    assertEquals(listOf(10, 10, 10, 10), delays)
  }

  @Test
  fun `a first wait larger than the ceiling is clamped`() {
    val settings = defaults.copy(initialSeconds = 30, maxSeconds = 20)
    assertEquals(20, OpenLimitRules.delaySeconds(settings, 1))
    assertEquals(20, OpenLimitRules.delaySeconds(settings, 5))
  }

  @Test
  fun `zero or negative attempts wait nothing`() {
    assertEquals(0, OpenLimitRules.delaySeconds(defaults, 0))
    assertEquals(0, OpenLimitRules.delaySeconds(defaults, -3))
  }

  @Test
  fun `gate opens only after the limit is consumed`() {
    assertFalse(OpenLimitRules.shouldGate(0, 5))
    assertFalse(OpenLimitRules.shouldGate(4, 5))
    assertTrue(OpenLimitRules.shouldGate(5, 5))
    assertTrue(OpenLimitRules.shouldGate(9, 5))
    assertFalse(OpenLimitRules.shouldGate(3, 0))
  }

  @Test
  fun `limits survive a round trip and ignore broken lines`() {
    val encoded = OpenLimitRules.encodeLimits(mapOf("com.a" to 3, "com.b" to 150))
    assertEquals(mapOf("com.a" to 3, "com.b" to 99), OpenLimitRules.decodeLimits(encoded))
    val broken = "com.a=2\nno-separator\ncom.b=x\ncom.c=0"
    assertEquals(mapOf("com.a" to 2), OpenLimitRules.decodeLimits(broken))
    assertEquals(emptyMap<String, Int>(), OpenLimitRules.decodeLimits(null))
  }

  @Test
  fun `counters are per day so midnight resets them`() {
    val first = OpenLimitRules.bumpDaily(null, "com.a", "2026-11-29")
    assertEquals(1, first.second)
    val second = OpenLimitRules.bumpDaily(first.first, "com.a", "2026-11-29")
    assertEquals(2, second.second)
    assertEquals(2, OpenLimitRules.dailyCounts(second.first, "2026-11-29")["com.a"])
    // يوم جديد: العدّاد يبدأ من صفر بدون أي كتابة أو مهمة ليلية.
    assertEquals(emptyMap<String, Int>(), OpenLimitRules.dailyCounts(second.first, "2026-11-30"))
    assertEquals(1, OpenLimitRules.bumpDaily(second.first, "com.a", "2026-11-30").second)
  }

  @Test
  fun `dropping an app clears only its counter`() {
    val both = OpenLimitRules.bumpDaily(null, "com.a").first
    val withB = OpenLimitRules.bumpDaily(both, "com.b").first
    val cleared = OpenLimitRules.clearDaily(withB, "com.a")
    val counts = OpenLimitRules.dailyCounts(cleared)
    assertEquals(setOf("com.b"), counts.keys)
    assertEquals(1, counts["com.b"])
  }
}
