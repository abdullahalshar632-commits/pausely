package com.pausely.app.service

import com.pausely.app.data.AppLocale
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pausely.app.util.notifyIfPermitted
import com.pausely.app.MainActivity
import com.pausely.app.R

/**
 * بديل نافذة الديتوكس لما المستخدم يختار «إشعار فقط» أو صلاحية العرض مش ممنوحة.
 *
 * قبل كده `showDetox` كان بيقف عند `hasOverlay` ويرجع بصمت، فالديتوكس في الوضع ده
 * ما كانش بيعمل أي حاجة: لا نافذة ولا إشعار. دلوقتي بيظهر إشعار ثابت عالي
 * الأولوية بيقول التطبيق مقفول وفاضل قد إيه، وفيه زرار «أرجع للرئيسية».
 */
internal class NotificationDetoxPresenter(private val context: Context) : DetoxUi {
  private val ui: Context get() = AppLocale.localized(context)

  private var shown = false
  private var lastText: String? = null

  override val isShowing: Boolean
    get() = shown

  override fun show(appLabel: String, endsAt: Long) {
    val text =
      ui.getString(R.string.detox_notification_text, appLabel, remaining(endsAt))
    // الحلقة بتنادي كل ٥ ثوانٍ: نحدّث الإشعار بس لما النص يتغيّر (دقيقة/تطبيق جديد).
    if (shown && text == lastText) return
    lastText = text
    ensureChannel()
    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle(ui.getString(R.string.detox_overlay_title))
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(openAppIntent())
        .addAction(0, ui.getString(R.string.detox_overlay_home), homeIntent())
        .build()
    val sent =
      notifyIfPermitted(context, NOTIFICATION_ID, notification) { error ->
        Log.e(TAG, "تعذّر عرض إشعار الديتوكس", error)
      }
    if (sent) shown = true
  }

  override fun hide() {
    if (!shown) return
    shown = false
    lastText = null
    runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
  }

  private fun remaining(endsAt: Long): String {
    val minutes = ((endsAt - System.currentTimeMillis()) / 60_000L).toInt().coerceAtLeast(0)
    return if (minutes >= 60) {
      ui.getString(R.string.duration_hours_minutes, minutes / 60, minutes % 60)
    } else {
      ui.getString(R.string.duration_minutes, minutes)
    }
  }

  /** فتح Pausely من الإشعار (مش الرئيسية) عشان يشوف حالة الديتوكس. */
  private fun openAppIntent(): PendingIntent {
    val intent =
      Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(
      context,
      OPEN_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  /** «أرجع للرئيسية» عبر LockActivity: بدء HOME من إشعار لازم يعدّي على نشاط. */
  private fun homeIntent(): PendingIntent =
    PendingIntent.getActivity(
      context,
      HOME_REQUEST_CODE,
      Intent(context, LockActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  private fun ensureChannel() {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    manager.createNotificationChannel(
      NotificationChannel(
          CHANNEL_ID,
          ui.getString(R.string.detox_notification_channel),
          NotificationManager.IMPORTANCE_HIGH,
        )
        .apply { description = ui.getString(R.string.detox_desc) }
    )
  }

  private companion object {
    const val CHANNEL_ID = "detox_guard"
    const val NOTIFICATION_ID = 2002
    const val OPEN_REQUEST_CODE = 2020
    const val HOME_REQUEST_CODE = 2021
    const val TAG = "ScrollFriction"
  }
}
