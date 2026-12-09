package com.pausely.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import com.pausely.app.data.AppLocale
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pausely.app.util.notifyIfPermitted
import androidx.core.content.ContextCompat
import com.pausely.app.MainActivity
import com.pausely.app.R
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.AdvancedProtectionRules
import com.pausely.app.data.AlternativesRepository
import com.pausely.app.data.BehaviorInsightsRepository
import com.pausely.app.data.BehaviorRules
import com.pausely.app.data.ContextMode
import com.pausely.app.data.HobbyCatalog
import com.pausely.app.data.DigitalEnvironmentRules
import com.pausely.app.data.FrictionEvent
import com.pausely.app.data.FrictionLogRepository
import com.pausely.app.data.FrictionOutcome
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.UrgeReason
import com.pausely.app.data.UrgeReasonRepository
import com.pausely.app.data.NotificationDigestRepository
import com.pausely.app.data.OpenLimitRules
import com.pausely.app.data.OpenLimitSettings
import com.pausely.app.data.ProtectionRules
import com.pausely.app.data.ReductionGoal
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.UsageRepository
import com.pausely.app.data.UsefulActivities
import com.pausely.app.data.WatchedApp
import com.pausely.app.receiver.TodayWidgetProvider
import com.pausely.app.security.TamperMonitor
import com.pausely.app.util.Permissions
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * المراقبة الخلفية (FR-06): خدمة أمامية بحلقة كل 5 ثوانٍ.
 *
 * قواعد أساسية محفوظة هنا عن قصد:
 * - الحلقة تتوقف فعليًا عندما تكون الشاشة مطفأة (البطارية).
 * - نافذة واحدة فقط في أي لحظة، ولا نافذة أثناء "إمهال".
 * - كل القراءات من النظام وقت الحاجة، لا حالة مخزّنة (صلاحية قد تُسحب).
 */
class MonitorService : Service() {

  /** سياق بلغة الواجهة الحالية — الخدمة بتفضل شغالة بعد تغيير اللغة. */
  private val ui: Context get() = AppLocale.localized(this)
  /** الإشعارات والنوافذ العائمة بتتكتب بلغة التطبيق المختارة، مش بلغة الجهاز. */
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.localized(newBase))
  }


  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  /** إشعارات الخدمة وقنواتها (الدائم وتنبيه اقتراب الحد). */
  private val notifications by lazy { MonitorNotifications(this, ui) }

  /** النوافذ والإشعارات التابعة للمحرّك (احتكاك/ديتوكس/أقفال/حد الفتح). */
  private lateinit var overlays: OverlayCoordinator

  private lateinit var settings: SettingsRepository
  private lateinit var usageRepository: UsageRepository
  private lateinit var appsRepository: InstalledAppsRepository
  private lateinit var alternativesRepository: AlternativesRepository
  private lateinit var frictionLog: FrictionLogRepository
  private lateinit var urgeReasons: UrgeReasonRepository
  private lateinit var behaviorRepository: BehaviorInsightsRepository
  private lateinit var riskNotifier: RiskAlertNotifier
  private lateinit var powerManager: PowerManager


  @Volatile private var smartLocks: Map<String, Long> = emptyMap()
  @Volatile private var smartBlockEnabled: Boolean = true
  @Volatile private var sleepProtection: Boolean = false
  @Volatile private var adaptiveProtection: Boolean = false
  @Volatile private var adaptiveWindow: BehaviorRules.Window? = null
  @Volatile private var emergencyUnlock: Boolean = true
  @Volatile private var emergencyUntil: Long = 0L
  private var emergencyPackages: Set<String> = emptySet()

  // البيئة الرقمية: كل القيم من إعدادات محلية، والمراقبة نفسها بلا GPS/شبكة.
  @Volatile private var scrollInterruption: Boolean = false
  @Volatile private var scrollInterruptionMinutes: Int = 8
  @Volatile private var contextBlocking: Boolean = false
  @Volatile private var contextMode: ContextMode = ContextMode.Off

  @Volatile private var digestEnabled: Boolean = false
  @Volatile private var digestHours: Set<Int> = emptySet()
  @Volatile private var digestLastKey: String? = null
  private lateinit var digestRepository: NotificationDigestRepository
  private lateinit var digestNotifier: NotificationDigestNotifier
  private var lastDigestCheck = 0L

  // اعتراض التمرير اللانهائي: حارس واحد بعدّاد ووقفة مربوطة بالتطبيق.
  // منع الشورتس/الريلز بقى على مستوى المحتوى في خدمة الوصول (BrowserWatchService).
  private val scrollGate = SessionPauseGate()
  private var contextGuardUntil: Long = 0L

  @Volatile private var watched: List<WatchedApp> = emptyList()
  @Volatile private var fullyBlockedApps: Set<String> = emptySet()
  @Volatile private var blockedAppUnlocks: Map<String, Long> = emptyMap()
  @Volatile private var useOverlay: Boolean = true
  @Volatile private var goal: ReductionGoal? = null
  @Volatile private var pinSet: Boolean = false

  /** هوايات المستخدم من أسئلة الإعداد — بتدخل في بدائل شاشة الاحتكاك. */
  @Volatile private var hobbies: List<String> = emptyList()

  // التحكم في فتح التطبيقات: حدود يومية + انتظار تدريجي بعد استهلاك الحد.
  @Volatile private var openLimitEnabled = false
  @Volatile private var openLimits: Map<String, Int> = emptyMap()
  @Volatile private var openLimitInitial = OpenLimitRules.DEFAULT_INITIAL_SECONDS
  @Volatile private var openLimitMultiplier = OpenLimitRules.DEFAULT_MULTIPLIER
  @Volatile private var openLimitMax = OpenLimitRules.DEFAULT_MAX_SECONDS
  @Volatile private var openLimitProgressive = true
  @Volatile private var openCounts: Map<String, Int> = emptyMap()
  /** التطبيق اللي اتحسب عليه الحد في الجلسة الحالية — مرة واحدة لكل دخول. */
  private var openLimitSessionPackage: String? = null
  @Volatile private var openAttempts: Map<String, Int> = emptyMap()
  private var loopStarted = false
  private var behaviorLoopStarted = false
  private var notificationText: String? = null

  /** آخر تطبيق أمامي معروف، ومؤشر الأحداث الذي وصلنا إليه. */
  private var currentForeground: String? = null
  private var eventCursor: Long = System.currentTimeMillis() - INITIAL_LOOKBACK_MILLIS

  /**
   * فتحنا شاشة القفل عشان «كمّل»؟
   * بدون ده شاشة الاحتكاك كانت ترجع تظهر فوق حوار الباسورد نفسه، فيلف المستخدم
   * بين الشاشتين ولا يقدر يكمّل. النافذة بتتساب مفتوحة لحد ما الباسورد يتأكد
   * (أو تنتهي المهلة).
   */
  @Volatile private var unlockRequestedAt: Long = 0L

  /** التطبيق اللي فتحنا له شاشة الباسورد — المهلة لا تتسرّب لتطبيق آخر. */
  @Volatile private var unlockPackage: String? = null

  /** وقت نهاية وضع الديتوكس (0 = متوقف). */
  @Volatile private var detoxUntil: Long = 0L
  private var dndSynced = false

  override fun onCreate() {
    super.onCreate()
    initRepositories()
    observeSettings()
    emergencyPackages = EmergencyApps.packages(this)
    scope.launch {
      AdvancedProtectionRepository(this@MonitorService).emergencyUntil.collect { until ->
        emergencyUntil = until
        if (AdvancedProtectionRules.emergencyActive(until)) {
          overlays.hideGuard()
          overlays.hideFriction()
        }
      }
    }
    // null = لسه بنقرأ الحالة؛ نتعامل معاها كقفل احتياطي لحد ما نوصل لقيمة مؤكدة.
    scope.launch { SecurityRepository(this@MonitorService).pinIsSet.collect { pinSet = it ?: true } }
  }

  /** كل الريبوهات والخدمات اللي المحرّك بيعتمد عليها. */
  private fun initRepositories() {
    settings = SettingsRepository(this)
    // الخدمة رجعت تشتغل: أي «النظام منع الإرجاع التلقائي» قديم بقى مش صحيح،
    // ولو سيبناها كانت البطاقة تفضل تقول إن النظام رافض وهي شغالة.
    scope.launch { runCatching { settings.clearProtectionRestartBlocked() } }
    usageRepository = UsageRepository(this)
    appsRepository = InstalledAppsRepository(this)
    alternativesRepository = AlternativesRepository(this)
    frictionLog = FrictionLogRepository(this)
    urgeReasons = UrgeReasonRepository(this)
    behaviorRepository = BehaviorInsightsRepository(this)
    riskNotifier = RiskAlertNotifier(this)
    digestRepository = NotificationDigestRepository(this)
    digestNotifier = NotificationDigestNotifier(this)
    powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
    overlays =
      OverlayCoordinator(
        context = this,
        ui = ui,
        deps =
          OverlayDeps(
            apps = appsRepository,
            settings = settings,
            frictionLog = frictionLog,
            urgeReasons = urgeReasons,
            alternatives = alternativesRepository,
            scope = scope,
            useOverlay = { useOverlay },
            goal = { goal },
            pinSet = { pinSet },
            hobbies = { hobbies },
            smartBlockEnabled = { smartBlockEnabled },
            openLimitEnabled = { openLimitEnabled },
            openLimits = { openLimits },
            openCounts = { openCounts },
            openAttempts = { openAttempts },
            openLimitSettings = {
              OpenLimitSettings(
                enabled = true,
                limits = openLimits,
                initialSeconds = openLimitInitial,
                multiplier = openLimitMultiplier,
                maxSeconds = openLimitMax,
                progressive = openLimitProgressive,
              )
            },
            onContinueUnlock = { packageName -> requestContinueUnlock(packageName) },
            onBlockedUnlock = { packageName -> requestBlockedAppUnlock(packageName) },
            goHome = { goHome() },
          ),
      )
    // إشعار حماية من تشغيل سابق (العملية اتقتلت قبل إلغائه) ما يفضلش معلّقًا.
    NotificationGuardPresenter.cancelStale(this)
  }

  /** متابعة إعدادات المستخدم: کل تغيير بيوصل للمحرّك فورًا. */
  private fun observeSettings() {
    scope.launch { settings.watchedApps.collect { watched = it } }
    scope.launch { settings.fullyBlockedApps.collect { fullyBlockedApps = it } }
    scope.launch { settings.blockedAppUnlocks.collect { blockedAppUnlocks = it } }
    scope.launch {
      settings.useOverlay.collect { value ->
        useOverlay = value
        // تغيير طريقة التدخل من الإعدادات يجب أن يُسقط المقدّم القديم فورًا.
        overlays.onInterventionModeChanged()
      }
    }
    scope.launch { settings.goal.collect { goal = it } }
    scope.launch { settings.hobbies.collect { hobbies = it } }
    scope.launch { settings.openLimitEnabled.collect { openLimitEnabled = it } }
    scope.launch { settings.openLimits.collect { openLimits = it } }
    scope.launch { settings.openLimitInitialSeconds.collect { openLimitInitial = it } }
    scope.launch { settings.openLimitMultiplier.collect { openLimitMultiplier = it } }
    scope.launch { settings.openLimitMaxSeconds.collect { openLimitMax = it } }
    scope.launch { settings.openLimitProgressive.collect { openLimitProgressive = it } }
    scope.launch { settings.openLimitCountsToday.collect { openCounts = it } }
    scope.launch { settings.openLimitAttemptsToday.collect { openAttempts = it } }
    scope.launch { settings.detoxEndsAt.collect { detoxUntil = it } }
    scope.launch { settings.smartLocks.collect { smartLocks = it } }
    scope.launch { settings.smartBlockEnabled.collect { smartBlockEnabled = it } }
    scope.launch { settings.sleepProtectionEnabled.collect { sleepProtection = it } }
    scope.launch {
      settings.adaptiveProtectionEnabled.collect { enabled ->
        adaptiveProtection = enabled
        if (!enabled) overlays.hideAdaptiveGuard()
        if (enabled) runCatching { refreshBehavior() }
      }
    }
    scope.launch { settings.emergencyUnlockEnabled.collect { emergencyUnlock = it } }
    scope.launch { settings.scrollInterruptionEnabled.collect { scrollInterruption = it } }
    scope.launch { settings.scrollInterruptionMinutes.collect { scrollInterruptionMinutes = it } }
    scope.launch { settings.contextBlockingEnabled.collect { contextBlocking = it } }
    scope.launch { settings.contextMode.collect { contextMode = it } }
    scope.launch {
      settings.notificationDigestEnabled.collect { enabled ->
        digestEnabled = enabled
        // إيقاف الميزة يمسح أي محتوى إشعارات كان متجمّعًا.
        if (!enabled) runCatching { digestRepository.clear() }
      }
    }
    scope.launch { settings.notificationDigestHours.collect { digestHours = it } }
    scope.launch { settings.notificationDigestLastKey.collect { digestLastKey = it } }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_CLEAR_UNLOCK_GUARD) {
      // المستخدم قفل حوار الباسورد بدون ما يكمّل: نلغي الإمهال فورًا، وإلا
      // صار «كمّل ← إلغاء» وسيلة لخمس دقايق استخدام مجاني.
      unlockRequestedAt = 0L
      unlockPackage = null
      return START_STICKY
    }
    if (intent?.action == MonitorNotifications.ACTION_STOP) {
      stopSelf()
      return START_NOT_STICKY
    }
    running = true
    startAsForeground()
    if (!loopStarted) {
      loopStarted = true
      scope.launch { monitorLoop() }
    }
    if (!behaviorLoopStarted) {
      behaviorLoopStarted = true
      scope.launch { behaviorLoop() }
    }
    return START_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  /**
   * المستخدم شال التطبيق من «الأخيرة» (أو النظام قتله): بنجدول رجوع سريع
   * للخدمة. من غير كده الحماية كانت بتقف بصمت لحد ما يفتح التطبيق تاني.
   */
  override fun onTaskRemoved(rootIntent: Intent?) {
    ProtectionWatchdog.scheduleRestart(this)
    super.onTaskRemoved(rootIntent)
  }

  override fun onDestroy() {
    running = false
    overlays.release()
    scope.cancel()
    super.onDestroy()
  }

  private suspend fun monitorLoop() {
    var ticks = 0
    while (currentCoroutineContext().isActive) {
      // النبضة بتتكتب من الفحص الناجح بس: لو `tick()` بيفشل باستمرار فالمراقبة
      // مش بتحمي فعلًا، والشاشة لازم تقول كده بدل ما تفضل خضراء.
      runCatching { tick() }
        .onSuccess { markHeartbeat() }
        .onFailure { Log.e(TAG, "فشل فحص المراقبة", it) }
      ticks++
      if (ticks % TAMPER_CHECK_TICKS == 0) {
        runCatching { TamperMonitor.check(this) }
          .onFailure { Log.e(TAG, "فشل فحص التلاعب", it) }
      }
      if (ticks % NOTIFICATION_REFRESH_TICKS == 0) {
        runCatching { refreshMonitoringNotification() }
          .onFailure { Log.e(TAG, "تعذّر تحديث الإشعار الدائم", it) }
      }
      delay(nextDelayMillis())
    }
  }

  /**
   * آخر نبضة حياة اتكتبت — منع كتابة DataStore مع كل نبضة فحص (كل ٥ ثوانٍ).
   * وقت استيقاظ زي اللي بيتحفظ، عشان النوم العميق ما يخليش أول نبضة بعد
   * الصحيان تتحسب «متأخرة» من غير ما تكون.
   */
  private var lastHeartbeat = 0L

  /**
   * يسجّل أن المراقبة فحصت فعلًا، فتقرأ الواجهة حالة حقيقية بدل الاعتماد على
   * تنفيذ منبّه قد يتأجّل ساعات وهو ما يجعل الحماية تبدو متوقفة.
   */
  private suspend fun markHeartbeat() {
    val now = SystemClock.uptimeMillis()
    if (now - lastHeartbeat < PROTECTION_HEARTBEAT_MILLIS) return
    lastHeartbeat = now
    runCatching { settings.markProtectionCheck() }
      .onFailure { Log.w(TAG, "تعذّر تسجيل نبضة الحماية", it) }
  }

  /**
   * فاصل النبضة حسب الحالة: تطبيق محظور بالكامل = ثانية (فرصة صغيرة للتفاعل
   * قبل شاشة القفل)، الفحص العادي = ٥ ثواني، والشاشة مطفية = دقيقة كاملة.
   * `tick` بيرجع فورًا والشاشة مطفية، فكانت الحلقة تصحّي المعالج ٧٢٠ مرة في
   * الساعة من غير أي فحص مفيد — ده كان استهلاك بطارية بلا مقابل.
   */
  private fun nextDelayMillis(): Long =
    when {
      !powerManager.isInteractive -> SCREEN_OFF_TICK_MILLIS
      fullyBlockedApps.isNotEmpty() -> BLOCKED_TICK_MILLIS
      else -> TICK_MILLIS
    }

  /**
   * تعلّم السلوك مرة عند التشغيل وكل ٣ ساعات: يحدّث نافذة الحماية التكيفية
   * ويبعت تنبيه خطر واحد كحد أقصى في اليوم.
   */
  private suspend fun behaviorLoop() {
    delay(BEHAVIOR_INITIAL_DELAY_MILLIS)
    while (currentCoroutineContext().isActive) {
      runCatching { refreshBehavior() }
        .onFailure { Log.e(TAG, "تعذّر تحليل السلوك", it) }
      delay(BEHAVIOR_REFRESH_MILLIS)
    }
  }

  private suspend fun refreshBehavior() {
    val data = behaviorRepository.load()
    adaptiveWindow = data.adaptiveWindow
    if (
      Permissions.hasNotifications(this) &&
        NotificationManagerCompat.from(this).areNotificationsEnabled()
    ) {
      val today = LocalDate.now().toString()
      if (
        BehaviorRules.shouldSendRiskAlert(
          hasData = data.hasData,
          risk = data.risk,
          lastAlertDate = settings.lastRiskAlertDate(),
          today = today,
        )
      ) {
        riskNotifier.show(data.risk.score)
        settings.setRiskAlertDate(today)
      }
    }
  }

  /** يجعل الإشعار الدائم يقول مجموع دقائق اليوم بدل جملة ثابتة (FR-06). */
  private suspend fun refreshMonitoringNotification() {
    val packages = watched.map { it.packageName }.toSet()
    if (packages.isEmpty()) return
    val totalMinutes =
      (usageRepository.todayUsageByPackage(packages).values.sum() / 60_000L).toInt()
    val text =
      if (totalMinutes <= 0) ui.getString(R.string.notification_monitoring_text)
      else ui.getString(R.string.notification_today_minutes, totalMinutes)
    if (text == notificationText) return
    notificationText = text
    notifyIfPermitted(this, MonitorNotifications.NOTIFICATION_ID, notifications.build(text))
    // الودجت بيقرأ نفس الأرقام، فأي تغيير في الدقايق لازم يظهر عليه فورًا.
    TodayWidgetProvider.update(this)
  }

  private suspend fun tick() {
    if (!powerManager.isInteractive) return
    runCatching { maybeSendDigest() }
      .onFailure { Log.w(TAG, "تعذّر إرسال ملخص الإشعارات", it) }

    val detoxOn = syncDetox()
    if (hasNothingToGuard()) {
      overlays.hideGuard()
      return
    }
    if (!Permissions.hasUsageAccess(this)) return

    updateForeground()
    if (inUnlockGrace()) return
    val foreground =
      currentForeground
        ?: run {
          overlays.hideGuard()
          overlays.hideOpenLimit()
          overlays.hideFriction()
          openLimitSessionPackage = null
          overlays.resetOpenLimitHandled()
          return
        }

    // تطبيق جديد في المقدمة = جلسة جديدة: الحد اليومي بيتحسب مرة واحدة لكل دخول،
    // وباقي النبضات (كل ٥ ثوانٍ) ما بتحسبش فتحات إضافية.
    if (foreground != openLimitSessionPackage) {
      overlays.hideOpenLimit()
      openLimitSessionPackage = foreground
      overlays.resetOpenLimitHandled()
    }

    // شاشة الاحتكاك بتاعة التطبيق اللي فاتت تنزل أول ما المقدمة تتغيّر: من غير
    // كده بتفضل فوق التطبيق الجديد بنص «مرة رقم ٦» وبتتراكب مع انتظار حد الفتح.
    overlays.hideFrictionIfNotFor(foreground)

    val now = System.currentTimeMillis()
    if (handleHardBlocks(foreground, now)) return

    trackDigitalSessions(foreground, now)

    if (handleTimedBlocks(foreground, now)) return

    val watchedApp = watched.firstOrNull { it.packageName == foreground }
    if (watchedApp == null) {
      // خرج المستخدم من التطبيق المقفول: النافذة لازم تختفي معه.
      overlays.hideGuard()
      // تطبيق مش تحت حد وقت، لكن ممكن يكون تحت حد فتح يومي.
      overlays.checkOpenLimit(foreground)
      return
    }

    if (handleLearnedBlocks(foreground, watchedApp, detoxOn, now)) return

    // حد الفتح اليومي أسبق من حد الوقت: حتى لو المستخدم لسه في حدود دقايقه،
    // بعد ما مرات الفتح تخلص لازم يستني قبل ما يدخل.
    if (overlays.checkOpenLimit(foreground)) return

    maybeShowFriction(foreground = foreground, watchedApp = watchedApp, now = now)
  }

  /** التجاوز الطارئ والحظر الكامل — أعلى أولوية من أي حد استخدام. */
  private fun handleHardBlocks(foreground: String, now: Long): Boolean {
    // التجاوز الطارئ بيوقف كل أقفال الحماية مؤقتًا، مع استمرار جمع الاستخدام.
    if (AdvancedProtectionRules.emergencyActive(emergencyUntil)) {
      overlays.hideGuard()
      overlays.hideOpenLimit()
      overlays.hideFriction()
      resetDigitalSessions()
      return true
    }

    // الفتح الطارئ: تطبيقات الاتصال/الرسائل الضرورية لا تُقفل أبدًا.
    if (emergencyUnlock && foreground in emergencyPackages) {
      overlays.hideGuard()
      overlays.hideOpenLimit()
      resetDigitalSessions()
      return true
    }

    // الحظر الكامل قبل أي حد استخدام أو قفل آخر: التطبيق لا يُفتح إلا برقم سري،
    // وبعد الفتح المؤقت تنتهي المهلة ويرجع القفل تلقائيًا.
    if (foreground in fullyBlockedApps && (blockedAppUnlocks[foreground] ?: 0L) <= now) {
      resetDigitalSessions()
      overlays.hideFriction()
      overlays.showAppBlock(foreground)
      return true
    }
    return false
  }

  /** يزامن قفل الإشعارات مع الديتوكس، ويرجّع حالة الديتوكس دلوقتي. */
  private fun syncDetox(): Boolean {
    val detoxOn = detoxUntil > System.currentTimeMillis()
    // تقليل الإشعارات يتزامن مع بداية/نهاية الديتوكس حتى لو التطبيق في الخلفية.
    if (detoxOn != dndSynced) {
      DetoxDnd.sync(this, detoxOn)
      dndSynced = detoxOn
    }
    // الديتوكس أسبق من تدخّل الحدود: لو فيه إشعار/نافذة احتكاك قديمة ظاهرة نقفلها،
    // وإلا بترجع الحلقة من السطر اللي تحت وما بيعرضش الديتوكس أبدًا في وضع «إشعار فقط».
    if (detoxOn) overlays.hideFrictionIfShowing()
    if (!detoxOn) overlays.hideDetox()
    return detoxOn
  }

  /** مفيش حاجة نحميها أصلًا؟ */
  private fun hasNothingToGuard(): Boolean =
    watched.isEmpty() &&
      fullyBlockedApps.isEmpty() &&
      !scrollInterruption &&
      !contextBlocking

  /** لو فيه مهلة فتح مؤقت لسه شغالة على نفس التطبيق. */
  private fun inUnlockGrace(): Boolean {
    if (unlockRequestedAt == 0L) return false
    val sameApp = unlockPackage == null || unlockPackage == currentForeground
    if (sameApp && System.currentTimeMillis() - unlockRequestedAt < UNLOCK_GRACE_MILLIS) {
      return true
    }
    unlockRequestedAt = 0L
    unlockPackage = null
    return false
  }

  /** الوقفة الإجبارية، وقفل السياق اليدوي، وحد التمرير اللانهائي. */
  private fun handleTimedBlocks(foreground: String, now: Long): Boolean {
    // الوقفة الإجبارية: بتفضل مربوطة بالتطبيق لحد ما وقتها يخلص، وبتظهر تاني
    // فورًا لو المستخدم رجع له في النص — حتى لو قفل النافذة أو خرج للرئيسية.
    if (scrollGate.isPaused(foreground, now)) {
      overlays.hideFriction()
      overlays.showGuard(
        foreground,
        R.string.scroll_pause_overlay_title,
        scrollGate.pauseEndsAt,
        preferWindow = true,
      )
      return true
    }

    // السياق اليدوي: لا GPS ولا SSID — المستخدم هو اللي يختار «شغل/مواصلات/ليل».
    if (contextBlocking && DigitalEnvironmentRules.isContextBlocked(contextMode, foreground)) {
      if (contextGuardUntil <= now) contextGuardUntil = now + CONTEXT_GUARD_MILLIS
      overlays.hideFriction()
      overlays.showGuard(foreground, R.string.context_overlay_title, contextGuardUntil)
      return true
    }
    contextGuardUntil = 0L

    // تمرير لانهائي: أي تطبيق مشتت/متصفح بعد حد أطول.
    if (
      DigitalEnvironmentRules.isDistracting(foreground) &&
        DigitalEnvironmentRules.scrollLimitReached(
          scrollInterruption,
          scrollInterruptionMinutes,
          scrollGate.usedMillis,
        )
    ) {
      overlays.hideFriction()
      val endsAt = scrollGate.pause(foreground, now, DIGITAL_PAUSE_MILLIS)
      overlays.showGuard(foreground, R.string.scroll_pause_overlay_title, endsAt, preferWindow = true)
      return true
    }
    return false
  }

  /** الديتوكس، حماية النوم، النافذة المتعلَّمة، والقفل الذكي. */
  private fun handleLearnedBlocks(
    foreground: String,
    watchedApp: WatchedApp,
    detoxOn: Boolean,
    now: Long,
  ): Boolean {
    // الديتوكس أسبق من الحدود: كل التطبيقات المختارة مقفولة مهما كان استخدامها.
    if (detoxOn) {
      overlays.hideGuard()
      overlays.showDetox(watchedApp.packageName, detoxUntil)
      return true
    }

    // حماية النوم: نافذة ليلية تقفل التطبيقات المراقَبة.
    if (sleepProtection) {
      sleepWindowEnd(now)?.let { endsAt ->
        if (endsAt > now) {
          // قفل النوم/السلوك أسبق من شاشة الاحتكاك: لو فيه إشعار أو نافذة
          // احتكاك ظاهرة نقفلها، وإلا الحلقة كانت تفضل ترجع من الفحص ده.
          overlays.hideFriction()
          overlays.showGuard(watchedApp.packageName, R.string.sleep_overlay_title, endsAt)
          return true
        }
      }
    }

    // الحماية التكيفية: نافذة اتعلمها التحليل من تكرار الاستخدام الليلي/المفرط.
    val learnedWindow = adaptiveWindow
    if (
      learnedWindow != null &&
        BehaviorRules.shouldBlockAdaptive(adaptiveProtection, learnedWindow, LocalTime.now().hour)
    ) {
      overlays.hideFriction()
      overlays.showGuard(watchedApp.packageName, R.string.adaptive_overlay_title, learnedWindow.endAfter(now))
      return true
    }

    // القفل الذكي: اشتغل بعد تكرار «كمّل» المبرمج في نفس التطبيق.
    val smartUntil = smartLocks[foreground] ?: 0L
    if (smartBlockEnabled && smartUntil > now) {
      overlays.hideFriction()
      overlays.showGuard(watchedApp.packageName, R.string.smart_overlay_title, smartUntil)
      return true
    }
    overlays.hideGuard()
    return false
  }

  /** شاشة الاحتكاك عند تعدّي الحد اليومي للتطبيق. */
  private suspend fun maybeShowFriction(foreground: String, watchedApp: WatchedApp, now: Long) {
    // بعد ضمان مفيش قفل أعلى أولوية: نتحاشى إعادة عرض الاحتكاك كل نبضة.
    if (overlays.frictionShowing) return
    val usedMillis = usageRepository.todayUsageByPackage(setOf(foreground))[foreground] ?: 0L
    // تنبيه قبل الحد (٨٠٪): فرصة أخيرة يوقف بنفسه قبل ما الشاشة تظهر.
    runCatching { maybeWarnNearLimit(watchedApp, usedMillis) }
      .onFailure { Log.w(TAG, "تعذّر تنبيه قرب الحد", it) }
    if (usedMillis < watchedApp.limitMinutes * 60_000L) return
    if (now < settings.snoozeUntil(foreground)) return
    overlays.showFriction(watchedApp, usedMillis)
  }

  /** نهاية نافذة الليل الحالية، أو null لو إحنا خارجها. */
  private fun sleepWindowEnd(now: Long): Long? = ProtectionRules.sleepEnd(now)

  /** يراكم وقت اعتراض التمرير؛ وقت التطبيق وهو في الخلفية مش بيتحسب. */
  private fun trackDigitalSessions(foreground: String, now: Long) {
    scrollGate.track(foreground, now, DigitalEnvironmentRules.isDistracting(foreground))
  }

  /** ملخص واحد في كل ساعة مختارة، وبس لو فيه إشعارات مؤجلة. */
  private suspend fun maybeSendDigest() {
    if (!digestEnabled) return
    if (!Permissions.hasNotifications(this)) return
    if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return

    val now = System.currentTimeMillis()
    if (now - lastDigestCheck < DIGEST_CHECK_INTERVAL_MILLIS) return
    lastDigestCheck = now
    val hour = LocalTime.now().hour
    val dateKey = LocalDate.now().toString()
    if (
      !DigitalEnvironmentRules.digestDue(true, digestHours, hour, digestLastKey, dateKey)
    ) {
      return
    }
    val items = digestRepository.take()
    if (items.isEmpty()) return
    digestNotifier.show(items)
    val key = DigitalEnvironmentRules.digestKey(dateKey, hour)
    digestLastKey = key
    settings.setNotificationDigestLastKey(key)
  }

  private fun resetDigitalSessions() {
    scrollGate.reset()
    contextGuardUntil = 0L
  }

  /**
   * قفل واحد للخروج من التطبيق: نافذة لما تكون مسموحة ومختارة، وإلا إشعار.
   * تغيير السبب (نوم ↔ قفل ذكي) يعيد بناء العرض بالنص المناسب.
   */
  private fun updateForeground() {
    val now = System.currentTimeMillis()
    val recent = usageRepository.lastResumedSince(eventCursor, now)
    if (recent != null) currentForeground = recent
    eventCursor = now
  }

  /** تنبيه «فاضل شوية» — مرة واحدة في اليوم لكل تطبيق، قبل الحد بشوية. */
  private suspend fun maybeWarnNearLimit(watchedApp: WatchedApp, usedMillis: Long) {
    val limitMillis = watchedApp.limitMinutes * 60_000L
    if (limitMillis <= 0L) return
    if (usedMillis < limitMillis * NEAR_LIMIT_PERCENT / 100) return
    if (usedMillis >= limitMillis) return
    if (!Permissions.hasNotifications(this)) return
    if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return

    val key = "${LocalDate.now()}|${watchedApp.packageName}"
    val fresh = runCatching { settings.claimNearLimitWarning(key) }.getOrDefault(false)
    if (!fresh) return
    val label =
      appsRepository.labelsFor(listOf(watchedApp.packageName))[watchedApp.packageName]
        ?: watchedApp.packageName
    val remaining = ((limitMillis - usedMillis) / 60_000L).toInt().coerceAtLeast(1)
    val percent = ((usedMillis * 100) / limitMillis).toInt()
    notifications.notifyNearLimit(label, remaining, percent)
  }
  /** فتح شاشة القفل لطلب «كمّل» بعد التحقق. */
  private fun requestContinueUnlock(packageName: String) {
    unlockRequestedAt = System.currentTimeMillis()
    unlockPackage = packageName
    startActivity(
      Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra(MainActivity.EXTRA_UNLOCK_CONTINUE, packageName)
    )
  }

  /** يفتح شاشة الرقم السري لفتح تطبيق محظور؛ الفتح المؤقت بيتم بعد التحقق فقط. */
  private fun requestBlockedAppUnlock(packageName: String) {
    unlockRequestedAt = System.currentTimeMillis()
    unlockPackage = packageName
    startActivity(
      Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra(MainActivity.EXTRA_UNLOCK_BLOCKED_APP, packageName)
    )
  }

  /** رجوع للرئيسية مع تصفير التطبيق الأمامي. */
  private fun goHome() {
    // بعد مغادرة التطبيق فورًا لسه الحلقة فاكرة إنه في المقدمة، فكانت شاشة الاحتكاك
    // ترجع تظهر فوق الرئيسية. نصفّر الحالة ونسيب أول حدث RESUMED يعيّن الجديد.
    currentForeground = null
    startActivity(
      Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_HOME)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
  }

  private fun startAsForeground() {
    notifications.ensureChannel()
    val text = notificationText ?: ui.getString(R.string.notification_monitoring_text)
    notificationText = text
    val notification = notifications.build(text)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(
        MonitorNotifications.NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(MonitorNotifications.NOTIFICATION_ID, notification)
    }
  }

  companion object {
    private const val NEAR_LIMIT_PERCENT = 80
    private const val TICK_MILLIS = 5_000L
    private const val BLOCKED_TICK_MILLIS = 1_000L
    private const val SCREEN_OFF_TICK_MILLIS = 60_000L
    private const val TAMPER_CHECK_TICKS = 6

    /** نبضة الحماية للواجهة: دقيقة كافية، والكتابة مش كل نبضة فحص. */
    private const val PROTECTION_HEARTBEAT_MILLIS = 60_000L
    private const val NOTIFICATION_REFRESH_TICKS = 12
    private const val INITIAL_LOOKBACK_MILLIS = 30_000L
    private const val UNLOCK_GRACE_MILLIS = 5 * 60_000L
    private const val BEHAVIOR_INITIAL_DELAY_MILLIS = 15_000L
    private const val BEHAVIOR_REFRESH_MILLIS = 3 * 60 * 60_000L
    private const val DIGITAL_PAUSE_MILLIS = 60_000L
    private const val CONTEXT_GUARD_MILLIS = 10 * 60_000L
    private const val DIGEST_CHECK_INTERVAL_MILLIS = 30_000L
    private const val ACTION_CLEAR_UNLOCK_GUARD =
      "com.pausely.app.action.CLEAR_UNLOCK_GUARD"
    private const val TAG = "ScrollFriction"

    /**
     * حالة التشغيل كـFlow: الواجهة كانت بتقرأ `isRunning()` مرة واحدة عند
     * الرجوع للرئيسية، والخدمة بتبدأ بعد كده، فالبطاقة كانت تفضل «الحماية واقفة»
     * والمراقبة شغالة طول الجلسة.
     */
    private val runningState = MutableStateFlow(false)

    val runningFlow: StateFlow<Boolean> = runningState.asStateFlow()

    private var running: Boolean
      get() = runningState.value
      set(value) {
        runningState.value = value
      }

    fun isRunning(): Boolean = running

    fun start(context: Context) {
      // فحص دوري خفيف: أي قتل صامت للخدمة ما يعدّيش من غير ملاحظة.
      ProtectionWatchdog.schedulePeriodic(context)
      ContextCompat.startForegroundService(context, Intent(context, MonitorService::class.java))
    }

    /** يُنادى لما يُغلق حوار الباسورد بدون تأكيد، فترجع شاشة الاحتكاك فورًا. */
    fun clearUnlockGuard(context: Context) {
      runCatching {
        context.startService(
          Intent(context, MonitorService::class.java).setAction(ACTION_CLEAR_UNLOCK_GUARD)
        )
      }
    }

    fun stop(context: Context) {
      ProtectionWatchdog.cancel(context)
      context.stopService(Intent(context, MonitorService::class.java))
    }
  }
}
