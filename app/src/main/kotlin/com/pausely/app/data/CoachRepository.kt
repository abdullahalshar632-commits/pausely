package com.pausely.app.data

import android.content.Context
import androidx.annotation.StringRes
import com.pausely.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * «المدرب الذكي»: يحوّل أرقام الأسبوع إلى ملاحظات سلوكية ونصيحة عملية.
 *
 * التحليل محلي وقواعدي بالكامل (بدون سيرفر أو نموذج لغوي): كل نصيحة مربوطة
 * بإشارة قابلة للقياس من بيانات الاستخدام الحقيقية، عشان مايبقاش كلام عام.
 */
class CoachRepository(context: Context) {

  private val appContext = context.applicationContext
  private val reportRepository = AddictionReportRepository(appContext)
  private val settings = SettingsRepository(appContext)

  data class Tip(
    @StringRes val titleRes: Int,
    val body: String,
    val positive: Boolean = false,
  )

  data class Coach(
    val report: AddictionReportRepository.Report,
    val tips: List<Tip>,
  ) {
    val hasData: Boolean
      get() = report.hasData
  }

  suspend fun load(): Coach = withContext(Dispatchers.IO) {
    // نصوص المدرب لازم تتبع لغة الواجهة المختارة، مش لغة الجهاز:
    // سياق التطبيق بيحمل إعدادات النظام، فهو اللي كان بيرجّع نص عربي فوق واجهة إنجليزي.
    val strings = AppLocale.localized(appContext)
    val report = reportRepository.load()
    val blocked = runCatching { settings.blockedAttemptsToday.first() }.getOrDefault(0)
    val tips =
      listOfNotNull(
          quickTip(report, strings),
          nightTip(report, strings),
          screenUpTip(report, strings),
          opensUpTip(report, strings),
          focusTip(report, strings),
          urgesTip(blocked, strings),
          goodTip(report, strings),
        )
        .ifEmpty { listOf(startTip(strings)) }
    Coach(report = report, tips = tips.take(MAX_TIPS))
  }

  /** الهروب المتكرر من تطبيق واحد: أكتر عادة واضحة في الأسبوع. */
  private fun quickTip(report: AddictionReportRepository.Report, strings: Context): Tip? {
    val quick =
      report.habits.firstOrNull {
        it.kind == AddictionReportRepository.HabitKind.QuickReopen
      }
    return quick?.let {
      Tip(
        R.string.coach_tip_quick_title,
        strings.getString(R.string.coach_tip_quick_body, it.appLabel, it.opens),
      )
    }
  }

  /** ذروة الاستخدام في نص الليل. */
  private fun nightTip(report: AddictionReportRepository.Report, strings: Context): Tip? {
    val peak = report.peakHour
    if (peak == null || (peak < 22 && peak >= 6)) return null
    return Tip(
      R.string.coach_tip_night_title,
      strings.getString(R.string.coach_tip_night_body),
    )
  }

  /** وقت الشاشة زاد أكتر من ١٥٪. */
  private fun screenUpTip(report: AddictionReportRepository.Report, strings: Context): Tip? {
    val screenChange = report.screenChangePercent
    if (screenChange == null || screenChange <= 15) return null
    return Tip(
      R.string.coach_tip_more_title,
      strings.getString(R.string.coach_tip_more_body, screenChange),
    )
  }

  /** عدد الفتحات زاد أكتر من ١٥٪. */
  private fun opensUpTip(report: AddictionReportRepository.Report, strings: Context): Tip? {
    val opensChange = report.opensChangePercent
    if (opensChange == null || opensChange <= 15) return null
    return Tip(
      R.string.coach_tip_opens_title,
      strings.getString(R.string.coach_tip_opens_body, opensChange),
    )
  }

  /** دقايق التركيز أقل من الأسبوع اللي فات. */
  private fun focusTip(report: AddictionReportRepository.Report, strings: Context): Tip? {
    if (report.focusMinutes >= report.focusMinutesBefore) return null
    return Tip(
      R.string.coach_tip_focus_title,
      strings.getString(
        R.string.coach_tip_focus_body,
        report.focusMinutes,
        report.focusMinutesBefore,
      ),
    )
  }

  /** محاولات فتح اتقفلت النهارده: نصيحة إيجابية. */
  private fun urgesTip(blocked: Int, strings: Context): Tip? {
    if (blocked <= 0) return null
    return Tip(
      R.string.coach_tip_urges_title,
      strings.getString(R.string.coach_tip_urges_body, blocked),
      positive = true,
    )
  }

  /** وقت الشاشة نزل ١٠٪ أو أكتر. */
  private fun goodTip(report: AddictionReportRepository.Report, strings: Context): Tip? {
    val screenChange = report.screenChangePercent
    if (screenChange == null || screenChange > -10) return null
    return Tip(
      R.string.coach_tip_good_title,
      strings.getString(R.string.coach_tip_good_body, -screenChange),
      positive = true,
    )
  }

  /** أول أسبوع من غير بيانات كفاية: نصيحة البداية. */
  private fun startTip(strings: Context): Tip =
    Tip(
      R.string.coach_tip_start_title,
      strings.getString(R.string.coach_tip_start_body),
    )

  private companion object {
    const val MAX_TIPS = 4
  }
}
