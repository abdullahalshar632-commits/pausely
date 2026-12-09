package com.pausely.app

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pausely.app.service.RiskAlertNotifier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * يتكلم مع NotificationManager الحقيقي على الجهاز/المحاكي:
 * ينشر تنبيه الخطر ويتأكد من القناة والعنوان والنص، ثم يمسحه.
 * يتطلب جهازًا متصلًا: `./gradlew connectedDebugAndroidTest`
 */
@RunWith(AndroidJUnit4::class)
class RiskAlertNotifierTest {

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val context = instrumentation.targetContext
  private val manager by lazy { context.getSystemService(NotificationManager::class.java) }

  @Before
  fun allowNotifications() {
    assertEquals("targetContext لازم يكون تطبيق التطبيق", TARGET_PACKAGE, context.packageName)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      // API متزامن ومقصود للاختبارات؛ لا يعتمد على هوية/مستخدم shell.
      runCatching {
        instrumentation.uiAutomation.grantRuntimePermission(
          context.packageName,
          Manifest.permission.POST_NOTIFICATIONS,
        )
      }
      if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
        // احتياطي: نقرأ خرج الأمر حتى ينتهي فعلًا قبل الفحص.
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
      }
    }
    assertTrue(
      "الإشعارات ممنوعة؛ الاختبار يحتاج POST_NOTIFICATIONS",
      NotificationManagerCompat.from(context).areNotificationsEnabled(),
    )
  }

  @After
  fun clearRiskNotifications() {
    manager.activeNotifications
      .filter { it.notification.channelId == CHANNEL_ID }
      .forEach { manager.cancel(it.id) }
  }

  @Test
  fun postsRiskNotificationWithScoreAndChannel() {
    RiskAlertNotifier(context).show(78)

    val record = awaitRiskNotification()
    assertNotNull("تنبيه الخطر لم يظهر في NotificationManager", record)
    val notification = record!!.notification

    assertEquals(CHANNEL_ID, notification.channelId)
    assertEquals(
      context.getString(R.string.risk_alert_title),
      notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
    )
    assertEquals(
      context.getString(R.string.risk_alert_text, 78),
      notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
    )
  }

  private fun awaitRiskNotification(): StatusBarNotification? {
    repeat(40) {
      manager.activeNotifications
        .firstOrNull { it.notification.channelId == CHANNEL_ID }
        ?.let { return it }
      SystemClock.sleep(50)
    }
    return null
  }

  private fun shell(command: String): String {
    val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
    return ParcelFileDescriptor.AutoCloseInputStream(descriptor)
      .bufferedReader()
      .use { it.readText() }
  }

  private companion object {
    const val CHANNEL_ID = "risk_alerts"
    const val TARGET_PACKAGE = "com.pausely.app"
  }
}
