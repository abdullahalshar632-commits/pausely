package com.pausely.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class DigestItem(
  val packageName: String,
  val title: String,
  val text: String,
  val capturedAt: Long,
)

private val Context.digestDataStore get() = preferencesStore(this, "notification_digest")

/**
 * صندوق محلي للإشعارات غير المهمة فقط. مفيش محتوى بيتسجل لو الإشعار من
 * التطبيق نفسه، أو مستمر، أو عالي الأهمية (مكالمات/رسايل/منبهات).
 */
class NotificationDigestRepository(private val context: Context) {

  private val dataStore = context.applicationContext.digestDataStore

  val pendingCount: Flow<Int> = dataStore.data.map { decode(it[itemsKey]).size }

  val pendingPackages: Flow<Set<String>> =
    dataStore.data.map { preferences ->
      decode(preferences[itemsKey]).map { it.packageName }.toSet()
    }

  suspend fun add(packageName: String, title: String, text: String) {
    val cleanTitle = sanitize(title).take(160)
    val cleanText = sanitize(text).take(280)
    if (cleanTitle.isBlank() && cleanText.isBlank()) return
    dataStore.edit { preferences ->
      val current = decode(preferences[itemsKey])
      val next =
        (current + DigestItem(packageName, cleanTitle, cleanText, System.currentTimeMillis()))
          .takeLast(MAX_ITEMS)
      preferences[itemsKey] = encode(next)
    }
  }

  suspend fun take(): List<DigestItem> {
    val current = decode(dataStore.data.first()[itemsKey])
    if (current.isNotEmpty()) dataStore.edit { it.remove(itemsKey) }
    return current
  }

  suspend fun clear() {
    dataStore.edit { it.remove(itemsKey) }
  }

  private fun sanitize(raw: String): String =
    raw.replace('\n', ' ').replace('\r', ' ').replace(FIELD_SEPARATOR, ' ').trim()

  private fun encode(items: List<DigestItem>): String =
    items.joinToString(separator = "\n") {
      listOf(
          it.capturedAt.toString(),
          it.packageName,
          it.title,
          it.text,
        )
        .joinToString(separator = FIELD_SEPARATOR.toString())
    }

  private fun decode(raw: String?): List<DigestItem> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.lineSequence().mapNotNull { line ->
      val parts = line.split(FIELD_SEPARATOR, limit = 4)
      if (parts.size != 4) return@mapNotNull null
      val at = parts[0].toLongOrNull() ?: return@mapNotNull null
      DigestItem(parts[1], parts[2], parts[3], at)
    }.toList()
  }

  private companion object {
    val itemsKey = stringPreferencesKey("pending_items")
    const val FIELD_SEPARATOR = '\u001F'
    const val MAX_ITEMS = 100
  }
}
