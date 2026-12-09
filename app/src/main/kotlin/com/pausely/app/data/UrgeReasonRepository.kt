package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val Context.urgeReasonStore: DataStore<Preferences> by
  preferencesDataStore(name = "urge_reasons")

/**
 * سجل أسباب الفتح محلي بالكامل: سطر لكل قرار في شاشة الاحتكاك.
 *
 * الاحتفاظ ١٢٠ يوم عشان يقارن أسابيع من غير ما يكبر الملف، والقراءة بتفلتر
 * الفترة المطلوبة وقت العرض.
 */
class UrgeReasonRepository(context: Context) {

  private val dataStore = context.applicationContext.urgeReasonStore

  suspend fun append(reason: UrgeReason) {
    val today = LocalDate.now()
    dataStore.edit { preferences ->
      val kept =
        UrgeReasonLog.decodeAll(preferences[logKey])
          .filter { (date, _) -> !date.isBefore(today.minusDays(RETENTION_DAYS)) }
          .takeLast(MAX_LINES - 1)
      preferences[logKey] = UrgeReasonLog.encodeAll(kept + (today to reason))
    }
  }

  suspend fun stats(from: LocalDate, to: LocalDate): UrgeReasonStats =
    withContext(Dispatchers.IO) {
      UrgeReasonStats.of(UrgeReasonLog.decodeAll(dataStore.data.first()[logKey]), from, to)
    }

  private companion object {
    val logKey = stringPreferencesKey("log")
    const val RETENTION_DAYS = 120L
    const val MAX_LINES = 400
  }
}
