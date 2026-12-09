package com.pausely.app.data

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import com.pausely.app.R

/**
 * هوايات القائمة الجاهزة بتتخزّن بمفتاح ثابت (`preset:hobby_sport`) مش بالنص المعروض،
 * عشان تفضل مفهومة وتتترجم بعد تغيير لغة الواجهة — بما فيها شاشة الاحتكاك والشاشة الرئيسية.
 * أي هواية بيكتبها المستخدم بنفسه بتتخزّن نص كما هو.
 */
object HobbyCatalog {

  private const val PREFIX = "preset:"

  @StringRes
  val presets =
    listOf(
      R.string.hobby_reading,
      R.string.hobby_drawing,
      R.string.hobby_sport,
      R.string.hobby_music,
      R.string.hobby_cooking,
      R.string.hobby_coding,
      R.string.hobby_photo,
      R.string.hobby_writing,
      R.string.hobby_garden,
      R.string.hobby_languages,
    )

  fun key(context: Context, @StringRes res: Int): String =
    PREFIX + context.resources.getResourceEntryName(res)

  fun isPreset(value: String): Boolean = value.startsWith(PREFIX)

  /** النص اللي يتعرض للمستخدم — سياق مترجَم في النوافذ العائمة والإشعارات. */
  fun label(context: Context, value: String): String {
    if (!isPreset(value)) return value
    val name = value.removePrefix(PREFIX)
    val id = context.resources.getIdentifier(name, "string", context.packageName)
    return if (id != 0) context.getString(id) else name
  }

  private var exportNames: Map<Int, String>? = null

  private fun nameOf(context: Context, @StringRes res: Int): String =
    exportNames?.get(res)
      ?: context.resources.getResourceEntryName(res).also { name ->
        exportNames = (exportNames ?: emptyMap()) + (res to name)
      }

  /**
   * القيم القديمة اتخزنت كنص بلغة الواجهة وقتها («رياضة»)، فبنقارنها بلافتات
   * كل اللغات المدعومة مرة واحدة ونحوّلها للمفتاح — والهواية الحرة بتفضل زي ما هي.
   */
  fun normalize(context: Context, value: String): String {
    if (isPreset(value)) return value
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return value
    for (language in Language.entries) {
      val localized = localize(context, language)
      for (res in presets) {
        if (localized.getString(res).trim() == trimmed) return PREFIX + nameOf(context, res)
      }
    }
    return value
  }

  fun normalizeAll(context: Context, values: Collection<String>): List<String> =
    values.map { normalize(context, it) }.distinct()

  private fun localize(context: Context, language: Language): Context {
    if (language == Language.System) return context
    val config = Configuration(context.resources.configuration)
    config.setLocale(language.locale)
    return context.createConfigurationContext(config)
  }
}
