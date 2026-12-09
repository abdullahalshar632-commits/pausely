package com.pausely.app.data

import androidx.annotation.StringRes
import com.pausely.app.R
import kotlin.math.roundToInt

/**
 * تقييم تعافي الدماغ من ١٠٠ نقطة، بيتحسب كل مرة من بيانات اليوم نفسها.
 *
 * الأوزان: الالتزام بحدود التطبيقات ٢٥، تقليل وقت الشاشة ٢٠، جلسات التركيز ٢٥،
 * الابتعاد عن المواقع الإباحية ٢٠، والأنشطة المفيدة ١٠.
 * لا شيء يُحفظ هنا: الحساب على الطاير، فمفيش رقم قديم يتعارض مع السجل.
 */
object RecoveryScore {

  data class Part(val labelRes: Int, val points: Int, val max: Int)

  data class Input(
    /** التطبيقات المراقَبة ووقتها اليوم، والحد بالدقايق لكل واحد. */
    val watched: List<WatchedApp>,
    val usageMillis: Map<String, Long>,
    /** مجموع وقت الشاشة النهارده لكل التطبيقات. */
    val screenTimeMillis: Long,
    /** متوسط يومي للأيام اللي فاتت — مرجع نقارن بيه. 0 = مفيش بيانات. */
    val baselineDailyMillis: Long,
    /** دقايق جلسات التركيز المكتملة النهارده. */
    val focusMinutes: Int,
    val blockSitesEnabled: Boolean,
    /** محاولات فتح مواقع مخلة اتجبت النهارده. */
    val blockedAttempts: Int,
    /** عدد الأنشطة المفيدة اللي أكّد إنه خلّصها النهارده. */
    val completedActivities: Int,
  )

  data class Score(val parts: List<Part>) {
    val total: Int
      get() = parts.sumOf { it.points }

    val max: Int
      get() = parts.sumOf { it.max }
  }

  const val MAX_LIMITS = 25
  const val MAX_SCREEN = 20
  const val MAX_FOCUS = 25
  const val MAX_BLOCK = 20
  const val MAX_ACTIVITIES = 10

  /** الهدف الافتراضي للتركيز في اليوم (دقايق) اللي عنده البند ياخد كل نقاطه. */
  const val FOCUS_TARGET_MINUTES = 25

  /** لو مفيش تاريخ نقارن بيه، نفترض يوم عادي = ٣ ساعات. */
  private const val FALLBACK_BASELINE_MILLIS = 3 * 60 * 60_000L

  fun calculate(input: Input): Score {
    // ١) الحدود: كل تطبيق ياخد نسبة ثابتة، ولو عدّى حده النسبة تقل تدريجيًا.
    val limitPoints =
      if (input.watched.isEmpty()) {
        0
      } else {
        val ratio =
          input.watched
            .map { app ->
              UsageLimitRules.complianceRatio(
                usedMillis = input.usageMillis[app.packageName] ?: 0L,
                limitMinutes = app.limitMinutes,
              )
            }
            .average()
        (ratio * MAX_LIMITS).roundToInt()
      }

    // ٢) وقت الشاشة: أقل من المرجع = نقاط أعلى، والزيادة الكبيرة تصفّر البند.
    val baseline = input.baselineDailyMillis.takeIf { it > 0 } ?: FALLBACK_BASELINE_MILLIS
    val screenRatio = (1.0 - input.screenTimeMillis.toDouble() / (baseline * 1.5))
    val screenPoints = (screenRatio.coerceIn(0.0, 1.0) * MAX_SCREEN).roundToInt()

    // ٣) التركيز: ٢٥ دقيقة مكتملة تكفي للبند كله.
    val focusPoints =
      (minOf(1.0, input.focusMinutes.toDouble() / FOCUS_TARGET_MINUTES) * MAX_FOCUS).roundToInt()

    // ٤) المواقع المخلة: المفتاح لازم يكون شغّال، وكل محاولة محجوبة تنقص ١٠.
    val blockPoints =
      if (!input.blockSitesEnabled) 0
      else (MAX_BLOCK - input.blockedAttempts * 10).coerceAtLeast(0)

    // ٥) الأنشطة المفيدة: نشاط واحد مؤكَّد ياخد البند كله.
    val activityPoints = if (input.completedActivities > 0) MAX_ACTIVITIES else 0

    return Score(
      parts =
        listOf(
          Part(R.string.score_limits, limitPoints, MAX_LIMITS),
          Part(R.string.score_screen, screenPoints, MAX_SCREEN),
          Part(R.string.score_focus, focusPoints, MAX_FOCUS),
          Part(R.string.score_sites, blockPoints, MAX_BLOCK),
          Part(R.string.score_activities, activityPoints, MAX_ACTIVITIES),
        )
    )
  }

  /** جملة مختصرة حسب النتيجة — تظهر تحت الرقم. */
  @StringRes
  fun verdictRes(total: Int): Int =
    when {
      total >= 85 -> R.string.score_verdict_great
      total >= 60 -> R.string.score_verdict_good
      total >= 35 -> R.string.score_verdict_ok
      else -> R.string.score_verdict_low
    }
}
