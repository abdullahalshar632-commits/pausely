package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pausely.app.data.local.PauselyDatabase
import com.pausely.app.data.local.toEntity
import com.pausely.app.data.local.toModel
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** التخزين القديم (ملف نصي في DataStore) — للترحيل مرة واحدة بس. */
private val Context.legacyFrictionLogStore: DataStore<Preferences> by
  preferencesDataStore(name = "friction_log")

/**
 * سجل قرارات الاحتكاك: كل مرة تظهر فيها شاشة الحد، وكل قرار بعدها.
 *
 * التخزين Room (جدول `friction_events` مفهرس بالتاريخ): الاستعلام بنطاق تاريخ
 * عملية واحدة سريعة، والنمو لسنين مش بيأثر على زمن الفتح زي الملف النصي.
 * الاحتفاظ ١٢٠ يوم، والقرارات القديمة بتتحذف في نفس كتابة الحدث الجديد.
 */
class FrictionLogRepository(
  context: Context,
  database: PauselyDatabase? = null,
) {

  private val appContext = context.applicationContext
  private val dao = (database ?: PauselyDatabase.get(appContext)).frictionEvents()
  private val legacyStore = appContext.legacyFrictionLogStore
  private val migrationMutex = Mutex()

  @Volatile private var legacyMigrated = false

  /** يضيف حدثًا ويقصّ ما زاد عن [RETENTION_DAYS] يوم (من تاريخ اليوم، مش من تاريخ الحدث). */
  suspend fun append(event: FrictionEvent) {
    migrateLegacyOnce()
    withContext(Dispatchers.IO) {
      dao.insert(event.toEntity())
      dao.deleteBefore(LocalDate.now().minusDays(RETENTION_DAYS - 1L).toString())
    }
  }

  /** كل السجل المحفوظ (١٢٠ يوم) — للتصدير اللي بيطلبه المستخدم بنفسه. */
  suspend fun recent(today: LocalDate = LocalDate.now()): List<FrictionEvent> =
    events(today.minusDays(RETENTION_DAYS - 1L), today)

  suspend fun events(from: LocalDate, to: LocalDate): List<FrictionEvent> {
    migrateLegacyOnce()
    return withContext(Dispatchers.IO) {
      dao.between(from.toString(), to.toString()).mapNotNull { it.toModel() }
    }
  }

  /**
   * كم مرة ظهرت شاشة الحد لهذا التطبيق في [day] (قبل تسجيل العرض الحالي).
   * العدّاد في الذاكرة كان بيضيع مع كل إعادة تشغيل للخدمة؛ السجل هو المصدر.
   */
  suspend fun shownCount(day: LocalDate, packageName: String): Int {
    migrateLegacyOnce()
    return withContext(Dispatchers.IO) {
      dao.countFor(day.toString(), packageName, FrictionOutcome.Shown.code)
    }
  }

  suspend fun stats(from: LocalDate, to: LocalDate): ComplianceStats =
    ComplianceStats.of(events(from, to), from, to)

  /** آخر ٧ أيام شاملة النهارده — نافذة «ملخص الأسبوع». */
  suspend fun week(today: LocalDate = LocalDate.now()): ComplianceStats =
    stats(today.minusDays(6), today)

  /**
   * ترحيل مرة واحدة من التخزين النصي القديم. لو الترحيل فشل، التطبيق يكمل
   * والأحداث الجديدة تتسجل عادي — السجل القديم مش حرج ولا يستحق تعطيل شيء.
   */
  private suspend fun migrateLegacyOnce() {
    if (legacyMigrated) return
    migrationMutex.withLock {
      if (legacyMigrated) return
      runCatching {
        withContext(Dispatchers.IO) {
          val preferences = legacyStore.data.first()
          if (preferences[legacyDoneKey] != true) {
            val pending = FrictionEventCodec.decodeAll(preferences[legacyEventsKey])
            if (pending.isNotEmpty()) dao.insertAll(pending.map { it.toEntity() })
            legacyStore.edit { mutable ->
              mutable[legacyDoneKey] = true
              mutable.remove(legacyEventsKey)
            }
          }
        }
      }
      legacyMigrated = true
    }
  }

  companion object {
    const val RETENTION_DAYS = 120L
    private val legacyEventsKey = stringPreferencesKey("events")
    private val legacyDoneKey = booleanPreferencesKey("migrated_to_room")
  }
}
