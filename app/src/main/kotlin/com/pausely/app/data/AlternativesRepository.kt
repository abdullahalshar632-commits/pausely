package com.pausely.app.data

import android.content.Context
import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pausely.app.R
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.alternativesDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "alternatives")

/** بديل مقترح عند الوصول للحد: «اقرأ ٥ صفحات» بدل «كمّل». */
data class UsefulActivity(
  val name: String,
  /** أكّد المستخدم إنه خلّص النشاط فعلًا (مش مجرد ما اختاره). */
  val completed: Boolean,
  val atMillis: Long,
)

/**
 * الأنشطة المفيدة اللي اختارها المستخدم بدل فتح التطبيق، وتأكيده إنه خلّصها.
 * كل حاجة محلية وتتصفّر يوميًا مثل بقية الأرقام (FR-13).
 */
class AlternativesRepository(context: Context) {

  private val dataStore = context.applicationContext.alternativesDataStore
  private val logKey = stringPreferencesKey("log")

  /** أنشطة اليوم مرتّبة بالأحدث. */
  val today: Flow<List<UsefulActivity>> =
    dataStore.data.map { preferences ->
      val today = LocalDate.now().toString()
      decode(preferences[logKey])
        .filter { it.date == today }
        .map { UsefulActivity(it.name, it.completed, it.atMillis) }
        .sortedByDescending { it.atMillis }
    }

  /**
   * سجّل اختيار بديل من شاشة الاحتكاك.
   * لو نفس البديل مختار ولسه مأكّدش، مش بنكرّره — المستخدم بضغط الزرار أكتر من مرة.
   */
  suspend fun choose(name: String) {
    val clean = name.trim().take(NAME_MAX_CHARS)
    if (clean.isEmpty()) return
    val now = System.currentTimeMillis()
    dataStore.edit { preferences ->
      val entries = decode(preferences[logKey])
      val today = LocalDate.now().toString()
      if (entries.any { it.date == today && it.name == clean }) return@edit
      preferences[logKey] = encode(entries + Entry(today, now, completed = false, name = clean))
    }
  }

  /** أكّد إنه خلّص النشاط — يحوّل الاختيار المعلّق لمكتمل، وياخد نقاط البند. */
  suspend fun markDone(name: String) {
    val clean = name.trim().take(NAME_MAX_CHARS)
    if (clean.isEmpty()) return
    val now = System.currentTimeMillis()
    dataStore.edit { preferences ->
      val entries = decode(preferences[logKey]).toMutableList()
      val today = LocalDate.now().toString()
      var found = false
      entries.indices.forEach { index ->
        val entry = entries[index]
        if (entry.date == today && entry.name == clean) {
          entries[index] = entry.copy(completed = true, atMillis = now)
          found = true
        }
      }
      if (!found) entries += Entry(today, now, completed = true, name = clean)
      preferences[logKey] = encode(entries)
    }
  }

  /** يعيد كتابة السجل كامل بعد تقليم الأيام القديمة. */
  private fun encode(entries: List<Entry>): String {
    val cutoff = LocalDate.now().minusDays(RETENTION_DAYS).toString()
    return entries
      .filter { it.date >= cutoff }
      .joinToString(separator = "\n") {
        "${it.date}|${it.atMillis}|${if (it.completed) 1 else 0}|${it.name}"
      }
  }

  /** سطر لكل نشاط: `date|millis|done|name` — الاسم آخر حاجة عشان لو فيه `|`. */
  private fun decode(raw: String?): List<Entry> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw
      .lineSequence()
      .mapNotNull { line ->
        val parts = line.split('|', limit = 4)
        if (parts.size < 4) return@mapNotNull null
        val at = parts[1].toLongOrNull() ?: return@mapNotNull null
        val name = parts[3].trim()
        if (name.isEmpty()) return@mapNotNull null
        Entry(parts[0], at, parts[2] == "1", name)
      }
      .toList()
  }

  private data class Entry(
    val date: String,
    val atMillis: Long,
    val completed: Boolean,
    val name: String,
  )

  private companion object {
    const val RETENTION_DAYS = 30L
    const val NAME_MAX_CHARS = 60
  }
}

/** البدائل الافتراضية الخمسة — تُعرض مع هوايات المستخدم في شاشة الاحتكاك. */
object UsefulActivities {

  @StringRes
  val defaultRes =
    listOf(
      R.string.useful_read,
      R.string.useful_walk,
      R.string.useful_words,
      R.string.useful_puzzle,
      R.string.useful_meditate,
    )

  fun defaults(context: Context): List<String> = defaultRes.map(context::getString)
}
