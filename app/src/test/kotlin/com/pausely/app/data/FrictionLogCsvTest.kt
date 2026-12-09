package com.pausely.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrictionLogCsvTest {

  private fun event(
    date: String = "2026-12-05",
    packageName: String = "com.android.chrome",
    outcome: FrictionOutcome = FrictionOutcome.Shown,
    used: Int = 7,
    limit: Int = 5,
    at: Long = 1_000L,
  ) =
    FrictionEvent(
      date = LocalDate.parse(date),
      packageName = packageName,
      outcome = outcome,
      usedMinutes = used,
      limitMinutes = limit,
      atMillis = at,
    )

  @Test
  fun `the file starts with the header row`() {
    val csv = FrictionLogCsv.build(emptyList())

    assertEquals(listOf(FrictionLogCsv.HEADER), csv.trim().lines())
  }

  @Test
  fun `each event becomes one row with its outcome name`() {
    val csv =
      FrictionLogCsv.build(
        listOf(
          event(outcome = FrictionOutcome.Locked, at = 2_000L),
          event(outcome = FrictionOutcome.Shown, at = 1_000L),
        )
      )

    assertEquals(
      listOf(
        "date,package,outcome,used_minutes,limit_minutes",
        "2026-12-05,com.android.chrome,Shown,7,5",
        "2026-12-05,com.android.chrome,Locked,7,5",
      ),
      csv.trim().lines(),
    )
  }

  @Test
  fun `a package with a comma is quoted`() {
    val csv = FrictionLogCsv.build(listOf(event(packageName = "a,b")))

    assertTrue(csv.lines().any { it.contains("\"a,b\"") })
  }
}
