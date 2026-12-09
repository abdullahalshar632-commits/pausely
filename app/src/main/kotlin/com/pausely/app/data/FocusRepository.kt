package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.focusDataStore: DataStore<Preferences> get() = preferencesStore(this, "focus")

/**
 * جلسات التركيز (Pomodoro) وسجلها اليومي.
 *
 * الجلسة النشطة محفوظة في التخزين لا في الذاكرة: لو النظام قتل الخدمة أو المستخدم
 * رجع للتطبيق بعد شوية، لازم نعرف إن فيه جلسة شغالة وامتى بتخلص.
 */
class FocusRepository(
  context: Context,
  dataStoreOverride: DataStore<Preferences>? = null,
) {

  data class ActiveSession(
    val startMillis: Long,
    val durationMillis: Long,
    val goal: String,
  ) {
    val endMillis: Long
      get() = startMillis + durationMillis

    fun remainingMillis(now: Long = System.currentTimeMillis()): Long =
      (endMillis - now).coerceAtLeast(0L)

    fun progress(now: Long = System.currentTimeMillis()): Float =
      if (durationMillis <= 0) 0f
      else ((now - startMillis).toFloat() / durationMillis).coerceIn(0f, 1f)
  }

  /** جلسة واحدة في السجل: يومها، دقايقها، وهل اكتملت ولا اتلغت. */
  data class SessionRecord(val date: LocalDate, val minutes: Int, val completed: Boolean)

  private val dataStore = dataStoreOverride ?: context.applicationContext.focusDataStore
  private val activeKey = stringPreferencesKey("active")
  private val goalKey = stringPreferencesKey("goal")
  private val minutesKey = intPreferencesKey("session_minutes")
  private val blockedKey = stringSetPreferencesKey("blocked_apps")
  private val historyKey = stringPreferencesKey("history")

  /** هدف الجلسة اللي كتبه المستخدم. */
  val goal: Flow<String> = dataStore.data.map { it[goalKey].orEmpty() }

  /** المدة المختارة للجلسة القادمة (دقايق). */
  val sessionMinutes: Flow<Int> = dataStore.data.map { it[minutesKey] ?: DEFAULT_MINUTES }

  /** التطبيقات اللي بتتقفل أثناء الجلسة. */
  val blockedApps: Flow<Set<String>> = dataStore.data.map { it[blockedKey] ?: emptySet() }

  val activeSession: Flow<ActiveSession?> =
    dataStore.data.map { preferences ->
      val raw = preferences[activeKey] ?: return@map null
      val parts = raw.split(';')
      val start = parts.getOrNull(0)?.toLongOrNull() ?: return@map null
      val duration = parts.getOrNull(1)?.toLongOrNull() ?: return@map null
      if (duration <= 0) return@map null
      ActiveSession(start, duration, preferences[goalKey].orEmpty())
    }

  val history: Flow<List<SessionRecord>> = dataStore.data.map { decodeHistory(it[historyKey]) }

  suspend fun setGoal(text: String) {
    dataStore.edit { preferences -> preferences[goalKey] = text.trim().take(GOAL_MAX_CHARS) }
  }

  suspend fun setSessionMinutes(minutes: Int) {
    dataStore.edit { preferences -> preferences[minutesKey] = minutes.coerceIn(1, MAX_MINUTES) }
  }

  suspend fun setBlocked(packageName: String, blocked: Boolean) {
    dataStore.edit { preferences ->
      val current = preferences[blockedKey] ?: emptySet()
      preferences[blockedKey] = if (blocked) current + packageName else current - packageName
    }
  }

  /** يبدأ جلسة الآن ويحفظ هدفها ومدتها. */
  suspend fun start(minutes: Int, goal: String) {
    val duration = minutes.coerceIn(1, MAX_MINUTES) * 60_000L
    dataStore.edit { preferences ->
      preferences[goalKey] = goal.trim().take(GOAL_MAX_CHARS)
      preferences[minutesKey] = minutes.coerceIn(1, MAX_MINUTES)
      preferences[activeKey] = "${System.currentTimeMillis()};$duration"
    }
  }

  /**
   * ينتهي الجلسة الحالية ويسجّلها.
   *
   * [completed] = خلصت بوقتها (تُسجَّل مدتها كاملة)، أو اتلغت (تُسجَّل الدقايق
   * الفعلية بس، ولو أقل من دقيقة مفيش تسجيل أصلًا).
   */
  suspend fun finish(completed: Boolean) {
    dataStore.edit { preferences ->
      val raw = preferences[activeKey] ?: return@edit
      preferences.remove(activeKey)
      val parts = raw.split(';')
      val start = parts.getOrNull(0)?.toLongOrNull() ?: return@edit
      val duration = parts.getOrNull(1)?.toLongOrNull() ?: return@edit
      val now = System.currentTimeMillis()
      val focusMillis = (minOf(now, start + duration) - start).coerceAtLeast(0L)
      val minutes =
        (if (completed) duration else focusMillis).let { (it / 60_000L).toInt() }
      if (minutes <= 0) return@edit

      val today = LocalDate.now().toString()
      val cutoff = LocalDate.now().minusDays(RETENTION_DAYS).toString()
      val kept =
        (preferences[historyKey] ?: "")
          .lineSequence()
          .filter { line -> line.isNotBlank() && line.substringBefore('|') >= cutoff }
      val line = "$today|$minutes|${if (completed) 1 else 0}"
      preferences[historyKey] = (kept + line).joinToString(separator = "\n")
    }
  }

  private fun decodeHistory(raw: String?): List<SessionRecord> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw
      .lineSequence()
      .mapNotNull { line ->
        val parts = line.split('|')
        if (parts.size < 3) return@mapNotNull null
        val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return@mapNotNull null
        val minutes = parts[1].toIntOrNull() ?: return@mapNotNull null
        SessionRecord(date = date, minutes = minutes, completed = parts[2] == "1")
      }
      .toList()
  }

  companion object {
    const val DEFAULT_MINUTES = 25
    const val MAX_MINUTES = 180
    private const val GOAL_MAX_CHARS = 120
    private const val RETENTION_DAYS = 60L
  }
}
