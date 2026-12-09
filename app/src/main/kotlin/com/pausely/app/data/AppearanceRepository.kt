package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appearanceStore: DataStore<Preferences> by
  preferencesDataStore(name = "appearance")

/**
 * تخزين شكل التطبيق في مخزن منفصل عن إعدادات الحماية: تغيير قالب ما يتلخبطش
 * مع مفاتيح الحظر، وقراءة الثيم في كل فتحة تفضل خفيفة.
 */
class AppearanceRepository(context: Context) {

  private val dataStore = context.applicationContext.appearanceStore

  private val presetKey = stringPreferencesKey("preset")
  private val accentKey = stringPreferencesKey("accent")
  private val surfaceKey = stringPreferencesKey("surface")
  private val cornersKey = stringPreferencesKey("corners")
  private val motionKey = stringPreferencesKey("motion")
  private val hairlinesKey = booleanPreferencesKey("hairlines")
  private val glowKey = booleanPreferencesKey("glow")

  val settings: Flow<AppearanceSettings> =
    dataStore.data.map { prefs ->
      AppearanceSettings(
        preset = ThemePreset.from(prefs[presetKey]),
        accent = AccentTone.from(prefs[accentKey]),
        surface = SurfaceTone.from(prefs[surfaceKey]),
        corners = CornerStyle.from(prefs[cornersKey]),
        motion = MotionStyle.from(prefs[motionKey]),
        hairlines = prefs[hairlinesKey] ?: true,
        glow = prefs[glowKey] ?: true,
      )
    }

  suspend fun setPreset(value: ThemePreset) {
    dataStore.edit { it[presetKey] = value.id }
  }

  suspend fun setAccent(value: AccentTone) {
    dataStore.edit { it[accentKey] = value.id }
  }

  suspend fun setSurface(value: SurfaceTone) {
    dataStore.edit { it[surfaceKey] = value.id }
  }

  suspend fun setCorners(value: CornerStyle) {
    dataStore.edit { it[cornersKey] = value.id }
  }

  suspend fun setMotion(value: MotionStyle) {
    dataStore.edit { it[motionKey] = value.id }
  }

  suspend fun setHairlines(value: Boolean) {
    dataStore.edit { it[hairlinesKey] = value }
  }

  suspend fun setGlow(value: Boolean) {
    dataStore.edit { it[glowKey] = value }
  }

  /** إرجاع الشكل الافتراضي: كل مفاتيح مخزن المظهر بتروح. */
  suspend fun reset() {
    dataStore.edit { it.clear() }
  }
}
