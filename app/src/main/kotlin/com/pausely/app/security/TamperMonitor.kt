package com.pausely.app.security

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.pausely.app.util.notifyIfPermitted
import com.pausely.app.MainActivity
import com.pausely.app.R
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.AdvancedProtectionRules
import com.pausely.app.data.ProtectionHealth
import com.pausely.app.data.TamperKind
import com.pausely.app.util.Permissions

/** قراءة حالة الحماية من النظام، وتسجيل أي صلاحية اتسحبت بعد ما كانت ممنوحة. */
object TamperMonitor {

  fun read(context: Context): ProtectionHealth =
    ProtectionHealth(
      usageAccess = Permissions.hasUsageAccess(context),
      overlay = Permissions.hasOverlay(context),
      notifications = Permissions.hasNotifications(context),
      browserService = Permissions.hasBrowserService(context),
      batteryExemption = Permissions.hasBatteryExemption(context),
      deviceAdmin = DeviceAdminGuard.isActive(context),
      notificationListener = Permissions.hasNotificationListener(context),
      dndAccess = Permissions.hasDndAccess(context),
      vpnConsent = Permissions.hasVpnConsent(context),
    )

  suspend fun check(context: Context): ProtectionHealth {
    val current = read(context)
    val repository = AdvancedProtectionRepository(context)
    val previous = repository.currentHealth()
    val lost = AdvancedProtectionRules.lostPermissions(previous, current)
    repository.saveHealth(current)
    lost.forEach { kind ->
      repository.recordTamper(kind)
    }
    if (lost.isNotEmpty()) TamperNotifier.notify(context, lost)
    return current
  }
}

/** تنبيه محلي عند سحب صلاحية؛ المحتوى عام حتى لا يكشف تفاصيل حساسة على شاشة القفل. */
object TamperNotifier {

  private const val CHANNEL_ID = "tamper_alerts"
  private const val NOTIFICATION_ID = 4101

  fun notify(context: Context, kinds: List<TamperKind>) {
    if (kinds.isEmpty() || !Permissions.hasNotifications(context)) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) == null) {
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_ID,
          context.getString(R.string.tamper_channel_name),
          NotificationManager.IMPORTANCE_DEFAULT,
        )
      )
    }
    val intent =
      PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_lock_lock)
        .setContentTitle(context.getString(R.string.tamper_notification_title))
        .setContentText(context.getString(R.string.tamper_notification_body))
        .setContentIntent(intent)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setVisibility(NotificationCompat.VISIBILITY_SECRET)
        .build()
    notifyIfPermitted(context, NOTIFICATION_ID, notification)
  }
}
