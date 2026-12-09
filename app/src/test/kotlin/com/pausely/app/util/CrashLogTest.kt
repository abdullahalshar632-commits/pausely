package com.pausely.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {

  @Test
  fun `format keeps the time, the type and the message apart`() {
    val text = CrashLog.format(0L, IllegalStateException("boom"))

    assertTrue(text.lineSequence().first().startsWith("time="))
    assertTrue(text.lines().any { it == "type=java.lang.IllegalStateException" })
    assertTrue(text.lines().any { it == "message=boom" })
  }

  @Test
  fun `format keeps the message on one line`() {
    val text = CrashLog.format(1L, RuntimeException("first\nsecond"))

    assertEquals(1, text.lines().count { it.startsWith("message=") })
    assertTrue(text.lines().any { it == "message=first second" })
  }

  @Test
  fun `format writes the stack trace after the header`() {
    val text = CrashLog.format(2L, IllegalStateException("deep"))

    assertTrue(text.lines().any { it.trimStart().startsWith("at ") })
    assertTrue(text.lines().count { it.isBlank() } >= 1)
  }

  @Test
  fun `summarize answers none when there is nothing usable`() {
    assertEquals("none", CrashLog.summarize(null))
    assertEquals("none", CrashLog.summarize(""))
    assertEquals("none", CrashLog.summarize("type=java.lang.Error"))
  }

  @Test
  fun `summarize keeps only the moment and the type`() {
    val raw =
      "time=2026-12-05 10:00:00\ntype=java.lang.ArithmeticException\nmessage=x\n\nat a.b(C.kt:1)"

    assertEquals("2026-12-05 10:00:00 java.lang.ArithmeticException", CrashLog.summarize(raw))
  }
}
