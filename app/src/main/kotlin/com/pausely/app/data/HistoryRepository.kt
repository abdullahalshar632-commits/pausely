package com.pausely.app.data

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * سجل يوم كامل: وقت كل تطبيق واستهلاك النت بتاعه.
 *
 * بنقرأ من النظام نفسه (نفس مصدر «استهلاك البيانات» و«الاستخدام» في الإعدادات)،
 * فالسجل بيغطي الأيام اللي النظام لسه محتفظ بيها (حوالي ٣٠ يوم) بدل ما نسجّل
 * نسخة خاصة بينا من اليوم اللي الميزة دي اتضافت.
 */
class HistoryRepository(context: Context) {

  private val appContext = context.applicationContext
  private val usage = UsageRepository(appContext)
  private val network = NetworkUsageRepository(appContext)
  private val apps = InstalledAppsRepository(appContext)
  private val sites = SiteUsageRepository(appContext)

  data class AppDayRow(
    val packageName: String,
    val label: String,
    val usedMinutes: Int,
    val wifiBytes: Long,
    val mobileBytes: Long,
  )

  /** نطاق زاره المستخدم في اليوم ده ووقته عليه (من خدمة الوصول). */
  data class SiteDayRow(val domain: String, val millis: Long)

  data class DayRecord(
    val day: LocalDate,
    val rows: List<AppDayRow>,
    val sites: List<SiteDayRow> = emptyList(),
    val totalMinutes: Int,
    val wifiBytes: Long,
    val mobileBytes: Long,
  )

  suspend fun load(day: LocalDate): DayRecord = withContext(Dispatchers.IO) {
    val zone = ZoneId.systemDefault()
    val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
    // لليوم الحالي نقف عند دلوقتي، والأيام اللي فاتت خد اليوم كامل.
    // نستخدم بداية اليوم التالي بالتوقيت المحلي، مش ٢٤ ساعة ثابتة، عشان أيام
    // التوقيت الصيفي ما تزحلقش ساعة من حدود اليوم.
    val end =
      minOf(
        day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        System.currentTimeMillis(),
      )
    if (end <= start) {
      return@withContext DayRecord(day, rows = emptyList(), totalMinutes = 0, wifiBytes = 0, mobileBytes = 0)
    }

    val installed = apps.loadLaunchableApps()
    val packages = installed.map { it.packageName }.toSet()
    val minutes = usage.usageByPackage(packages, start, end)
    val net = network.usageForRange(packages, start, end)

    val siteRows =
      sites
        .usageOn(day)
        .entries
        .map { SiteDayRow(domain = it.key, millis = it.value) }
        .sortedByDescending { it.millis }

    val rows =
      installed
        .mapNotNull { app ->
          val usedMinutes = ((minutes[app.packageName] ?: 0L) / 60_000L).toInt()
          val wifi = net[app.packageName]?.wifiBytes ?: 0L
          val mobile = net[app.packageName]?.mobileBytes ?: 0L
          // صفوف الكيلوبايتات مع ٠ دقيقة بتغرق السجل بلا فايدة — نعرض ما له معنى.
          val worthShowing = usedMinutes > 0 || wifi + mobile >= MIN_VISIBLE_BYTES
          if (!worthShowing) null else AppDayRow(app.packageName, app.label, usedMinutes, wifi, mobile)
        }
        .sortedWith(
          compareByDescending<AppDayRow> { it.usedMinutes }
            .thenByDescending { it.wifiBytes + it.mobileBytes }
        )

    DayRecord(
      day = day,
      rows = rows,
      sites = siteRows,
      totalMinutes = rows.sumOf { it.usedMinutes },
      wifiBytes = rows.sumOf { it.wifiBytes },
      mobileBytes = rows.sumOf { it.mobileBytes },
    )
  }

  private companion object {
    /** أقل استهلاك شبكة يستحق صفًا في السجل لو مفيش وقت استخدام. */
    const val MIN_VISIBLE_BYTES = 1_000_000L
  }
}
