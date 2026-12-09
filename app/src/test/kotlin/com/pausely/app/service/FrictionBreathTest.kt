package com.pausely.app.service

import org.junit.Assert.assertEquals
import org.junit.Test

class FrictionBreathTest {

  private fun phases(seconds: Int) = (0 until seconds).map(::frictionBreathAt)

  @Test
  fun `the cycle breathes in for four seconds, holds for two and breathes out for two`() {
    assertEquals(
      listOf(
        FrictionBreath.In,
        FrictionBreath.In,
        FrictionBreath.In,
        FrictionBreath.In,
        FrictionBreath.Hold,
        FrictionBreath.Hold,
        FrictionBreath.Out,
        FrictionBreath.Out,
      ),
      phases(8),
    )
  }

  @Test
  fun `the cycle repeats every eight seconds`() {
    assertEquals(phases(8), phases(16).drop(8))
    assertEquals(FrictionBreath.In, frictionBreathAt(8))
    assertEquals(FrictionBreath.Out, frictionBreathAt(15))
  }

  @Test
  fun `negative elapsed time counts as the first second`() {
    assertEquals(FrictionBreath.In, frictionBreathAt(-3))
  }
}
