package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.attentionRecoveryStore: DataStore<Preferences> by
  preferencesDataStore(name = "attention_recovery")

/** جلسة واحدة من تمارين استعادة الانتباه — كلها محلية على الجهاز. */
data class AttentionSession(
  val at: Long,
  val exercise: String,
  val level: Int,
  val score: Int,
  val accuracy: Int?,
  val durationSeconds: Int,
  val completed: Boolean = true,
) {
  val kind: AttentionExercise?
    get() = AttentionExercise.fromId(exercise)
}

/**
 * سجل محلي لنتائج التمارين. صيغة السطر بسيطة ومقصودة:
 * `at|exercise|level|score|accuracy|duration|completed`
 * عشان البيانات تفضل قابلة للقراءة من غير مكتبة تسلسل إضافية.
 */
class AttentionRecoveryRepository(context: Context) {

  private val dataStore = context.applicationContext.attentionRecoveryStore
  private val sessionsKey = stringPreferencesKey("sessions")

  val sessions: Flow<List<AttentionSession>> =
    dataStore.data.map { preferences -> decode(preferences[sessionsKey]) }

  suspend fun record(session: AttentionSession) {
    dataStore.edit { preferences ->
      val existing = decode(preferences[sessionsKey])
      val kept = (existing + session)
        .filter { it.at >= System.currentTimeMillis() - RETENTION_MILLIS }
        .sortedByDescending { it.at }
        .take(MAX_SESSIONS)
      preferences[sessionsKey] = kept.joinToString(separator = "\n", transform = ::encode)
    }
  }

  private fun encode(session: AttentionSession): String =
    listOf(
        session.at.toString(),
        session.exercise,
        session.level.toString(),
        session.score.toString(),
        session.accuracy?.toString() ?: "-1",
        session.durationSeconds.toString(),
        if (session.completed) "1" else "0",
      )
      .joinToString("|")

  private fun decode(raw: String?): List<AttentionSession> =
    raw.orEmpty()
      .lineSequence()
      .mapNotNull { line ->
        val parts = line.split('|')
        if (parts.size != 7) return@mapNotNull null
        val at = parts[0].toLongOrNull() ?: return@mapNotNull null
        val exercise = AttentionExercise.fromId(parts[1])?.id ?: return@mapNotNull null
        AttentionSession(
          at = at,
          exercise = exercise,
          level = parts[2].toIntOrNull()?.coerceAtLeast(1) ?: 1,
          score = parts[3].toIntOrNull()?.coerceIn(0, 100) ?: 0,
          accuracy = parts[4].toIntOrNull()?.takeIf { it >= 0 }?.coerceAtMost(100),
          durationSeconds = parts[5].toIntOrNull()?.coerceAtLeast(0) ?: 0,
          completed = parts[6] == "1",
        )
      }
      .toList()
      .sortedByDescending { it.at }

  private companion object {
    val RETENTION_MILLIS = TimeUnit.DAYS.toMillis(120)
    const val MAX_SESSIONS = 500
  }
}
