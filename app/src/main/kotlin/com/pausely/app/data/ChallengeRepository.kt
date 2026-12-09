package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.challengeStore: DataStore<Preferences> by
  preferencesDataStore(name = "challenges")

/**
 * التحديات النشِطة: معرّف التحدي ووقت بدايته، سطر لكل تحدّي (`id|startMillis`).
 * الحساب نفسه مش مخزّن — بيتحسب من أحداث الاستخدام وقت فتح الشاشة.
 */
class ChallengeRepository(context: Context) {

  private val dataStore = context.applicationContext.challengeStore
  private val activeKey = stringPreferencesKey("active")

  val active: Flow<Map<String, Long>> =
    dataStore.data.map { preferences ->
      preferences[activeKey].orEmpty().lineSequence()
        .mapNotNull { line ->
          val parts = line.split('|')
          val id = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
          val start = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
          id to start
        }
        .toMap()
    }

  suspend fun start(id: String) {
    dataStore.edit { preferences ->
      val current = decode(preferences[activeKey])
      if (current.containsKey(id)) return@edit
      preferences[activeKey] = encode(current + (id to System.currentTimeMillis()))
    }
  }

  suspend fun stop(id: String) {
    dataStore.edit { preferences ->
      val current = decode(preferences[activeKey])
      if (!current.containsKey(id)) return@edit
      preferences[activeKey] = encode(current - id)
    }
  }

  private fun decode(raw: String?): Map<String, Long> =
    raw.orEmpty().lineSequence()
      .mapNotNull { line ->
        val parts = line.split('|')
        val id = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val start = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
        id to start
      }
      .toMap()

  private fun encode(values: Map<String, Long>): String =
    values.entries.joinToString(separator = "\n") { "${it.key}|${it.value}" }
}
