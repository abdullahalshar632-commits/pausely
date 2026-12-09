package com.pausely.app.service

import com.pausely.app.data.AppLocale
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pausely.app.util.notifyIfPermitted
import com.pausely.app.MainActivity
import com.pausely.app.R

/**
 * بديل شاشة حماية النوم/القفل الذكي لما المستخدم يختار «إشعار فقط» أو صلاحية
 * النافذة العائمة مش ممنوحة.
 *
 * قبل كده `showGuard` كان بيرجع بصمت في الحالتين، فالميزتين ما كانوش بيعملوا
 * أي حاجة غير في وضع النافذة. دلوقتي بيظهر إشعار ثابت عالي الأولوية فيه اسم
 * التطبيق والوقت الفاضل وزرار «أرجع للرئيسية».
 */
internal class NotificationGuardPresenter(private val context: Context) {
  private val ui: Context get() = AppLocale.localized(context)

  private var shown = false
  private var lastText: String? = null
  private var lastTitle: Int = 0

  val isShowing: Boolean
    get() = shown

  fun show(
    appLabel: String,
    endsAt: Long,
    @StringRes titleRes: Int,
    blockedPackage: String? = null,
  ) {
    val textRes = textResFor(titleRes)
    val text =
      if (blockedPackage != null) ui.getString(textRes, appLabel)
      else ui.getString(textRes, appLabel, remaining(endsAt))
    if (shown && text == lastText && titleRes == lastTitle) return
    lastText = text
    lastTitle = titleRes
    ensureChannel()
    val notification =
      buildNotification(titleRes = titleRes, text = text, blockedPackage = blockedPackage)
    val sent =
      notifyIfPermitted(context, NOTIFICATION_ID, notification) { error ->
        Log.e(TAG, "تعذّر عرض إشعار الحماية", error)
      }
    if (sent) shown = true
  }

  /** نص الشرح المطابق لعنوان الإشعار. */
  @StringRes
  private fun textResFor(@StringRes titleRes: Int): Int =
    when (titleRes) {
      R.string.sleep_overlay_title -> R.string.sleep_notification_text
      R.string.adaptive_overlay_title -> R.string.adaptive_notification_text
      R.string.context_overlay_title -> R.string.context_notification_text
      R.string.short_form_overlay_title -> R.string.short_form_notification_text
      R.string.scroll_pause_overlay_title -> R.string.scroll_pause_notification_text
      R.string.blocked_app_title -> R.string.blocked_app_notification_text
      else -> R.string.smart_notification_text
    }

  /** إشعار الحماية المستمر مع زر الفتح أو الرئيسية. */
  private fun buildNotification(
    @StringRes titleRes: Int,
    text: String,
    blockedPackage: String?,
  ): Notification =
    NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
      .setContentTitle(ui.getString(titleRes))
      .setContentText(text)
      .setStyle(NotificationCompat.BigTextStyle().bigText(text))
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openAppIntent(blockedPackage))
      .addAction(
        0,
        ui.getString(
          if (blockedPackage != null) R.string.blocked_app_unlock
          else R.string.detox_overlay_home
        ),
        if (blockedPackage != null) unlockIntent(blockedPackage) else homeIntent(),
      )
      .build()

  fun hide() {
    if (!shown) return
    shown = false
    lastText = null
    lastTitle = 0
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

  private fun openAppIntent(blockedPackage: String? = null): PendingIntent =
    PendingIntent.getActivity(
      context,
      OPEN_REQUEST_CODE,
      Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .apply {
          if (blockedPackage != null) {
            putExtra(MainActivity.EXTRA_UNLOCK_BLOCKED_APP, blockedPackage)
          }
        },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  private fun unlockIntent(blockedPackage: String): PendingIntent =
    PendingIntent.getActivity(
      context,
      UNLOCK_REQUEST_CODE,
      Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(MainActivity.EXTRA_UNLOCK_BLOCKED_APP, blockedPackage),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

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
          ui.getString(R.string.guard_notification_channel),
          NotificationManager.IMPORTANCE_HIGH,
        )
        .apply { description = ui.getString(R.string.guard_notification_channel_desc) }
    )
  }

  internal companion object {
    const val CHANNEL_ID = "protection_guard"
    const val NOTIFICATION_ID = 2003
    const val OPEN_REQUEST_CODE = 2030
    const val HOME_REQUEST_CODE = 2031
    const val UNLOCK_REQUEST_CODE = 2032
    const val TAG = "ScrollFriction"

    /**
     * إشعار قفل قديم بيفضل في اللوحة لو العملية اتقتلت قبل ما الحلقة تلغيه.
     * بنمسحه عند بدء الخدمة؛ لو القفل لسه ساري هيظهر تاني في أول نبضة.
     */
    fun cancelStale(context: Context) {
      runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }
  }
}
