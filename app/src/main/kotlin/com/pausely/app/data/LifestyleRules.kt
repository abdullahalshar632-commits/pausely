package com.pausely.app.data

import java.time.LocalDate

/** الستة أشياء الواقعية اللي بنتابعها بعيدًا عن الشاشة. */
enum class LifestyleTracker(
  val id: String,
  val defaultTarget: Int,
  val step: Int,
  val minTarget: Int,
  val maxTarget: Int,
) {
  Sleep("sleep", 450, 30, 240, 720),
  Morning("morning", 3, 1, 1, 3),
  Activity("activity", 30, 5, 5, 180),
  Reading("reading", 20, 5, 5, 180),
  Outdoor("outdoor", 20, 10, 10, 240),
  Social("social", 1, 1, 1, 10);

  companion object {
    fun fromId(id: String?): LifestyleTracker? = entries.firstOrNull { it.id == id }
  }
}

/** خطوات روتين الصباح الثلاثة. */
enum class MorningAction(val id: String) {
  MakeBed("bed"),
  Water("water"),
  Sunlight("sun");

  companion object {
    fun fromId(id: String?): MorningAction? = entries.firstOrNull { it.id == id }
  }
}

/** خطوات روتين ما قبل النوم — الجزء اللي كان ناقص في متتبّع النوم. */
enum class SleepRoutineAction(val id: String) {
  ScreenOff("screen_off"),
  WindDown("wind_down");

  companion object {
    fun fromId(id: String?): SleepRoutineAction? = entries.firstOrNull { it.id == id }
  }
}

/** أهداف وقت النوم والاستيقاظ؛ التسامح الافتراضي نصف ساعة. */
data class SleepTargets(
  val bedtimeMinutes: Int = 23 * 60,
  val wakeMinutes: Int = 7 * 60,
  val toleranceMinutes: Int = 30,
)

data class LifestyleDay(
  val date: LocalDate,
  val values: Map<LifestyleTracker, Int> = emptyMap(),
  val morningActions: Set<MorningAction> = emptySet(),
  val sleepBedtimeMinutes: Int? = null,
  val sleepWakeMinutes: Int? = null,
  val sleepActions: Set<SleepRoutineAction> = emptySet(),
) {
  /** مدة النوم المحسوبة من الوقتين، مع دعم البيانات القديمة بالدقايق فقط. */
  val sleepDurationMinutes: Int?
    get() {
      val bedtime = sleepBedtimeMinutes ?: return null
      val wake = sleepWakeMinutes ?: return null
      return LifestyleRules.sleepDuration(bedtime, wake)
    }

  fun value(tracker: LifestyleTracker): Int =
    when (tracker) {
      LifestyleTracker.Morning -> morningActions.size
      LifestyleTracker.Sleep -> sleepDurationMinutes ?: values[tracker] ?: 0
      else -> values[tracker] ?: 0
    }

  fun complete(tracker: LifestyleTracker, target: Int): Boolean = value(tracker) >= target

  /** فرق وقت النوم عن الهدف بالدقايق، ليه حساب دائري حوالين منتصف الليل. */
  fun bedtimeDeviation(targets: SleepTargets): Int? =
    sleepBedtimeMinutes?.let { LifestyleRules.circularMinutes(it, targets.bedtimeMinutes) }

  fun wakeDeviation(targets: SleepTargets): Int? =
    sleepWakeMinutes?.let { LifestyleRules.circularMinutes(it, targets.wakeMinutes) }
}

object LifestyleRules {

  const val WEEK_DAYS = 7

  fun defaultGoals(): Map<LifestyleTracker, Int> =
    LifestyleTracker.entries.associateWith { it.defaultTarget }

  fun normalizedGoal(tracker: LifestyleTracker, value: Int): Int =
    value.coerceIn(tracker.minTarget, tracker.maxTarget)

  fun emptyWeek(today: LocalDate): List<LifestyleDay> =
    (WEEK_DAYS - 1 downTo 0).map { offset -> LifestyleDay(today.minusDays(offset.toLong())) }

  /**
   * النوم المكتمل = مدة كافية + وقت نوم قريب من الهدف + وقت استيقاظ قريب من الهدف
   * + خطوات الروتين اللي قبل النوم. الساعات وحدها ما بقتش كافية.
   */
  fun sleepComplete(
    day: LifestyleDay,
    targetMinutes: Int,
    targets: SleepTargets = SleepTargets(),
  ): Boolean {
    val duration = day.sleepDurationMinutes ?: return false
    val bedtimeDeviation = day.bedtimeDeviation(targets) ?: return false
    val wakeDeviation = day.wakeDeviation(targets) ?: return false
    return duration >= targetMinutes &&
      bedtimeDeviation <= targets.toleranceMinutes &&
      wakeDeviation <= targets.toleranceMinutes &&
      day.sleepActions.containsAll(SleepRoutineAction.entries)
  }

  fun isComplete(
    day: LifestyleDay,
    tracker: LifestyleTracker,
    target: Int,
    sleepTargets: SleepTargets = SleepTargets(),
  ): Boolean =
    if (tracker == LifestyleTracker.Sleep) sleepComplete(day, target, sleepTargets)
    else day.value(tracker) >= target

  fun completedCount(
    day: LifestyleDay,
    goals: Map<LifestyleTracker, Int>,
    sleepTargets: SleepTargets = SleepTargets(),
  ): Int =
    LifestyleTracker.entries.count { tracker ->
      isComplete(day, tracker, goals[tracker] ?: tracker.defaultTarget, sleepTargets)
    }

  fun weekCompletions(
    days: List<LifestyleDay>,
    tracker: LifestyleTracker,
    target: Int,
    sleepTargets: SleepTargets = SleepTargets(),
  ): Int = days.count { isComplete(it, tracker, target, sleepTargets) }

  /** سلسلة متصلة من النهاردة للخلف، بحد أقصى أيام الأسبوع المعروضة. */
  fun currentStreak(
    days: List<LifestyleDay>,
    tracker: LifestyleTracker,
    target: Int,
    today: LocalDate,
    sleepTargets: SleepTargets = SleepTargets(),
  ): Int {
    val byDate = days.associateBy { it.date }
    return (0 until WEEK_DAYS)
      .map { offset -> byDate[today.minusDays(offset.toLong())] }
      .takeWhile { day ->
        day != null && isComplete(day, tracker, target, sleepTargets)
      }
      .size
  }

  fun weeklySummary(
    days: List<LifestyleDay>,
    goals: Map<LifestyleTracker, Int>,
    sleepTargets: SleepTargets = SleepTargets(),
  ): Map<LifestyleTracker, Int> =
    LifestyleTracker.entries.associateWith { tracker ->
      weekCompletions(days, tracker, goals[tracker] ?: tracker.defaultTarget, sleepTargets)
    }

  /** مدة نوم بين وقتين، مع عبور منتصف الليل. */
  fun sleepDuration(bedtimeMinutes: Int, wakeMinutes: Int): Int {
    val difference = (wakeMinutes - bedtimeMinutes + MINUTES_PER_DAY) % MINUTES_PER_DAY
    return if (difference == 0) 0 else difference
  }

  /** أقرب فرق بين وقتين على مدار اليوم، عشان ٢٣:٥٠ و٠٠:١٠ يبقوا قريبين. */
  fun circularMinutes(first: Int, second: Int): Int {
    val difference = kotlin.math.abs(first - second)
    return minOf(difference, MINUTES_PER_DAY - difference)
  }

  private const val MINUTES_PER_DAY = 24 * 60
}
