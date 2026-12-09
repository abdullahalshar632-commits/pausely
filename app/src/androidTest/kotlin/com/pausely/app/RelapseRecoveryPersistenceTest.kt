package com.pausely.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pausely.app.data.RelapseReason
import com.pausely.app.data.RelapseRecoveryRepository
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * اختبارات تكرارية لمسارات الحفظ الحقيقية في DataStore:
 * دفتر الأسباب، خطوات خطة العودة، ملاحظة الأسبوع، وتواريخ الالتزام.
 *
 * كل اختبار يستخدم ملف preferences مؤقتًا خاصًا به، فلا يلمس بيانات المستخدم
 * ولا يعتمد على وجود انتكاسة سابقة على الجهاز.
 *
 * التشغيل:
 * `./gradlew connectedDebugAndroidTest \
 *   -Pandroid.testInstrumentationRunnerArguments.class=com.pausely.app.RelapseRecoveryPersistenceTest`
 */
@RunWith(AndroidJUnit4::class)
class RelapseRecoveryPersistenceTest {

  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private lateinit var scope: CoroutineScope
  private lateinit var storeFile: File
  private lateinit var store: DataStore<Preferences>

  @Before
  fun setUp() {
    scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    storeFile = File(context.cacheDir, "recovery-test-${System.nanoTime()}.preferences_pb")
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

  private fun repository() = RelapseRecoveryRepository(context, dataStoreOverride = store)

  @Test
  fun journalReasonsAndNoteSurviveANewRepositoryInstance() = runBlocking {
    val day = LocalDate.of(2026, 11, 22)
    repository().saveJournal(
      date = day,
      reasons = setOf(RelapseReason.Stress, RelapseReason.Boredom),
      note = "  ضغط الشغل\nوالسهر  ",
    )

    val entry = repository().journalFor(day)
    assertNotNull("السبب المحفوظ لم يُقرأ بعد إعادة فتح المخزن", entry)
    assertEquals(setOf(RelapseReason.Stress, RelapseReason.Boredom), entry!!.reasons)
    assertEquals("ضغط الشغل والسهر", entry.note)

    // مسح اختياري للسبب: الحفظ الفارغ لازم يشيل المفتاح بدل ما يخزّن سطرًا فارغًا.
    repository().saveJournal(day, emptySet(), "")
    assertNull(repository().journalFor(day))
  }

  @Test
  fun journalEntriesAreScopedByDate() = runBlocking {
    val first = LocalDate.of(2026, 11, 20)
    val second = LocalDate.of(2026, 11, 21)
    repository().saveJournal(first, setOf(RelapseReason.LateNight), "سهر")
    repository().saveJournal(second, setOf(RelapseReason.Notification), "إشعار")

    val reopened = repository()
    assertEquals(setOf(RelapseReason.LateNight), reopened.journalFor(first)!!.reasons)
    assertEquals(setOf(RelapseReason.Notification), reopened.journalFor(second)!!.reasons)
  }

  @Test
  fun protocolStepsPersistAndTheLastUncheckRemovesThePlanKey() = runBlocking {
    val day = LocalDate.of(2026, 11, 22)
    repository().toggleStep(day, "pause", done = true)
    repository().toggleStep(day, "name", done = true)
    assertEquals(setOf("pause", "name"), repository().completedStepsFor(day))

    repository().toggleStep(day, "pause", done = false)
    assertEquals(setOf("name"), repository().completedStepsFor(day))

    repository().toggleStep(day, "name", done = false)
    assertTrue(repository().completedStepsFor(day).isEmpty())
    val planKeyExists =
      store.data.first().asMap().keys.any { it.name == "plan_$day" }
    assertTrue("مفتاح الخطة لازم يتشال بعد آخر خطوة", !planKeyExists)
  }

  @Test
  fun weeklyReflectionNotePersistsAndBlankClearsIt() = runBlocking {
    val weekStart = LocalDate.of(2026, 11, 16)
    repository().saveWeeklyNote(weekStart, "  أقل تمرير، ونوم أفضل  ")
    assertEquals("أقل تمرير، ونوم أفضل", repository().weeklyNoteFor(weekStart))

    repository().saveWeeklyNote(weekStart, "   ")
    assertTrue(repository().weeklyNoteFor(weekStart).isBlank())
    val weekKeyExists =
      store.data.first().asMap().keys.any { it.name == "weekly_$weekStart" }
    assertTrue("مفتاح المراجعة لازم يتشال لما تكون فاضية", !weekKeyExists)
  }

  @Test
  fun committedDatesAccumulateWithoutDroppingEarlierDays() = runBlocking {
    val first = LocalDate.of(2026, 11, 18)
    val second = LocalDate.of(2026, 11, 19)
    val third = LocalDate.of(2026, 11, 20)

    repository().rememberCommittedDates(setOf(first, second))
    repository().rememberCommittedDates(setOf(second, third))

    assertEquals(setOf(first, second, third), repository().committedDates())

    // Repository جديد على نفس مخزن DataStore لازم يقرأ نفس الرصيد —
    // ده اللي بيمنع تصفير الإنجاز لما الشاشة تتعاد بناؤها.
    val reopened = RelapseRecoveryRepository(context, dataStoreOverride = store)
    assertEquals(setOf(first, second, third), reopened.committedDates())
  }
}
