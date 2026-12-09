package com.pausely.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pausely.app.data.local.PauselyDatabase
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * تأكيد إن سجل الاحتكاك الجديد (Room) بيكتب ويقرا بنطاق التاريخ صح على جهاز
 * حقيقي — الـDAO مش بيتحقق منه وقت الـcompile، فالاختبار ده هو الفحص الفعلي.
 */
@RunWith(AndroidJUnit4::class)
class FrictionLogRoomTest {

  private lateinit var database: PauselyDatabase
  private lateinit var repository: FrictionLogRepository
  private val today: LocalDate = LocalDate.of(2026, 12, 5)

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    database =
      Room.inMemoryDatabaseBuilder(context, PauselyDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    repository = FrictionLogRepository(context, database)
  }

  @After
  fun tearDown() {
    database.close()
  }

  private fun event(
    packageName: String,
    outcome: FrictionOutcome,
    date: LocalDate = today,
    at: Long = 1_000L,
  ) = FrictionEvent(
    date = date,
    packageName = packageName,
    outcome = outcome,
    usedMinutes = 61,
    limitMinutes = 60,
    atMillis = at,
  )

  @Test
  fun eventsAreQueryableByDateRange() = runTest {
    repository.append(event("com.probe.a", FrictionOutcome.Shown, at = 1))
    repository.append(event("com.probe.a", FrictionOutcome.Locked, at = 2))
    repository.append(
      event("com.probe.b", FrictionOutcome.Shown, date = today.minusDays(1), at = 3)
    )

    val onlyToday = repository.events(today, today)
    assertEquals(2, onlyToday.size)
    assertTrue(onlyToday.all { it.packageName == "com.probe.a" })
    assertEquals(
      listOf(FrictionOutcome.Shown, FrictionOutcome.Locked),
      onlyToday.map { it.outcome },
    )

    val bothDays = repository.events(today.minusDays(1), today)
    assertEquals(3, bothDays.size)
  }

  @Test
  fun statsSeeTheDecisions() = runTest {
    repository.append(event("com.probe.c", FrictionOutcome.Shown, at = 1))
    repository.append(event("com.probe.c", FrictionOutcome.Locked, at = 2))
    repository.append(event("com.probe.c", FrictionOutcome.Shown, at = 3))

    val stats = repository.stats(today, today)
    val app = stats.apps.firstOrNull { it.packageName == "com.probe.c" }
    assertTrue(app != null)
    assertEquals(2, app?.shown)
    assertEquals(1, app?.locked)
  }

  @Test
  fun oldRowsArePrunedOnWrite() = runTest {
    val expired = today.minusDays(FrictionLogRepository.RETENTION_DAYS + 5)
    repository.append(event("com.probe.old", FrictionOutcome.Shown, date = expired, at = 1))
    repository.append(event("com.probe.fresh", FrictionOutcome.Shown, at = 2))

    val remaining = database.frictionEvents().between("1970-01-01", today.toString())
    assertTrue(remaining.none { it.packageName == "com.probe.old" })
    assertTrue(remaining.any { it.packageName == "com.probe.fresh" })
  }
}
