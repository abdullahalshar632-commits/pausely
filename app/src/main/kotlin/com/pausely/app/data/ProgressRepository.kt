package com.pausely.app.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pausely.app.util.Permissions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val Context.progressStore: DataStore<Preferences> by
  preferencesDataStore(name = "progress")

/**
 * قياس التغيّر الحقيقي على ٣٠ و٦٠ و٩٠ يوم.
 *
 * الأرقام كلها من مصادر محلية:
 * - أحداث الاستخدام من أندرويد (وقت الشاشة، السوشيال، وفتحات التطبيقات).
 * - جلسات التركيز المكتملة من `FocusRepository`.
 * - دقايق القراءة من `LifestyleRepository`.
 *
 * بنحفظ لقطة يومية محليًا عشان المقارنات الطويلة تفضل متاحة بعد ما النظام
 * يحذف أحداث الاستخدام القديمة. المقارنة وصفيّة: بتوصف تغيّر السلوك، ومش
 * إثبات سببي لتحسن الانتباه أو الذاكرة.
 */
class ProgressRepository(
  context: Context,
  dataStoreOverride: DataStore<Preferences>? = null,
) {

  private val appContext = context.applicationContext
  private val usageStats =
    appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
  private val focus = FocusRepository(appContext)
  private val lifestyle = LifestyleRepository(appContext)
  private val dataStore = dataStoreOverride ?: appContext.progressStore

  private val startKey = stringPreferencesKey("tracking_start")
  private val daysKey = stringPreferencesKey("daily")

  enum class Metric(val higherIsBetter: Boolean) {
    ScreenTime(false),
    SocialMedia(false),
    FocusSessions(true),
    AppOpenings(false),
    ReadingTime(true),
  }

  data class DailyProgress(
    val date: LocalDate,
    /** null = اليوم مش مغطّى ببيانات استخدام. */
    val screenMillis: Long? = null,
    val socialMillis: Long? = null,
    val openings: Int? = null,
    val focusSessions: Int = 0,
    val readingMinutes: Int = 0,
  ) {
    fun value(metric: Metric): Double? =
      when (metric) {
        Metric.ScreenTime -> screenMillis?.div(60_000.0)
        Metric.SocialMedia -> socialMillis?.div(60_000.0)
        Metric.FocusSessions -> focusSessions.toDouble()
        Metric.AppOpenings -> openings?.toDouble()
        Metric.ReadingTime -> readingMinutes.toDouble()
      }

    val hasActivity: Boolean
      get() =
        (screenMillis ?: 0L) > 0L ||
          (socialMillis ?: 0L) > 0L ||
          (openings ?: 0) > 0 ||
          focusSessions > 0 ||
          readingMinutes > 0
  }

  data class MetricAverage(
    val metric: Metric,
    val value: Double?,
    val days: Int,
  )

  data class MetricComparison(
    val metric: Metric,
    val baseline: Double?,
    val after: Double?,
    val baselineDays: Int,
    val afterDays: Int,
  ) {
    val percentChange: Int?
      get() {
        val base = baseline ?: return null
        val end = after ?: return null
        if (base == 0.0) return if (end == 0.0) 0 else null
        return (((end - base) / base) * 100.0).toInt()
      }

    val improved: Boolean?
      get() {
        val base = baseline ?: return null
        val end = after ?: return null
        if (base == end) return null
        return if (metric.higherIsBetter) end > base else end < base
      }
  }

  data class Checkpoint(
    val days: Int,
    val targetDate: LocalDate,
    val available: Boolean,
    val daysRemaining: Int,
    val metrics: List<MetricComparison>,
  )

  data class Snapshot(
    val startDate: LocalDate,
    val today: LocalDate,
    val dataFrom: LocalDate?,
    val usageAccess: Boolean,
    val daysTracked: Int,
    val daily: List<DailyProgress>,
    val baseline: List<MetricAverage>,
    val checkpoints: List<Checkpoint>,
    val focusDays: Int,
    val readingDays: Int,
  )

  suspend fun load(): Snapshot = withContext(Dispatchers.IO) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val chartStart = today.minusDays(CHART_DAYS - 1L)
    val prefs = dataStore.data.first()
    val stored = decodeDays(prefs[daysKey])
    val persistedStart = prefs[startKey]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val usageAccess = Permissions.hasUsageAccess(appContext)

    val usage = if (usageAccess) scanUsage(chartStart, today, zone) else UsageScan(emptyMap(), null)

    val merged =
      mergeDays(
        stored = stored,
        usage = usage,
        focusByDay = focusCounts(chartStart, today),
        readingByDay = readingValues(chartStart, today),
        chartStart = chartStart,
        today = today,
      )

    val earliestActivity =
      merged.values.filter { it.hasActivity }.minOfOrNull { it.date } ?: today
    val start = persistedStart ?: earliestActivity
    val firstChartDate = maxOf(start, chartStart)
    val complete =
      completeDays(
        merged = merged,
        coveredFrom = usage.coveredFrom,
        from = firstChartDate,
        to = today,
      )
    persistDays(persistedStart = persistedStart, start = start, today = today, complete = complete)

    val daily = complete.values.toList()
    val baseline = baselineOf(daily = daily, start = start)
    val checkpoints =
      checkpointsOf(
        daily = daily,
        baseline = baseline.associateBy { it.metric },
        start = start,
        today = today,
      )

    Snapshot(
      startDate = start,
      today = today,
      dataFrom = daily.firstOrNull { it.hasActivity }?.date,
      usageAccess = usageAccess,
      daysTracked = (ChronoUnit.DAYS.between(start, today) + 1).toInt().coerceAtLeast(1),
      daily = daily,
      baseline = baseline,
      checkpoints = checkpoints,
      focusDays = daily.count { it.focusSessions > 0 },
      readingDays = daily.count { it.readingMinutes > 0 },
    )
  }

  /** يدمج المسح اليومي مع المدفوع المحفوظ (المدفوع بيغطي اللي قبل التغطية). */
  private fun mergeDays(
    stored: Map<LocalDate, DailyProgress>,
    usage: UsageScan,
    focusByDay: Map<LocalDate, Int>,
    readingByDay: Map<LocalDate, Int>,
    chartStart: LocalDate,
    today: LocalDate,
  ): Map<LocalDate, DailyProgress> {
    val merged = HashMap<LocalDate, DailyProgress>()
    for (date in datesIn(chartStart, today)) {
      val covered = usage.coveredFrom?.let { !date.isBefore(it) } == true
      val day =
        mergedDay(
          date = date,
          covered = covered,
          scanned = usage.days[date],
          old = stored[date],
          focusCount = focusByDay[date] ?: 0,
          reading = readingByDay[date] ?: 0,
        )
      if (day != null) merged[date] = day
    }
    return merged
  }

  /** يوم واحد بعد الدمج، أو null لو اليوم مش فيه أي أثر للنشاط. */
  private fun mergedDay(
    date: LocalDate,
    covered: Boolean,
    scanned: UsageDay?,
    old: DailyProgress?,
    focusCount: Int,
    reading: Int,
  ): DailyProgress? {
    val screen = if (covered) scanned?.screenMillis ?: 0L else old?.screenMillis
    val social = if (covered) scanned?.socialMillis ?: 0L else old?.socialMillis
    val openings = if (covered) scanned?.openings ?: 0 else old?.openings
    val hasActivity = screen != null || social != null || openings != null
    if (!hasActivity && focusCount == 0 && reading == 0) return null
    return DailyProgress(
      date = date,
      screenMillis = screen,
      socialMillis = social,
      openings = openings,
      focusSessions = focusCount,
      readingMinutes = reading,
    )
  }

  /**
   * نكمل الأيام من البداية لليوم الحالي، والأصفار دي أصفار حقيقية لأن اليوم إما
   * داخل تغطية أحداث الاستخدام أو بعده.
   */
  private fun completeDays(
    merged: Map<LocalDate, DailyProgress>,
    coveredFrom: LocalDate?,
    from: LocalDate,
    to: LocalDate,
  ): LinkedHashMap<LocalDate, DailyProgress> {
    val complete = LinkedHashMap<LocalDate, DailyProgress>()
    for (date in datesIn(from, to)) {
      val day = merged[date]
      val covered = coveredFrom?.let { !date.isBefore(it) } == true
      complete[date] =
        DailyProgress(
          date = date,
          screenMillis = day?.screenMillis ?: if (covered) 0L else null,
          socialMillis = day?.socialMillis ?: if (covered) 0L else null,
          openings = day?.openings ?: if (covered) 0 else null,
          focusSessions = day?.focusSessions ?: 0,
          readingMinutes = day?.readingMinutes ?: 0,
        )
    }
    return complete
  }

  /** يحفظ أول يوم تتبع ويقص الأيام الأقدم من مدة الاحتفاظ. */
  private suspend fun persistDays(
    persistedStart: LocalDate?,
    start: LocalDate,
    today: LocalDate,
    complete: Map<LocalDate, DailyProgress>,
  ) {
    if (persistedStart == null) {
      dataStore.edit { preferences -> preferences[startKey] = start.toString() }
    }
    val keepFrom = today.minusDays(RETENTION_DAYS - 1L)
    val toStore = complete.values.filter { !it.date.isBefore(keepFrom) }
    if (toStore.isNotEmpty()) {
      dataStore.edit { preferences -> preferences[daysKey] = encodeDays(toStore) }
    }
  }

  /** متوسط أول ٧ أيام لكل مقياس — ده خط الأساس. */
  private fun baselineOf(daily: List<DailyProgress>, start: LocalDate): List<MetricAverage> {
    val baselineWindow = start..start.plusDays(6)
    return Metric.entries.map { metric ->
      val values = daily.filter { it.date in baselineWindow }.mapNotNull { it.value(metric) }
      MetricAverage(
        metric = metric,
        value = if (values.isEmpty()) null else values.average(),
        days = values.size,
      )
    }
  }

  /** محطات ٣٠/٦٠/٩٠ يوم: مقارنة أسبوع كامل بعد المحطة بخط الأساس. */
  private fun checkpointsOf(
    daily: List<DailyProgress>,
    baseline: Map<Metric, MetricAverage>,
    start: LocalDate,
    today: LocalDate,
  ): List<Checkpoint> =
    CHECKPOINTS.map { days ->
      val target = start.plusDays(days.toLong())
      val afterWindow = target.minusDays(6)..target
      val metrics =
        Metric.entries.map { metric ->
          val base = baseline[metric]
          val values = daily.filter { it.date in afterWindow }.mapNotNull { it.value(metric) }
          MetricComparison(
            metric = metric,
            baseline = base?.value,
            after = if (values.isEmpty()) null else values.average(),
            baselineDays = base?.days ?: 0,
            afterDays = values.size,
          )
        }
      val remaining = ChronoUnit.DAYS.between(today, target).toInt().coerceAtLeast(0)
      Checkpoint(
        days = days,
        targetDate = target,
        available = remaining == 0,
        daysRemaining = remaining,
        metrics = metrics,
      )
    }

  private data class UsageDay(
    var screenMillis: Long = 0L,
    var socialMillis: Long = 0L,
    var openings: Int = 0,
  )

  private data class UsageScan(
    val days: Map<LocalDate, UsageDay>,
    val coveredFrom: LocalDate?,
  )

  private fun scanUsage(startDate: LocalDate, today: LocalDate, zone: ZoneId): UsageScan {
    val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = System.currentTimeMillis()
    if (end <= start) return UsageScan(emptyMap(), null)
    val reader = UsageSessionReader(rangeStart = start, rangeEnd = end)
    val firstEvent =
      try {
        readUsageEvents(reader = reader, start = start, end = end)
      } catch (error: SecurityException) {
        // صلاحية الاستخدام مسحوبة: التقدّم يبان فاضي، فلازم ييسيب أثر في اللوج.
        Log.w(TAG, "تعذّرت قراءة أحداث الاستخدام للتقدّم", error)
        return UsageScan(emptyMap(), null)
      }

    val days = HashMap<LocalDate, UsageDay>()
    accumulateSessions(sessions = reader.sessions, zone = zone, days = days)

    countAppOpenings(
        opens = reader.opens,
        startDate = startDate,
        endDate = today,
        zone = zone,
        ignoredPackages = IGNORED_PACKAGES + appContext.packageName,
      )
      .forEach { (day, count) ->
        days.getOrPut(day) { UsageDay() }.openings += count
      }

    val coveredFrom =
      firstEvent?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    return UsageScan(days, coveredFrom)
  }

  /** يمرّر أحداث الاستخدام للقارئ، ويرجّع وقت أول حدث داخل المدى (أو null). */
  private fun readUsageEvents(reader: UsageSessionReader, start: Long, end: Long): Long? {
    val queryStart = maxOf(0L, start - LOOKBACK_MILLIS)
    val events = usageStats.queryEvents(queryStart, end)
    val event = UsageEvents.Event()
    var firstEvent: Long? = null
    while (events.hasNextEvent()) {
      events.getNextEvent(event)
      val at = event.timeStamp
      if (at in start until end) {
        val previousFirst = firstEvent
        firstEvent = if (previousFirst == null) at else minOf(previousFirst, at)
      }
      // اسم النشاط بيفرّق أنشطة نفس التطبيق (صورة داخل صورة/انقسام شاشة).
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
    return firstEvent
  }

  /**
   * يحوّل الجلسات المقفولة لأيام، ويقسّم الجلسة اللي تعدّي نص الليل على اليومين.
   * جلسات مقفولة بحدث حقيقي بس — الباقي طوله غير معروف وممكن يتضخّم.
   */
  private fun accumulateSessions(
    sessions: List<AppUsageSession>,
    zone: ZoneId,
    days: MutableMap<LocalDate, UsageDay>,
  ) {
    sessions.filter { it.closedByEvent }.forEach { session ->
      if (session.packageName == appContext.packageName || session.packageName in IGNORED_PACKAGES) {
        return@forEach
      }
      addSessionToDays(session = session, zone = zone, days = days)
    }
  }

  /** يوزّع جلسة واحدة على الأيام اللي بتلمسها. */
  private fun addSessionToDays(
    session: AppUsageSession,
    zone: ZoneId,
    days: MutableMap<LocalDate, UsageDay>,
  ) {
    val social = session.packageName in SOCIAL_PACKAGES
    var cursor = session.start
    while (cursor < session.end) {
      val day = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
      val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
      val segmentEnd = minOf(session.end, dayEnd)
      if (segmentEnd > cursor) {
        val row = days.getOrPut(day) { UsageDay() }
        row.screenMillis += segmentEnd - cursor
        if (social) row.socialMillis += segmentEnd - cursor
      }
      cursor = segmentEnd.coerceAtLeast(cursor + 1)
    }
  }

  private fun datesIn(start: LocalDate, end: LocalDate): Sequence<LocalDate> =
    if (start.isAfter(end)) emptySequence()
    else generateSequence(start) { date -> if (date.isBefore(end)) date.plusDays(1) else null }

  private suspend fun focusCounts(start: LocalDate, end: LocalDate): Map<LocalDate, Int> =
    runCatching { focus.history.first() }
      .getOrDefault(emptyList())
      .filter { it.completed && !it.date.isBefore(start) && !it.date.isAfter(end) }
      .groupBy { it.date }
      .mapValues { (_, sessions) -> sessions.size }

  private suspend fun readingValues(start: LocalDate, end: LocalDate): Map<LocalDate, Int> =
    runCatching { lifestyle.valuesBetween(start, end) }
      .getOrDefault(emptyMap())
      .mapValues { (_, values) -> values[LifestyleTracker.Reading] ?: 0 }

  private fun decodeDays(raw: String?): Map<LocalDate, DailyProgress> =
    raw.orEmpty()
      .lineSequence()
      .mapNotNull { line ->
        val parts = line.split('|')
        if (parts.size < 6) return@mapNotNull null
        val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return@mapNotNull null
        DailyProgress(
          date = date,
          screenMillis = parts[1].toLongOrNull(),
          socialMillis = parts[2].toLongOrNull(),
          openings = parts[3].toIntOrNull(),
          focusSessions = parts[4].toIntOrNull() ?: 0,
          readingMinutes = parts[5].toIntOrNull() ?: 0,
        )
      }
      .associateBy { it.date }

  private fun encodeDays(days: Collection<DailyProgress>): String =
    days
      .sortedBy { it.date }
      .joinToString("\n") { day ->
        listOf(
          day.date.toString(),
          day.screenMillis?.toString().orEmpty(),
          day.socialMillis?.toString().orEmpty(),
          day.openings?.toString().orEmpty(),
          day.focusSessions.toString(),
          day.readingMinutes.toString(),
        ).joinToString("|")
      }

  private companion object {
    const val TAG = "ProgressRepository"
    const val CHART_DAYS = 90L
    const val RETENTION_DAYS = 120L
    const val LOOKBACK_MILLIS = 24 * 60 * 60 * 1000L
    val CHECKPOINTS = listOf(30, 60, 90)

    /** مش تطبيقات المستخدم: اللانشر، واجهة النظام، الإعدادات، وأندرويد نفسه. */
    val IGNORED_PACKAGES = SYSTEM_UI_PACKAGES

    /** نفس تصنيف السوشيال المستخدم في باقي التطبيق، عشان المقارنة متتناقضش. */
    val SOCIAL_PACKAGES = DigitalEnvironmentRules.SOCIAL_PACKAGES
  }
}
