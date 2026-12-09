package com.pausely.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class UsageSessionReaderTest {

  private val start = 1_000_000L
  private val minute = 60_000L
  private val end = start + 60 * minute

  @Test
  fun switchingToAnotherAppClosesThePreviousSession() {
    val reader = UsageSessionReader(start, end)

    reader.onResumed("com.example.one", 1, start)
    reader.onClosed("com.example.one", 1, start + 10 * minute)
    reader.onResumed("com.example.two", 1, start + 10 * minute)
    reader.finish()

    assertEquals(
      listOf(
        AppUsageSession("com.example.one", start, start + 10 * minute),
        AppUsageSession(
          "com.example.two",
          start + 10 * minute,
          end,
          closedByEvent = false,
        ),
      ),
      reader.sessions,
    )
  }

  /**
   * الجلسة اللي مالهاش حدث إغلاق ما تاخدش طول النطاق: لو الجهاز نام أو الأحداث
   * اتقطعت، التطبيق اللي كان مفتوح كان بيطلع بطول أيام.
   */
  @Test
  fun unclosedSessionIsCappedAtTwoHours() {
    val longEnd = start + 30 * 60 * minute
    val reader = UsageSessionReader(start, longEnd)

    reader.onResumed("com.example.one", 1, start)
    reader.finish()

    val session = reader.sessions.single()
    assertEquals(2 * 60 * minute, session.millis)
    assertFalse(session.closedByEvent)
  }

  @Test
  fun screenOffClosesTheOpenSession() {
    val reader = UsageSessionReader(start, end)

    reader.onResumed("com.example.one", 1, start)
    reader.onScreenOff(start + 7 * minute)
    reader.finish()

    assertEquals(7 * minute, reader.sessions.single().millis)
  }

  @Test
  fun stoppedAndResumedAgainProducesTwoSessions() {
    val reader = UsageSessionReader(start, end)

    reader.onResumed("com.example.one", 1, start)
    reader.onClosed("com.example.one", 1, start + 5 * minute)
    reader.onResumed("com.example.one", 1, start + 20 * minute)
    reader.finish()

    assertEquals(listOf(5 * minute, 40 * minute), reader.sessions.map { it.millis })
  }

  @Test
  fun sessionOpenAtMidnightIsClippedToTheRequestedRange() {
    val reader = UsageSessionReader(start, end)

    reader.onResumed("com.example.one", 1, start - 30 * minute)
    reader.onScreenOff(start + 2 * minute)
    reader.finish()

    assertEquals(start, reader.sessions.single().start)
    assertEquals(start + 2 * minute, reader.sessions.single().end)
    assertEquals(start - 30 * minute, reader.sessions.single().openedAt)
  }

  @Test
  fun eventsBeforeTheRangeDoNotCountAsAnEventInRange() {
    val reader = UsageSessionReader(start, end)

    reader.onResumed("com.example.one", 1, start - 10 * minute)
    reader.onScreenOff(start - 5 * minute)
    reader.finish()

    assertFalse(reader.sawEventInRange)
    assertEquals(emptyList<AppUsageSession>(), reader.sessions)
  }

  /** صورة داخل صورة: تطبيقان ظاهران في نفس اللحظة، والوقت بيتحسب للاتنين. */
  @Test
  fun pictureInPictureKeepsTheUnderlyingAppOpen() {
    val reader = UsageSessionReader(start, end)

    reader.onResumed("com.example.video", 1, start)
    reader.onResumed("com.example.chat", 1, start + 20 * minute)
    // فيديو لسه ظاهر في نافذة صغيرة لحد ما المستخدم قفل النافذة.
    reader.onClosed("com.example.video", 1, start + 45 * minute)
    reader.onClosed("com.example.chat", 1, start + 50 * minute)
    reader.finish()

    val byPackage = reader.sessions.associateBy { it.packageName }
    assertEquals(45 * minute, byPackage.getValue("com.example.video").millis)
    assertEquals(30 * minute, byPackage.getValue("com.example.chat").millis)
  }

  /** نشاط تاني لنفس التطبيق بيفضل مفتوح لما نشاط داخلي يتقفل. */
  @Test
  fun closingOneActivityDoesNotCloseThePackage() {
    val reader = UsageSessionReader(start, end)

    reader.onResumed("com.example.one", 1, start)
    reader.onResumed("com.example.one", 2, start + 5 * minute)
    reader.onClosed("com.example.one", 1, start + 6 * minute)
    reader.onScreenOff(start + 10 * minute)
    reader.finish()

    assertEquals(10 * minute, reader.sessions.single().millis)
  }

  /** فتحة لكل رجوع للتطبيق بعد ما اختفى، مش لكل نشاط داخلي. */
  @Test
  fun opensCountEachReturnButNotInternalActivitySwitches() {
    val reader = UsageSessionReader(start, end)

    reader.onResumed("com.example.one", 1, start)
    reader.onResumed("com.example.one", 2, start + 2 * minute)
    reader.onClosed("com.example.one", 1, start + 3 * minute)
    reader.onClosed("com.example.one", 2, start + 4 * minute)
    reader.onResumed("com.example.two", 1, start + 5 * minute)
    reader.onClosed("com.example.two", 1, start + 6 * minute)
    reader.onResumed("com.example.one", 1, start + 7 * minute)
    reader.finish()

    assertEquals(
      listOf("com.example.one", "com.example.two", "com.example.one"),
      reader.opens.map { it.packageName },
    )
    assertEquals(mapOf("com.example.one" to 2, "com.example.two" to 1), countOpensByPackage(reader.opens))
  }

  /**
   * تبديل الأنشطة الداخلية وإعادة تشغيل النشاط من غير تطبيق تاني في النص
   * ما بيتعدّوش فتحات زيادة (اللاونشر/تطبيق تاني هما اللي بيفصلوا بين فتحتين).
   */
  @Test
  fun internalActivitySwitchesAreNotExtraOpens() {
    val reader = UsageSessionReader(start, end)

    reader.onResumed("com.facebook.katana", 1, start)
    reader.onResumed("com.facebook.katana", 2, start + 1 * minute)
    reader.onClosed("com.facebook.katana", 1, start + 2 * minute)
    reader.onClosed("com.facebook.katana", 2, start + 3 * minute)
    reader.onResumed("com.facebook.katana", 1, start + 20 * minute)
    reader.finish()

    assertEquals(1, countOpensByPackage(reader.opens)["com.facebook.katana"])
  }

  @Test
  fun pauseOfTheLastActivityClosesThePackage() {
    val reader = UsageSessionReader(start, end)

    reader.onResumed("com.example.one", 1, start)
    reader.onClosed("com.example.one", 1, start + 3 * minute)
    reader.finish()

    assertEquals(3 * minute, reader.sessions.single().millis)
  }
}
