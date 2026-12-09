package com.pausely.app.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * تحليل سلوكي مبني على أحداث الاستخدام الحقيقية (آخر ١٤ يوم):
 * أنماط كل تطبيق، المحفّز الزمني المتكرر، دورة العادة، ومؤشر خطر الرجوع.
 *
 * كل الحسابات محلية، وما بتُخزَّنش أي بيانات جديدة على السيرفر.
 */
class BehaviorInsightsRepository(context: Context) {

  private val appContext = context.applicationContext
  private val usageStats =
    appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
  private val apps = InstalledAppsRepository(appContext)
  private val settings = SettingsRepository(appContext)

  data class AppPattern(
    val packageName: String,
    val label: String,
    val totalMillis: Long,
    val opens: Int,
    val avgSessionMillis: Long,
    val peakHour: Int?,
    val lateNightMillis: Long,
    val activeDays: Int,
    val trendPercent: Int?,
  )

  data class Trigger(
    val kind: BehaviorRules.TriggerKind,
    val packageName: String,
    val appLabel: String,
    val window: BehaviorRules.Window,
    val avgMinutes: Int,
    val occurrences: Int,
    val dayCount: Int,
    val totalMillis: Long,
  )

  enum class RewardKind { WindDown, Novelty, Entertainment }

  data class HabitLoop(
    val trigger: Trigger,
    val opensPerDay: Int,
    val reward: RewardKind,
  )

  data class Insight(
    val patterns: List<AppPattern>,
    val trigger: Trigger?,
    val loop: HabitLoop?,
    val risk: BehaviorRules.Risk,
    val adaptiveWindow: BehaviorRules.Window?,
    val learnedDays: Int,
    val totalMillis: Long,
    val snoozeCount: Int,
  ) {
    val hasData: Boolean get() = totalMillis > 0
  }

  private data class Session(
    val packageName: String,
    val start: Long,
    val end: Long,
    val day: LocalDate,
    val startHour: Int,
  ) {
    val millis: Long get() = end - start
  }

  suspend fun load(days: Int = DAYS): Insight = withContext(Dispatchers.IO) {
    val watched = settings.watchedApps.first()
    val packages = watched.map { it.packageName }.toSet()
    if (packages.isEmpty()) return@withContext empty()

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val startDate = today.minusDays(days - 1L)
    val startMillis = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = System.currentTimeMillis()

    val scan = readSessions(packages, startMillis, end)
    val sessions = scan.sessions
    val labels = runCatching { apps.labelsFor(packages.toList()) }.getOrDefault(emptyMap())

    val dates = List(days) { startDate.plusDays(it.toLong()) }
    val daily = LongArray(days)
    val lateNightMillis =
      sessions.filter { it.startHour >= 22 || it.startHour < 6 }.sumOf { it.millis }

    sessions.forEach { session ->
      val index = dates.indexOf(session.day)
      if (index >= 0) daily[index] += session.millis
    }

    val totalMillis = sessions.sumOf { it.millis }
    val learnedDays = dates.indices.count { daily[it] > 0 }

    // خط الأساس = الأيام من ٤ إلى ١٤ (بنستبعد آخر ٣ أيام من الحساب).
    val baselineDays = daily.dropLast(3)
    val baseline =
      if (baselineDays.isEmpty()) 0L else baselineDays.sum() / baselineDays.size.coerceAtLeast(1)
    val recent = daily.takeLast(3).sum() / 3
    val snoozeCount =
      watched.sumOf { app -> runCatching { settings.snoozeCountToday(app.packageName) }.getOrDefault(0) }

    val risk =
      BehaviorRules.riskScore(
        recentDailyMillis = recent,
        baselineDailyMillis = baseline,
        lateNightRatio = if (totalMillis > 0) lateNightMillis.toFloat() / totalMillis else 0f,
        highStreakDays = BehaviorRules.highStreak(daily.dropLast(1).toList(), baseline),
        snoozeCount = snoozeCount,
      )

    val patterns =
      appPatterns(
        sessions = sessions,
        scan = scan,
        labels = labels,
        days = days,
        today = today,
        zone = zone,
      )

    val trigger = detectTrigger(sessions, patterns, labels)
    val loop = habitLoop(trigger = trigger, patterns = patterns)

    Insight(
      patterns = patterns.take(MAX_PATTERNS),
      trigger = trigger,
      loop = loop,
      risk = risk,
      adaptiveWindow = trigger?.window,
      learnedDays = learnedDays,
      totalMillis = totalMillis,
      snoozeCount = snoozeCount,
    )
  }

  /**
   * المحفّز = نمط زمني بيتكرر على نفس التطبيق.
   * الأولوية للمحفّز الليلي (الاستخدام بعد ١٠ بالليل)، وبعده أي ساعة متكررة.
   */
  private fun detectTrigger(
    sessions: List<Session>,
    patterns: List<AppPattern>,
    labels: Map<String, String>,
  ): Trigger? {
    val lateNight = patterns.mapNotNull { lateNightTrigger(it, sessions, labels) }
    if (lateNight.isNotEmpty()) return lateNight.maxByOrNull { it.totalMillis }

    // مفيش نمط ليلي واضح: ندور على ساعة بداية متكررة في أي وقت.
    return patterns
      .mapNotNull { recurringHourTrigger(it, sessions, labels) }
      .maxByOrNull { it.totalMillis }
  }

  /** محفّز ليلي لتطبيق واحد: ٣ جلسات على ٣ أيام بمعدل كفاية. */
  private fun lateNightTrigger(
    pattern: AppPattern,
    sessions: List<Session>,
    labels: Map<String, String>,
  ): Trigger? {
    val appSessions = sessions.filter { it.packageName == pattern.packageName }
    val late = appSessions.filter { it.startHour >= 22 || it.startHour < 6 }
    val lateDays = late.map { it.day }.distinct().size
    val lateAvg = if (late.isEmpty()) 0L else late.sumOf { it.millis } / late.size / 60_000L
    if (late.size < 3 || lateDays < 3) return null
    if (lateAvg < 20 && late.sumOf { it.millis } < 45 * 60_000L) return null
    val window = BehaviorRules.lateNightWindow(late.map { it.startHour }, lateAvg) ?: return null
    return Trigger(
      kind = BehaviorRules.TriggerKind.LateNight,
      packageName = pattern.packageName,
      appLabel = labels[pattern.packageName] ?: pattern.label,
      window = window,
      avgMinutes = lateAvg.toInt(),
      occurrences = late.size,
      dayCount = lateDays,
      totalMillis = late.sumOf { it.millis },
    )
  }

  /** محفّز ساعة بداية متكررة في أي وقت: ٣ جلسات على ٣ أيام بمتوسط ١٥ دقيقة على الأقل. */
  private fun recurringHourTrigger(
    pattern: AppPattern,
    sessions: List<Session>,
    labels: Map<String, String>,
  ): Trigger? {
    val appSessions = sessions.filter { it.packageName == pattern.packageName }
    val byHour = appSessions.groupBy { it.startHour }
    val recurring =
      byHour.entries
        .filter { it.value.size >= 3 && it.value.map { s -> s.day }.distinct().size >= 3 }
        .maxByOrNull { it.value.size }
        ?: return null
    val avgMinutes = recurring.value.sumOf { it.millis } / recurring.value.size / 60_000L
    if (avgMinutes < 15) return null
    val startHour = recurring.key
    val length = ((avgMinutes + 59) / 60).coerceIn(1, 4).toInt()
    return Trigger(
      kind = BehaviorRules.triggerKind(startHour),
      packageName = pattern.packageName,
      appLabel = labels[pattern.packageName] ?: pattern.label,
      window = BehaviorRules.Window(startHour, (startHour + length) % 24),
      avgMinutes = avgMinutes.toInt(),
      occurrences = recurring.value.size,
      dayCount = recurring.value.map { it.day }.distinct().size,
      totalMillis = recurring.value.sumOf { it.millis },
    )
  }

  /** نمط كل تطبيق: ساعات الاستخدام، متوسط الجلسة، والاتجاه مقارنة بالأيام السابقة. */
  private fun appPatterns(
    sessions: List<Session>,
    scan: Scan,
    labels: Map<String, String>,
    days: Int,
    today: LocalDate,
    zone: ZoneId,
  ): List<AppPattern> =
    sessions
      .groupBy { it.packageName }
      .map { (packageName, appSessions) ->
        val hourly = LongArray(24)
        appSessions.forEach { session ->
          BehaviorRules.addToHours(hourly, zone, session.start, session.end)
        }
        val recentApp = appSessions.filter { it.day > today.minusDays(3) }.sumOf { it.millis }
        val beforeApp =
          appSessions.filter { it.day <= today.minusDays(3) }.sumOf { it.millis } /
            (days - 3).coerceAtLeast(1)
        val total = appSessions.sumOf { it.millis }
        AppPattern(
          packageName = packageName,
          label = labels[packageName] ?: packageName,
          totalMillis = total,
          opens = scan.opens[packageName] ?: 0,
          avgSessionMillis = if (appSessions.isEmpty()) 0 else total / appSessions.size,
          peakHour = hourly.indices.maxByOrNull { hourly[it] }?.takeIf { hourly[it] > 0 },
          lateNightMillis =
            appSessions.filter { it.startHour >= 22 || it.startHour < 6 }.sumOf { it.millis },
          activeDays = appSessions.map { it.day }.distinct().size,
          trendPercent = percentChange(recentApp / 3, beforeApp),
        )
      }
      .sortedByDescending { it.totalMillis }

  /** حلقة العادة: المحفّز، عدد الفتحات اليومي، والمكافأة. */
  private fun habitLoop(trigger: Trigger?, patterns: List<AppPattern>): HabitLoop? =
    trigger?.let {
      HabitLoop(
        trigger = it,
        opensPerDay =
          ((patterns.firstOrNull { p -> p.packageName == it.packageName }?.opens ?: 0) /
              it.dayCount.coerceAtLeast(1))
            .coerceAtLeast(1),
        reward = rewardFor(it),
      )
    }

  private fun rewardFor(trigger: Trigger): RewardKind =
    when {
      trigger.kind == BehaviorRules.TriggerKind.LateNight -> RewardKind.WindDown
      trigger.avgMinutes <= 2 && trigger.occurrences >= 8 -> RewardKind.Novelty
      else -> RewardKind.Entertainment
    }

  private data class Scan(val sessions: List<Session>, val opens: Map<String, Int>)

  /**
   * الجلسات والفتحات من نفس قارئ الاستخدام: كل نشاط ظاهر بيتحسب (مش تطبيق واحد
   * في المقدمة)، عشان الصورة داخل الصورة وانقسام الشاشة ما يخسّروش وقت أو فتحات.
   */
  private fun readSessions(packages: Set<String>, start: Long, end: Long): Scan {
    val reader = UsageSessionReader(rangeStart = start, rangeEnd = end)
    val zone = ZoneId.systemDefault()

    try {
      val events = usageStats.queryEvents(start, end)
      val event = UsageEvents.Event()
      while (events.hasNextEvent()) {
        events.getNextEvent(event)
        val activityKey = event.className?.hashCode() ?: 0
        when (event.eventType) {
          UsageEvents.Event.ACTIVITY_RESUMED ->
            reader.onResumed(event.packageName, activityKey, event.timeStamp)
          UsageEvents.Event.ACTIVITY_STOPPED ->
            reader.onClosed(event.packageName, activityKey, event.timeStamp)
          UsageEvents.Event.SCREEN_NON_INTERACTIVE -> reader.onScreenOff(event.timeStamp)
        }
      }
      reader.finish()
    } catch (error: SecurityException) {
      Log.w(TAG, "تعذّرت قراءة أحداث السلوك: ${error.message}")
      return Scan(emptyList(), emptyMap())
    }

    val sessions =
      reader.sessions
        // الجلسات اللي اتقفلت بحدث حقيقي بس: أي جلسة اتقفلت عند نهاية النطاق
        // بتطلع بطول مش حقيقي لو الجهاز نام أو الأحداث اتقطعت.
        .filter { it.closedByEvent && it.packageName in packages && it.millis >= MIN_SESSION_MILLIS }
        .map { session ->
          val zoned = Instant.ofEpochMilli(session.start).atZone(zone)
          Session(
            packageName = session.packageName,
            start = session.start,
            end = session.end,
            day = zoned.toLocalDate(),
            startHour = zoned.hour,
          )
        }
    val opens =
      countOpensByPackage(
        opens = reader.opens.filter { it.packageName in packages && it.at in start until end },
        ignoredPackages = SYSTEM_UI_PACKAGES,
      )
    return Scan(sessions, opens)
  }

  private fun percentChange(recentDaily: Long, baselineDaily: Long): Int? {
    if (baselineDaily <= 0) return null
    return (((recentDaily - baselineDaily) * 100.0) / baselineDaily).roundToInt()
  }

  private fun empty() =
    Insight(
      patterns = emptyList(),
      trigger = null,
      loop = null,
      risk = BehaviorRules.Risk(0, BehaviorRules.RiskLevel.Low, null, 0, 0),
      adaptiveWindow = null,
      learnedDays = 0,
      totalMillis = 0,
      snoozeCount = 0,
    )

  private companion object {
    const val DAYS = 14
    const val MAX_PATTERNS = 5
    const val MIN_SESSION_MILLIS = 5_000L
    const val TAG = "ScrollFriction"
  }
}
