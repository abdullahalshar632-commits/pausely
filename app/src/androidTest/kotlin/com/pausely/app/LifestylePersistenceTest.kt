package com.pausely.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pausely.app.data.LifestyleRepository
import com.pausely.app.data.LifestyleTracker
import com.pausely.app.data.MorningAction
import com.pausely.app.data.SleepRoutineAction
import com.pausely.app.data.SleepTargets
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * اختبارات تكرارية لمسار حفظ نمط الحياة في DataStore.
 * كل اختبار بيملك ملف preferences مؤقتًا، فمفيش بيانات مستخدم بتتأثر.
 */
@RunWith(AndroidJUnit4::class)
class LifestylePersistenceTest {

  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private lateinit var scope: CoroutineScope
  private lateinit var storeFile: File
  private lateinit var store: DataStore<Preferences>

  @Before
  fun setUp() {
    scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    storeFile = File(context.cacheDir, "lifestyle-test-${System.nanoTime()}.preferences_pb")
    store =
      PreferenceDataStoreFactory.create(
        scope = scope,
        produceFile = { storeFile },
      )
  }

  @After
  fun tearDown() {
    scope.cancel()
    storeFile.delete()
  }

  private fun repository() = LifestyleRepository(context, dataStoreOverride = store)

  @Test
  fun realWorldValuesPersistPerTrackerAndPerDate() = runBlocking {
    val day = LocalDate.of(2026, 11, 22)
    val otherDay = day.minusDays(1)
    repository().add(LifestyleTracker.Activity, 15, day)
    repository().add(LifestyleTracker.Activity, 10, day)
    repository().add(LifestyleTracker.Sleep, 30, day)

    val reopened = repository()
    assertEquals(25, reopened.valueFor(day, LifestyleTracker.Activity))
    assertEquals(30, reopened.valueFor(day, LifestyleTracker.Sleep))
    assertEquals(0, reopened.valueFor(otherDay, LifestyleTracker.Activity))

    // القيمة السالبة ما تنزلش تحت الصفر، والقيمة الكبيرة بتتقصّ عند سقف اليوم.
    reopened.add(LifestyleTracker.Activity, -100, day)
    assertEquals(0, reopened.valueFor(day, LifestyleTracker.Activity))
  }

  @Test
  fun morningActionsPersistAndTheLastUncheckClearsTheDay() = runBlocking {
    val day = LocalDate.of(2026, 11, 22)
    repository().toggleMorning(MorningAction.MakeBed, done = true, date = day)
    repository().toggleMorning(MorningAction.Water, done = true, date = day)

    assertEquals(
      setOf(MorningAction.MakeBed, MorningAction.Water),
      repository().morningActionsFor(day),
    )

    repository().toggleMorning(MorningAction.MakeBed, done = false, date = day)
    assertEquals(setOf(MorningAction.Water), repository().morningActionsFor(day))
    repository().toggleMorning(MorningAction.Water, done = false, date = day)
    assertTrue(repository().morningActionsFor(day).isEmpty())
  }

  @Test
  fun lifestyleGoalsPersistAndClampToTrackerRanges() = runBlocking {
    repository().setGoal(LifestyleTracker.Activity, 45)
    repository().setGoal(LifestyleTracker.Morning, 99)
    repository().setGoal(LifestyleTracker.Sleep, 10_000)

    val reopened = repository()
    assertEquals(45, reopened.goalFor(LifestyleTracker.Activity))
    assertEquals(3, reopened.goalFor(LifestyleTracker.Morning))
    assertEquals(720, reopened.goalFor(LifestyleTracker.Sleep))
    assertEquals(1, reopened.goalFor(LifestyleTracker.Social))
  }

  @Test
  fun sleepScheduleRoutineAndTargetsPersistTogether() = runBlocking {
    val day = LocalDate.now()
    repository().setSleepTime(bedtime = true, minutes = 23 * 60 + 30, date = day)
    repository().setSleepTime(bedtime = false, minutes = 7 * 60, date = day)
    repository().toggleSleepAction(SleepRoutineAction.ScreenOff, done = true, date = day)
    repository().toggleSleepAction(SleepRoutineAction.WindDown, done = true, date = day)
    repository().setSleepTargets(bedtimeMinutes = 23 * 60, wakeMinutes = 7 * 60)

    val reopened = repository()
    assertEquals(23 * 60 + 30, reopened.sleepBedtimeFor(day))
    assertEquals(7 * 60, reopened.sleepWakeFor(day))
    assertEquals(
      setOf(SleepRoutineAction.ScreenOff, SleepRoutineAction.WindDown),
      reopened.sleepActionsFor(day),
    )
    assertEquals(SleepTargets(23 * 60, 7 * 60), reopened.sleepTargets())
    assertEquals(450, reopened.load().days.last { it.date == day }.value(LifestyleTracker.Sleep))
  }

  @Test
  fun loadBuildsSevenDaysAndReadsAStoredPastDay() = runBlocking {
    val today = LocalDate.now()
    val past = today.minusDays(2)
    repository().add(LifestyleTracker.Reading, 30, past)
    repository().toggleMorning(MorningAction.Sunlight, done = true, date = today)

    val snapshot = repository().load()
    assertEquals(7, snapshot.days.size)
    assertEquals(today, snapshot.today)
    assertEquals(30, snapshot.days.first { it.date == past }.value(LifestyleTracker.Reading))
    assertEquals(
      setOf(MorningAction.Sunlight),
      snapshot.days.first { it.date == today }.morningActions,
    )
    assertEquals(450, snapshot.goals.getValue(LifestyleTracker.Sleep))
    assertEquals(SleepTargets(23 * 60, 7 * 60), snapshot.sleepTargets)
  }
}
