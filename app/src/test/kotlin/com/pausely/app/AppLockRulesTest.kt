package com.pausely.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قفل التطبيق: متى يظهر ومتى يسيب الشاشة لغيرها.
 *
 * التست الأول هو الانحدار اللي حصل فعلًا: رقم سري اتسجل في خطوة الإعداد الأولى،
 * والتطبيق اتقفل قبل ما الإعداد يخلص، فالقفل طلع فوق شاشة اختيار اللغة.
 */
class AppLockRulesTest {

  private fun show(
    pinSet: Boolean? = true,
    onboardingDone: Boolean? = true,
    appUnlocked: Boolean = false,
    pendingContinue: String? = null,
    pendingBlockedApp: String? = null,
  ) = AppLockRules.shouldShow(
    pinSet = pinSet,
    onboardingDone = onboardingDone,
    appUnlocked = appUnlocked,
    pendingContinue = pendingContinue,
    pendingBlockedApp = pendingBlockedApp,
  )

  @Test
  fun `a pin set mid-onboarding never locks the onboarding screens`() {
    assertFalse(show(pinSet = true, onboardingDone = false))
    assertFalse(show(pinSet = true, onboardingDone = null))
  }

  @Test
  fun `the app locks on first open once onboarding is done`() {
    assertTrue(show())
  }

  @Test
  fun `an unlocked app does not ask again`() {
    assertFalse(show(appUnlocked = true))
  }

  @Test
  fun `no pin means nothing to unlock`() {
    assertFalse(show(pinSet = false))
  }

  @Test
  fun `a pin we have not read yet must not flash a lock screen`() {
    assertFalse(show(pinSet = null))
  }

  @Test
  fun `a pending continue request owns the screen instead of the lock`() {
    assertFalse(show(pendingContinue = "com.zhiliaoapp.musically"))
  }

  @Test
  fun `a pending blocked-app unlock owns the screen instead of the lock`() {
    assertFalse(show(pendingBlockedApp = "com.instagram.android"))
  }

  @Test
  fun `the lock returns after the app goes to the background`() {
    // الشل بيصفّر appUnlocked عند ON_STOP، فالحالة دي هي اللي بتحصل عند الرجوع.
    assertTrue(show(appUnlocked = false))
  }
}
