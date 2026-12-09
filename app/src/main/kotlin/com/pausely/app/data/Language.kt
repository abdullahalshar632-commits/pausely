package com.pausely.app.data

import com.pausely.app.R
import java.util.Locale

/**
 * لغة واجهة التطبيق.
 *
 * `values/` هي العربية المصرية (الافتراضية)، وكل لغة ليها مجلد موارد بتاعها
 * (`values-en`, `values-de`…). [translated] بتحدد إن واجهة اللغة متضافه ولا لسه.
 */
enum class Language(val tag: String, val labelRes: Int, val translated: Boolean) {
  System("", R.string.language_system, true),
  ArabicEgyptian("ar-EG", R.string.language_ar_eg, true),
  ArabicStandard("ar-SA", R.string.language_ar_msa, true),
  English("en", R.string.language_en, true),
  German("de", R.string.language_de, true),
  French("fr", R.string.language_fr, true),
  Russian("ru", R.string.language_ru, true),
  Japanese("ja", R.string.language_ja, true),
  Indonesian("in", R.string.language_id, true),
  Latin("la", R.string.language_la, true),
  Hindi("hi", R.string.language_hi, true),
  ;

  val locale: Locale
    get() = if (tag.isEmpty()) Locale.getDefault() else Locale.forLanguageTag(tag)

  /** العربية بس هي اللي بتتكتب من اليمين — والباقي LTR. */
  val isRtl: Boolean
    get() = if (tag.isEmpty()) TextDirection.isRtl(Locale.getDefault()) else TextDirection.isRtl(locale)

  companion object {
    fun fromTag(tag: String?): Language =
      entries.firstOrNull { it.tag == (tag ?: "") } ?: System
  }
}

/** فحص اتجاه الكتابة بدون Android، عشان النوافذ العائمة والأرقام. */
internal object TextDirection {
  private val RTL = setOf("ar", "arb", "arz", "fa", "he", "iw", "ur", "ps", "sd", "yi")

  fun isRtl(locale: Locale): Boolean = locale.language in RTL
}
