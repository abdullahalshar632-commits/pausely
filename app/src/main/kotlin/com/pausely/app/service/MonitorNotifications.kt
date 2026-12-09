package com.pausely.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.pausely.app.MainActivity
import com.pausely.app.R
import com.pausely.app.util.notifyIfPermitted

/**
 * إشعارات خدمة المراقبة: الإشعار الدائم، تنبيه اقتراب الحد، وقنواتهما.
 *
 * السياق بيتاخد بلغة الواجهة الحالية من الخدمة، فالنصوص بتتبع لغة التطبيق.
 */
internal class MonitorNotifications(private val service: Service, private val ui: Context) {

  /** الإشعار الدائم اللي بيخلّي الخدمة شغالة في المقدمة. */
  fun build(text: String): Notification {
    val stopIntent =
      PendingIntent.getService(
        service,
        0,
        Intent(service, MonitorService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    return NotificationCompat.Builder(service, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_menu_recent_history)
      .setContentTitle(ui.getString(R.string.notification_monitoring_title))
      .setContentText(text)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .addAction(0, ui.getString(R.string.notification_stop), stopIntent)
      .build()
  }

  fun ensureChannel() {
    val manager = service.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    manager.createNotificationChannel(
      NotificationChannel(
          CHANNEL_ID,
          ui.getString(R.string.notification_channel_monitor),
          NotificationManager.IMPORTANCE_LOW,
        )
        .apply { description = ui.getString(R.string.notification_monitoring_text) }
    )
  }

  /** إشعار عادي (مش دائم) قابل للإلغاء، وبيفتح التطبيق على الضغط. */
  fun notifyNearLimit(label: String, remainingMinutes: Int, percent: Int) {
    ensureLimitChannel()
    val open =
      PendingIntent.getActivity(
        service,
        NEAR_LIMIT_NOTIFICATION_ID,
        Intent(service, MainActivity::class.java)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val notification =
      NotificationCompat.Builder(service, LIMIT_CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_recent_history)
        .setContentTitle(ui.getString(R.string.limit_warning_title, label, remainingMinutes))
        .setContentText(ui.getString(R.string.limit_warning_body, percent))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setContentIntent(open)
        .build()
    notifyIfPermitted(service, NEAR_LIMIT_NOTIFICATION_ID, notification)
  }

  fun ensureLimitChannel() {
    val manager = service.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(LIMIT_CHANNEL_ID) != null) return
    manager.createNotificationChannel(
      NotificationChannel(
        LIMIT_CHANNEL_ID,
        ui.getString(R.string.limit_warning_channel),
        NotificationManager.IMPORTANCE_DEFAULT,
      )
    )
  }

  companion object {
    const val CHANNEL_ID = "monitoring"
    const val LIMIT_CHANNEL_ID = "limit_warning"
    const val NOTIFICATION_ID = 1001
    const val NEAR_LIMIT_NOTIFICATION_ID = 1002
    const val ACTION_STOP = "com.pausely.app.action.STOP"
  }
}
