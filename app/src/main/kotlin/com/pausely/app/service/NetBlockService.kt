package com.pausely.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.pausely.app.data.AppLocale
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.pausely.app.R
import com.pausely.app.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * منع الشبكة لتطبيقات مختارة، بلا root.
 *
 * الحيلة: الـVPN يضم **التطبيقات المختارة فقط** (`addAllowedApplication`)، وكل ما
 * يخرج منها يُقرأ ويُرمى — فتُقطع عن الشبكة، وباقي التطبيقات لا تمرّ عبر النفق أصلًا
 * فما تتأثرش ولا تستهلك بطارية زيادة.
 *
 * القيود: يحتاج موافقة VPN مرة واحدة من المستخدم، ولا يعمل مع تطبيق يستخدم VPN آخر
 * (أندرويد يسمح بنفق واحد لكل جهاز).
 */
class NetBlockService : VpnService() {

  /** سياق بلغة الواجهة الحالية — الخدمة بتفضل شغالة بعد تغيير اللغة. */
  private val ui: Context get() = AppLocale.localized(this)
  /** الإشعارات والنوافذ العائمة بتتكتب بلغة التطبيق المختارة، مش بلغة الجهاز. */
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.localized(newBase))
  }


  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var worker: Thread? = null

  @Volatile private var running = false

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    startForeground(NOTIFICATION_ID, buildNotification())
    scope.launch {
      val blocked = SettingsRepository(applicationContext).netBlockedApps.first()
      if (blocked.isEmpty()) {
        stopSelf()
        return@launch
      }
      // القائمة قد تكون تغيّرت ونحن شغالين: نعيد بناء النفق بالمجموعة الجديدة.
      teardown()
      establish(blocked)
    }
    return START_STICKY
  }

  /**
   * نفق يضم التطبيقات المختارة بس، أو null لو مفيش تطبيق صالح واحد.
   * بنبنيه من جديد لكل محاولة: Builder بيتستهلك بعد `establish`.
   */
  private fun tunnelBuilder(blocked: Set<String>): Builder? {
    val builder =
      Builder()
        .setSession(ui.getString(R.string.app_name))
        .addAddress("10.111.0.1", 32)
        .addRoute("0.0.0.0", 0)
        .setBlocking(true)

    var added = 0
    blocked.forEach { packageName ->
      // تطبيق محذوف أو غير مرئي يُتجاهل بدل ما يفشل النفق كله.
      val ok = runCatching { builder.addAllowedApplication(packageName) }.isSuccess
      if (ok) added++
    }
    return if (added == 0) null else builder
  }

  private fun establish(blocked: Set<String>): Unit {
    if (running) return
    val first = tunnelBuilder(blocked)
    if (first == null) {
      stopSelf()
      return
    }

    var tunnel = runCatching { first.establish() }.getOrNull()
    if (tunnel == null) {
      // أندرويد بيسلّم النفق من خدمة VPN تانية (حماية DNS) وممكن ياخد لحظة.
      Thread.sleep(TUNNEL_HANDOVER_MILLIS)
      tunnel = runCatching { tunnelBuilder(blocked)?.establish() }.getOrNull()
    }
    if (tunnel == null) {
      // الموافقة اتسحبت أو فيه VPN من تطبيق تاني شغّال.
      stopSelf()
      return
    }

    running = true
    alive = true
    worker =
      Thread {
          val buffer = ByteArray(32 * 1024)
          try {
            ParcelFileDescriptor.AutoCloseInputStream(tunnel).use { input ->
              while (running) {
                // نقرأ ونرمي: لا شيء يُمرَّر، فالتطبيق يفقد الشبكة.
                if (input.read(buffer) < 0) break
              }
            }
          } catch (_: Exception) {
            // إغلاق النفق طبيعي عند الإيقاف.
          } finally {
            runCatching { tunnel.close() }
          }
        }
        .also { it.isDaemon = true; it.start() }
  }

  override fun onRevoke() {
    stopSelf()
    super.onRevoke()
  }

  private fun teardown() {
    running = false
    alive = false
    runCatching { worker?.interrupt() }
    worker = null
  }

  override fun onDestroy() {
    teardown()
    scope.coroutineContext.cancelChildren()
    super.onDestroy()
  }

  private fun buildNotification() =
    NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_lock_lock)
      .setContentTitle(ui.getString(R.string.net_block_running_title))
      .setContentText(ui.getString(R.string.net_block_running_body))
      .setOngoing(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .build()

  override fun onCreate() {
    super.onCreate()
    val manager = getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    manager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_ID,
        ui.getString(R.string.net_block_channel),
        NotificationManager.IMPORTANCE_LOW,
      )
    )
  }

  companion object {
    private const val CHANNEL_ID = "net_block"
    private const val NOTIFICATION_ID = 2012
    private const val TUNNEL_HANDOVER_MILLIS = 700L

    /** الخدمة شغالة في نفس العملية؟ (بتحكم تنبيه تعارض النفق في الواجهة) */
    @Volatile private var alive = false

    fun isRunning(): Boolean = alive

    /** الموافقة ممنوحة بالفعل؟ لو لا، نحتاج `prepare()` من واجهة. */
    fun hasConsent(context: Context): Boolean = prepare(context) == null

    fun start(context: Context) {
      runCatching {
        context.startForegroundService(Intent(context, NetBlockService::class.java))
      }
    }

    fun stop(context: Context) {
      runCatching { context.stopService(Intent(context, NetBlockService::class.java)) }
    }

    /** يشغّل/يوقف النفق حسب القائمة المحفوظة. */
    fun sync(context: Context, blocked: Set<String>) {
      if (blocked.isEmpty()) stop(context) else start(context)
    }
  }
}
