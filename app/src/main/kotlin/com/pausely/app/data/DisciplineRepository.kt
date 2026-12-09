package com.pausely.app.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import com.pausely.app.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** القواعد اللي بيتحسب بيها التحدّي يوم بيوم. */
enum class ChallengeRule {
  /** ممنوع فتح تطبيق معيّن خالص (تيك توك مثلًا). */
  NoApp,
  /** يوم التزام: مفيش تطبيق مراقَب عدّى حده. */
  Discipline,
  /** ممنوع أي استخدام للموبايل في نافذة ساعات محددة. */
  NoUsageWindow,
}

data class ChallengeSpec(
  val id: String,
  @StringRes val titleRes: Int,
  @StringRes val descRes: Int,
  val days: Int,
  val rule: ChallengeRule,
  val packages: Set<String> = emptySet(),
  val startHour: Int = -1,
  val endHour: Int = -1,
)

object Challenges {
  /** تيك توك العالمي والنسخة الإقليمية — أي واحد فيهم بيكسر التحدّي. */
  private val TIKTOK = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")

  val specs =
    listOf(
      ChallengeSpec(
        id = "tiktok7",
        titleRes = R.string.challenge_tiktok_title,
        descRes = R.string.challenge_tiktok_desc,
        days = 7,
        rule = ChallengeRule.NoApp,
        packages = TIKTOK,
      ),
      ChallengeSpec(
        id = "facebook7",
        titleRes = R.string.challenge_facebook_title,
        descRes = R.string.challenge_facebook_desc,
        days = 7,
        rule = ChallengeRule.NoApp,
        packages = setOf("com.facebook.katana", "com.facebook.lite"),
      ),
      ChallengeSpec(
        id = "youtube7",
        titleRes = R.string.challenge_youtube_title,
        descRes = R.string.challenge_youtube_desc,
        days = 7,
        rule = ChallengeRule.NoApp,
        packages = setOf("com.google.android.youtube"),
      ),
      ChallengeSpec(
        id = "instagram7",
        titleRes = R.string.challenge_instagram_title,
        descRes = R.string.challenge_instagram_desc,
        days = 7,
        rule = ChallengeRule.NoApp,
        packages = setOf("com.instagram.android"),
      ),
      ChallengeSpec(
        id = "discipline30",
        titleRes = R.string.challenge_discipline_title,
        descRes = R.string.challenge_discipline_desc,
        days = 30,
        rule = ChallengeRule.Discipline,
      ),
      ChallengeSpec(
        id = "first_hour",
        titleRes = R.string.challenge_first_hour_title,
        descRes = R.string.challenge_first_hour_desc,
        days = 30,
        rule = ChallengeRule.NoUsageWindow,
        startHour = 6,
        endHour = 7,
      ),
      ChallengeSpec(
        id = "before_sleep",
        titleRes = R.string.challenge_sleep_title,
        descRes = R.string.challenge_sleep_desc,
        days = 30,
        rule = ChallengeRule.NoUsageWindow,
        startHour = 23,
        endHour = 24,
      ),
    )
}

/**
 * تقرير الالتزام: سلسلة الأيام، الإنجازات، وحالة التحديات — كلها محسوبة من
 * أحداث الاستخدام الحقيقية (مرة واحدة لكل الفترة) مش من عدّادات مخزّنة.
 */
class DisciplineRepository(context: Context) {

  private val appContext = context.applicationContext

  /**
   * سياق بلغة الواجهة المختارة: الإنجازات نصها بيتولّد هنا وقت التحميل، ولو
   * استخدمنا سياق التطبيق (system) ثبتت الإنجليزي/العربي حسب لغة الجهاز بس.
   */
  private val ui: Context get() = AppLocale.localized(appContext)

  private val usageStats =
    appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
  private val settings = SettingsRepository(appContext)
  private val focus = FocusRepository(appContext)
  private val challengeStore = ChallengeRepository(appContext)
  private val ownPackage = appContext.packageName

  data class Milestone(val days: Int, val achieved: Boolean)

  data class Achievement(
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val unlocked: Boolean,
    val progress: String,
  )

  data class ChallengeState(
    val spec: ChallengeSpec,
    val started: Boolean,
    val startDate: LocalDate?,
    val passedDays: Int,
    val totalDays: Int,
    val completed: Boolean,
    val violatedToday: Boolean,
  )

  data class Report(
    val currentStreak: Int,
    val bestStreak: Int,
    val watchedCount: Int,
    /** كام يوم في النافذة عليه أحداث مسجّلة — أقل من ٣ يعني لسه بنجمع بيانات. */
    val dataDaysCount: Int,
    val milestones: List<Milestone>,
    val achievements: List<Achievement>,
    val challenges: List<ChallengeState>,
  )

  suspend fun load(): Report = withContext(Dispatchers.IO) {
    val watched = runCatching { settings.watchedApps.first() }.getOrDefault(emptyList())
    val focusHistory = runCatching { focus.history.first() }.getOrDefault(emptyList())
    val active = runCatching { challengeStore.active.first() }.getOrDefault(emptyMap())
    val today = LocalDate.now()
    val scan = scanUsage(today, watched)

    val completedFocus = focusHistory.filter { it.completed }
    val focusByDay =
      completedFocus.groupBy { it.date }.mapValues { entry -> entry.value.sumOf { it.minutes } }

    /** يوم عندنا فيه أحداث استخدام مسجّلة فعلًا — من غيره مفيش دليل نقول عليه «ملتزم». */
    fun hasEvidence(day: LocalDate): Boolean =
      day in scan.daysWithEvents || (focusByDay[day] ?: 0) > 0

    /**
     * اليوم اللي مفيش فيه أي حدث استخدام مسجّل (قبل ما الصلاحية تتفتح، أو الجهاز
     * كان مقفول) مش «ملتزم»؛ كان بيتحسب كده، فالسلسلة والإنجازات كانت بتتفتح
     * من غير ما المستخدم يعمل حاجة. النهاردة استثناء: لسه مفتوح وبيتحسب له.
     */
    fun committed(day: LocalDate): Boolean =
      DisciplineRules.isCommitted(
        dayUsageMillis = scan.usageByDay[day].orEmpty(),
        watched = watched,
        focusMinutes = focusByDay[day] ?: 0,
        hasData = hasEvidence(day) || day == today,
      )

    val current = DisciplineRules.currentStreak(today, WINDOW_DAYS) { day -> committed(day) }
    val best = DisciplineRules.bestStreak(today, WINDOW_DAYS) { day -> committed(day) }
    val milestones =
      DisciplineRules.milestoneStates(best).map { (days, achieved) -> Milestone(days, achieved) }

    val screen = screenStats(scan, today, ::hasEvidence)
    val focusTotalMinutes = completedFocus.sumOf { it.minutes }
    val achievements =
      achievementsFor(
        watched = watched,
        completedFocus = completedFocus,
        bestStreak = best,
        focusTotalMinutes = focusTotalMinutes,
        gapMillis = screen.gapMillis,
        avgScreenMillis = screen.avgScreenMillis,
      )

    // إشعار مرة واحدة لكل إنجاز بيتفتح فعلًا (مش عند كل فتح للشاشة).
    runCatching {
      AchievementNotifier(appContext).notifyNew(achievements.filter { it.unlocked }.map { it.titleRes })
    }

    Report(
      currentStreak = current,
      bestStreak = best,
      watchedCount = watched.size,
      dataDaysCount = scan.daysWithEvents.size,
      milestones = milestones,
      achievements = achievements,
      challenges = challengeStatesFor(active, today, scan, ::committed),
    )
  }

  /** إحصائيات الشاشة: أطول فجوة سوشيال، ومتوسط الأيام اللي فيها دليل فعلي. */
  private class ScreenStats(val gapMillis: Long, val avgScreenMillis: Long)

  private fun screenStats(
    scan: Scan,
    today: LocalDate,
    hasEvidence: (LocalDate) -> Boolean,
  ): ScreenStats {
    val gapMillis = longestSocialGap(scan.socialResumes, scan.coverageStart)
    val weekScreenMillis =
      (0..6).sumOf { offset -> scan.totalByDay[today.minusDays(offset.toLong())] ?: 0L }
    // المتوسط على الأيام اللي عندنا فيها بيانات فعلًا، مش على ٧ دايمًا.
    val weekDaysCovered =
      (0..6).count { offset -> hasEvidence(today.minusDays(offset.toLong())) }
    val avgScreenMillis = if (weekDaysCovered == 0) 0L else weekScreenMillis / weekDaysCovered
    return ScreenStats(gapMillis = gapMillis, avgScreenMillis = avgScreenMillis)
  }

  /** قائمة الإنجازات: كل واحدة بحالة الفتح والتقدّم المكتوب. */
  private fun achievementsFor(
    watched: List<WatchedApp>,
    completedFocus: List<FocusRepository.SessionRecord>,
    bestStreak: Int,
    focusTotalMinutes: Int,
    gapMillis: Long,
    avgScreenMillis: Long,
  ): List<Achievement> =
    listOf(
      Achievement(
        titleRes = R.string.ach_first_focus_title,
        descRes = R.string.ach_first_focus_desc,
        unlocked = completedFocus.isNotEmpty(),
        progress =
          ui.getString(
            R.string.ach_progress_sessions,
            completedFocus.size,
          ),
      ),
      Achievement(
        titleRes = R.string.ach_no_social_title,
        descRes = R.string.ach_no_social_desc,
        unlocked = watched.isNotEmpty() && gapMillis >= DAY_MILLIS,
        progress =
          ui.getString(
            R.string.ach_progress_gap,
            (gapMillis / HOUR_MILLIS).toInt(),
          ),
      ),
      Achievement(
        titleRes = R.string.ach_seven_title,
        descRes = R.string.ach_seven_desc,
        unlocked = bestStreak >= 7,
        progress = ui.getString(R.string.ach_progress_days, bestStreak.coerceAtMost(7), 7),
      ),
      Achievement(
        titleRes = R.string.ach_deep_work_title,
        descRes = R.string.ach_deep_work_desc,
        unlocked = focusTotalMinutes >= DEEP_WORK_MINUTES,
        progress =
          ui.getString(
            R.string.ach_progress_hours,
            (focusTotalMinutes / 60).coerceAtMost(DEEP_WORK_MINUTES / 60),
            DEEP_WORK_MINUTES / 60,
          ),
      ),
      Achievement(
        titleRes = R.string.ach_minimalist_title,
        descRes = R.string.ach_minimalist_desc,
        unlocked = avgScreenMillis in 1 until MINIMALIST_LIMIT_MILLIS,
        progress =
          ui.getString(
            R.string.ach_progress_avg,
            (avgScreenMillis / 60_000L).toInt(),
          ),
      ),
    )

  /** حالة كل تحدي: متبدأش، شغّال بتقدّمه، أو خلص. */
  private fun challengeStatesFor(
    active: Map<String, Long>,
    today: LocalDate,
    scan: Scan,
    committed: (LocalDate) -> Boolean,
  ): List<ChallengeState> =
    Challenges.specs.map { spec ->
      val startMillis = active[spec.id]
      if (startMillis == null) {
        ChallengeState(
          spec,
          started = false,
          startDate = null,
          passedDays = 0,
          totalDays = spec.days,
          completed = false,
          violatedToday = false,
        )
      } else {
        val startDate = Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val progress =
          DisciplineRules.challengeProgress(startDate, today, spec.days) { day ->
            when (spec.rule) {
              ChallengeRule.NoApp ->
                spec.packages.all { pkg -> (scan.usageByDay[day]?.get(pkg) ?: 0L) == 0L }
              ChallengeRule.Discipline -> committed(day)
              ChallengeRule.NoUsageWindow ->
                hoursAreClear(scan.hoursByDay[day], spec.startHour, spec.endHour)
            }
          }
        ChallengeState(
          spec = spec,
          started = true,
          startDate = startDate,
          passedDays = progress.passedDays,
          totalDays = spec.days,
          completed = progress.completed,
          violatedToday = progress.violatedToday,
        )
      }
    }

  private class Scan(
    val usageByDay: Map<LocalDate, Map<String, Long>>,
    val totalByDay: Map<LocalDate, Long>,
    val hoursByDay: Map<LocalDate, BooleanArray>,
    val socialResumes: List<Long>,
    /** الأيام اللي فيها أحداث استخدام مسجّلة — دليل إن البيانات كانت متاحة. */
    val daysWithEvents: Set<LocalDate>,
    /** أول لحظة عندنا فيها حدث؛ قبلها مفيش بيانات نعتمد عليها. */
    val coverageStart: Long,
  )

  /**
   * مسحة واحدة على أحداث آخر ٣٠ يوم: مدة كل تطبيق لكل يوم، إجمالي كل يوم،
   * الساعات اللي فيها استخدام، وأوقات فتح التطبيقات المراقَبة.
   *
   * بنمرّ على نفس قارئ الجلسات المستخدم في الرئيسية والتحليلات: الجلسة بتتقفل
   * بحدث حقيقي، واللي مالهاش حدث إغلاق طولها مجهول فمش بنحسبها. قبل كده كانت
   * بتتحسب من أول فتحة لآخر النطاق، فالمتوسط اليومي طلع ٢٤٣٩ دقيقة.
   */
  private fun scanUsage(today: LocalDate, watched: List<WatchedApp>): Scan {
    val zone = ZoneId.systemDefault()
    val windowStartDate = today.minusDays(WINDOW_DAYS - 1L)
    val windowStart = windowStartDate.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = System.currentTimeMillis()
    val totals = DayTotals(zone)
    val daysWithEvents = HashSet<LocalDate>()
    var firstEventAt = end
    val watchedPackages = watched.map { it.packageName }.toSet()
    val reader = UsageSessionReader(rangeStart = windowStart, rangeEnd = end)

    try {
      // نبدأ قبل النطاق بيوم عشان نعرف التطبيق اللي كان مفتوحًا لحظة بدايته.
      val events = usageStats.queryEvents(maxOf(0L, windowStart - LOOKBACK_MILLIS), end)
      val event = UsageEvents.Event()
      while (events.hasNextEvent()) {
        events.getNextEvent(event)
        // اسم النشاط بيفرّق أنشطة نفس التطبيق (صورة داخل صورة/انقسام شاشة).
        val activityKey = event.className?.hashCode() ?: 0
        when (event.eventType) {
          UsageEvents.Event.ACTIVITY_RESUMED ->
            reader.onResumed(event.packageName, activityKey, event.timeStamp)
          UsageEvents.Event.ACTIVITY_STOPPED ->
            reader.onClosed(event.packageName, activityKey, event.timeStamp)
          // الشاشة اتقفلت: كل اللي مفتوح بيتقفل عند اللحظة دي.
          UsageEvents.Event.SCREEN_NON_INTERACTIVE -> reader.onScreenOff(event.timeStamp)
        }
        if (event.timeStamp in windowStart until end) {
          daysWithEvents += localDayOf(event.timeStamp, zone)
          firstEventAt = minOf(firstEventAt, event.timeStamp)
        }
      }
      reader.finish()
    } catch (error: SecurityException) {
      // صلاحية الاستخدام مسحوبة — الشاشة هتعرض أصفار بدل ما تنهار.
      Log.w(TAG, "تعذّرت قراءة استخدام الانضباط", error)
      return Scan(emptyMap(), emptyMap(), emptyMap(), emptyList(), emptySet(), end)
    }

    reader.sessions.forEach { session ->
      // جلسة من غير حدث إغلاق = طولها مجهول (الجهاز ممكن يكون نام).
      if (!session.closedByEvent) return@forEach
      if (session.packageName == ownPackage) return@forEach
      if (session.packageName in SYSTEM_UI_PACKAGES) return@forEach
      totals.addSegment(session.packageName, session.start, session.end)
    }

    val socialResumes =
      reader.opens
        .filter { opening -> opening.packageName in watchedPackages }
        .map { opening -> opening.at }
        .filter { at -> at in windowStart until end }

    return Scan(
      usageByDay = totals.usageByDay,
      totalByDay = totals.totalByDay,
      hoursByDay = totals.hoursByDay,
      socialResumes = socialResumes,
      daysWithEvents = daysWithEvents,
      coverageStart = maxOf(windowStart, firstEventAt),
    )
  }

  /**
   * مجاميع الوقت لكل يوم/تطبيق + ساعات النشاط، مع تقسيم الجلسات على حدود اليوم.
   */
  private class DayTotals(private val zone: ZoneId) {
    val usageByDay = HashMap<LocalDate, HashMap<String, Long>>()
    val totalByDay = HashMap<LocalDate, Long>()
    val hoursByDay = HashMap<LocalDate, BooleanArray>()

    fun addSegment(packageName: String, from: Long, to: Long) {
      var cursor = from
      while (cursor < to) {
        val day = localDayOf(cursor, zone)
        val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val segmentEnd = minOf(to, dayEnd)
        if (segmentEnd > cursor) {
          val duration = segmentEnd - cursor
          val perPackage = usageByDay.getOrPut(day) { HashMap() }
          perPackage[packageName] = (perPackage[packageName] ?: 0L) + duration
          totalByDay[day] = (totalByDay[day] ?: 0L) + duration
          val hours = hoursByDay.getOrPut(day) { BooleanArray(24) }
          val firstHour = Instant.ofEpochMilli(cursor).atZone(zone).hour
          val lastHour = Instant.ofEpochMilli(segmentEnd - 1).atZone(zone).hour
          for (hour in firstHour..lastHour) hours[hour] = true
        }
        cursor = segmentEnd.coerceAtLeast(cursor + 1)
      }
    }
  }

  /**
   * أطول فترة من غير فتح أي تطبيق مراقَب.
   *
   * البداية من أول لحظة عندنا فيها بيانات مش من أول الشهر: النظام بيرجّع أحداث
   * حوالي أسبوعين بس، فالفراغ اللي قبل أول حدث كان بيتحسب «فاصل ٦١٦ ساعة»
   * ويفتح إنجاز الـ٢٤ ساعة من غير ما المستخدم يعمله.
   */
  private fun longestSocialGap(resumes: List<Long>, coverageStart: Long): Long {
    if (resumes.isEmpty()) return 0L
    val now = System.currentTimeMillis()
    val sorted = resumes.sorted()
    var maxGap = (sorted.first() - coverageStart).coerceAtLeast(0L)
    for (index in 1 until sorted.size) {
      maxGap = maxOf(maxGap, sorted[index] - sorted[index - 1])
    }
    return maxOf(maxGap, now - sorted.last())
  }

  private fun hoursAreClear(hours: BooleanArray?, startHour: Int, endHour: Int): Boolean {
    if (hours == null) return true
    val last = endHour.coerceIn(0, 24)
    return (startHour until last).none { hour -> hours[hour] }
  }

  private companion object {
    const val TAG = "DisciplineRepository"
    const val WINDOW_DAYS = 30
    const val DAY_MILLIS = 24 * 60 * 60 * 1000L
    const val HOUR_MILLIS = 60 * 60 * 1000L

    /** نرجع يومًا للخلف لالتقاط جلسة كانت مفتوحة عند بداية النطاق. */
    const val LOOKBACK_MILLIS = 24 * 60 * 60 * 1000L
    const val DEEP_WORK_MINUTES = 10 * 60
    const val MINIMALIST_LIMIT_MILLIS = 2 * HOUR_MILLIS
  }
}

/** يوم التقويم المحلي للحظة معيّنة. */
private fun localDayOf(millis: Long, zone: ZoneId): LocalDate =
  Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

