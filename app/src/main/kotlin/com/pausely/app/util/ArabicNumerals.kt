package com.pausely.app.util

import com.pausely.app.data.AppLocale

private const val WESTERN = "0123456789"
private const val ARABIC = "٠١٢٣٤٥٦٧٨٩"

/**
 * يحوّل الأرقام اللاتينية في النص لأرقام عربية-هندية.
 * بيتفعّل مع اللغات العربية بس — الإنجليزي والألماني وغيره بيفضلوا لاتيني.
 */
fun String.arabicDigits(): String {
  if (!AppLocale.useArabicDigits) return this
  if (none { it in '0'..'9' }) return this
  return buildString(length) {
    for (ch in this@arabicDigits) {
      val index = WESTERN.indexOf(ch)
      append(if (index >= 0) ARABIC[index] else ch)
    }
  }
}

fun Int.arabicDigits(): String = toString().arabicDigits()
