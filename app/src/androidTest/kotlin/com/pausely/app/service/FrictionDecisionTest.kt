package com.pausely.app.service

import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.pausely.app.R
import com.pausely.app.data.AppLocale
import com.pausely.app.data.UsageLimitRules
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * المسار الحرج الحقيقي على الجهاز: من الوصول للحد ⇦ شاشة الاحتكاك ⇦ قرار القفل.
 *
 * الاختبار بيمسك نفس الكلاسات اللي `MonitorService` بيستخدمها (نفس
 * `OverlayFrictionPresenter` ونفس `FrictionOverlayView`)، فلو النافذة مقدرتش
 * تتضاف أو زر القفل مابقاش بيقفل، الاختبار بيفشل.
 *
 * يتطلب جهازًا/محاكيًا متصلًا وصلاحية النوافذ العائمة.
 */
@RunWith(AndroidJUnit4::class)
class FrictionDecisionTest {

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val context = instrumentation.targetContext
  private val device = UiDevice.getInstance(instrumentation)

  /** نفس الـContext اللي النافذة بتبني بيه نصوصها، فالمقارنة بتطابق أي لغة. */
  private val ui = AppLocale.localized(context)

  private var presenter: OverlayFrictionPresenter? = null

  @Before
  fun allowOverlay() {
    assertEquals("targetContext لازم يكون تطبيق التطبيق", TARGET_PACKAGE, context.packageName)
    if (!Settings.canDrawOverlays(context)) {
      shell("appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow")
    }
    assertTrue(
      "صلاحية SYSTEM_ALERT_WINDOW مطلوبة لاختبار شاشة الاحتكاك",
      Settings.canDrawOverlays(context),
    )
  }

  @After
  fun cleanUp() {
    presenter?.hide()
    presenter = null
  }

  @Test
  fun frictionOverlayOpensClosesAndReportsLock() {
    val locked = AtomicReference<String?>(null)
    val lockFired = CountDownLatch(1)
    val active =
      newPresenter(
        onLock = { packageName, _ ->
          locked.set(packageName)
          lockFired.countDown()
        }
      )
    presenter = active

    active.show(request(visitIndex = 1))
    instrumentation.waitForIdleSync()

    // النافذة اتضافت فعليًا وظهرت للنظام، مش بس اتحطّت في متغير.
    val lockLabel = ui.getString(R.string.friction_lock)
    val lockButton = device.wait(Until.findObject(By.text(lockLabel)), WINDOW_TIMEOUT)
    assertNotNull("زر «$lockLabel» مش ظاهر — النافذة مااتضافتش", lockButton)
    assertTrue("مفروض النافذة تكون شغالة بعد ما ظهرت", active.isShowing)

    // «كمّل» مقفول في أول ثانية: ده جوهر شاشة الاحتكاك، مش زينة.
    val continueButton = device.findObject(By.text(ui.getString(R.string.friction_continue)))
    if (continueButton != null) {
      assertFalse("«كمّل» مفتوح قبل انتهاء الانتظار", continueButton.isEnabled)
    }

    lockButton.click()

    assertTrue("قرار القفل مارجعش في الوقت المتوقع", lockFired.await(5, TimeUnit.SECONDS))
    assertEquals("القفل اتبعت لتطبيق غلط", TARGET_PACKAGE, locked.get())
    assertFalse("النافذة فضلت معروضة بعد القفل", active.isShowing)
  }

  @Test
  fun overlayShowsTheSameUsageNumbersTheLimitRuleUses() {
    // نفس الأرقام اللي الرئيسية بتعرضها البطاقة: الحد بلغ، فالنسبة ١٠٠٪.
    val usedMillis = UsageLimitRules.limitMillis(LIMIT_MINUTES)
    assertTrue(UsageLimitRules.isReached(usedMillis, LIMIT_MINUTES))
    assertEquals(1f, UsageLimitRules.progress(usedMillis, LIMIT_MINUTES), 0.0001f)
    assertEquals(0, UsageLimitRules.remainingMinutes(usedMillis, LIMIT_MINUTES))

    val active = newPresenter(onLock = { _, _ -> })
    presenter = active
    active.show(request(visitIndex = 1))
    instrumentation.waitForIdleSync()

    val body = ui.getString(R.string.friction_body, LIMIT_MINUTES, LIMIT_MINUTES)
    assertNotNull(
      "نص الاستخدام («$body») مش ظاهر في شاشة الاحتكاك",
      device.wait(Until.findObject(By.text(body)), WINDOW_TIMEOUT),
    )
  }

  private fun request(visitIndex: Int) =
    FrictionRequest(
      packageName = TARGET_PACKAGE,
      appLabel = "Pausely",
      usedMinutes = LIMIT_MINUTES,
      limitMinutes = LIMIT_MINUTES,
      requiresUnlock = false,
      visitIndex = visitIndex,
    )

  private fun newPresenter(onLock: (String, String?) -> Unit) =
    OverlayFrictionPresenter(
      context = context,
      onLock = onLock,
      onContinue = { _, _ -> },
      onAlternative = {},
    )

  private fun shell(command: String): String {
    val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
    return android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor)
      .bufferedReader()
      .use { it.readText() }
  }

  private companion object {
    const val TARGET_PACKAGE = "com.pausely.app"
    const val LIMIT_MINUTES = 1
    const val WINDOW_TIMEOUT = 10_000L
  }
}
