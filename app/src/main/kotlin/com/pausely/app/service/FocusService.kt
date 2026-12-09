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
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.pausely.app.util.notifyIfPermitted
import androidx.core.content.ContextCompat
import com.pausely.app.MainActivity
import com.pausely.app.R
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.AdvancedProtectionRules
import com.pausely.app.data.FocusRepository
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.UsageRepository
import com.pausely.app.util.Permissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * جلسة تركيز شغالة: إشعار بعدّاد تنازلي + منع التطبيقات المشتتة أثناء الجلسة.
 *
 * الحلقة كل نبضتين ثانية: لو التطبيق الأمامي من قائمة الحجب، تظهر نافذة تركيز
 * فوقه وترجّعه للرئيسية. الشاشة المطفأة بتوقف الفحص (بطارية) لكن الجلسة نفسها
 * بتكمل وقتها لأن الحساب من `startMillis` المحفوظ لا من عدّاد في الذاكرة.
 */
class FocusService : Service() {
  /** الإشعارات والنوافذ العائمة بتتكتب بلغة التطبيق المختارة، مش بلغة الجهاز. */
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.localized(newBase))
  }


  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val mainHandler = Handler(Looper.getMainLooper())

  private lateinit var repository: FocusRepository
  private lateinit var usageRepository: UsageRepository
  private lateinit var appsRepository: InstalledAppsRepository
  private lateinit var powerManager: PowerManager
  private lateinit var windowManager: WindowManager

  @Volatile private var session: FocusRepository.ActiveSession? = null
  @Volatile private var blocked: Set<String> = emptySet()
  @Volatile private var emergencyUntil: Long = 0L
  private var overlayView: FocusOverlayView? = null
  private var loopStarted = false
  private var eventCursor = System.currentTimeMillis()

  override fun onCreate() {
    super.onCreate()
    repository = FocusRepository(this)
    usageRepository = UsageRepository(this)
    appsRepository = InstalledAppsRepository(this)
    powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
    windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

    scope.launch { repository.activeSession.collect { value -> session = value } }
    scope.launch { repository.blockedApps.collect { value -> blocked = value } }
    scope.launch {
      AdvancedProtectionRepository(applicationContext).emergencyUntil.collect { until ->
        emergencyUntil = until
        if (AdvancedProtectionRules.emergencyActive(until)) hideOverlay()
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      scope.launch {
        syncFocusDnd(enabled = false)
        repository.finish(completed = false)
        stopSelf()
      }
      return START_NOT_STICKY
    }
    ensureChannel()
    // قراءة الجلسة قبل تشغيل الإشعار وقبل الحلقة: الحلقة كانت بتشوف null
    // لو إنشاء الـ flow سبقها، فتوقف الخدمة فورًا مع إن فيه جلسة.
    val current = runBlocking { repository.activeSession.first() }
    session = current
    if (current == null) {
      stopSelf()
      return START_NOT_STICKY
    }
    startAsForeground(current)
    // بيئة التركيز: «عدم الإزعاج» مع بداية الجلسة، ويرجع مع نهايتها.
    scope.launch { syncFocusDnd(enabled = true) }
    if (!loopStarted) {
      loopStarted = true
      scope.launch { focusLoop() }
    }
    return START_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    hideOverlay()
    runCatching {
      runBlocking {
        val detox = SettingsRepository(this@FocusService).detoxActive.first()
        if (!detox) DetoxDnd.sync(this@FocusService, enabled = false)
      }
    }
    scope.cancel()
    super.onDestroy()
  }

  /**
   * جلسة التركيز بتفعّل عدم الإزعاج (أولوية) عشان الإشعارات ما تقطعش العمل.
   * لو فيه ديتوكس شغال نسيب الإعداد له: هو اللي بيدير الفلتر ويرجّعه.
   */
  private suspend fun syncFocusDnd(enabled: Boolean) {
    val detox = runCatching { SettingsRepository(this).detoxActive.first() }.getOrDefault(false)
    if (detox) return
    DetoxDnd.sync(this, enabled)
  }

  private suspend fun focusLoop() {
    while (currentCoroutineContext().isActive) {
      val current = session
      if (current == null) {
        // مفيش جلسة محفوظة (اتلغت أو خلصت من شاشة التطبيق): الخدمة ملها لازمة.
        stopSelf()
        return
      }
      val now = System.currentTimeMillis()
      if (now >= current.endMillis) {
        syncFocusDnd(enabled = false)
        repository.finish(completed = true)
        notifyCompleted(current)
        stopSelf()
        return
      }
      updateOverlayRemaining(current, now)
      runCatching { checkForeground(current) }
        .onFailure { Log.e(TAG, "فشل فحص التطبيق الأمامي في جلسة التركيز", it) }
      delay(TICK_MILLIS)
    }
  }

  /** يقفل التطبيق المشتت لو بقى في المقدمة، ويشيل النافذة لو المستخدم خرج منه. */
  private fun checkForeground(current: FocusRepository.ActiveSession) {
    if (!powerManager.isInteractive) return
    if (AdvancedProtectionRules.emergencyActive(emergencyUntil)) {
      hideOverlay()
      return
    }
    if (blocked.isEmpty()) return
    if (!Permissions.hasUsageAccess(this)) return

    val now = System.currentTimeMillis()
    val foreground = usageRepository.lastResumedSince(eventCursor, now)
    eventCursor = now
    if (foreground == null) return

    if (foreground !in blocked) {
      // خرج من التطبيق المشتت (زر الرئيسية مثلًا): النافذة ملهاش لازمة.
      hideOverlay()
      return
    }
    if (overlayView != null) return
    if (!Permissions.hasOverlay(this)) {
      // بلا صلاحية النافذة العائمة: نرجّعه للرئيسية بدل ما يكمّل عادي.
      goHome()
      return
    }
    showOverlay(foreground, current)
  }

  private fun showOverlay(packageName: String, current: FocusRepository.ActiveSession) {
    if (overlayView != null) return
    mainHandler.post {
      if (overlayView != null) return@post
      try {
        val label =
          appsRepository.labelsFor(listOf(packageName))[packageName] ?: packageName
        val view =
          FocusOverlayView(
            context = AppLocale.localized(this),
            appLabel = label,
            goal = current.goal,
            // نقفل النافذة قبل الرجوع للرئيسية: لو سيبناها فاضلة هتفضل مغطية
            // الشاشة كلها لباقي الجلسة حتى بعد ما المستخدم خرج من التطبيق المشتت.
            onReturn = { hideOverlay(); goHome() },
          )
        view.setRemainingMinutes((current.remainingMillis() / 60_000L).toInt())
        windowManager.addView(view, overlayParams())
        overlayView = view
      } catch (error: Exception) {
        overlayView = null
        Log.e(TAG, "تعذّر عرض نافذة التركيز", error)
      }
    }
  }

  private fun updateOverlayRemaining(current: FocusRepository.ActiveSession, now: Long) {
    val view = overlayView ?: return
    val minutes = (current.remainingMillis(now) / 60_000L).toInt()
    mainHandler.post { runCatching { view.setRemainingMinutes(minutes) } }
  }

  private fun hideOverlay() {
    val view = overlayView ?: return
    overlayView = null
    mainHandler.post { runCatching { windowManager.removeView(view) } }
  }

  private fun overlayParams(): WindowManager.LayoutParams =
    WindowManager.LayoutParams(
      WindowManager.LayoutParams.MATCH_PARENT,
      WindowManager.LayoutParams.MATCH_PARENT,
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
      },
      WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
      PixelFormat.TRANSLUCENT,
    )

  private fun goHome() {
    startActivity(
      Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_HOME)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
  }

  private fun startAsForeground(current: FocusRepository.ActiveSession) {
    val endTime = current.endMillis
    // العدّاد التنازلي في الإشعار يديره النظام: لا نحدّث النص كل ثانية.
    val notification =
      baseBuilder()
        .setContentTitle(getString(R.string.focus_notification_title))
        .setContentText(
          current?.goal?.takeIf { it.isNotBlank() } ?: getString(R.string.focus_notification_running)
        )
        .setUsesChronometer(true)
        .setChronometerCountDown(true)
        .setWhen(endTime)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .addAction(0, getString(R.string.focus_stop), stopIntent())
        .build()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  /** إشعار عادي (غير دائم) عند إكمال الجلسة — يفضل ظاهر كتذكير بالإنجاز. */
  private fun notifyCompleted(current: FocusRepository.ActiveSession) {
    val minutes = (current.durationMillis / 60_000L).toInt()
    val notification =
      baseBuilder()
        .setContentTitle(getString(R.string.focus_notification_done_title))
        .setContentText(getString(R.string.focus_notification_done_text, minutes))
        .setAutoCancel(true)
        .setOngoing(false)
        .setContentIntent(
          PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        )
        .build()
    notifyIfPermitted(this, COMPLETED_ID, notification)
  }

  private fun baseBuilder(): NotificationCompat.Builder =
    NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setVisibility(NotificationCompat.VISIBILITY_SECRET)
      .setCategory(NotificationCompat.CATEGORY_STOPWATCH)

  private fun stopIntent(): PendingIntent =
    PendingIntent.getService(
      this,
      0,
      Intent(this, FocusService::class.java).setAction(ACTION_STOP),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  private fun ensureChannel() {
    val manager = getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    manager.createNotificationChannel(
      NotificationChannel(
          CHANNEL_ID,
          getString(R.string.focus_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        )
        .apply { description = getString(R.string.focus_notification_running) }
    )
  }

  companion object {
    private const val CHANNEL_ID = "focus_sessions"
    private const val NOTIFICATION_ID = 3001
    private const val COMPLETED_ID = 3002
    private const val TICK_MILLIS = 2_000L
    private const val ACTION_STOP = "com.pausely.app.action.STOP_FOCUS"
    private const val TAG = "ScrollFriction"

    fun start(context: Context) {
      ContextCompat.startForegroundService(context, Intent(context, FocusService::class.java))
    }

    fun stop(context: Context) {
      context.stopService(Intent(context, FocusService::class.java))
    }
  }
}
