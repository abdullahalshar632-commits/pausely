package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val Context.siteDataStore: DataStore<Preferences> get() = preferencesStore(this, "sites")

/**
 * وقت اليوم لكل موقع (نطاق) داخل المتصفح.
 *
 * أندرويد لا يعطي أي تطبيق سجل تصفّح، فالبيانات تُجمع من خدمة الوصول
 * (`BrowserWatchService`) التي تقرأ عنوان الصفحة من شريط المتصفح.
 * المفتاح `domain|yyyy-MM-dd` حتى يتصفّر يوميًا مثل بقية الأرقام (FR-13).
 */
class SiteUsageRepository(
  context: Context,
  dataStoreOverride: DataStore<Preferences>? = null,
) {

  private val dataStore = dataStoreOverride ?: context.applicationContext.siteDataStore
  private val usageKey = stringPreferencesKey("site_usage")

  /** مواقع اليوم فقط، نطاق ← ميلي ثانية. */
  val todayUsage: Flow<Map<String, Long>> =
    dataStore.data.map { preferences ->
      val today = todayKey()
      decode(preferences[usageKey])
        .filterKeys { it.substringAfterLast('|') == today }
        .entries
        .associate { it.key.substringBeforeLast('|') to it.value }
    }

  /** مواقع يوم معيّن — يستخدمه السجل لعرض الأيام اللي فاتت. */
  suspend fun usageOn(date: LocalDate): Map<String, Long> =
    withContext(Dispatchers.IO) {
      val day = date.toString()
      decode(dataStore.data.first()[usageKey])
        .filterKeys { it.substringAfterLast('|') == day }
        .entries
        .associate { it.key.substringBeforeLast('|') to it.value }
        .filterValues { it > 0 }
    }

  suspend fun add(entries: Map<String, Long>) {
    if (entries.isEmpty()) return
    val today = todayKey()
    dataStore.edit { preferences ->
      // المفاتيح بصيغة `domain|date`، وبنحتفظ بأيام السجل بدل ما نرميها مع كل تحديث.
      val map = decode(preferences[usageKey]).toMutableMap()
      entries.forEach { (domain, millis) ->
        if (millis > 0) {
          val key = "$domain|$today"
          map[key] = (map[key] ?: 0L) + millis
        }
      }
      // تقليم قديم السجل: أيام أقدم من حدّ الاحتفاظ تتحذف من الملف.
      val cutoff = LocalDate.now().minusDays(RETENTION_DAYS).toString()
      preferences[usageKey] =
        map.entries
          .filter { it.value > 0 && it.key.substringAfterLast('|') >= cutoff }
          .joinToString(separator = "\n") { "${it.key}=${it.value}" }
    }
  }

  /** يقرأ الملف كما هو: مفتاح `domain|date` ← ميلي ثانية. */
  private fun decode(raw: String?): Map<String, Long> {
    if (raw.isNullOrBlank()) return emptyMap()
    return raw
      .lineSequence()
      .mapNotNull { line ->
        val separator = line.lastIndexOf('=')
        if (separator <= 0) return@mapNotNull null
        val millis = line.substring(separator + 1).toLongOrNull() ?: return@mapNotNull null
        line.substring(0, separator) to millis
      }
      .toMap()
  }

  private fun todayKey(): String = LocalDate.now().toString()

  private companion object {
    /** مدة الاحتفاظ بسجل المواقع محليًا (التاريخ بنص ISO، فالمقارنة النصية سليمة). */
    const val RETENTION_DAYS = 60L
  }
}
