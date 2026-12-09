package com.pausely.app.service

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.pausely.app.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * تقليل الإشعارات في وضع الديتوكس عبر «عدم الإزعاج» (أولوية فقط).
 *
 * أندرويد يمنع تغيير الفلتر بدون إذن `ACCESS_NOTIFICATION_POLICY`، وبنرجّع الفلتر
 * اللي كان مفعّل قبل الديتوكس بدل ما نسيب الجهاز صامتًا بعد انتهائه.
 */
object DetoxDnd {

  private const val TAG = "ScrollFriction"

  /** إذن عدم الإزعاج ممنوح؟ */
  fun canReduce(context: Context): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return false
    return manager.isNotificationPolicyAccessGranted
  }

  /** يفتح شاشة إذن عدم الإزعاج في إعدادات النظام. */
  fun openPermissionSettings(context: Context) {
    runCatching {
      context.startActivity(
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    }
  }

  /** يُطبّق/يرفع تقليل الإشعارات حسب حالة الديتوكس. */
  fun sync(context: Context, enabled: Boolean) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    val settings = SettingsRepository(context)
    if (enabled) {
      if (!manager.isNotificationPolicyAccessGranted) return
      if (manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
        return
      }
      // نحفظ الفلتر الأصلي مرة واحدة فقط عشان الرجوع يبقى صحيح.
      val restore =
        runBlocking { runCatching { settings.dndRestoreFilter.first() }.getOrNull() }
      if (restore == null) {
        runBlocking {
          runCatching {
            settings.setDndRestoreFilter(manager.currentInterruptionFilter)
          }
        }
      }
      runCatching {
          manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        }
        .onFailure { Log.w(TAG, "تعذّر تفعيل عدم الإزعاج", it) }
    } else {
      val restore = runBlocking { runCatching { settings.dndRestoreFilter.first() }.getOrNull() }
      if (restore == null) return
      if (!manager.isNotificationPolicyAccessGranted) return
      runCatching {
          manager.setInterruptionFilter(restore)
          runBlocking { settings.setDndRestoreFilter(null) }
        }
        .onFailure { Log.w(TAG, "تعذّر إرجاع فلتر الإشعارات", it) }
    }
  }
}
