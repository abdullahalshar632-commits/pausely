package com.pausely.app.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration

/**
 * اللغة المختارة، وبتتقرأ بشكل متزامن من SharedPreferences لأن
 * `attachBaseContext` بيشتغل قبل أي DataStore أو Compose.
 *
 * المصدر الأساسي للقيمة هو [SettingsRepository.language]؛ الملف ده مرآة
 * بتتكتب في نفس اللحظة، زي `OverlayTheme` بالظبط.
 */
object AppLocale {

  const val SYSTEM = "system"

  private const val PREFS = "app_locale"
  private const val KEY = "tag"

  /** اللغة السارية في العملية — بتتقرأ من النوافذ العائمة والأرقام كمان. */
  @Volatile
  var current: Language = Language.System
    private set

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  fun savedTag(context: Context): String = prefs(context).getString(KEY, SYSTEM) ?: SYSTEM

  fun save(context: Context, language: Language) {
    prefs(context)
      .edit()
      .putString(KEY, language.tag.ifEmpty { SYSTEM })
      .apply()
    current = language
  }

  /** يقرأ اللغة من الملف ويحدّد اتجاه الأرقام، وبيرجّع سياق مترجم لو فيه لغة محددة. */
  fun localized(context: Context): Context {
    val language = Language.fromTag(savedTag(context))
    current = language
    if (language == Language.System) return context
    val base = context.resources.configuration
    val config = Configuration(base)
    config.setLocale(language.locale)
    config.setLayoutDirection(language.locale)
    return context.createConfigurationContext(config)
  }

  /** الأرقام العربية-الهندية للعربية بس؛ أي لغة تانية بتاخد الأرقام اللاتينية. */
  val useArabicDigits: Boolean
    get() = current.isRtl

  /**
   * الفرنسي بيقرا الساعة بنظام 24 ساعة — «11 PM» جوه جملة فرنسية مش مقبولة.
   * باقي اللغات لسه على صيغة 12 ساعة + لاحقة (ص/م، AM/PM).
   */
  val use24HourClock: Boolean
    get() = current == Language.French

  fun findActivity(context: Context): Activity? {
    var cursor: Context? = context
    while (cursor is ContextWrapper) {
      if (cursor is Activity) return cursor
      cursor = cursor.baseContext
    }
    return null
  }
}
