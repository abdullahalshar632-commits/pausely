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

/**
 * تنبيه الخطر: إشعار واحد كحد أقصى في اليوم لما التحليل يلاقي نمطًا مفرطًا
 * (استخدام أعلى من المعتاد + ساعات ليلية + تكرار «كمّل»).
 */
class RiskAlertNotifier(private val context: Context) {
  private val ui: Context get() = AppLocale.localized(context)

  fun show(score: Int) {
    ensureChannel()
    val text = ui.getString(R.string.risk_alert_text, score)
    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_friction_notification)
        .setColor(0xFFE7A85A.toInt())
        .setContentTitle(ui.getString(R.string.risk_alert_title))
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setAutoCancel(true)
        .setContentIntent(openAppIntent())
        .build()
    notifyIfPermitted(context, NOTIFICATION_ID, notification)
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
          ui.getString(R.string.risk_alert_channel),
          NotificationManager.IMPORTANCE_HIGH,
        )
        .apply { description = ui.getString(R.string.risk_alert_channel_desc) }
    )
  }

  private companion object {
    const val CHANNEL_ID = "risk_alerts"
    const val NOTIFICATION_ID = 2005
    const val OPEN_REQUEST_CODE = 2040
  }
}
