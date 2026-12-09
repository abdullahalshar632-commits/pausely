package com.pausely.app.data

import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * تقرير أسبوعي عن العلاقة بالموبايل: بيجمع أرقام الأسبوع الحالي (٧ أيام) مع
 * الأسبوع اللي قبله من نفس المصادر اللي الشاشة الرئيسية بتقرأ منها:
 * أحداث الاستخدام من النظام + سجل جلسات التركيز المحفوظ عندنا.
 */
class AddictionReportRepository(context: Context) {

  private val appContext = context.applicationContext
  private val insights = ScreenTimeInsightsRepository(appContext)
  private val focus = FocusRepository(appContext)

  enum class HabitKind { TopTime, TopOpens, PeakHour, QuickReopen }

  /** عادة تشتيت واحدة، بشكل بيانات تُترجم لنص في الواجهة. */
  data class Habit(
    val kind: HabitKind,
    val appLabel: String = "",
    val millis: Long = 0L,
    val opens: Int = 0,
    val hour: Int? = null,
  )

  data class Report(
    val days: Int,
    val screenMillis: Long,
    val screenChangePercent: Int?,
    val opens: Int,
    val opensChangePercent: Int?,
    val focusMinutes: Int,
    val focusMinutesBefore: Int,
    val topApps: List<ScreenTimeInsightsRepository.AppInsight>,
    val peakHour: Int?,
    val habits: List<Habit>,
  ) {
    val hasData: Boolean
      get() = screenMillis > 0 || focusMinutes > 0 || focusMinutesBefore > 0
  }

  suspend fun load(): Report = withContext(Dispatchers.IO) {
    val data = insights.load(DAYS)
    val history = runCatching { focus.history.first() }.getOrDefault(emptyList())
    val today = LocalDate.now()
    val weekStart = today.minusDays(DAYS - 1L)
    val beforeStart = today.minusDays(2L * DAYS - 1L)

    // جلسات التركيز المكتملة بس — الجلسة الملغية دقايقها الفعلية مسجّلة لكن مش إنجاز.
    val focusThis =
      history.filter { it.completed && !it.date.isBefore(weekStart) }.sumOf { it.minutes }
    val focusBefore =
      history
        .filter { it.completed && !it.date.isBefore(beforeStart) && it.date.isBefore(weekStart) }
        .sumOf { it.minutes }

    val topByTime = data.topApps.firstOrNull()
    val topByOpens = data.topApps.maxByOrNull { it.opens }?.takeIf { it.opens > 0 }
    // فتح متكرر وجلسات قصيرة = العادة اللي بتبدأ بلا سبب واضح وتخلص بسرعة.
    val quickReopen =
      data.topApps
        .filter { it.opens >= QUICK_OPENS && it.avgSessionMillis in 1L until QUICK_SESSION_MILLIS }
        .maxByOrNull { it.opens }

    val habits =
      buildList {
          topByTime?.let {
            add(
              Habit(
                kind = HabitKind.TopTime,
                appLabel = it.label,
                millis = it.millis,
                opens = it.opens,
              )
            )
          }
          topByOpens
            ?.takeIf { it.packageName != topByTime?.packageName }
            ?.let { add(Habit(kind = HabitKind.TopOpens, appLabel = it.label, opens = it.opens)) }
          data.peakHour?.let { add(Habit(kind = HabitKind.PeakHour, hour = it)) }
          quickReopen
            ?.takeIf {
              it.packageName != topByTime?.packageName && it.packageName != topByOpens?.packageName
            }
            ?.let { add(Habit(kind = HabitKind.QuickReopen, appLabel = it.label, opens = it.opens)) }
        }
        .take(MAX_HABITS)

    Report(
      days = DAYS,
      screenMillis = data.totalMillis,
      screenChangePercent = data.totalChangePercent,
      opens = data.totalOpens,
      opensChangePercent = data.opensChangePercent,
      focusMinutes = focusThis,
      focusMinutesBefore = focusBefore,
      topApps = data.topApps.take(TOP_APPS),
      peakHour = data.peakHour,
      habits = habits,
    )
  }

  private companion object {
    const val DAYS = 7
    const val TOP_APPS = 3
    const val MAX_HABITS = 4
    const val QUICK_OPENS = 5
    const val QUICK_SESSION_MILLIS = 2 * 60_000L
  }
}
