package com.pausely.app

import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pausely.app.service.DetoxPresenter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * يتأكد أن نافذة الحماية التكيفية الحقيقية تُضاف وتُزال، بنفس المقدّم
 * اللي تستخدمه MonitorService. يتطلب جهازًا متصلًا وصلاحية overlay.
 */
@RunWith(AndroidJUnit4::class)
class AdaptiveGuardTest {

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val context = instrumentation.targetContext

  @Before
  fun allowOverlay() {
    assertEquals("targetContext لازم يكون تطبيق التطبيق", TARGET_PACKAGE, context.packageName)
    if (!Settings.canDrawOverlays(context)) {
      // نقرأ خرج الأمر حتى ينتهي فعلًا قبل فحص الصلاحية.
      shell("appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow")
    }
    assertTrue(
      "صلاحية SYSTEM_ALERT_WINDOW مطلوبة لاختبار نافذة الحماية",
      Settings.canDrawOverlays(context),
    )
  }

  @Test
  fun adaptiveGuardWindowShowsAndHides() {
    val presenter = DetoxPresenter(context, onGoHome = {})
    try {
      presenter.show(
        appLabel = "Facebook",
        endsAt = System.currentTimeMillis() + 60_000L,
        titleRes = R.string.adaptive_overlay_title,
      )
      // الإضافة تتم على الـ main looper؛ ننتظر المهمة المعلّقة لتمييز النجاح من فشل addView.
      instrumentation.runOnMainSync {}
      assertTrue("نافذة الحماية التكيفية لم تُضف", presenter.isShowing)
    } finally {
      presenter.hide()
    }
    instrumentation.runOnMainSync {}
    assertFalse("نافذة الحماية التكيفية لم تُزل", presenter.isShowing)
  }

  private fun shell(command: String): String {
    val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
    return ParcelFileDescriptor.AutoCloseInputStream(descriptor)
      .bufferedReader()
      .use { it.readText() }
  }

  private companion object {
    const val TARGET_PACKAGE = "com.pausely.app"
  }
}
