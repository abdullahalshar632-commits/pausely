package com.pausely.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrictionEscalationTest {

  @Test
  fun `the first three visits keep the short wait`() {
    assertEquals(15, FrictionEscalation.waitSeconds(1))
    assertEquals(15, FrictionEscalation.waitSeconds(3))
    assertFalse(FrictionEscalation.isEscalated(3))
  }

  @Test
  fun `the fourth and fifth visits wait twice as long`() {
    assertEquals(30, FrictionEscalation.waitSeconds(4))
    assertEquals(30, FrictionEscalation.waitSeconds(5))
    assertTrue(FrictionEscalation.isEscalated(4))
  }

  @Test
  fun `from the sixth visit there is no extension left today`() {
    assertEquals(45, FrictionEscalation.waitSeconds(6))
    assertEquals(45, FrictionEscalation.waitSeconds(12))
    assertTrue(FrictionEscalation.allowsContinue(5))
    assertFalse(FrictionEscalation.allowsContinue(6))
  }

  @Test
  fun `a zero or negative visit index behaves like the first visit`() {
    assertEquals(15, FrictionEscalation.waitSeconds(0))
    assertEquals(15, FrictionEscalation.waitSeconds(-2))
    assertTrue(FrictionEscalation.allowsContinue(0))
  }
}
