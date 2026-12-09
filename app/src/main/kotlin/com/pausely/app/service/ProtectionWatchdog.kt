package com.pausely.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.pausely.app.data.RestoreRules
import com.pausely.app.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "ProtectionWatchdog"

/**
 * شبكة أمان للمراقبة: بتعيد تشغيل الخدمة بعد ما النظام أو شركة الموبايل
 * تقتلها، وبتتأكد كل نص ساعة إنها لسه شغالة.
 *
 * من غيرها، أي قتل صامت للخدمة = حماية واقفة وأرقام ناقصة لحد ما المستخدم
 * يفتح التطبيق تاني. المستخدم مش هيعرف إن ده حصل أصلًا.
 */
object ProtectionWatchdog {

  private const val REQUEST_RESTART = 4101
  private const val REQUEST_PERIODIC = 4102
  private const val RESTART_DELAY_MILLIS = 2_000L
  private const val PERIOD_MILLIS = 30 * 60_000L

  /** رجوع سريع بعد إغلاق التطبيق من «الأخيرة». */
  fun scheduleRestart(context: Context) {
    val manager = context.getSystemService(AlarmManager::class.java) ?: return
    val pending = pendingIntent(context, REQUEST_RESTART)
    val triggerAt = System.currentTimeMillis() + RESTART_DELAY_MILLIS
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
      } else {
        manager.set(AlarmManager.RTC_WAKEUP, triggerAt, pending)
      }
    }
  }

  /**
   * فحص دوري (كل نص ساعة) — تكرار غير دقيق عمدًا: الغرض إن أي قتل طويل
   * ما يعدّيش من غير ما نلاحظه، مش دقة التوقيت.
   */
  fun schedulePeriodic(context: Context) {
    val manager = context.getSystemService(AlarmManager::class.java) ?: return
    val pending = pendingIntent(context, REQUEST_PERIODIC)
    runCatching {
      manager.setInexactRepeating(
        AlarmManager.RTC,
        System.currentTimeMillis() + PERIOD_MILLIS,
        PERIOD_MILLIS,
        pending,
      )
    }
  }

  fun cancel(context: Context) {
    val manager = context.getSystemService(AlarmManager::class.java) ?: return
    manager.cancel(pendingIntent(context, REQUEST_RESTART))
    manager.cancel(pendingIntent(context, REQUEST_PERIODIC))
  }

  private fun pendingIntent(context: Context, requestCode: Int): PendingIntent {
    val intent =
      Intent(context, ProtectionWatchdogReceiver::class.java).apply {
        action = ACTION_CHECK
      }
    return PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  const val ACTION_CHECK = "com.pausely.app.action.PROTECTION_CHECK"
}

/**
 * بيشغّل الخدمة تاني لو فيه تطبيقات مراقَبة وهي مش شغالة.
 *
 * أندرويد ١٢+ بيمنع بدء خدمة أمامية من الخلفية في حالات كتير، فالمحاولة
 * ملفوفة بـ`runCatching`؛ اللي بيفضل مضمون هو بووت الجهاز + فتح التطبيق،
 * وده اللي بنغطيه في الواجهة ببطاقة «الحماية وقفت».
 */
class ProtectionWatchdogReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != ProtectionWatchdog.ACTION_CHECK) return
    val pending = goAsync()
    val appContext = context.applicationContext
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val settings = SettingsRepository(appContext)
        // المنبّه **مش** بيكتب نبضة الفحص: كان بيكتبها كل نص ساعة حتى والخدمة
        // واقفة أو حلقتها ميتة، فالبطاقة كانت تقول «آخر فحص قبل دقيقة» وحلقة
        // المراقبة مش شغالة. «آخر فحص» بقى مصدره `MonitorService` وحده.
        val watched = runCatching { settings.watchedApps.first() }.getOrDefault(emptyList())
        if (!RestoreRules.shouldRestartMonitor(MonitorService.isRunning(), watched.size)) {
          return@launch
        }
        // أندرويد ١٢+ بيرمي ForegroundServiceStartNotAllowedException لو البدء
        // جاي من الخلفية. الفشل ده مش تفصيلة لوج: معناه الحماية واقفة والشاشة
        // بتقول الأحمر من غير سبب، فبنسجّله عشان البطاقة تشرحه وتدّي زر.
        runCatching { MonitorService.start(appContext) }
          .onFailure {
            Log.w(TAG, "تعذّر إرجاع المراقبة: ${it.message}", it)
            runCatching { settings.markProtectionRestartBlocked() }
          }
      } finally {
        pending.finish()
      }
    }
  }
}
