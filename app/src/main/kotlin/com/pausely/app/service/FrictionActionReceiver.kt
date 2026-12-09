package com.pausely.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.pausely.app.MainActivity
import com.pausely.app.data.FrictionEvent
import com.pausely.app.data.FrictionLogRepository
import com.pausely.app.data.FrictionOutcome
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** أزرار إشعار الاحتكاك (FR-12): قفل أو إمهال. تُغلق الإشعار فورًا في الحالتين. */
class FrictionActionReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val packageName = intent.getStringExtra(EXTRA_PACKAGE) ?: return
    val action = intent.action ?: return
    val pendingResult = goAsync()
    val appContext = context.applicationContext

    CoroutineScope(Dispatchers.IO).launch {
      try {
        NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID)
        // نفس السجل اللي بتكتب فيه شاشة العرض — عشان نسبة الالتزام تشمل الطريقتين.
        val outcome =
          if (action == ACTION_CONTINUE) FrictionOutcome.Continued else FrictionOutcome.Locked
        runCatching {
          FrictionLogRepository(appContext)
            .append(
              FrictionEvent(
                date = LocalDate.now(),
                packageName = packageName,
                outcome = outcome,
                usedMinutes = 0,
                limitMinutes = 0,
                atMillis = System.currentTimeMillis(),
              )
            )
        }
        if (action == ACTION_CONTINUE) {
          // نفس قاعدة شاشة الاحتكاك: التمديد المحمي يحتاج فتح القفل أولًا.
          if (SecurityRepository(appContext).isPinSet()) {
            appContext.startActivity(
              Intent(appContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(MainActivity.EXTRA_UNLOCK_CONTINUE, packageName)
            )
          } else {
            val settings = SettingsRepository(appContext)
            settings.snoozeNow(packageName)
            settings.recordSnoozeDecision(packageName, settings.smartBlockEnabled.first())
          }
        } else if (action == ACTION_LOCK) {
          appContext.startActivity(
            Intent(Intent.ACTION_MAIN)
              .addCategory(Intent.CATEGORY_HOME)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          )
        }
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    const val ACTION_LOCK = "com.pausely.app.action.LOCK"
    const val ACTION_CONTINUE = "com.pausely.app.action.CONTINUE"
    const val EXTRA_PACKAGE = "package"
    private const val NOTIFICATION_ID = 2001
  }
}
