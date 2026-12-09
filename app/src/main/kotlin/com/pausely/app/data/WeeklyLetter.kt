package com.pausely.app.data

import android.content.Context
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import java.time.format.DateTimeFormatter

/**
 * ملخص أسبوع قابل للمشاركة كنص.
 *
 * النص كله بيتكوّن على الجهاز من السجل المحلي، ومفيش أي رقم بيتحسب على سيرفر —
 * فالمشاركة آمنة وممكن المستخدم يبعتها لنفسه أو لصاحبه من غير حساب.
 */
object WeeklyLetter {

  private val DAY_FORMAT = DateTimeFormatter.ofPattern("d/M")

  fun build(context: Context, stats: ComplianceStats, topAppLabel: String?): String {
    val ui = AppLocale.localized(context)
    val title = ui.getString(R.string.weekly_letter_title)
    if (!stats.hasData) return "$title\n\n" + ui.getString(R.string.weekly_letter_no_data)

    val rate = stats.ratePercent ?: 0
    val app = topAppLabel ?: ui.getString(R.string.weekly_letter_unknown_app)
    val day =
      (stats.bestDay?.format(DAY_FORMAT) ?: ui.getString(R.string.weekly_letter_unknown_app))
        .arabicDigits()
    val body =
      ui.getString(
        R.string.weekly_letter_body,
        stats.shown.arabicDigits(),
        stats.locked.arabicDigits(),
        rate.arabicDigits(),
        app,
        day,
      )
    return "$title\n\n$body"
  }
}
