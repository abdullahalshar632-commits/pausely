package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val Context.lifestyleStore: DataStore<Preferences> by
  preferencesDataStore(name = "lifestyle")

/**
 * متابعة الأنشطة الواقعية كلها محلية:
 * النوم، روتين الصباح، الحركة، القراءة، الخروج، والتفاعل الاجتماعي.
 *
 * القيمة اليومية محفوظة بمفتاح تاريخ، فأول ما اليوم يتغيّر تبدأ الأرقام من صفر
 * بشكل طبيعي، والأيام السابقة تفضل موجودة لآخر ٧ أيام.
 */
class LifestyleRepository(
  context: Context,
  dataStoreOverride: DataStore<Preferences>? = null,
) {

  private val appContext = context.applicationContext
  private val dataStore = dataStoreOverride ?: appContext.lifestyleStore

  data class Snapshot(
    val today: LocalDate,
    val days: List<LifestyleDay>,
    val goals: Map<LifestyleTracker, Int>,
    val sleepTargets: SleepTargets,
  )

  suspend fun load(): Snapshot = withContext(Dispatchers.IO) {
    val today = LocalDate.now()
    val preferences = dataStore.data.first()
    val valuesByDate = decodeValues(preferences[valuesKey])
    val morningsByDate = decodeMornings(preferences[morningKey])
    val bedtimes = decodeClock(preferences[sleepBedKey])
    val wakes = decodeClock(preferences[sleepWakeKey])
    val sleepRoutines = decodeSleepActions(preferences[sleepRoutineKey])
    val goals = goals(preferences)
    val sleepTargets = sleepTargets(preferences)
    val days =
      (LifestyleRules.WEEK_DAYS - 1 downTo 0).map { offset ->
        val date = today.minusDays(offset.toLong())
        LifestyleDay(
          date = date,
          values = valuesByDate[date].orEmpty(),
          morningActions = morningsByDate[date].orEmpty(),
          sleepBedtimeMinutes = bedtimes[date],
          sleepWakeMinutes = wakes[date],
          sleepActions = sleepRoutines[date].orEmpty(),
        )
      }
    Snapshot(today, days, goals, sleepTargets)
  }

  /** يضيف قيمة يومية (دقايق للنوم/الحركة/القراءة/الخروج، أو عدد للتفاعل). */
  suspend fun add(
    tracker: LifestyleTracker,
    amount: Int,
    date: LocalDate = LocalDate.now(),
  ) {
    if (tracker == LifestyleTracker.Morning || amount == 0) return
    dataStore.edit { preferences ->
      val all =
        decodeValues(preferences[valuesKey])
          .mapValues { (_, values) -> values.toMutableMap() }
          .toMutableMap()
      val day = all.getOrPut(date) { mutableMapOf() }
      val current = day[tracker] ?: 0
      day[tracker] = (current + amount).coerceIn(0, maxValue(tracker))
      preferences[valuesKey] = encodeValues(all)
    }
  }

  suspend fun toggleMorning(
    action: MorningAction,
    done: Boolean,
    date: LocalDate = LocalDate.now(),
  ) {
    dataStore.edit { preferences ->
      val all = decodeMornings(preferences[morningKey]).toMutableMap()
      val current = all[date].orEmpty().toMutableSet()
      if (done) current += action else current -= action
      if (current.isEmpty()) all.remove(date) else all[date] = current
      preferences[morningKey] = encodeMornings(all)
    }
  }

  suspend fun setGoal(tracker: LifestyleTracker, target: Int) {
    dataStore.edit { preferences ->
      val current = goals(preferences).toMutableMap()
      current[tracker] = LifestyleRules.normalizedGoal(tracker, target)
      preferences[goalsKey] =
        LifestyleTracker.entries.mapNotNull { item ->
          current[item]?.let { "${item.id}=$it" }
        }.joinToString(",")
    }
  }

  suspend fun setSleepTargets(bedtimeMinutes: Int, wakeMinutes: Int) {
    dataStore.edit { preferences ->
      preferences[sleepBedTargetKey] = bedtimeMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
      preferences[sleepWakeTargetKey] = wakeMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
    }
  }

  /** تعديل وقت نوم أو استيقاظ اليوم؛ minutes محسوبة من منتصف الليل. */
  suspend fun setSleepTime(bedtime: Boolean, minutes: Int, date: LocalDate = LocalDate.now()) {
    dataStore.edit { preferences ->
      val key = if (bedtime) sleepBedKey else sleepWakeKey
      val all = decodeClock(preferences[key]).toMutableMap()
      all[date] = Math.floorMod(minutes, MINUTES_PER_DAY)
      preferences[key] = encodeClock(all)
    }
  }

  suspend fun toggleSleepAction(
    action: SleepRoutineAction,
    done: Boolean,
    date: LocalDate = LocalDate.now(),
  ) {
    dataStore.edit { preferences ->
      val all = decodeSleepActions(preferences[sleepRoutineKey]).toMutableMap()
      val current = all[date].orEmpty().toMutableSet()
      if (done) current += action else current -= action
      if (current.isEmpty()) all.remove(date) else all[date] = current
      preferences[sleepRoutineKey] = encodeSleepActions(all)
    }
  }

  suspend fun valueFor(date: LocalDate, tracker: LifestyleTracker): Int =
    decodeValues(dataStore.data.first()[valuesKey])[date]?.get(tracker) ?: 0

  /** قيم كل يوم في نطاق واحد — لقراءة سجل القراءة في شاشة التقدم. */
  suspend fun valuesBetween(
    start: LocalDate,
    end: LocalDate,
  ): Map<LocalDate, Map<LifestyleTracker, Int>> = withContext(Dispatchers.IO) {
    decodeValues(dataStore.data.first()[valuesKey])
      .filterKeys { date -> !date.isBefore(start) && !date.isAfter(end) }
  }

  suspend fun morningActionsFor(date: LocalDate): Set<MorningAction> =
    decodeMornings(dataStore.data.first()[morningKey])[date].orEmpty()

  suspend fun goalFor(tracker: LifestyleTracker): Int =
    goals(dataStore.data.first())[tracker] ?: tracker.defaultTarget

  suspend fun sleepTargets(): SleepTargets = sleepTargets(dataStore.data.first())

  suspend fun sleepBedtimeFor(date: LocalDate): Int? =
    decodeClock(dataStore.data.first()[sleepBedKey])[date]

  suspend fun sleepWakeFor(date: LocalDate): Int? =
    decodeClock(dataStore.data.first()[sleepWakeKey])[date]

  suspend fun sleepActionsFor(date: LocalDate): Set<SleepRoutineAction> =
    decodeSleepActions(dataStore.data.first()[sleepRoutineKey])[date].orEmpty()

  private fun sleepTargets(preferences: Preferences): SleepTargets =
    SleepTargets(
      bedtimeMinutes = preferences[sleepBedTargetKey]?.coerceIn(0, MINUTES_PER_DAY - 1)
        ?: SleepTargets().bedtimeMinutes,
      wakeMinutes = preferences[sleepWakeTargetKey]?.coerceIn(0, MINUTES_PER_DAY - 1)
        ?: SleepTargets().wakeMinutes,
    )

  private fun goals(preferences: Preferences): Map<LifestyleTracker, Int> {
    val stored =
      preferences[goalsKey]
        .orEmpty()
        .split(',')
        .mapNotNull { item ->
          val parts = item.split('=', limit = 2)
          val tracker = LifestyleTracker.fromId(parts.firstOrNull()) ?: return@mapNotNull null
          val value = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
          tracker to LifestyleRules.normalizedGoal(tracker, value)
        }
        .toMap()
    return LifestyleTracker.entries.associateWith { tracker ->
      stored[tracker] ?: tracker.defaultTarget
    }
  }

  private fun decodeValues(raw: String?): Map<LocalDate, Map<LifestyleTracker, Int>> =
    raw.orEmpty()
      .lineSequence()
      .mapNotNull { line ->
        val separator = line.indexOf('|')
        if (separator <= 0) return@mapNotNull null
        val date = runCatching { LocalDate.parse(line.substring(0, separator)) }.getOrNull()
          ?: return@mapNotNull null
        val values =
          line.substring(separator + 1)
            .split(',')
            .mapNotNull { item ->
              val parts = item.split('=', limit = 2)
              val tracker = LifestyleTracker.fromId(parts.firstOrNull()) ?: return@mapNotNull null
              val value = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
              tracker to value.coerceAtLeast(0)
            }
            .toMap()
        date to values
      }
      .toMap()

  private fun encodeValues(values: Map<LocalDate, Map<LifestyleTracker, Int>>): String =
    values.entries
      .sortedBy { it.key }
      .joinToString("\n") { (date, trackers) ->
        val encoded =
          trackers.entries
            .filter { it.value > 0 }
            .sortedBy { it.key.ordinal }
            .joinToString(",") { "${it.key.id}=${it.value}" }
        "$date|$encoded"
      }

  private fun decodeMornings(raw: String?): Map<LocalDate, Set<MorningAction>> =
    raw.orEmpty()
      .lineSequence()
      .mapNotNull { line ->
        val separator = line.indexOf('|')
        if (separator <= 0) return@mapNotNull null
        val date = runCatching { LocalDate.parse(line.substring(0, separator)) }.getOrNull()
          ?: return@mapNotNull null
        val actions =
          line.substring(separator + 1)
            .split(',')
            .mapNotNull { MorningAction.fromId(it) }
            .toSet()
        date to actions
      }
      .toMap()

  private fun encodeMornings(values: Map<LocalDate, Set<MorningAction>>): String =
    values.entries
      .sortedBy { it.key }
      .mapNotNull { (date, actions) ->
        if (actions.isEmpty()) null
        else "$date|${actions.sortedBy { it.ordinal }.joinToString(",") { it.id }}"
      }
      .joinToString("\n")

  private fun decodeClock(raw: String?): Map<LocalDate, Int> =
    raw.orEmpty()
      .lineSequence()
      .mapNotNull { line ->
        val separator = line.indexOf('|')
        if (separator <= 0) return@mapNotNull null
        val date = runCatching { LocalDate.parse(line.substring(0, separator)) }.getOrNull()
          ?: return@mapNotNull null
        val minutes = line.substring(separator + 1).toIntOrNull() ?: return@mapNotNull null
        date to minutes.coerceIn(0, MINUTES_PER_DAY - 1)
      }
      .toMap()

  private fun encodeClock(values: Map<LocalDate, Int>): String =
    values.entries
      .sortedBy { it.key }
      .joinToString("\n") { (date, minutes) -> "$date|$minutes" }

  private fun decodeSleepActions(raw: String?): Map<LocalDate, Set<SleepRoutineAction>> =
    raw.orEmpty()
      .lineSequence()
      .mapNotNull { line ->
        val separator = line.indexOf('|')
        if (separator <= 0) return@mapNotNull null
        val date = runCatching { LocalDate.parse(line.substring(0, separator)) }.getOrNull()
          ?: return@mapNotNull null
        val actions =
          line.substring(separator + 1)
            .split(',')
            .mapNotNull { SleepRoutineAction.fromId(it) }
            .toSet()
        date to actions
      }
      .toMap()

  private fun encodeSleepActions(values: Map<LocalDate, Set<SleepRoutineAction>>): String =
    values.entries
      .sortedBy { it.key }
      .mapNotNull { (date, actions) ->
        if (actions.isEmpty()) null
        else "$date|${actions.sortedBy { it.ordinal }.joinToString(",") { it.id }}"
      }
      .joinToString("\n")

  private fun maxValue(tracker: LifestyleTracker): Int =
    when (tracker) {
      LifestyleTracker.Sleep,
      LifestyleTracker.Activity,
      LifestyleTracker.Reading,
      LifestyleTracker.Outdoor -> 24 * 60
      LifestyleTracker.Social -> 100
      LifestyleTracker.Morning -> 3
    }

  private val valuesKey = stringPreferencesKey("values")
  private val morningKey = stringPreferencesKey("morning")
  private val goalsKey = stringPreferencesKey("goals")
  private val sleepBedKey = stringPreferencesKey("sleep_bedtimes")
  private val sleepWakeKey = stringPreferencesKey("sleep_wakes")
  private val sleepRoutineKey = stringPreferencesKey("sleep_routine")
  private val sleepBedTargetKey = intPreferencesKey("sleep_bed_target")
  private val sleepWakeTargetKey = intPreferencesKey("sleep_wake_target")

  private companion object {
    const val MINUTES_PER_DAY = 24 * 60
  }
}
