package com.pausely.app.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** نتيجة تتبّع تحدّي من يوم بدايته لحد النهارده. */
data class ChallengeProgress(
  val passedDays: Int,
  val violatedToday: Boolean,
  val completed: Boolean,
)

/**
 * قواعد الالتزام كدوال نقية (بلا أندرويد) عشان تتختبر مباشرة:
 * اليوم الملتزم، طول السلسلة، محطاتها، وتقدّم التحدي يوم بيوم.
 *
 * ملاحظة: بلوغ الحد = تجاوز، نفس قاعدة شاشة الاحتكاك.
 */
object DisciplineRules {

  val MILESTONES = listOf(3, 7, 14, 30)

  /**
   * [hasData] = عندنا أحداث استخدام مسجّلة لهذا اليوم فعلًا.
   *
   * من غير الدليل ده، أي يوم فاضي (قبل ما صلاحية الاستخدام تتفتح، أو الجهاز
   * كان مقفول) كان بيتحسب «ملتزم»، فالسلسلة والإنجازات كانت بتتفتح لوحدها.
   */
  fun isCommitted(
    dayUsageMillis: Map<String, Long>,
    watched: List<WatchedApp>,
    focusMinutes: Int,
    hasData: Boolean = true,
  ): Boolean {
    if (!hasData) return false
    if (watched.isEmpty()) return focusMinutes > 0
    return watched.all { app ->
      (dayUsageMillis[app.packageName] ?: 0L) < app.limitMinutes * 60_000L
    }
  }

  /** عدد الأيام المتتالية الملتزمة من [today] للخلف، بحد أقصى [maxDays]. */
  fun currentStreak(today: LocalDate, maxDays: Int, committed: (LocalDate) -> Boolean): Int {
    var count = 0
    var cursor = today
    while (count < maxDays && committed(cursor)) {
      count++
      cursor = cursor.minusDays(1)
    }
    return count
  }

  /** أطول سلسلة داخل نافذة [maxDays] يوم اللي بتنتهي النهارده. */
  fun bestStreak(today: LocalDate, maxDays: Int, committed: (LocalDate) -> Boolean): Int {
    var best = 0
    var run = 0
    for (offset in (maxDays - 1) downTo 0) {
      if (committed(today.minusDays(offset.toLong()))) {
        run++
        best = maxOf(best, run)
      } else {
        run = 0
      }
    }
    return best
  }

  fun milestoneStates(best: Int): List<Pair<Int, Boolean>> =
    MILESTONES.map { days -> days to (best >= days) }

  /**
   * تقدّم تحدّي: أيام ناجحة متتالية من [start] لحد [today].
   * - انكسار في يوم سابق = وقوف عند الأيام اللي قبله.
   * - انكسار النهارده = [violatedToday] والعدّاد بيفضل على اللي قبل النهارده.
   */
  fun challengeProgress(
    start: LocalDate,
    today: LocalDate,
    totalDays: Int,
    passed: (LocalDate) -> Boolean,
  ): ChallengeProgress {
    val span = ChronoUnit.DAYS.between(start, today)
    // البداية بعد النهارده: مفيش أيام تتحسب (وبدون انكسار، لأن التحدي ملوش بداية فعلًا).
    if (span < 0) return ChallengeProgress(0, violatedToday = false, completed = totalDays <= 0)
    val daysBeforeToday = (0 until span.toInt()).map { start.plusDays(it.toLong()) }
    val passedBeforeToday = daysBeforeToday.takeWhile(passed).size
    // النهارده بيتقيّم بس لو السلسلة وصلت له: انكسار قبل كده معناه إن التحدي
    // وقف، ومش من العدل نعتبر النهارده انكسارًا أو نجاحًا في الحالة دي.
    val reachedToday =
      passedBeforeToday == daysBeforeToday.size && passedBeforeToday < totalDays
    val todayPassed = reachedToday && passed(today)
    val capped = (passedBeforeToday + if (todayPassed) 1 else 0).coerceAtMost(totalDays)
    return ChallengeProgress(
      passedDays = capped,
      violatedToday = reachedToday && !todayPassed,
      completed = capped >= totalDays,
    )
  }
}
