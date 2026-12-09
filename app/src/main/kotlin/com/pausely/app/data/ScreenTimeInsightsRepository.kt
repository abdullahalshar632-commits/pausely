package com.pausely.app.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * تحليلات وقت الشاشة: أكثر تطبيق، أكثر ساعة استخدامًا، عدد الفتحات، متوسط الجلسة،
 * ومقارنة بالفترة اللي قبلها.
 *
 * كل الأرقام من نفس قارئ الجلسات المستخدم في الرئيسية والسجل:
 * - **الفتحة** = التطبيق بقى في المقدمة بعد تطبيق تاني (مش تنقّل بين شاشاته الداخلية،
 *   ومش حوارات مؤقتة بترجع لنفس التطبيق).
 * - **الجلسة** = الفترة المتصلة اللي التطبيق فيها في المقدمة.
 * - الجلسة اللي تعدّي بداية الفترة أو منتصف الليل بتتقصّ على الجزء المطلوب فقط.
 *
 * النظام بيحتفظ بأحداث حوالي أسبوعين، فالمقارنة بعيدة المدى محدودة.
 */
class ScreenTimeInsightsRepository(context: Context) {

  private val appContext = context.applicationContext
  private val usageStatsManager =
    appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
  private val apps = InstalledAppsRepository(appContext)

  data class AppInsight(
    val packageName: String,
    val label: String,
    val millis: Long,
    /** عدد مرات فتح التطبيق حسب عدّاد النظام. */
    val opens: Int,
  ) {
    /** متوسط مدة البقاء في التطبيق لكل مرة يفتح. */
    val avgSessionMillis: Long
      get() = if (opens <= 0) 0L else millis / opens
  }

  data class Insights(
    val days: Int,
    val totalMillis: Long,
    val totalOpens: Int,
    val avgSessionMillis: Long,
    val topApps: List<AppInsight>,
    /** ساعة اليوم (٠–٢٣) اللي فيها أطول استخدام، وشرائح الـ٢٤ ساعة. */
    val peakHour: Int?,
    val hourlyMillis: List<Long>,
    val previousTotalMillis: Long,
    val previousOpens: Int,
    /** نسبة التغيير عن الفترة اللي فاتت؛ null لو مفيش بيانات قديمة نقارن بيها. */
    val totalChangePercent: Int?,
    val opensChangePercent: Int?,
  ) {
    val topApp: AppInsight?
      get() = topApps.firstOrNull()
  }

  suspend fun load(days: Int = 7): Insights = withContext(Dispatchers.IO) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val end = System.currentTimeMillis()
    val start = today.minusDays(days - 1L).atStartOfDay(zone).toInstant().toEpochMilli()
    val prevStart = today.minusDays(2L * days - 1L).atStartOfDay(zone).toInstant().toEpochMilli()

    val reader = UsageSessionReader(rangeStart = prevStart, rangeEnd = end)
    try {
      feedEvents(reader = reader, prevStart = prevStart, end = end)
    } catch (error: SecurityException) {
      // الصلاحية سُحبت: نرجع تحليلات فاضية بدل الانهيار.
      Log.w(TAG, "قراءة أحداث الاستخدام فشلت: ${error.message}")
      return@withContext emptyInsights(days)
    }

    val totals = HashMap<String, Long>()
    val hourly = LongArray(24)

    // الجلسات المقفولة بحدث حقيقي بس. الجلسة اللي اتقفلت عند نهاية النطاق
    // طولها مش معروف (الجهاز ممكن يكون نام والأحداث اتقطعت)، وكانت بتطلع
    // بطول أيام — فمش بنحسبها لا في المدد ولا في شريط الساعات.
    val previousMillis =
      aggregateSessions(
        sessions = reader.sessions,
        start = start,
        prevStart = prevStart,
        end = end,
        zone = zone,
        totals = totals,
        hourly = hourly,
      )

    // الفتحات بتُعدّ من سجل الظهور (بعد استبعاد تبديلات النظام) مش من الجلسات،
    // عشان تطبيق فاضل ظاهر (صورة داخل صورة) بيتعدّ لما المستخدم يرجعله.
    val (opens, previousOpens) =
      countOpens(reader = reader, start = start, prevStart = prevStart, end = end)

    val labels = runCatching { apps.labelsFor(totals.keys.toList()) }.getOrDefault(emptyMap())

    val appList = appInsights(totals = totals, opens = opens, labels = labels)

    val totalMillis = appList.sumOf { it.millis }
    val totalOpens = opens.values.sum()
    val peakHour = hourly.indices.maxByOrNull { hourly[it] }?.takeIf { hourly[it] > 0 }

    Insights(
      days = days,
      totalMillis = totalMillis,
      totalOpens = totalOpens,
      avgSessionMillis = if (totalOpens > 0) totalMillis / totalOpens else 0L,
      topApps = appList,
      peakHour = peakHour,
      hourlyMillis = hourly.toList(),
      previousTotalMillis = previousMillis,
      previousOpens = previousOpens,
      totalChangePercent = percentChange(totalMillis, previousMillis),
      opensChangePercent = percentChange(totalOpens.toLong(), previousOpens.toLong()),
    )
  }

  /**
   * يمرّر أحداث الاستخدام للقارئ. بنبدأ قبل الفترة السابقة بيوم عشان نعرف
   * التطبيق اللي كان مفتوحًا لحظة بدايتها، بدل ما نفوّت جلسته أو نبدأها من الصفر.
   */
  private fun feedEvents(reader: UsageSessionReader, prevStart: Long, end: Long) {
    val queryStart = maxOf(0L, prevStart - LOOKBACK_MILLIS)
    val events = usageStatsManager.queryEvents(queryStart, end)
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
        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> reader.onScreenOff(event.timeStamp)
      }
    }
    reader.finish()
  }

  /** يجمّع مدد الجلسات في تطبيقات وساعات، ويرجّع إجمالي الفترة السابقة. */
  private fun aggregateSessions(
    sessions: List<AppUsageSession>,
    start: Long,
    prevStart: Long,
    end: Long,
    zone: ZoneId,
    totals: MutableMap<String, Long>,
    hourly: LongArray,
  ): Long {
    var previousMillis = 0L
    sessions.forEach { session ->
      if (!session.closedByEvent) return@forEach
      if (session.packageName == appContext.packageName) return@forEach
      if (session.packageName in SYSTEM_UI_PACKAGES) return@forEach

      val from = maxOf(session.start, start)
      val to = minOf(session.end, end)
      if (to > from) {
        totals[session.packageName] = (totals[session.packageName] ?: 0L) + (to - from)
        addToHours(hourly, zone, from, to)
      }

      val previousFrom = maxOf(session.start, prevStart)
      val previousTo = minOf(session.end, start)
      if (previousTo > previousFrom) previousMillis += previousTo - previousFrom
    }
    return previousMillis
  }

  /** فتحات الفترة الحالية لكل تطبيق، وعدد فتحات الفترة السابقة. */
  private fun countOpens(
    reader: UsageSessionReader,
    start: Long,
    prevStart: Long,
    end: Long,
  ): Pair<Map<String, Int>, Int> {
    val opens =
      countOpensByPackage(
        opens = reader.opens.filter { it.at in start until end },
        ignoredPackages = SYSTEM_UI_PACKAGES + appContext.packageName,
      )
    val previousOpens =
      reader.opens.count {
        it.at in prevStart until start &&
          it.packageName !in SYSTEM_UI_PACKAGES &&
          it.packageName != appContext.packageName
      }
    return opens to previousOpens
  }

  /** قائمة التطبيقات مرتبة بالوقت، مع الاسم والفتحات. */
  private fun appInsights(
    totals: Map<String, Long>,
    opens: Map<String, Int>,
    labels: Map<String, String>,
  ): List<AppInsight> =
    totals.entries
      .filter { it.value > 0 }
      .map { (packageName, millis) ->
        AppInsight(
          packageName = packageName,
          label = labels[packageName] ?: packageName,
          millis = millis,
          opens = opens[packageName] ?: 0,
        )
      }
      .sortedByDescending { it.millis }

  /** يوزّع مدة الجلسة على ساعات اليوم (الجلسة ممكن تعدّي أكثر من ساعة). */
  private fun addToHours(hourly: LongArray, zone: ZoneId, from: Long, to: Long) {
    var cursor = from
    while (cursor < to) {
      val zoned = Instant.ofEpochMilli(cursor).atZone(zone)
      val nextHour = zoned.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
      val slice = minOf(nextHour, to) - cursor
      hourly[zoned.hour] += slice
      cursor += slice
    }
  }

  private fun percentChange(current: Long, previous: Long): Int? {
    if (previous <= 0) return null
    return (((current - previous) * 100.0) / previous).roundToInt()
  }

  private fun emptyInsights(days: Int) =
    Insights(
      days = days,
      totalMillis = 0,
      totalOpens = 0,
      avgSessionMillis = 0,
      topApps = emptyList(),
      peakHour = null,
      hourlyMillis = List(24) { 0L },
      previousTotalMillis = 0,
      previousOpens = 0,
      totalChangePercent = null,
      opensChangePercent = null,
    )

  private companion object {
    const val TAG = "ScrollFriction"

    /** نرجع يومًا للخلف لالتقاط جلسة كانت مفتوحة عند بداية الفترة. */
    const val LOOKBACK_MILLIS = 24 * 60 * 60 * 1000L
  }
}
