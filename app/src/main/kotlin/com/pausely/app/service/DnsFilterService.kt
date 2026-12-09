package com.pausely.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.pausely.app.data.AppLocale
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.pausely.app.R
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.AdvancedProtectionRules
import com.pausely.app.data.SettingsRepository
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * حماية DNS محلية بلا سيرفر:
 *
 * النفق بيضم **عنوان خادم DNS الافتراضي بس** (10.111.0.2/32)، مش كل الترافيك.
 * أندرويد بيوجّه استعلامات DNS للنفق، إحنا نقرأ UDP/53، نحجب النطاقات المخلة
 * برد 0.0.0.0، ونمرر الباقي لـ1.1.1.1 عبر socket محمي من النفق.
 *
 * حدود صريحة: DoH جوه بعض المتصفحات، DNS-over-TLS (Private DNS)، IPv6،
 * واستعلامات TCP/53 ممكن تتجاوز الفلتر. التطبيق بيشرح ده في الواجهة.
 */
class DnsFilterService : VpnService() {

  /** سياق بلغة الواجهة الحالية — الخدمة بتفضل شغالة بعد تغيير اللغة. */
  private val ui: Context get() = AppLocale.localized(this)
  /** الإشعارات والنوافذ العائمة بتتكتب بلغة التطبيق المختارة، مش بلغة الجهاز. */
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.localized(newBase))
  }


  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private lateinit var repository: AdvancedProtectionRepository
  private lateinit var settings: SettingsRepository

  @Volatile private var running = false
  @Volatile private var emergencyUntil = 0L
  @Volatile private var userBlocked: Set<String> = emptySet()
  private var tunnel: ParcelFileDescriptor? = null
  private var worker: Thread? = null

  override fun onCreate() {
    super.onCreate()
    repository = AdvancedProtectionRepository(this)
    settings = SettingsRepository(this)
    ensureChannel()
    scope.launch { repository.emergencyUntil.collect { emergencyUntil = it } }
    scope.launch { settings.userBlockedSites.collect { userBlocked = it } }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      shutdown()
      return START_NOT_STICKY
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    } else {
      startForeground(NOTIFICATION_ID, buildNotification())
    }
    if (running) return START_STICKY
    establish()
    return START_STICKY
  }

  override fun onRevoke() {
    shutdown()
    super.onRevoke()
  }

  /**
   * stopService لوحده مش كفاية مع VpnService: النظام بيحتفظ بالخدمة مربوطة.
   * بنقفل النفق وبنوقف الخدمة من جواها، عشان الـVPN يختفي فورًا.
   */
  private fun shutdown() {
    Log.d(TAG, "shutdown running=$running")
    running = false
    alive = false
    runCatching { worker?.interrupt() }
    worker = null
    runCatching { tunnel?.close() }
    tunnel = null
    runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    stopSelf()
  }

  private fun establish() {
    val tunnel =
      runCatching {
          Builder()
            .setSession(ui.getString(R.string.dns_vpn_session))
            .addAddress("10.111.0.1", 32)
            .addDnsServer(DnsPacket.DNS_SERVER_IP.joinToString(".") { (it.toInt() and 0xFF).toString() })
            // مسار خادم DNS فقط: باقي الترافيك يفضل على الشبكة العادية.
            .addRoute("10.111.0.2", 32)
            .setBlocking(true)
            .establish()
        }
        .getOrNull()
    if (tunnel == null) {
      stopSelf()
      return
    }
    this.tunnel = tunnel
    running = true
    alive = true
    worker =
      Thread {
          runCatching { readLoop(tunnel) }
          running = false
        }
        .also {
          it.isDaemon = true
          it.start()
        }
  }

  private fun readLoop(tunnel: ParcelFileDescriptor) {
    val input = FileInputStream(tunnel.fileDescriptor)
    val output = FileOutputStream(tunnel.fileDescriptor)
    val buffer = ByteArray(MAX_PACKET)
    try {
      var keepReading = true
      while (running && keepReading) {
        keepReading = answerQuery(input, output, buffer)
      }
    } finally {
      runCatching { input.close() }
      runCatching { output.close() }
    }
  }

  /**
   * يقرأ استعلامًا واحدًا ويجاوبه. `false` معناه إن القناة اتقفلت فنوقف الحلقة.
   *
   * الاستعلامات المشوّشة (parse بيرجع null) بتتخطى من غير ما تقفل القناة —
   * ده اللي بيحصل مع أي باكت مش DNS، ولازم ما يوقفش الحماية كلها.
   */
  private fun answerQuery(
    input: FileInputStream,
    output: FileOutputStream,
    buffer: ByteArray,
  ): Boolean {
    val length = input.read(buffer)
    if (length <= 0) return false
    val query = buffer.copyOf(length).let { DnsPacket.parseUdpQuery(it) } ?: return true
    val question = DnsPacket.parseQuestion(query.payload) ?: return true
    val bypass =
      AdvancedProtectionRules.emergencyActive(emergencyUntil) || !shouldBlock(question.name)
    val response =
      if (bypass) {
        forward(query.payload)
      } else {
        scope.launch { repository.recordDnsBlock() }
        DnsPacket.blockedResponse(query.payload, question)
      }
    if (response != null) {
      runCatching { output.write(DnsPacket.buildUdpResponse(query, response)) }
    }
    return true
  }

  private fun shouldBlock(name: String): Boolean {
    val clean = name.lowercase().trimEnd('.')
    if (clean.isBlank()) return false
    if (BlockList.isBlocked(clean)) return true
    return userBlocked.any { site -> clean == site || clean.endsWith(".$site") }
  }

  private fun forward(payload: ByteArray): ByteArray? =
    runCatching {
        DatagramSocket().use { socket ->
          // لازم protect قبل الإرسال: من غيرها الاستعلام نفسه هيرجع للنفق.
          val protected = protect(socket)
          Log.d(TAG, "DNS forward protect=$protected size=${payload.size}")
          socket.soTimeout = UPSTREAM_TIMEOUT_MILLIS
          socket.connect(InetAddress.getByName(UPSTREAM_DNS), 53)
          socket.send(DatagramPacket(payload, payload.size))
          val response = ByteArray(MAX_PACKET)
          val packet = DatagramPacket(response, response.size)
          socket.receive(packet)
          Log.d(TAG, "DNS forward response=${packet.length}")
          response.copyOf(packet.length)
        }
      }
      .onFailure { Log.e(TAG, "تعذّر تمرير DNS", it) }
      .getOrNull()

  override fun onDestroy() {
    Log.d(TAG, "onDestroy running=$running")
    running = false
    alive = false
    runCatching { worker?.interrupt() }
    worker = null
    runCatching { tunnel?.close() }
    tunnel = null
    // لو النظام سحب الـVPN أو التطبيق اتقفل، الحالة لازم ترجع «متوقفة».
    // ممنوع runBlocking هنا: ممكن يعلّق onDestroy ويخلّي النفق شغال.
    CoroutineScope(Dispatchers.IO).launch {
      runCatching { repository.setDnsProtection(false) }
    }
    scope.cancel()
    super.onDestroy()
  }

  private fun buildNotification() =
    NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_lock_lock)
      .setContentTitle(ui.getString(R.string.dns_notification_title))
      .setContentText(ui.getString(R.string.dns_notification_body))
      .setOngoing(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .build()

  private fun ensureChannel() {
    val manager = getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    manager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_ID,
        ui.getString(R.string.dns_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      )
    )
  }

  companion object {
    private const val TAG = "DnsFilter"
    private const val CHANNEL_ID = "dns_protection"
    private const val NOTIFICATION_ID = 2013
    private const val MAX_PACKET = 32 * 1024
    private const val UPSTREAM_DNS = "1.1.1.1"
    private const val UPSTREAM_TIMEOUT_MILLIS = 4_000
    private const val ACTION_STOP = "com.pausely.app.action.STOP_DNS"

    /** الخدمة شغالة في نفس العملية؟ (بتتحكم تنبيه تعارض النفق) */
    @Volatile private var alive = false

    fun isRunning(): Boolean = alive

    fun hasConsent(context: Context): Boolean = prepare(context) == null

    fun start(context: Context) {
      runCatching {
        ContextCompat.startForegroundService(context, Intent(context, DnsFilterService::class.java))
      }
    }

    fun stop(context: Context): Boolean {
      val stopIntent =
        Intent(context, DnsFilterService::class.java).setAction(ACTION_STOP)
      val sent = runCatching { context.startService(stopIntent) }.isSuccess
      Log.d(TAG, "stopIntent=$sent")
      return sent
    }

    fun sync(context: Context) {
      val repository = AdvancedProtectionRepository(context)
      CoroutineScope(Dispatchers.IO).launch {
        val enabled = repository.dnsProtection.first()
        val hasConsent = hasConsent(context)
        if (enabled && hasConsent) start(context) else stop(context)
        if (enabled && !hasConsent) repository.setDnsProtection(false)
      }
    }
  }
}
