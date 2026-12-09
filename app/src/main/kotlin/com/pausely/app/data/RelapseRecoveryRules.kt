package com.pausely.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** أسباب الرجوع للعادة القديمة — الاختيار بيغذّي الخطة والمراجعة الأسبوعية. */
enum class RelapseReason(val id: String) {
  Boredom("boredom"),
  Stress("stress"),
  Notification("notification"),
  LateNight("late_night"),
  NoAlternative("no_alternative"),
  Emotional("emotional"),
  Automatic("automatic");

  companion object {
    fun fromId(id: String?): RelapseReason? = entries.firstOrNull { it.id == id }
  }
}

/** حصيلة يوم واحد بالنسبة للتطبيقات المراقَبة. */
data class RecoveryDay(
  val date: LocalDate,
  val committed: Boolean,
  val usageMillis: Map<String, Long>,
  val watched: List<WatchedApp>,
) {
  val overLimitPackages: List<String>
    get() =
      watched
        .filter { app -> (usageMillis[app.packageName] ?: 0L) >= app.limitMinutes * 60_000L }
        .map { it.packageName }

  /** خروج فعلي عن الخطة، مش مجرد يوم من غير استخدام. */
  val isRelapse: Boolean
    get() = watched.isNotEmpty() && !committed && overLimitPackages.isNotEmpty()
}

data class ReturnEvent(
  val relapseDate: LocalDate,
  val returnedDate: LocalDate,
  /** كام يوم استغرق الرجوع لأول يوم التزام بعد الخروج. */
  val days: Int,
)

data class ResilienceStats(
  val trackedDays: Int,
  val committedDays: Int,
  val relapseDates: List<LocalDate>,
  val returns: List<ReturnEvent>,
  val averageReturnDays: Double?,
  val lastReturnDays: Int?,
  /** لسه في خروج مفتوح من غير يوم التزام بعده. */
  val ongoingRelapseDays: Int,
)

data class WeeklyRecoverySummary(
  val weekStart: LocalDate,
  val committedDays: Int,
  val relapseDays: Int,
  val trackedDays: Int,
  val previousCommittedDays: Int,
  val watchedMinutes: Int,
  val topReason: RelapseReason?,
)

/**
 * قواعد التعافي كدوال نقية:
 * - الخروج = تطبيق مراقَب وصل لحدّه أو عدّاه (نفس قاعدة شاشة الاحتكاك).
 * - الرجوع = أول يوم التزام بعد الخروج.
 * - مفيش هنا أي تصفير: أفضل سلسلة وأيام الالتزام تُحسب من مجموعة تواريخ محفوظة.
 */
object RelapseRecoveryRules {

  /** نافذة التحليل: ٣٠ يومًا تشمل النهاردة. */
  const val WINDOW_DAYS = 30

  fun day(
    date: LocalDate,
    usageMillis: Map<String, Long>,
    watched: List<WatchedApp>,
    /** عندنا أحداث استخدام مسجّلة لهذا اليوم — من غيرها اليوم مش «ملتزم»، هو مجهول. */
    hasData: Boolean = true,
  ): RecoveryDay =
    RecoveryDay(
      date = date,
      committed = DisciplineRules.isCommitted(usageMillis, watched, focusMinutes = 0, hasData = hasData),
      usageMillis = usageMillis,
      watched = watched,
    )

  fun resilience(days: List<RecoveryDay>, today: LocalDate): ResilienceStats {
    val ordered = days.filter { !it.date.isAfter(today) }.sortedBy { it.date }
    val tracked = ordered.filter { it.watched.isNotEmpty() }
    val relapses = tracked.filter { it.isRelapse }
    val returns = ArrayList<ReturnEvent>()

    var index = 0
    while (index < ordered.size) {
      if (!ordered[index].isRelapse) {
        index++
        continue
      }
      val relapseDate = ordered[index].date
      var cursor = index + 1
      while (cursor < ordered.size && !ordered[cursor].committed) cursor++
      if (cursor < ordered.size) {
        returns +=
          ReturnEvent(
            relapseDate = relapseDate,
            returnedDate = ordered[cursor].date,
            days = cursor - index,
          )
      }
      index = cursor
    }

    var ongoing = 0
    var ongoingCursor = ordered.lastIndex
    while (
      ongoingCursor >= 0 &&
        !ordered[ongoingCursor].committed &&
        ordered[ongoingCursor].watched.isNotEmpty()
    ) {
      ongoing++
      ongoingCursor--
    }

    return ResilienceStats(
      trackedDays = tracked.size,
      committedDays = tracked.count { it.committed },
      relapseDates = relapses.map { it.date },
      returns = returns,
      averageReturnDays = returns.takeIf { it.isNotEmpty() }?.map { it.days }?.average(),
      lastReturnDays = returns.lastOrNull()?.days,
      ongoingRelapseDays = ongoing,
    )
  }

  fun weekly(
    days: List<RecoveryDay>,
    today: LocalDate,
    reasonsByDate: Map<LocalDate, Set<RelapseReason>> = emptyMap(),
  ): WeeklyRecoverySummary {
    val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val previousStart = weekStart.minusDays(7)
    val previousEnd = weekStart.minusDays(1)
    val current = days.filter { !it.date.isBefore(weekStart) && !it.date.isAfter(today) }
    val previous = days.filter { !it.date.isBefore(previousStart) && !it.date.isAfter(previousEnd) }
    val reasons =
      current
        .flatMap { day -> reasonsByDate[day.date].orEmpty() }
        .groupingBy { it }
        .eachCount()
    val topReason = reasons.maxByOrNull { it.value }?.key

    return WeeklyRecoverySummary(
      weekStart = weekStart,
      committedDays = current.count { it.watched.isNotEmpty() && it.committed },
      relapseDays = current.count { it.isRelapse },
      trackedDays = current.count { it.watched.isNotEmpty() },
      previousCommittedDays = previous.count { it.watched.isNotEmpty() && it.committed },
      watchedMinutes =
        (current.flatMap { it.usageMillis.values }.sum() / 60_000L).toInt(),
      topReason = topReason,
    )
  }

  /** أطول سلسلة في أي وقت — بتُحسب من تواريخ محفوظة، فمش بتتصفّر بيوم سيئ. */
  fun bestStreak(committedDates: Set<LocalDate>): Int {
    val ordered = committedDates.sorted()
    var best = 0
    var run = 0
    var previous: LocalDate? = null
    for (date in ordered) {
      run = if (previous != null && date == previous.plusDays(1)) run + 1 else 1
      best = maxOf(best, run)
      previous = date
    }
    return best
  }

  fun currentStreak(committedDates: Set<LocalDate>, today: LocalDate): Int {
    var cursor = today
    var count = 0
    while (cursor in committedDates) {
      count++
      cursor = cursor.minusDays(1)
    }
    return count
  }

  /**
   * خطة العودة بتتولّد تلقائيًا من السبب: خطوات صغيرة قابلة للتنفيذ،
   * ومفيش فيها لوم أو عقاب.
   */
  fun protocol(reason: RelapseReason?): List<String> {
    val specific =
      when (reason) {
        RelapseReason.Boredom -> "ready"
        RelapseReason.Stress -> "decompress"
        RelapseReason.Notification -> "mute"
        RelapseReason.LateNight -> "wind_down"
        RelapseReason.NoAlternative -> "reachable"
        RelapseReason.Emotional -> "write"
        RelapseReason.Automatic -> "signal"
        null -> "restart"
      }
    return listOf("pause", "name", specific, "alternative", "return")
  }

  /** دقايق استخدام التطبيق الأكثر استهلاكًا في يوم الخروج. */
  fun topUsageMinutes(day: RecoveryDay): Int =
    (day.overLimitPackages.maxOfOrNull { day.usageMillis[it] ?: 0L } ?: 0L).div(60_000L).toInt()

  fun topUsagePackage(day: RecoveryDay): String? =
    day.overLimitPackages.maxByOrNull { day.usageMillis[it] ?: 0L }
}
