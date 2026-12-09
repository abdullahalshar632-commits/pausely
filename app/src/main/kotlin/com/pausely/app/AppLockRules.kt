package com.pausely.app

/**
 * متى يظهر قفل التطبيق — منطق نقي بيتحسب من أعلام الشل، والشاشة بتنفّذه بس.
 *
 * ليه مستخرَج في دالة لوحده: الشرط ده **اتشال بصمت مرة** في تفكيك الشل —
 * `AppLockGate` كان بيتنادى من غير أي تحقق من اكتمال الإعداد، فقفلٌ بيطلب رقمًا
 * سريًا كان بيغطي شاشة اختيار اللغة في نص الـonboarding، ولو المستخدم نسي
 * الرقم كان بيفضل واقف مكانه بلا طريق. الكود المدفون جوه Composable مالوش أي
 * حماية من نوع الغلط ده؛ دالة نقية + تست بيمنعوا تكراره.
 */
internal object AppLockRules {

  /**
   * القفل بيظهر بعد اكتمال الإعداد بس، ولما يكون فيه رقم سري فعلاً، ولما يكون
   * التطبيق مقفول — ومن غير ما يزاحم بوابة تانية (`كمّل` أو فتح تطبيق محظور)
   * لأن دول بيلبسوا نفس الشاشة ولازم واحد بس يظهر.
   *
   * [pinSet] و[onboardingDone] بـ`null` معناها «لسه بنقرا الحالة»، فمبنقفلش
   * قبل ما نعرفها (وإلا الشاشة كانت هتبلّع أول لحظة بلا سبب).
   */
  fun shouldShow(
    pinSet: Boolean?,
    onboardingDone: Boolean?,
    appUnlocked: Boolean,
    pendingContinue: String?,
    pendingBlockedApp: String?,
  ): Boolean =
    onboardingDone == true &&
      pinSet == true &&
      !appUnlocked &&
      pendingContinue == null &&
      pendingBlockedApp == null
}
