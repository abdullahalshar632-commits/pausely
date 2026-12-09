package com.pausely.app.service

import com.pausely.app.data.AppLocale
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pausely.app.util.notifyIfPermitted
import com.pausely.app.MainActivity
import com.pausely.app.R

/**
 * الخطة البديلة (FR-12): إشعار عالي الأولوية بنفس القرارين.
 * يُستخدم تلقائيًا لو لم تُمنح صلاحية العرض فوق التطبيقات، أو يدويًا بمفتاح `use_overlay`.
 */
class NotificationFrictionPresenter(private val context: Context) : FrictionPresenter {
  private val ui: Context get() = AppLocale.localized(context)

  private var shown = false

  /**
   * الإشعار ممكن يتلغي من برّه (زرار «كمّل»/«قفل» في FrictionActionReceiver) والكائن
   * ما بيعرفش، فيفضل `isShowing` صح للأبد وتوقف حلقة المراقبة كلها. بنتحقق من
   * وجود الإشعار فعليًا بدل ما نثق بعلم محلي.
   */
  override val isShowing: Boolean
    get() = shown && notificationActive()

  override fun show(request: FrictionRequest) {
    if (isShowing) return
    ensureChannel()
    val body =
      ui.getString(R.string.friction_body, request.usedMinutes, request.limitMinutes)
    val bigText = if (request.goalLine == null) body else "$body\n\n${request.goalLine}"
    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_friction_notification)
        .setColor(0xFF6FD9B8.toInt())
        .setSubText(ui.getString(R.string.landing_title))
        .setContentTitle(ui.getString(R.string.friction_title, request.appLabel))
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setAutoCancel(false)
        .setOngoing(true)
        .addAction(0, ui.getString(R.string.friction_lock), lockIntent())
        .addAction(
          0,
          ui.getString(R.string.friction_continue),
          // «كمّل» المحمي يفتح النشاط مباشرة: بدء نشاط من مُستقبِل في الخلفية محظور
          // على أندرويد 10+، فالحل القديم كان يفشل بصمت ويترك المستخدم عالقًا.
          if (request.requiresUnlock) unlockIntent(request.packageName)
          else actionIntent(request.packageName, FrictionActionReceiver.ACTION_CONTINUE),
        )
        .build()

    if (notifyIfPermitted(context, NOTIFICATION_ID, notification)) shown = true
  }

  override fun hide() {
    if (!shown) return
    runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    shown = false
  }

  private fun notificationActive(): Boolean =
    runCatching {
        context.getSystemService(NotificationManager::class.java)
          ?.activeNotifications
          ?.any { it.id == NOTIFICATION_ID } == true
      }
      .getOrDefault(false)

  private fun actionIntent(packageName: String, action: String): PendingIntent {
    val intent =
      Intent(context, FrictionActionReceiver::class.java).apply {
        this.action = action
        putExtra(FrictionActionReceiver.EXTRA_PACKAGE, packageName)
      }
    return PendingIntent.getBroadcast(
      context,
      action.hashCode(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  /** زر «قفل»: نشاط بلا واجهة يرجع للرئيسية — البدء من مُستقبِل في الخلفية يُرفض. */
  private fun lockIntent(): PendingIntent {
    val intent = Intent(context, LockActivity::class.java)
    return PendingIntent.getActivity(
      context,
      LOCK_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun unlockIntent(packageName: String): PendingIntent {
    val intent =
      Intent(context, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        putExtra(MainActivity.EXTRA_UNLOCK_CONTINUE, packageName)
      }
    return PendingIntent.getActivity(
      context,
      UNLOCK_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun ensureChannel() {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    manager.createNotificationChannel(
      NotificationChannel(
          CHANNEL_ID,
          ui.getString(R.string.notification_channel_friction),
          NotificationManager.IMPORTANCE_HIGH,
        )
        .apply { description = ui.getString(R.string.notification_channel_friction) }
    )
  }

  private companion object {
    const val CHANNEL_ID = "friction_alerts"
    const val NOTIFICATION_ID = 2001
    const val UNLOCK_REQUEST_CODE = 2010
    const val LOCK_REQUEST_CODE = 2011
  }
}
