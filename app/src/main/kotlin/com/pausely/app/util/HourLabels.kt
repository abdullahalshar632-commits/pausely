package com.pausely.app.util

import android.content.Context
import android.text.format.DateFormat
import com.pausely.app.R
import com.pausely.app.data.AppLocale
import java.util.Calendar

/**
 * ساعة اليوم بصيغة اللغة الحالية.
 *
 * الفرنسي بيقرا الساعة بنظام 24 ساعة، فبياخد «23:00» من نظام التشغيل بنفس لغة
 * الواجهة. باقي اللغات بتفضل على صيغة 12 ساعة + ص/م أو AM/PM زي الأصل.
 */
fun hourOfDayLabel(context: Context, hour: Int): String {
  if (AppLocale.use24HourClock) {
    val calendar =
      Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    return DateFormat.getTimeFormat(context).format(calendar.time).arabicDigits()
  }
  val twelve = if (hour % 12 == 0) 12 else hour % 12
  val suffix = context.getString(if (hour < 12) R.string.insights_am else R.string.insights_pm)
  return "$twelve $suffix".arabicDigits()
}
