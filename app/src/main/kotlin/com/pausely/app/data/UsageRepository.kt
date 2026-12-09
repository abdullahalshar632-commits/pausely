package com.pausely.app.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

/**
 * قراءة وقت الاستخدام من النظام.
 *
 * نعتمد على `queryEvents` لا على `queryUsageStats(INTERVAL_DAILY)`:
 * دلاء الإحصاء اليومية قد تبدأ من منتصف ليل غير منتصف ليلنا المحلي، فنحسب
 * الجلسات (RESUMED → خروج) بأنفسنا من منتصف ليل اليوم المحلي (FR-05, FR-13, G1).
 */
class UsageRepository(context: Context) {

  private val usageStatsManager =
    context.applicationContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

  /**
   * وقت الاستخدام اليوم لكل حزمة مطلوبة في مسار واحد على الأحداث.
   *
   * لا نرجع لإحصاء اليوم المحفوظ في النظام هنا: الإحصاء ده ممكن يكون لليوم
   * اللي فات بعد نص الليل، وده اللي كان بيعرض أرقام أمس في أول اليوم.
   */
  fun todayUsageByPackage(packages: Set<String>): Map<String, Long> =
    readSessions(packages, startOfTodayMillis(), System.currentTimeMillis()).totals

  /**
   * الأيام اللي فيها أي حدث استخدام مسجّل بين [startDate] و[endDate].
   *
   * النظام بيرجّع أحداث حوالي أسبوعين بس، فغياب الأحداث عن يوم معناها «مفيش
   * بيانات» مش «مفيش استخدام». الفرق ده هو اللي بيمنع حساب الأيام الفاضية
   * على إنها أيام التزام وفتح السلاسل والإنجازات من غير دليل.
   */
  fun daysWithEvents(startDate: LocalDate, endDate: LocalDate): Set<LocalDate> {
    if (endDate.isBefore(startDate)) return emptySet()
    val zone = ZoneId.systemDefault()
    val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
    val end =
      minOf(
        endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        System.currentTimeMillis(),
      )
    if (end <= start) return emptySet()
    val days = HashSet<LocalDate>()
    try {
      val events = usageStatsManager.queryEvents(start, end)
      val event = UsageEvents.Event()
      while (events.hasNextEvent()) {
        events.getNextEvent(event)
        if (event.timeStamp in start until end) {
          days += Instant.ofEpochMilli(event.timeStamp).atZone(zone).toLocalDate()
        }
      }
    } catch (e: SecurityException) {
      // مش خطأ يوقف الشاشة، لكنه مش صامت: من غيره "صفر استخدام" بيبان كأنه حقيقة.
      Log.w(TAG, "تعذّرت قراءة أيام الاستخدام", e)
      return emptySet()
    }
    return days
  }

  /**
   * وقت الاستخدام لكل حزمة في أي نطاق — يستخدمه السجل لأيام سابقة.
   *
   * نجرّب الأحداث (أدق). لو اليوم قديم والأحداث بتاعته اتحذفت من النظام،
   * نرجع للدلاء اليومية مع قصّها على النطاق المطلوب حتى لا تتسرّب أرقام يوم آخر.
   */
  fun usageByPackage(packages: Set<String>, start: Long, end: Long): Map<String, Long> {
    if (packages.isEmpty() || end <= start) return emptyMap()
    val read = readSessions(packages, start, end)
    if (read.totals.isNotEmpty() || read.sawEventInRange || start >= startOfTodayMillis()) {
      return read.totals
    }
    // اليوم الحالي لا يستخدم الإحصاء القديم أبدًا، حتى لو مفيش أحداث لسه.
    return try {
      aggregatedUsage(packages, start, end)
    } catch (e: SecurityException) {
      Log.w(TAG, "تعذّرت قراءة الاستخدام للفترة", e)
      emptyMap()
    }
  }

  /** مجموع `totalTimeInForeground` من الدلاء اليومية المحفوظة في النظام. */
  private fun aggregatedUsage(packages: Set<String>, start: Long, end: Long): Map<String, Long> {
    val totals = HashMap<String, Long>()
    usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end).forEach { stat ->
      if (stat.packageName !in packages) return@forEach
      if (stat.lastTimeStamp <= start || stat.firstTimeStamp >= end) return@forEach
      val clippedStart = maxOf(stat.firstTimeStamp, start)
      val maxPossible = end - clippedStart
      if (maxPossible <= 0) return@forEach
      // الدلو ممكن يحتوي جزءًا من يوم سابق؛ لا نسمح له يتجاوز حدود النطاق.
      val duration = minOf(stat.totalTimeInForeground, maxPossible)
      if (duration > 0) {
        totals[stat.packageName] = (totals[stat.packageName] ?: 0L) + duration
      }
    }
    return totals
  }

  /**
   * تقسيم وقت اليوم حسب طول الجلسة الواحدة.
   *
   * أندرويد لا يكشف نوع المحتوى داخل التطبيق (Shorts أم فيديو طويل)، فيُستخدم طول الجلسة
   * كبديل صادق: تحت دقيقتين سكرول، ومن دقيقتين لعشر شورتس غالبًا، وأطول من كده
   * فيديو طويل أو لعبة أو أي محتوى مستمر.
   */
  data class SessionBreakdown(
    val shortMillis: Long,
    val mediumMillis: Long,
    val longMillis: Long,
  ) {
    val totalMillis: Long
      get() = shortMillis + mediumMillis + longMillis
  }

  fun todaySessionBreakdown(packages: Set<String>): SessionBreakdown {
    if (packages.isEmpty()) return SessionBreakdown(0, 0, 0)
    val read = readSessions(packages, startOfTodayMillis(), System.currentTimeMillis())
    var short = 0L
    var medium = 0L
    var long = 0L
    read.sessions.forEach { session ->
      val duration = session.millis
      when {
        duration < SHORT_SESSION_MILLIS -> short += duration
        duration < LONG_SESSION_MILLIS -> medium += duration
        else -> long += duration
      }
    }
    return SessionBreakdown(short, medium, long)
  }

  /**
   * وقت كل تطبيق مطلوب لكل يوم محلي داخل نطاق التواريخ.
   *
   * نمسح الأحداث مرة واحدة بدل استعلام يوم لكل يوم، والجلسة اللي تعدّي
   * منتصف الليل بتتقسّم على اليومين بدل ما تتحسب كلها لليوم اللي بدأت فيه.
   */
  fun dailyUsageByPackage(
    packages: Set<String>,
    startDate: LocalDate,
    endDate: LocalDate,
  ): Map<LocalDate, Map<String, Long>> {
    if (packages.isEmpty() || endDate.isBefore(startDate)) return emptyMap()
    val zone = ZoneId.systemDefault()
    val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
    val end =
      minOf(
        endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        System.currentTimeMillis(),
      )
    if (end <= start) return emptyMap()

    val totals = HashMap<LocalDate, HashMap<String, Long>>()
    val read = readSessions(packages, start, end)

    fun addSegment(packageName: String, from: Long, to: Long) {
      var cursor = from
      while (cursor < to) {
        val day = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
        val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val segmentEnd = minOf(to, dayEnd)
        if (segmentEnd > cursor) {
          val perPackage = totals.getOrPut(day) { HashMap() }
          perPackage[packageName] = (perPackage[packageName] ?: 0L) + (segmentEnd - cursor)
        }
        cursor = segmentEnd.coerceAtLeast(cursor + 1)
      }
    }

    read.sessions.forEach { session -> addSegment(session.packageName, session.start, session.end) }
    return totals
  }

  /**
   * آخر تطبيق ظهر في المقدمة بين [start] و[end]، أو null لو لم يحدث انتقال في هذه الفترة.
   *
   * الخدمة تتابع الحالة بين النبضات: البحث عن حدث داخل آخر ثوانٍ فقط يرجع null
   * لمستخدم يمرّر في نفس الشاشة دقائق بلا انتقال، وهذا يُعطّل المراقبة بصمت.
   */
  fun lastResumedSince(start: Long, end: Long): String? {
    if (end <= start) return null
    return try {
      val events = usageStatsManager.queryEvents(start, end)
      val event = UsageEvents.Event()
      var last: String? = null
      while (events.hasNextEvent()) {
        events.getNextEvent(event)
        if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
          last = event.packageName
        }
      }
      last
    } catch (e: SecurityException) {
      Log.w(TAG, "تعذّرت قراءة آخر حدث استخدام", e)
      null
    }
  }

  /**
   * متوسط وقت الشاشة اليومي على كل التطبيقات في آخر [days] أيام كاملة.
   *
   * شاشة الاستقبال بتعرض الرقم ده قبل الأسئلة، فمينفعش يبقى تقديرًا من
   * عندنا: بنجمع الجلسات الفعلية من الأحداث، ونقسم على الأيام اللي فيها
   * استخدام مسجّل فعلًا (النظام بيرجّع أسبوعين بس)، ولو مفيش ولا يوم كامل
   * نرجع لاستخدام النهارده.
   */
  fun averageDailyScreenTimeMillis(days: Int = 7): Long {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val lastDay = today.minusDays(1)
    val firstDay = today.minusDays(days.coerceAtLeast(1).toLong())
    val start = firstDay.atStartOfDay(zone).toInstant().toEpochMilli()
    val end =
      minOf(
        lastDay.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        System.currentTimeMillis(),
      )
    val total = if (end > start) totalSessionMillis(start, end) else 0L
    if (total > 0) {
      val counted = daysWithEvents(firstDay, lastDay).size.coerceAtLeast(1)
      return total / counted
    }
    return totalSessionMillis(startOfTodayMillis(), System.currentTimeMillis())
  }

  /** مجموع كل الجلسات (كل التطبيقات) في نطاق — من غير تصفية بحزمة. */
  private fun totalSessionMillis(start: Long, end: Long): Long =
    if (end <= start) 0L else readSessions(null, start, end).sessions.sumOf { it.millis }

  private data class SessionRead(
    val totals: Map<String, Long>,
    val sawEventInRange: Boolean,
    val sessions: List<AppUsageSession> = emptyList(),
  )

  /**
   * يقرأ الأحداث مرة واحدة ويحوّلها لجلسات. النطاق بيبدأ قبل [start] بيوم
   * عشان نعرف التطبيق اللي كان مفتوحًا وقت منتصف الليل ونحسب منه الجزء
   * اللي داخل اليوم فقط.
   */
  private fun readSessions(
    packages: Set<String>?,
    start: Long,
    end: Long,
  ): SessionRead {
    if (packages != null && packages.isEmpty() || end <= start) return SessionRead(emptyMap(), false)
    val reader = UsageSessionReader(rangeStart = start, rangeEnd = end)
    try {
      val queryStart = maxOf(0L, start - LOOKBACK_MILLIS)
      val events = usageStatsManager.queryEvents(queryStart, end)
      val event = UsageEvents.Event()
      while (events.hasNextEvent()) {
        events.getNextEvent(event)
        // معرّف النشاط بيفرّق أنشطة نفس التطبيق (صورة داخل صورة/انقسام شاشة).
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
    } catch (e: SecurityException) {
      // الصلاحية سُحبت بين القراءة والاستخدام: نُرجع صفرًا بدل الانهيار.
      Log.w(TAG, "سُحبت صلاحية الاستخدام أثناء القراءة", e)
      return SessionRead(emptyMap(), false)
    }

    val relevant = reader.sessions.filter { packages == null || it.packageName in packages }
    val totals = HashMap<String, Long>()
    relevant.forEach { session ->
      totals[session.packageName] = (totals[session.packageName] ?: 0L) + session.millis
    }
    return SessionRead(totals, reader.sawEventInRange, relevant)
  }

  /** منتصف ليل اليوم بالتوقيت المحلي — منه يأتي التصفير اليومي تلقائيًا (FR-13). */
  private fun startOfTodayMillis(): Long =
    Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

  private companion object {
    const val TAG = "UsageRepository"

    /** جلسة أقل من دقيقتين = تمرير سريع. */
    const val SHORT_SESSION_MILLIS = 2 * 60_000L

    /** جلسة أكثر من عشر دقائق = مشاهدة مطوّلة. */
    const val LONG_SESSION_MILLIS = 10 * 60_000L

    /** نرجع يومًا للخلف لالتقاط جلسة كانت مفتوحة عند بداية النطاق. */
    const val LOOKBACK_MILLIS = 24 * 60 * 60 * 1000L
  }
}
