package com.pausely.app.service

import android.content.Context
import com.pausely.app.data.AppLocale
import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.pausely.app.data.NotificationDigestRepository
import com.pausely.app.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * يجمع الإشعارات غير المهمة فقط، محليًا، بدون أي اتصال بالشبكة.
 * الإشعارات العالية الأهمية والمكالمات والرسايل والمنبهات لا تُسجَّل.
 */
class NotificationDigestService : NotificationListenerService() {
  /** الإشعارات والنوافذ العائمة بتتكتب بلغة التطبيق المختارة، مش بلغة الجهاز. */
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.localized(newBase))
  }


  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private lateinit var repository: NotificationDigestRepository

  @Volatile private var enabled = false

  override fun onCreate() {
    super.onCreate()
    repository = NotificationDigestRepository(this)
    val settings = SettingsRepository(this)
    // لا نسجّل أي إشعار قبل ما المستخدم يفعّل الميزة صراحةً.
    scope.launch { settings.notificationDigestEnabled.collect { enabled = it } }
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    if (!enabled) return
    sbn ?: return
    val notification = sbn.notification ?: return
    if (sbn.packageName == packageName) return
    if (sbn.isOngoing) return
    if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
    if (notification.flags and Notification.FLAG_ONGOING_EVENT != 0) return
    if (notification.category in IMPORTANT_CATEGORIES) return

    val importance =
      runCatching {
          val ranking = NotificationListenerService.Ranking()
          currentRanking?.getRanking(sbn.key, ranking)
          ranking.importance
        }
        .getOrDefault(NotificationManagerImportance.UNKNOWN)
    if (importance >= NotificationManagerImportance.HIGH) return
    if (notification.priority >= NotificationManagerImportance.HIGH) return

    val title =
      notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val text =
      (notification.extras.getCharSequence(Notification.EXTRA_TEXT)
          ?: notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
        ?.toString()
        .orEmpty()
    if (title.isBlank() && text.isBlank()) return

    scope.launch { repository.add(sbn.packageName, title, text) }
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  private companion object {
    val IMPORTANT_CATEGORIES =
      setOf(
        Notification.CATEGORY_CALL,
        Notification.CATEGORY_MESSAGE,
        Notification.CATEGORY_ALARM,
        Notification.CATEGORY_EVENT,
        Notification.CATEGORY_REMINDER,
      )
  }
}

/** أسماء محلية بدل استيراد NotificationManager كله في مسار الاستماع. */
private object NotificationManagerImportance {
  const val UNKNOWN = -1000
  const val HIGH = 4
}
