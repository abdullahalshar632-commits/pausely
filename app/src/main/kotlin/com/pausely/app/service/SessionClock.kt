package com.pausely.app.service

/**
 * حساب الوقت اللي بيتحسب على موقع — منطق نقي بيتختبر.
 *
 * الأخطاء هنا هي اللي بتظهر على الأجهزة الحقيقية بس: الشاشة بتطفي والأحداث
 * بتقف، فالفارق بين آخر نبضة واللي بعدها ممكن يبقى ساعات؛ ولو اتساب من غير
 * سقف بيتحوّل لدقايق مشاهدة وهمية. والعكس: على شاشة الحجب الوقت مايتحسبش أصلًا
 * لأن المستخدم مش بيتفرج.
 */
object SessionClock {

  /** أقصى فارق بين نبضتين يتحسب — أطول من كده معناه إن الشاشة كانت مطفية. */
  const val MAX_GAP_MILLIS = 20_000L

  /**
   * الوقت المتاح للحساب في النبضة دي.
   *
   * @param now وقت النبضة الحالية.
   * @param lastTick وقت آخر نبضة (0 = لسه مفيش تتبع).
   * @param domain الموقع اللي إحنا عليه دلوقتي (null = مفيش جلسة).
   * @param blockedDomain الموقع المعروض عليه شاشة الحجب (null = مفيش حجب).
   */
  fun delta(now: Long, lastTick: Long, domain: String?, blockedDomain: String?): Long {
    if (domain == null || lastTick == 0L) return 0L
    if (domain == blockedDomain) return 0L
    // فارق سالب معناه إن الساعة رجعت (تغيير وقت الجهاز): نتجاهله بدل ما نطرح وقت.
    return (now - lastTick).coerceIn(0L, MAX_GAP_MILLIS)
  }
}
