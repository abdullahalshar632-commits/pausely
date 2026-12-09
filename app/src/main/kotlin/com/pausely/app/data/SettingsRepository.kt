package com.pausely.app.data

import android.content.Context
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

private val Context.dataStore: DataStore<Preferences> get() = preferencesStore(this, "settings")

/** إعدادات المستخدم محلية بالكامل. */
class SettingsRepository(context: Context) {

  private val appContext = context.applicationContext

  private val dataStore = appContext.dataStore

  private val onboardingDoneKey = booleanPreferencesKey("onboarding_done")
  private val privacyAcceptedKey = booleanPreferencesKey("privacy_accepted")
  private val watchedAppsKey = stringPreferencesKey("watched_apps")
  private val useOverlayKey = booleanPreferencesKey("use_overlay")
  private val snoozeMinutesKey = intPreferencesKey("snooze_minutes")
  private val snoozesKey = stringPreferencesKey("snoozes")
  private val userNameKey = stringPreferencesKey("user_name")
  private val goalKey = stringPreferencesKey("goal")
  private val scrollWindowKey = stringPreferencesKey("scroll_window")
  private val blockSitesKey = booleanPreferencesKey("block_sites")
  private val netBlockKey = stringSetPreferencesKey("net_block_apps")
  private val userBlockedSitesKey = stringSetPreferencesKey("user_blocked_sites")
  private val hobbiesKey = stringSetPreferencesKey("hobbies")
  private val blockedAttemptsKey = stringPreferencesKey("blocked_attempts")
  private val detoxEndsAtKey = longPreferencesKey("detox_ends_at")
  private val dndRestoreKey = intPreferencesKey("dnd_restore_filter")
  private val smartBlockKey = booleanPreferencesKey("smart_block")
  private val sleepProtectionKey = booleanPreferencesKey("sleep_protection")
  private val adaptiveProtectionKey = booleanPreferencesKey("adaptive_protection")
  private val riskAlertDateKey = stringPreferencesKey("risk_alert_date")
  private val emergencyUnlockKey = booleanPreferencesKey("emergency_unlock")
  private val blockedCategoriesKey = stringSetPreferencesKey("blocked_site_categories")
  private val smartLocksKey = stringPreferencesKey("smart_locks")
  private val snoozeCountsKey = stringPreferencesKey("snooze_counts")
  private val blockedAppsKey = stringSetPreferencesKey("fully_blocked_apps")
  private val blockedAppUnlocksKey = stringPreferencesKey("blocked_app_unlocks")
  // وقت استيقاظ مش ساعة حيطة: النوم العميق بيوقّف النبضة والحلقة مع بعض،
  // فقياسها بالوقت الحقيقي كان بيحمّر البطاقة بعد كل ليلة نوم.
  private val lastProtectionCheckKey = longPreferencesKey("last_protection_check_uptime")
  private val restartBlockedKey = booleanPreferencesKey("protection_restart_blocked")
  private val shortFormBlocksKey = stringPreferencesKey("short_form_blocks")
  private val shortFormUncoveredKey = stringPreferencesKey("short_form_uncovered")
  private val nearLimitWarnedKey = stringSetPreferencesKey("near_limit_warned")

  // البيئة الرقمية
  private val shortFormShieldKey = booleanPreferencesKey("short_form_shield")
  private val scrollInterruptionKey = booleanPreferencesKey("scroll_interruption")
  private val scrollInterruptionLimitKey = intPreferencesKey("scroll_interruption_minutes")
  private val digestEnabledKey = booleanPreferencesKey("notification_digest")
  private val digestHoursKey = stringPreferencesKey("notification_digest_hours")
  private val digestLastKey = stringPreferencesKey("notification_digest_last")
  private val contextBlockingKey = booleanPreferencesKey("context_blocking")
  private val contextModeKey = stringPreferencesKey("context_mode")
  private val launcherAppsKey = stringSetPreferencesKey("launcher_apps")
  private val themeModeKey = stringPreferencesKey("theme_mode")
  private val fontScaleKey = stringPreferencesKey("font_scale")
  private val languageKey = stringPreferencesKey("language")

  // التحكم في فتح التطبيقات: حدود يومية + انتظار تدريجي.
  private val openLimitEnabledKey = booleanPreferencesKey("open_limit_enabled")
  private val openLimitsKey = stringPreferencesKey("open_limits")
  private val openLimitInitialKey = intPreferencesKey("open_limit_initial")
  private val openLimitMultiplierKey = stringPreferencesKey("open_limit_multiplier")
  private val openLimitMaxKey = intPreferencesKey("open_limit_max")
  private val openLimitProgressiveKey = booleanPreferencesKey("open_limit_progressive")
  private val openLimitCountsKey = stringPreferencesKey("open_limit_counts")
  private val openLimitAttemptsKey = stringPreferencesKey("open_limit_attempts")

  /**
   * وقت استيقاظ آخر فحص تلقائي للحماية (٠ = لسه محصلش). بطاقة الحالة في
   * الرئيسية بتقارنه بـ`SystemClock.uptimeMillis()` عشان تقول «الحماية شغالة»
   * بثقة مش بتخمين. القيمة بتترجع صفر بعد أي إعادة تشغيل لأن العدّاد بيبدأ
   * من جديد، والقاعدة بتقراها «لسه محصلش فحص» مش «الحلقة ماتت».
   */
  val lastProtectionCheck: Flow<Long> = dataStore.data.map { it[lastProtectionCheckKey] ?: 0L }

  suspend fun markProtectionCheck() {
    dataStore.edit { preferences ->
      preferences[lastProtectionCheckKey] = SystemClock.uptimeMillis()
    }
  }

  /**
   * النظام رفض إرجاع المراقبة من الخلفية (مش محفوظ = مفيش رفض معلوم).
   * من غيرها الفشل كان بيتكتب في الـlog بس، والمستخدم يشوف «واقفة» من غير سبب.
   * البطاقة بتقول «النظام منع الإرجاع» ومبتعرضش وقت، فمفيش داعي نخزّن طابع زمني.
   */
  val protectionRestartBlocked: Flow<Boolean> =
    dataStore.data.map { it[restartBlockedKey] == true }

  suspend fun markProtectionRestartBlocked() {
    dataStore.edit { it[restartBlockedKey] = true }
  }

  suspend fun clearProtectionRestartBlocked() {
    dataStore.edit { it.remove(restartBlockedKey) }
  }

  /** صحة كشف الفيديو القصير النهارده: اللي اتمنع، واللي عدّى من غير منع. */
  data class ShortFormHealth(val blockedToday: Int, val uncoveredToday: Int) {
    val detectionLooksBroken: Boolean get() = uncoveredToday > 0
  }

  val shortFormHealth: Flow<ShortFormHealth> =
    dataStore.data.map { preferences ->
      ShortFormHealth(
        blockedToday = dailyValue(preferences[shortFormBlocksKey]),
        uncoveredToday = dailyValue(preferences[shortFormUncoveredKey]),
      )
    }

  suspend fun recordShortFormBlock() = bumpDaily(shortFormBlocksKey)

  suspend fun recordShortFormUncovered() = bumpDaily(shortFormUncoveredKey)

  /** قيمة عدّاد اليوم من نص شكله `yyyy-MM-dd=count` — أي يوم قديم بيتشال. */
  private fun dailyValue(raw: String?): Int {
    val day = java.time.LocalDate.now().toString()
    return raw
      ?.lineSequence()
      ?.firstOrNull { it.startsWith("$day=") }
      ?.substringAfter('=')
      ?.toIntOrNull()
      ?: 0
  }

  private suspend fun bumpDaily(key: androidx.datastore.preferences.core.Preferences.Key<String>) {
    val day = java.time.LocalDate.now().toString()
    dataStore.edit { preferences ->
      val current = dailyValue(preferences[key])
      preferences[key] = "$day=${current + 1}"
    }
  }

  /**
   * يحجز تنبيه «فاضل شوية» لتطبيق في يوم واحد: أول نداء بس هو اللي بيرجع true.
   * المفتاح شكله `yyyy-MM-dd|package`، وأي مفتاح من يوم قديم بيتشال في نفس الكتابة.
   */
  suspend fun claimNearLimitWarning(key: String): Boolean {
    var claimed = false
    dataStore.edit { preferences ->
      val current = preferences[nearLimitWarnedKey].orEmpty()
      if (key in current) return@edit
      val day = key.substringBefore('|')
      claimed = true
      preferences[nearLimitWarnedKey] =
        current.filter { it.substringBefore('|') == day }.toSet() + key
    }
    return claimed
  }

  /** هل أنهى المستخدم شاشة الترحيب والصلاحيات؟ */
  val onboardingDone: Flow<Boolean> = dataStore.data.map { it[onboardingDoneKey] ?: false }

  /** هل وافق على رسالة الخصوصية والصلاحيات؟ (بتظهر مرة واحدة بس) */
  val privacyAccepted: Flow<Boolean> = dataStore.data.map { it[privacyAcceptedKey] ?: false }

  suspend fun setPrivacyAccepted(accepted: Boolean) {
    dataStore.edit { preferences -> preferences[privacyAcceptedKey] = accepted }
  }

  /** اسم المستخدم من شاشة الاستقبال (نص فارغ قبل إدخاله). */
  val userName: Flow<String> = dataStore.data.map { it[userNameKey].orEmpty() }

  /** سبب التقليل المختار (سؤال اختياري). */
  val goal: Flow<ReductionGoal?> = dataStore.data.map { ReductionGoal.fromKey(it[goalKey]) }

  /** أكتر وقت تمرير (سؤال اختياري). */
  val scrollWindow: Flow<ScrollWindow?> =
    dataStore.data.map { ScrollWindow.fromKey(it[scrollWindowKey]) }

  suspend fun setUserName(name: String) {
    dataStore.edit { preferences -> preferences[userNameKey] = name }
  }

  suspend fun setGoal(goal: ReductionGoal?) {
    dataStore.edit { preferences ->
      if (goal == null) preferences.remove(goalKey) else preferences[goalKey] = goal.key
    }
  }

  suspend fun setScrollWindow(window: ScrollWindow?) {
    dataStore.edit { preferences ->
      if (window == null) preferences.remove(scrollWindowKey)
      else preferences[scrollWindowKey] = window.key
    }
  }

  /** التطبيقات المراقَبة مع حدودها اليومية (FR-04). */
  val watchedApps: Flow<List<WatchedApp>> =
    dataStore.data.map { preferences ->
      WatchedAppCodec.decode(preferences[watchedAppsKey])
    }

  /** هل نعرض شاشة الاحتكاك كنافذة عائمة أم كإشعار (مفتاح الخطة البديلة FR-12). */
  val useOverlay: Flow<Boolean> = dataStore.data.map { it[useOverlayKey] ?: true }

  /** المظهر المختار: فاتح أو غامق أو حسب النظام (الافتراضي). */
  val themeMode: Flow<ThemeMode> = dataStore.data.map { ThemeMode.fromKey(it[themeModeKey]) }

  suspend fun setThemeMode(mode: ThemeMode) {
    dataStore.edit { preferences -> preferences[themeModeKey] = mode.key }
  }

  /** حجم الخط المختار (الافتراضي متوسط). */
  val fontScale: Flow<FontScale> = dataStore.data.map { FontScale.fromKey(it[fontScaleKey]) }

  val language: Flow<Language> = dataStore.data.map { Language.fromTag(it[languageKey]) }

  suspend fun setLanguage(language: Language) {
    dataStore.edit { preferences -> preferences[languageKey] = language.tag }
  }

  suspend fun setFontScale(scale: FontScale) {
    dataStore.edit { preferences -> preferences[fontScaleKey] = scale.key }
  }

  suspend fun setOnboardingDone(done: Boolean) {
    dataStore.edit { preferences -> preferences[onboardingDoneKey] = done }
  }

  suspend fun setWatchedApps(apps: List<WatchedApp>) {
    dataStore.edit { preferences ->
      preferences[watchedAppsKey] = WatchedAppCodec.encode(apps)
    }
  }

  /** هل حجب المواقع المخلة مفعّل؟ (إيقافه يحتاج رقمًا سريًا في الواجهة). */
  val blockSitesEnabled: Flow<Boolean> = dataStore.data.map { it[blockSitesKey] ?: true }

  /** هوايات المستخدم (سؤال الإعداد) — تُعرض كبدائل مفيدة في شاشة الاحتكاك. */
  val hobbies: Flow<List<String>> =
    dataStore.data.map { prefs ->
      HobbyCatalog.normalizeAll(appContext, prefs[hobbiesKey] ?: emptySet())
    }

  suspend fun setHobbies(hobbies: Collection<String>) {
    dataStore.edit { preferences ->
      preferences[hobbiesKey] =
        hobbies
          .map { HobbyCatalog.normalize(appContext, it.trim().take(HOBBY_MAX_CHARS)) }
          .filter { it.isNotEmpty() }
          .toSet()
    }
  }

  /**
   * عدد محاولات فتح المواقع المخلة اللي اتحجبت النهارده.
   * بيغذّي بند «الابتعاد عن المواقع الإباحية» في تقييم اليوم، ويتصفّر كل يوم.
   */
  val blockedAttemptsToday: Flow<Int> =
    dataStore.data.map { preferences ->
      val raw = preferences[blockedAttemptsKey] ?: return@map 0
      val day = todayKey()
      raw.lineSequence()
        .firstOrNull { it.startsWith("$day=") }
        ?.substringAfter('=')
        ?.toIntOrNull()
        ?: 0
    }

  suspend fun recordBlockedAttempt() {
    dataStore.edit { preferences ->
      val day = todayKey()
      val current = (preferences[blockedAttemptsKey] ?: "").lineSequence()
        .firstOrNull { it.startsWith("$day=") }
        ?.substringAfter('=')
        ?.toIntOrNull()
        ?: 0
      // نسجّل اليوم الحالي فقط: الأيام القديمة مش مستخدمة في أي حساب.
      preferences[blockedAttemptsKey] = "$day=${current + 1}"
    }
  }

  /** مواقع اختارها المستخدم بنفسه لتُحجب مع القائمة الجاهزة. */
  val userBlockedSites: Flow<Set<String>> =
    dataStore.data.map { it[userBlockedSitesKey] ?: emptySet() }

  suspend fun addBlockedSite(host: String) {
    dataStore.edit { preferences ->
      preferences[userBlockedSitesKey] = (preferences[userBlockedSitesKey] ?: emptySet()) + host
    }
  }

  suspend fun removeBlockedSite(host: String) {
    dataStore.edit { preferences ->
      preferences[userBlockedSitesKey] = (preferences[userBlockedSitesKey] ?: emptySet()) - host
    }
  }

  /** تطبيقات ممنوع عليها الشبكة (واي فاي وبيانات) عبر VpnService محلي. */
  val netBlockedApps: Flow<Set<String>> = dataStore.data.map { it[netBlockKey] ?: emptySet() }

  /** تطبيقات محظورة بالكامل: لا تفتح إلا بعد رقم سري. */
  val fullyBlockedApps: Flow<Set<String>> =
    dataStore.data.map { it[blockedAppsKey] ?: emptySet() }

  suspend fun setFullyBlockedApps(packages: Set<String>) {
    dataStore.edit { preferences ->
      preferences[blockedAppsKey] =
        packages.map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
  }

  /**
   * فترات الفتح المؤقت للتطبيقات المحظورة: package ← وقت الانتهاء.
   * الفتح بيتم بعد الرقم السري فقط، وبعد انتهاء المهلة يقفل التطبيق تاني.
   */
  val blockedAppUnlocks: Flow<Map<String, Long>> =
    dataStore.data.map { preferences ->
      val now = System.currentTimeMillis()
      decodeTimed(preferences[blockedAppUnlocksKey]).filterValues { it > now }
    }

  suspend fun unlockBlockedApp(
    packageName: String,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    val until = nowMillis + BLOCKED_APP_UNLOCK_MILLIS
    dataStore.edit { preferences ->
      val current = decodeTimed(preferences[blockedAppUnlocksKey]).filterValues { it > nowMillis }
      preferences[blockedAppUnlocksKey] = encodeTimed(current + (packageName to until))
    }
  }

  suspend fun setNetBlocked(packageName: String, blocked: Boolean) {
    dataStore.edit { preferences ->
      val current = preferences[netBlockKey] ?: emptySet()
      preferences[netBlockKey] =
        if (blocked) current + packageName else current - packageName
    }
  }

  /**
   * وضع الديتوكس: وقت نهايته (0 = مش شغّال).
   * التاريخ في المفتاح نفسه، فأي انتهاء طبيعي بيتقرأ كـ«غير شغّال» بدون كتابة.
   */
  val detoxEndsAt: Flow<Long> = dataStore.data.map { it[detoxEndsAtKey] ?: 0L }

  val detoxActive: Flow<Boolean> =
    detoxEndsAt.map { endsAt -> endsAt > System.currentTimeMillis() }

  suspend fun setDetoxEndsAt(endsAt: Long) {
    dataStore.edit { preferences ->
      if (endsAt <= 0L) preferences.remove(detoxEndsAtKey)
      else preferences[detoxEndsAtKey] = endsAt
    }
  }

  /** القفل الذكي: يفعل تلقائيًا لما المستخدم يكرر «كمّل» على نفس التطبيق. */
  val smartBlockEnabled: Flow<Boolean> = dataStore.data.map { it[smartBlockKey] ?: true }

  suspend fun setSmartBlockEnabled(enabled: Boolean) {
    dataStore.edit { preferences -> preferences[smartBlockKey] = enabled }
  }

  /** حماية النوم: قفل التطبيقات المراقَبة في نافذة الليل. */
  val sleepProtectionEnabled: Flow<Boolean> = dataStore.data.map { it[sleepProtectionKey] ?: false }

  suspend fun setSleepProtectionEnabled(enabled: Boolean) {
    dataStore.edit { preferences -> preferences[sleepProtectionKey] = enabled }
  }

  /** الحماية التكيفية: نافذة الحجب بتتغيّر حسب المحفّز اللي اتعلمه التطبيق. */
  val adaptiveProtectionEnabled: Flow<Boolean> =
    dataStore.data.map { it[adaptiveProtectionKey] ?: false }

  suspend fun setAdaptiveProtectionEnabled(enabled: Boolean) {
    dataStore.edit { preferences -> preferences[adaptiveProtectionKey] = enabled }
  }

  /** آخر يوم اتبعت فيه تنبيه خطر — تنبيه واحد كحد أقصى في اليوم. */
  suspend fun lastRiskAlertDate(): String? = dataStore.data.first()[riskAlertDateKey]

  suspend fun setRiskAlertDate(date: String) {
    dataStore.edit { preferences -> preferences[riskAlertDateKey] = date }
  }

  /** الفتح الطارئ: التطبيقات الضرورية (اتصال/رسائل) ما بتتقفلش أبدًا. */
  val emergencyUnlockEnabled: Flow<Boolean> = dataStore.data.map { it[emergencyUnlockKey] ?: true }

  suspend fun setEmergencyUnlockEnabled(enabled: Boolean) {
    dataStore.edit { preferences -> preferences[emergencyUnlockKey] = enabled }
  }

  /** فئات المواقع اللي المستخدم اختار حجبها (social/video/news/...). */
  val blockedSiteCategories: Flow<Set<String>> =
    dataStore.data.map { it[blockedCategoriesKey] ?: emptySet() }

  suspend fun setSiteCategoryBlocked(categoryId: String, blocked: Boolean) {
    dataStore.edit { preferences ->
      val current = preferences[blockedCategoriesKey] ?: emptySet()
      preferences[blockedCategoriesKey] =
        if (blocked) current + categoryId else current - categoryId
    }
  }

  /** أقفال ذكية نشطة: الحزمة ← وقت انتهاء القفل. */
  val smartLocks: Flow<Map<String, Long>> =
    dataStore.data.map { preferences -> decodeTimed(preferences[smartLocksKey]) }

  suspend fun setSmartLock(packageName: String, until: Long) {
    dataStore.edit { preferences ->
      val now = System.currentTimeMillis()
      val current = decodeTimed(preferences[smartLocksKey]).filterValues { it > now }
      preferences[smartLocksKey] = encodeTimed(current + (packageName to until))
    }
  }

  /** يزيد عدّاد «كمّل» النهارده للتطبيق ويرجع الجديد. */
  suspend fun recordSnooze(packageName: String): Int {
    val today = todayKey()
    var next = 0
    dataStore.edit { preferences ->
      val current = decodeCounts(preferences[snoozeCountsKey])
      val map = current.filterKeys { it.substringAfterLast('|') == today }.toMutableMap()
      val key = "$packageName|$today"
      next = (map[key] ?: 0) + 1
      map[key] = next
      preferences[snoozeCountsKey] =
        map.entries.joinToString(separator = "\n") { "${it.key}=${it.value}" }
    }
    return next
  }

  suspend fun snoozeCountToday(packageName: String): Int {
    val key = "$packageName|${todayKey()}"
    return decodeCounts(dataStore.data.first()[snoozeCountsKey])[key] ?: 0
  }

  /**
   * يسجّل «كمّل» ويقرر القفل الذكي في مكان واحد.
   * بعد تفعيل القفل نصفّر العدّاد: القفل نفسه هو الجزاء، وبعد انتهائه لازم
   * يبدأ المستخدم من جديد بدل ما يتقفل مع أول «كمّل» باقي اليوم.
   */
  suspend fun recordSnoozeDecision(packageName: String, smartEnabled: Boolean): Boolean {
    val count = recordSnooze(packageName)
    if (!ProtectionRules.shouldSmartLock(smartEnabled, count)) return false
    setSmartLock(packageName, System.currentTimeMillis() + ProtectionRules.SMART_LOCK_MILLIS)
    clearSnoozeCount(packageName)
    return true
  }

  private suspend fun clearSnoozeCount(packageName: String) {
    val today = todayKey()
    dataStore.edit { preferences ->
      val map = decodeCounts(preferences[snoozeCountsKey]).toMutableMap()
      map.remove("$packageName|$today")
      preferences[snoozeCountsKey] =
        map.entries.joinToString(separator = "\n") { "${it.key}=${it.value}" }
    }
  }

  private fun decodeTimed(raw: String?): Map<String, Long> =
    if (raw.isNullOrBlank()) emptyMap()
    else
      raw.lineSequence()
        .mapNotNull { line ->
          val separator = line.lastIndexOf('=')
          if (separator <= 0) return@mapNotNull null
          val until = line.substring(separator + 1).toLongOrNull() ?: return@mapNotNull null
          line.substring(0, separator) to until
        }
        .toMap()

  private fun encodeTimed(values: Map<String, Long>): String =
    values.entries.joinToString(separator = "\n") { "${it.key}=${it.value}" }

  private fun decodeCounts(raw: String?): Map<String, Int> =
    if (raw.isNullOrBlank()) emptyMap()
    else
      raw.lineSequence()
        .mapNotNull { line ->
          val separator = line.lastIndexOf('=')
          if (separator <= 0) return@mapNotNull null
          val count = line.substring(separator + 1).toIntOrNull() ?: return@mapNotNull null
          line.substring(0, separator) to count
        }
        .toMap()

  /** فلتر الإشعارات اللي كان مفعّل قبل الديتوكس — نرجّعه بعدين. */
  val dndRestoreFilter: Flow<Int?> = dataStore.data.map { it[dndRestoreKey] }

  suspend fun setDndRestoreFilter(filter: Int?) {
    dataStore.edit { preferences ->
      if (filter == null) preferences.remove(dndRestoreKey)
      else preferences[dndRestoreKey] = filter
    }
  }

  suspend fun setBlockSitesEnabled(enabled: Boolean) {
    dataStore.edit { preferences -> preferences[blockSitesKey] = enabled }
  }

  suspend fun setUseOverlay(enabled: Boolean) {
    dataStore.edit { preferences -> preferences[useOverlayKey] = enabled }
  }

  /**
   * حتى متى يُمنع ظهور الشاشة لهذا التطبيق (0 = لا إمهال).
   *
   * المفتاح يحمل تاريخ اليوم (FR-13): إمهال أمس لا يجب أن يُسكت شاشة اليوم،
   * وإلا صار التطبيق صامتًا كل ليلة بعد تجاوز العرض.
   */
  suspend fun snoozeUntil(packageName: String): Long {
    val raw = dataStore.data.first()[snoozesKey]
    return decodeSnoozes(raw)[snoozeKey(packageName, todayKey())] ?: 0L
  }

  /** يسجّل "كمّل" لمدة الإمهال (افتراضي 10 دقائق) تحت تاريخ اليوم. */
  suspend fun snoozeNow(packageName: String) {
    val minutes = dataStore.data.first()[snoozeMinutesKey] ?: DEFAULT_SNOOZE_MINUTES
    val until = System.currentTimeMillis() + minutes * 60_000L
    dataStore.edit { preferences ->
      val today = todayKey()
      val map =
        decodeSnoozes(preferences[snoozesKey])
          .filterKeys { it.substringAfterLast('|') == today }
          .toMutableMap()
      map[snoozeKey(packageName, today)] = until
      preferences[snoozesKey] =
        map.entries.joinToString(separator = "\n") { "${it.key}=${it.value}" }
    }
  }

  private fun snoozeKey(packageName: String, date: String) = "$packageName|$date"

  /** تاريخ ISO بأرقام لاتينية دائمًا: `String.format` يكتب أرقامًا عربية على جهاز عربي. */
  private fun todayKey(): String = LocalDate.now().toString()

  private fun decodeSnoozes(raw: String?): Map<String, Long> {
    if (raw.isNullOrBlank()) return emptyMap()
    return raw
      .lineSequence()
      .mapNotNull { line ->
        val separator = line.lastIndexOf('=')
        if (separator <= 0) return@mapNotNull null
        val until = line.substring(separator + 1).toLongOrNull() ?: return@mapNotNull null
        line.substring(0, separator) to until
      }
      .toMap()
  }

  // -------------------------------------------------- التحكم في فتح التطبيقات

  /** المفتاح الرئيسي للميزة: لو مقفول ما فيش عدّ ولا انتظار. */
  val openLimitEnabled: Flow<Boolean> = dataStore.data.map { it[openLimitEnabledKey] ?: false }

  /** الحد اليومي لكل تطبيق (حزمة ← عدد الفتحات). */
  val openLimits: Flow<Map<String, Int>> =
    dataStore.data.map { OpenLimitRules.decodeLimits(it[openLimitsKey]) }

  val openLimitInitialSeconds: Flow<Int> =
    dataStore.data.map { it[openLimitInitialKey] ?: OpenLimitRules.DEFAULT_INITIAL_SECONDS }

  val openLimitMultiplier: Flow<Double> =
    dataStore.data.map {
      (it[openLimitMultiplierKey] ?: OpenLimitRules.DEFAULT_MULTIPLIER.toString())
        .toDoubleOrNull()
        ?.takeIf { value -> value >= 1.0 }
        ?: OpenLimitRules.DEFAULT_MULTIPLIER
    }

  val openLimitMaxSeconds: Flow<Int> =
    dataStore.data.map { it[openLimitMaxKey] ?: OpenLimitRules.DEFAULT_MAX_SECONDS }

  val openLimitProgressive: Flow<Boolean> =
    dataStore.data.map { it[openLimitProgressiveKey] ?: true }

  /** عدّ الفتحات النهارده لكل تطبيق — يتصفّر تلقائيًا مع تغيّر تاريخ اليوم. */
  val openLimitCountsToday: Flow<Map<String, Int>> =
    dataStore.data.map { OpenLimitRules.dailyCounts(it[openLimitCountsKey]) }

  /** عدد المرات اللي استهلكت الحد النهارده (بتحدّد مدة الانتظار التالية). */
  val openLimitAttemptsToday: Flow<Map<String, Int>> =
    dataStore.data.map { OpenLimitRules.dailyCounts(it[openLimitAttemptsKey]) }

  suspend fun openLimitSettings(): OpenLimitSettings {
    val prefs = dataStore.data.first()
    return OpenLimitSettings(
      enabled = prefs[openLimitEnabledKey] ?: false,
      limits = OpenLimitRules.decodeLimits(prefs[openLimitsKey]),
      initialSeconds = prefs[openLimitInitialKey] ?: OpenLimitRules.DEFAULT_INITIAL_SECONDS,
      multiplier =
        (prefs[openLimitMultiplierKey] ?: OpenLimitRules.DEFAULT_MULTIPLIER.toString())
          .toDoubleOrNull()
          ?.takeIf { value -> value >= 1.0 }
          ?: OpenLimitRules.DEFAULT_MULTIPLIER,
      maxSeconds = prefs[openLimitMaxKey] ?: OpenLimitRules.DEFAULT_MAX_SECONDS,
      progressive = prefs[openLimitProgressiveKey] ?: true,
    )
  }

  suspend fun setOpenLimitEnabled(enabled: Boolean) {
    dataStore.edit { preferences -> preferences[openLimitEnabledKey] = enabled }
  }

  /** حد تطبيق واحد؛ القيمة null تشيله من الميزة. */
  suspend fun setOpenLimit(packageName: String, limit: Int?) {
    dataStore.edit { preferences ->
      val current = OpenLimitRules.decodeLimits(preferences[openLimitsKey]).toMutableMap()
      if (limit == null) current.remove(packageName)
      else
        current[packageName] =
          limit.coerceIn(OpenLimitRules.MIN_LIMIT, OpenLimitRules.MAX_LIMIT)
      preferences[openLimitsKey] = OpenLimitRules.encodeLimits(current)
      // تطبيق خرج من الميزة ما يفضلش واخد عدّاد قديم.
      if (limit == null) {
        val day = OpenLimitRules.dayKey()
        preferences[openLimitCountsKey] =
          OpenLimitRules.clearDaily(preferences[openLimitCountsKey], packageName, day)
        preferences[openLimitAttemptsKey] =
          OpenLimitRules.clearDaily(preferences[openLimitAttemptsKey], packageName, day)
      }
    }
  }

  suspend fun setOpenLimitInitialSeconds(seconds: Int) {
    dataStore.edit { preferences ->
      preferences[openLimitInitialKey] =
        seconds.coerceIn(OpenLimitRules.MIN_LIMIT, OpenLimitRules.MAX_CHOICES.last())
    }
  }

  suspend fun setOpenLimitMultiplier(multiplier: Double) {
    dataStore.edit { preferences ->
      preferences[openLimitMultiplierKey] = multiplier.coerceAtLeast(1.0).toString()
    }
  }

  suspend fun setOpenLimitMaxSeconds(seconds: Int) {
    dataStore.edit { preferences ->
      preferences[openLimitMaxKey] = seconds.coerceAtLeast(OpenLimitRules.MIN_LIMIT)
    }
  }

  suspend fun setOpenLimitProgressive(enabled: Boolean) {
    dataStore.edit { preferences -> preferences[openLimitProgressiveKey] = enabled }
  }

  /** يحتسب فتحة جديدة للتطبيق النهارده ويرجع العدد الجديد. */
  suspend fun recordOpenLimitOpen(packageName: String): Int {
    var next = 0
    dataStore.edit { preferences ->
      val (encoded, count) =
        OpenLimitRules.bumpDaily(preferences[openLimitCountsKey], packageName)
      next = count
      preferences[openLimitCountsKey] = encoded
    }
    return next
  }

  /** يحتسب محاولة زيادة (بعد استهلاك الحد) ويرجع رقمها — عليها تُحسب مدة الانتظار. */
  suspend fun recordOpenLimitAttempt(packageName: String): Int {
    var next = 0
    dataStore.edit { preferences ->
      val (encoded, count) =
        OpenLimitRules.bumpDaily(preferences[openLimitAttemptsKey], packageName)
      next = count
      preferences[openLimitAttemptsKey] = encoded
    }
    return next
  }

  // ------------------------------------------------------------ البيئة الرقمية

  val shortFormShieldEnabled: Flow<Boolean> =
    dataStore.data.map { it[shortFormShieldKey] ?: false }

  suspend fun setShortFormShieldEnabled(enabled: Boolean) {
    dataStore.edit { it[shortFormShieldKey] = enabled }
  }

  val scrollInterruptionEnabled: Flow<Boolean> =
    dataStore.data.map { it[scrollInterruptionKey] ?: false }

  val scrollInterruptionMinutes: Flow<Int> =
    dataStore.data.map { it[scrollInterruptionLimitKey] ?: 8 }

  suspend fun setScrollInterruptionEnabled(enabled: Boolean) {
    dataStore.edit { it[scrollInterruptionKey] = enabled }
  }

  suspend fun setScrollInterruptionMinutes(minutes: Int) {
    dataStore.edit { it[scrollInterruptionLimitKey] = minutes.coerceIn(1, 60) }
  }

  val notificationDigestEnabled: Flow<Boolean> =
    dataStore.data.map { it[digestEnabledKey] ?: false }

  /** ساعات إرسال ملخص الإشعارات — افتراضيًا الظهر والسادسة مساءً. */
  val notificationDigestHours: Flow<Set<Int>> =
    dataStore.data.map { preferences ->
      (preferences[digestHoursKey] ?: "12,18")
        .split(',')
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it in 0..23 }
        .toSet()
    }

  suspend fun setNotificationDigestEnabled(enabled: Boolean) {
    dataStore.edit { it[digestEnabledKey] = enabled }
  }

  suspend fun setNotificationDigestHours(hours: Set<Int>) {
    dataStore.edit { it[digestHoursKey] = hours.sorted().joinToString(",") }
  }

  val notificationDigestLastKey: Flow<String?> =
    dataStore.data.map { it[digestLastKey] }

  suspend fun setNotificationDigestLastKey(key: String) {
    dataStore.edit { it[digestLastKey] = key }
  }

  val contextBlockingEnabled: Flow<Boolean> =
    dataStore.data.map { it[contextBlockingKey] ?: false }

  val contextMode: Flow<ContextMode> =
    dataStore.data.map { ContextMode.fromId(it[contextModeKey]) }

  suspend fun setContextBlockingEnabled(enabled: Boolean) {
    dataStore.edit { it[contextBlockingKey] = enabled }
  }

  suspend fun setContextMode(mode: ContextMode) {
    dataStore.edit { it[contextModeKey] = mode.id }
  }

  /** التطبيقات المفيدة اللي تظهر في المشغّل البديل. */
  val launcherApps: Flow<Set<String>> =
    dataStore.data.map { (it[launcherAppsKey] ?: emptySet()).filter { pkg -> pkg.isNotBlank() }.toSet() }

  suspend fun setLauncherApps(packages: Set<String>) {
    dataStore.edit { preferences ->
      preferences[launcherAppsKey] =
        packages.map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
  }

  suspend fun toggleLauncherApp(packageName: String, selected: Boolean) {
    dataStore.edit { preferences ->
      val current = preferences[launcherAppsKey] ?: emptySet()
      preferences[launcherAppsKey] =
        if (selected) current + packageName else current - packageName
    }
  }

  companion object {
    const val DEFAULT_SNOOZE_MINUTES = 10
    const val BLOCKED_APP_UNLOCK_MILLIS = 5 * 60_000L
    private const val HOBBY_MAX_CHARS = 40

    /**
     * يحوّل أي نص يكتبه المستخدم إلى نطاق نقي: يشيل https:// وwww. والمسار.
     * يرجع null لو النص مش نطاق صالح.
     */
    fun normalizeSite(raw: String): String? {
      var text = raw.trim().lowercase()
      text = text.removePrefix("https://").removePrefix("http://")
      text = text.substringBefore('/').substringBefore('?').substringBefore('#')
      text = text.removePrefix("www.").trim().trimEnd('.')
      if (text.isEmpty() || text.any { it.isWhitespace() }) return null
      if (!text.contains('.')) return null
      if (!SITE_REGEX.matches(text)) return null
      return text
    }

    private val SITE_REGEX = Regex("^[a-z0-9][a-z0-9.-]*\\.[a-z]{2,}$")
  }
}
