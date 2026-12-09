package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.advancedProtectionStore: DataStore<Preferences> by
  preferencesDataStore(name = "advanced_protection")

/**
 * حالة الحماية المتقدمة. كل الحالة محلية، ومفيش سر أو مفتاح بيتخزن هنا:
 * - الوضع الخاص وDNS.
 * - وقت التجاوز الطارئ.
 * - آخر فحص صلاحيات وسجل التلاعب.
 */
class AdvancedProtectionRepository(
  context: Context,
  dataStoreOverride: DataStore<Preferences>? = null,
) {

  private val dataStore = dataStoreOverride ?: context.applicationContext.advancedProtectionStore

  private val privateModeKey = booleanPreferencesKey("private_mode")
  private val dnsProtectionKey = booleanPreferencesKey("dns_protection")
  private val emergencyUntilKey = longPreferencesKey("emergency_until")
  private val healthKey = stringPreferencesKey("health")
  private val lastCheckKey = longPreferencesKey("last_check")
  private val eventsKey = stringPreferencesKey("tamper_events")
  private val dnsBlocksKey = stringPreferencesKey("dns_blocks")

  val privateMode: Flow<Boolean> = dataStore.data.map { it[privateModeKey] ?: false }
  val dnsProtection: Flow<Boolean> = dataStore.data.map { it[dnsProtectionKey] ?: false }
  val emergencyUntil: Flow<Long> = dataStore.data.map { it[emergencyUntilKey] ?: 0L }
  val lastCheck: Flow<Long> = dataStore.data.map { it[lastCheckKey] ?: 0L }
  val health: Flow<ProtectionHealth?> =
    dataStore.data.map { AdvancedProtectionRules.decodeHealth(it[healthKey]) }
  val tamperEvents: Flow<List<TamperEvent>> =
    dataStore.data.map { AdvancedProtectionRules.decodeEvents(it[eventsKey]) }

  val dnsBlockedToday: Flow<Int> =
    dataStore.data.map { preferences ->
      val day = LocalDate.now().toString()
      preferences[dnsBlocksKey]
        ?.lineSequence()
        ?.firstOrNull { it.startsWith("$day=") }
        ?.substringAfter('=')
        ?.toIntOrNull()
        ?: 0
    }

  suspend fun setPrivateMode(enabled: Boolean) {
    dataStore.edit { it[privateModeKey] = enabled }
  }

  suspend fun setDnsProtection(enabled: Boolean) {
    dataStore.edit { it[dnsProtectionKey] = enabled }
  }

  suspend fun activateEmergency(
    nowMillis: Long = System.currentTimeMillis(),
    minutes: Int = AdvancedProtectionRules.EMERGENCY_MINUTES,
  ) {
    dataStore.edit { preferences ->
      preferences[emergencyUntilKey] = nowMillis + minutes.coerceAtLeast(1) * 60_000L
    }
  }

  suspend fun clearEmergency() {
    dataStore.edit { it.remove(emergencyUntilKey) }
  }

  suspend fun saveHealth(health: ProtectionHealth, nowMillis: Long = System.currentTimeMillis()) {
    dataStore.edit { preferences ->
      preferences[healthKey] = AdvancedProtectionRules.encodeHealth(health)
      preferences[lastCheckKey] = nowMillis
    }
  }

  suspend fun currentHealth(): ProtectionHealth? =
    AdvancedProtectionRules.decodeHealth(dataStore.data.first()[healthKey])

  /** يسجّل محاولة تعطيل واحدة، ويمنع تكرار نفس النوع خلال ١٠ دقايق. */
  suspend fun recordTamper(kind: TamperKind, nowMillis: Long = System.currentTimeMillis()) {
    dataStore.edit { preferences ->
      val current = AdvancedProtectionRules.decodeEvents(preferences[eventsKey])
      val duplicate =
        current.any {
          it.kind == kind && nowMillis - it.atMillis in 0..TAMPER_DEDUPE_MILLIS
        }
      if (duplicate) return@edit
      val updated = (current + TamperEvent(kind, nowMillis)).take(30)
      preferences[eventsKey] = AdvancedProtectionRules.encodeEvents(updated)
    }
  }

  suspend fun recordDnsBlock(nowMillis: Long = System.currentTimeMillis()) {
    // اليوم من الوقت المُمرَّر مش من ساعة الجهاز مباشرة: بيسمح بتسترات على
    // تغيير اليوم، وبيتفق مع اللي بيتسجل في الباقي.
    val day = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    dataStore.edit { preferences ->
      val lines = preferences[dnsBlocksKey].orEmpty().lineSequence().filter { it.isNotBlank() }.toList()
      val current =
        lines.firstOrNull { it.startsWith("$day=") }?.substringAfter('=')?.toIntOrNull() ?: 0
      preferences[dnsBlocksKey] = "$day=${current + 1}"
    }
  }

  companion object {
    const val TAMPER_DEDUPE_MILLIS = 10 * 60_000L
  }
}
