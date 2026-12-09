package com.pausely.app.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.pausely.app.R

/**
 * إشعار لكل إنجاز بيتفتح فعلًا — مرة واحدة، مش كل ما الشاشة تتفتح.
 *
 * الإنجازات بقت محسوبة من بيانات حقيقية (يوم بدليل)، فالإشعار هنا معناه
 * «عملته» مش «العداد وصلك». أول تحميل بعد التحديث بيسجّل الموجود بصمت
 * عشان ما يزعجكوش بخمس إشعارات مرة واحدة.
 */
class AchievementNotifier(context: Context) {

  private val appContext = context.applicationContext
  private val prefs =
    appContext.getSharedPreferences("achievements_notified", Context.MODE_PRIVATE)

  /** كل الإنجازات المفتوحة حاليًا (بمفاتيح نصوصها) — بيرجّع الجديد بس. */
  fun notifyNew(unlocked: List<Int>): List<Int> {
    if (unlocked.isEmpty()) return emptyList()
    val stored = prefs.getStringSet(KEY, null)
    val seen = stored.orEmpty()
    val fresh = unlocked.filter { it.toString() !in seen }
    // أول مرة (مفيش لستة محفوظة): نسجّل بصمت بدل ما نفجّر إشعارات قديمة.
    if (stored == null) {
      prefs.edit().putStringSet(KEY, unlocked.map(Int::toString).toSet()).apply()
      return emptyList()
    }
    if (fresh.isEmpty()) return emptyList()
    prefs.edit().putStringSet(KEY, seen + fresh.map(Int::toString)).apply()
    post(fresh)
    return fresh
  }

  private fun post(titles: List<Int>) {
    val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      manager.getNotificationChannel(CHANNEL_ID) == null
    ) {
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_ID,
          appContext.getString(R.string.ach_unlocked_channel),
          NotificationManager.IMPORTANCE_DEFAULT,
        )
      )
    }
    titles.forEachIndexed { index, titleRes ->
      val notification =
        NotificationCompat.Builder(appContext, CHANNEL_ID)
          .setSmallIcon(android.R.drawable.ic_menu_recent_history)
          .setContentTitle(
            appContext.getString(R.string.ach_unlocked_title, appContext.getString(titleRes))
          )
          .setContentText(appContext.getString(R.string.ach_unlocked_body))
          .setAutoCancel(true)
          .setOnlyAlertOnce(true)
          .build()
      runCatching { manager.notify(NOTIFICATION_BASE_ID + index, notification) }
    }
  }

  private companion object {
    const val KEY = "unlocked"
    const val CHANNEL_ID = "achievements"
    const val NOTIFICATION_BASE_ID = 4200
  }
}
