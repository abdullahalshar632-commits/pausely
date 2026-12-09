package com.pausely.app.service

import com.pausely.app.data.AppLocale
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.pausely.app.util.notifyIfPermitted
import com.pausely.app.MainActivity
import com.pausely.app.R
import com.pausely.app.data.DigestItem

/** ملخص واحد في الوقت المختار بدل سلسلة تنبيهات متفرقة. */
internal class NotificationDigestNotifier(private val context: Context) {
  private val ui: Context get() = AppLocale.localized(context)

  fun show(items: List<DigestItem>) {
    if (items.isEmpty()) return
    ensureChannel()
    val packages = items.map { it.packageName }.distinct()
    val labels =
      packageLabels(packages).values
        .distinct()
        .take(3)
        .joinToString(separator = ui.getString(R.string.list_separator))
    val text = ui.getString(R.string.digest_notification_text, items.size, labels)
    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(ui.getString(R.string.digest_notification_title))
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setContentIntent(openAppIntent())
        .build()
    notifyIfPermitted(context, NOTIFICATION_ID, notification)
  }

  private fun packageLabels(packages: List<String>): Map<String, String> {
    val manager = context.packageManager
    return packages.associateWith { packageName ->
      runCatching {
          manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
        }
        .getOrDefault(packageName)
    }
  }

  private fun openAppIntent(): PendingIntent =
    PendingIntent.getActivity(
      context,
      OPEN_REQUEST_CODE,
      Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  private fun ensureChannel() {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    manager.createNotificationChannel(
      NotificationChannel(
          CHANNEL_ID,
          ui.getString(R.string.digest_channel),
          NotificationManager.IMPORTANCE_DEFAULT,
        )
        .apply { description = ui.getString(R.string.digest_channel_desc) }
    )
  }

  private companion object {
    const val CHANNEL_ID = "notification_digest"
    const val NOTIFICATION_ID = 2011
    const val OPEN_REQUEST_CODE = 2040
  }
}
