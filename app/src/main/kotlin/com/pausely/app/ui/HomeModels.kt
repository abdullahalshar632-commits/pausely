package com.pausely.app.ui
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.pausely.app.data.UsageLimitRules

/** تقريب للدقيقة الأقرب للعرض فقط (زي شاشة أندرويد): 4.87 دقيقة تُعرض 5. */
internal fun roundedMinutes(millis: Long): Int = ((millis + 30_000L) / 60_000L).toInt()

/** صف تطبيق مراقَب: استُخدم اليوم مقابل الحد، مع أيقونته. */
@Immutable
internal data class WatchedUsage(
  val packageName: String,
  val label: String,
  val icon: ImageBitmap?,
  /** الوقت الحقيقي بالمللي — أساس الحد والتقدّم، والعرض يُقرَّب منه. */
  val usedMillis: Long,
  val limitMinutes: Int,
) {
  val usedMinutes: Int
    get() = roundedMinutes(usedMillis)

  val isOverLimit: Boolean
    get() = UsageLimitRules.isReached(usedMillis, limitMinutes)

  val progress: Float
    get() = UsageLimitRules.progress(usedMillis, limitMinutes)
}

/** صف في تبويب «المواقع»: نطاق زاره المستخدم اليوم وكم قعد عليه. */
@Immutable
internal data class SiteUsageRow(
  val domain: String,
  val millis: Long,
  /** تقديري: نصيب الموقع من نت المتصفح بحسب نسبة وقته (أندرويد ما بيديش نت لكل موقع). */
  val estimatedBytes: Long = 0L,
)

/** صف في تبويب «كل التطبيقات»: وقت اليوم بغض النظر عن كونه مراقَبًا أم لا. */
@Immutable
internal data class OtherAppUsage(
  val packageName: String,
  val label: String,
  val icon: ImageBitmap?,
  val usedMinutes: Int,
  val wifiBytes: Long = 0L,
  val mobileBytes: Long = 0L,
  /** آخر ٢٤ ساعة — تُعرض لو مفيش استهلاك من نص الليل. */
  val recentWifiBytes: Long = 0L,
  val recentMobileBytes: Long = 0L,
)
