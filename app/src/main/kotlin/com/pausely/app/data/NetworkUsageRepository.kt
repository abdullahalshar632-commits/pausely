package com.pausely.app.data

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * استهلاك الشبكة لكل تطبيق: واي فاي وبيانات موبايل منفصلين.
 *
 * المصدر `NetworkStatsManager` (نفس مصدر «استهلاك البيانات» في إعدادات أندرويد)،
 * ويحتاج صلاحية `PACKAGE_USAGE_STATS` الموجودة أصلًا للمراقبة.
 *
 * نعرض «من بداية اليوم»، ولو التطبيق ما استهلكش حاجة النهارده (شائع بعد نص الليل)
 * نعرض آخر ٢٤ ساعة بدل ما يظهر صفر مضلِّل — التسمية في الواجهة توضّح الفرق.
 */
class NetworkUsageRepository(private val context: Context) {

  data class NetUsage(
    /** من بداية اليوم (توقيت الجهاز). */
    val wifiBytes: Long = 0L,
    val mobileBytes: Long = 0L,
    /** آخر ٢٤ ساعة — تُملأ فقط لو مفيش استهلاك النهارده. */
    val recentWifiBytes: Long = 0L,
    val recentMobileBytes: Long = 0L,
  )

  suspend fun todayUsage(packages: Collection<String>): Map<String, NetUsage> =
    withContext(Dispatchers.IO) {
      val manager = manager() ?: return@withContext emptyMap()
      val zone = ZoneId.systemDefault()
      val start = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
      val end = System.currentTimeMillis()
      val dayAgo = end - DAY_MILLIS

      usageForRange(packages, start, end).mapValues { (packageName, usage) ->
        if (usage.wifiBytes + usage.mobileBytes > 0) return@mapValues usage
        val uid = uidOf(packageName) ?: return@mapValues usage
        usage.copy(
          recentWifiBytes = query(manager, ConnectivityManager.TYPE_WIFI, uid, dayAgo, end),
          recentMobileBytes = query(manager, ConnectivityManager.TYPE_MOBILE, uid, dayAgo, end),
        )
      }
    }

  /** استهلاك الشبكة في أي نطاق زمني — يستخدمه السجل لأيام سابقة. */
  @Suppress("DEPRECATION") // TYPE_WIFI / TYPE_MOBILE هما المطلوبين في NetworkStatsManager.
  suspend fun usageForRange(
    packages: Collection<String>,
    start: Long,
    end: Long,
  ): Map<String, NetUsage> =
    withContext(Dispatchers.IO) {
      if (packages.isEmpty() || end <= start) return@withContext emptyMap()
      val manager = manager() ?: return@withContext emptyMap()
      packages.associateWith { packageName ->
        val uid = uidOf(packageName) ?: return@associateWith NetUsage()
        NetUsage(
          wifiBytes = query(manager, ConnectivityManager.TYPE_WIFI, uid, start, end),
          mobileBytes = query(manager, ConnectivityManager.TYPE_MOBILE, uid, start, end),
        )
      }
    }

  @Suppress("DEPRECATION")
  private fun manager(): NetworkStatsManager? =
    runCatching { context.getSystemService(NetworkStatsManager::class.java) }.getOrNull()

  private fun uidOf(packageName: String): Int? =
    runCatching { context.packageManager.getApplicationInfo(packageName, 0).uid }.getOrNull()

  /**
   * هل الجهاز بيسجّل استهلاك الشبكة أصلًا؟ بعض الأجهزة/النسخ تمنع التفصيل
   * لتطبيق عادي، وساعتها الرسالة في الواجهة تكون صادقة بدل ما تعرض صفر فقط.
   */
  @Suppress("DEPRECATION")
  suspend fun hasAnyHistory(): Boolean =
    withContext(Dispatchers.IO) {
      val manager = manager() ?: return@withContext false
      val end = System.currentTimeMillis()
      val since = end - DAY_MILLIS * 30
      val wifi = deviceSummary(manager, ConnectivityManager.TYPE_WIFI, since, end)
      val mobile = deviceSummary(manager, ConnectivityManager.TYPE_MOBILE, since, end)
      wifi + mobile > 0
    }

  @Suppress("DEPRECATION")
  private fun deviceSummary(
    manager: NetworkStatsManager,
    networkType: Int,
    start: Long,
    end: Long,
  ): Long =
    runCatching {
        val summary = manager.querySummaryForDevice(networkType, null, start, end)
        (summary.rxBytes + summary.txBytes).coerceAtLeast(0L)
      }
      .getOrElse { error ->
        Log.w(TAG, "فشل ملخّص شبكة الجهاز ($networkType): ${error.javaClass.simpleName}")
        0L
      }

  @Suppress("DEPRECATION")
  private fun query(
    manager: NetworkStatsManager,
    networkType: Int,
    uid: Int,
    start: Long,
    end: Long,
  ): Long =
    runCatching {
        val stats = manager.queryDetailsForUid(networkType, null, start, end, uid)
        val bucket = NetworkStats.Bucket()
        var total = 0L
        while (stats.hasNextBucket()) {
          stats.getNextBucket(bucket)
          total += bucket.rxBytes + bucket.txBytes
        }
        total
      }
      .getOrElse { error ->
        // لو النظام رفض الاستعلام، نعرض صفر بدل ما الشاشة تنهار — مع أثر واضح في اللوج.
        Log.w(
          TAG,
          "فشل استعلام الشبكة ($networkType/$uid): ${error.javaClass.simpleName} ${error.message}",
        )
        0L
      }

  private companion object {
    const val TAG = "ScrollFriction"
    const val DAY_MILLIS = 86_400_000L
  }
}
