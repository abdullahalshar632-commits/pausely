package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pausely.app.util.Permissions
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val Context.recoveryStore: DataStore<Preferences> by
  preferencesDataStore(name = "recovery")

/**
 * بيانات التعافي كلها محلية: أسباب محفوظة، خطوات خطة اتcompleted، ملاحظات
 * المراجعة الأسبوعية، وتواريخ الالتزام اللي بتحمي الإنجازات من التصفير.
 */
class RelapseRecoveryRepository(
  context: Context,
  // حقن مخزن مؤقت في الاختبارات؛ التطبيق يستخدم مخزن recovery الثابت.
  dataStoreOverride: DataStore<Preferences>? = null,
) {

  private val appContext = context.applicationContext
  private val dataStore = dataStoreOverride ?: appContext.recoveryStore
  private val settings = SettingsRepository(appContext)
  private val usage = UsageRepository(appContext)
  private val apps = InstalledAppsRepository(appContext)

  data class JournalEntry(
    val date: LocalDate,
    val reasons: Set<RelapseReason>,
    val note: String,
  )

  data class Snapshot(
    val today: LocalDate,
    val usageAccess: Boolean,
    val watched: List<WatchedApp>,
    val labels: Map<String, String>,
    val stats: ResilienceStats,
    val lifetimeCommittedDays: Int,
    val bestStreak: Int,
    val currentStreak: Int,
    val activeRelapse: RecoveryDay?,
    val relapseAppLabel: String?,
    val relapseMinutes: Int,
    val journal: JournalEntry?,
    val journalDate: LocalDate,
    val recentEntries: List<JournalEntry>,
    val protocol: List<String>,
    val completedSteps: Set<String>,
    val weekly: WeeklyRecoverySummary,
    val weeklyNote: String,
  )

  suspend fun load(): Snapshot = withContext(Dispatchers.IO) {
    val today = LocalDate.now()
    val watched = runCatching { settings.watchedApps.first() }.getOrDefault(emptyList())
    val usageAccess = Permissions.hasUsageAccess(appContext)
    val firstDay = today.minusDays(RelapseRecoveryRules.WINDOW_DAYS - 1L)
    val (days, hasDataDays) = loadRecoveryDays(usageAccess, watched, firstDay, today)

    val preferences = dataStore.data.first()
    val persisted =
      syncCommittedDates(
        storedCommitted = decodeDates(preferences[committedDatesKey]),
        days = days,
        hasDataDays = hasDataDays,
        firstDay = firstDay,
        today = today,
        usageAccess = usageAccess,
      )

    val allCommittedForDisplay =
      persisted + days.filter { it.committed }.map { it.date }.toSet()
    val stats = RelapseRecoveryRules.resilience(days, today)
    val recentRelapse =
      days
        .lastOrNull { it.isRelapse }
        ?.takeIf { ChronoUnit.DAYS.between(it.date, today) <= ACTIVE_WINDOW_DAYS }
    val entries = decodeEntries(preferences)
    val journalDate = recentRelapse?.date ?: today
    val journal = entries[journalDate]
    val reasonsByDate = entries.mapValues { it.value.reasons }
    val weekly = RelapseRecoveryRules.weekly(days, today, reasonsByDate)
    val protocol =
      if (recentRelapse != null) RelapseRecoveryRules.protocol(journal?.reasons?.firstOrNull())
      else emptyList()
    val labels = apps.labelsFor(watched.map { it.packageName })
    val relapsePackage = recentRelapse?.let { RelapseRecoveryRules.topUsagePackage(it) }

    Snapshot(
      today = today,
      usageAccess = usageAccess,
      watched = watched,
      labels = labels,
      stats = stats,
      lifetimeCommittedDays = allCommittedForDisplay.size,
      bestStreak = RelapseRecoveryRules.bestStreak(allCommittedForDisplay),
      currentStreak = RelapseRecoveryRules.currentStreak(allCommittedForDisplay, today),
      activeRelapse = recentRelapse,
      relapseAppLabel = relapsePackage?.let { labels[it] ?: it },
      relapseMinutes = recentRelapse?.let { RelapseRecoveryRules.topUsageMinutes(it) } ?: 0,
      journal = journal,
      journalDate = journalDate,
      recentEntries = entries.values.sortedByDescending { it.date }.take(RECENT_ENTRIES),
      protocol = protocol,
      completedSteps = decodeIds(preferences[planKey(journalDate)]),
      weekly = weekly,
      weeklyNote = preferences[weeklyKey(weekly.weekStart)].orEmpty(),
    )
  }

  /**
   * أيام النافذة لليوم الحالي، والأيام اللي عندنا فيها أحداث مسجّلة. من غير
   * الأيام دي كل يوم فاضي (قبل ما الصلاحية تتفتح، أو الجهاز كان مقفول) كان
   * بيتحسب «ملتزم».
   */
  private suspend fun loadRecoveryDays(
    usageAccess: Boolean,
    watched: List<WatchedApp>,
    firstDay: LocalDate,
    today: LocalDate,
  ): Pair<List<RecoveryDay>, Set<LocalDate>> {
    val hasUsage = usageAccess && watched.isNotEmpty()
    val rawUsage =
      if (hasUsage) {
        runCatching {
            usage.dailyUsageByPackage(watched.map { it.packageName }.toSet(), firstDay, today)
          }
          .getOrDefault(emptyMap())
      } else {
        emptyMap()
      }
    val hasDataDays =
      if (hasUsage) {
        runCatching { usage.daysWithEvents(firstDay, today) }.getOrDefault(emptySet())
      } else {
        emptySet()
      }
    if (!usageAccess) return emptyList<RecoveryDay>() to hasDataDays
    val days =
      (0 until RelapseRecoveryRules.WINDOW_DAYS).map { offset ->
        val date = firstDay.plusDays(offset.toLong())
        RelapseRecoveryRules.day(
          date = date,
          usageMillis = rawUsage[date].orEmpty(),
          watched = watched,
          hasData = date in hasDataDays || date == today,
        )
      }
    return days to hasDataDays
  }

  /**
   * تواريخ محفوظة من نسخ قديمة ممكن تكون اتسجّلت من غير دليل: اللي جو النافذة
   * ومن غير بيانات بنشيلها، والأقدم بنسيبه (النظام مش بيرجّع أحداثه أصلًا).
   * والنهاردة ما بتتحفظش قبل نهايته: ممكن المستخدم يخرج عن الخطة بعد كده.
   */
  private suspend fun syncCommittedDates(
    storedCommitted: Set<LocalDate>,
    days: List<RecoveryDay>,
    hasDataDays: Set<LocalDate>,
    firstDay: LocalDate,
    today: LocalDate,
    usageAccess: Boolean,
  ): Set<LocalDate> {
    val storedVerified =
      storedCommitted
        .filter { date -> date.isBefore(firstDay) || date in hasDataDays || date == today }
        .toSet()
    val pastCommitted =
      days.filter { it.date.isBefore(today) && it.committed }.map { it.date }.toSet()
    val persisted = storedVerified + pastCommitted
    if (usageAccess && persisted != storedCommitted) {
      replaceCommittedDates(persisted)
    }
    return persisted
  }

  suspend fun saveJournal(date: LocalDate, reasons: Set<RelapseReason>, note: String) {
    val cleanReasons = reasons.sortedBy { it.ordinal }
    val cleanNote = note.trim().replace('\n', ' ').take(MAX_NOTE_CHARS)
    dataStore.edit { preferences ->
      if (cleanReasons.isEmpty() && cleanNote.isBlank()) {
        preferences.remove(journalKey(date))
      } else {
        preferences[journalKey(date)] =
          cleanReasons.joinToString(",") { it.id } + "\n" + cleanNote
      }
    }
  }

  suspend fun toggleStep(date: LocalDate, stepId: String, done: Boolean) {
    dataStore.edit { preferences ->
      val current = decodeIds(preferences[planKey(date)]).toMutableSet()
      if (done) current += stepId else current -= stepId
      if (current.isEmpty()) preferences.remove(planKey(date))
      else preferences[planKey(date)] = current.joinToString(",")
    }
  }

  suspend fun saveWeeklyNote(weekStart: LocalDate, note: String) {
    val clean = note.trim().take(MAX_NOTE_CHARS)
    dataStore.edit { preferences ->
      if (clean.isBlank()) preferences.remove(weeklyKey(weekStart))
      else preferences[weeklyKey(weekStart)] = clean
    }
  }

  // قراءات صغيرة مستقلة عن بيانات الاستخدام — تستخدمها اختبارات الحفظ أيضًا.
  suspend fun journalFor(date: LocalDate): JournalEntry? {
    val raw = dataStore.data.first()[journalKey(date)] ?: return null
    return decodeEntry(date, raw)
  }

  suspend fun completedStepsFor(date: LocalDate): Set<String> =
    decodeIds(dataStore.data.first()[planKey(date)])

  suspend fun weeklyNoteFor(weekStart: LocalDate): String =
    dataStore.data.first()[weeklyKey(weekStart)].orEmpty()

  suspend fun committedDates(): Set<LocalDate> =
    decodeDates(dataStore.data.first()[committedDatesKey])

  /** كتابة تواريخ الالتزام بالظبط كما هي — بتنضّف التواريخ اللي من غير دليل. */
  suspend fun replaceCommittedDates(dates: Set<LocalDate>) {
    dataStore.edit { preferences ->
      if (dates.isEmpty()) preferences.remove(committedDatesKey)
      else preferences[committedDatesKey] = dates.map(LocalDate::toString).toSet()
    }
  }

  /** دمج تواريخ الالتزام المنتهية بدون مسح أي تاريخ قديم. */
  suspend fun rememberCommittedDates(dates: Set<LocalDate>) {
    dataStore.edit { preferences ->
      preferences[committedDatesKey] =
        (decodeDates(preferences[committedDatesKey]) + dates).map(LocalDate::toString).toSet()
    }
  }

  private fun decodeEntries(preferences: Preferences): Map<LocalDate, JournalEntry> =
    preferences.asMap().entries.mapNotNull { (key, value) ->
      val name = key.name
      if (!name.startsWith(JOURNAL_PREFIX)) return@mapNotNull null
      val date = runCatching { LocalDate.parse(name.removePrefix(JOURNAL_PREFIX)) }.getOrNull()
        ?: return@mapNotNull null
      val raw = value as? String ?: return@mapNotNull null
      val entry = decodeEntry(date, raw) ?: return@mapNotNull null
      date to entry
    }.toMap()

  private fun decodeEntry(date: LocalDate, raw: String): JournalEntry? {
    val parts = raw.split('\n', limit = 2)
    val reasons =
      parts.firstOrNull()
        .orEmpty()
        .split(',')
        .mapNotNull { RelapseReason.fromId(it.trim()) }
        .sortedBy { it.ordinal }
        .toSet()
    val note = parts.getOrElse(1) { "" }.trim()
    if (reasons.isEmpty() && note.isBlank()) return null
    return JournalEntry(date, reasons, note)
  }

  private fun decodeDates(raw: Set<String>?): Set<LocalDate> =
    raw.orEmpty().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()

  private fun decodeIds(raw: String?): Set<String> =
    raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()

  private fun journalKey(date: LocalDate) = stringPreferencesKey("$JOURNAL_PREFIX$date")

  private fun planKey(date: LocalDate) = stringPreferencesKey("$PLAN_PREFIX$date")

  private fun weeklyKey(weekStart: LocalDate) =
    stringPreferencesKey("$WEEKLY_PREFIX$weekStart")

  private val committedDatesKey = stringSetPreferencesKey("committed_dates")

  private companion object {
    const val JOURNAL_PREFIX = "journal_"
    const val PLAN_PREFIX = "plan_"
    const val WEEKLY_PREFIX = "weekly_"
    const val ACTIVE_WINDOW_DAYS = 7L
    const val RECENT_ENTRIES = 5
    const val MAX_NOTE_CHARS = 400
  }
}
