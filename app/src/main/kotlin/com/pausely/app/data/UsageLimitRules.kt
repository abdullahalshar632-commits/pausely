package com.pausely.app.data

/**
 * قواعد الحد اليومي كدوال نقية (بلا أندرويد) عشان تتختبر مباشرة.
 *
 * القاعدة الأساسية: **بلوغ الحد = تجاوز**. استخدام ٣٠ دقيقة بحد ٣٠ دقيقة يتحسب
 * تجاوزًا، وده متسق بين شاشة الاحتكاك (`MonitorService`) والالتزام
 * (`DisciplineRules`) والتعافي (`RelapseRecoveryRules`).
 */
object UsageLimitRules {

  const val MILLIS_PER_MINUTE = 60_000L

  fun limitMillis(limitMinutes: Int): Long = limitMinutes.coerceAtLeast(0) * MILLIS_PER_MINUTE

  /** هل وصل الحد؟ `limitMinutes <= 0` معناها مفيش حد، فالإجابة لا دايمًا. */
  fun isReached(usedMillis: Long, limitMinutes: Int): Boolean =
    limitMinutes > 0 && usedMillis >= limitMillis(limitMinutes)

  /** نسبة التقدّم للعرض: مقصوصة بين ٠ و١، وصفر لو مفيش حد. */
  fun progress(usedMillis: Long, limitMinutes: Int): Float =
    if (limitMinutes <= 0) 0f
    else (usedMillis.toFloat() / limitMillis(limitMinutes).toFloat()).coerceIn(0f, 1f)

  /**
   * نسبة الالتزام بالحد: ١ تحت الحد، وتقل تدريجيًا كل ما عدّى.
   * بتستخدمها بطاقة التقييم عشان ما تديش نقاط كاملة لتطبيق عدّى حده.
   */
  fun complianceRatio(usedMillis: Long, limitMinutes: Int): Double {
    if (limitMinutes <= 0) return 0.0
    val limit = limitMillis(limitMinutes)
    if (usedMillis <= limit) return 1.0
    return limit.toDouble() / usedMillis
  }

  fun usedMinutes(usedMillis: Long): Int = (usedMillis / MILLIS_PER_MINUTE).toInt()

  /** الدقايق المتبقية قبل الحد (بتقرّب لفوق)؛ صفر لو وصل أو عدّى. */
  fun remainingMinutes(usedMillis: Long, limitMinutes: Int): Int {
    if (limitMinutes <= 0) return 0
    val remaining = limitMillis(limitMinutes) - usedMillis
    if (remaining <= 0) return 0
    return ((remaining + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE).toInt()
  }

  /** الحزم اللي وصلت حدها، بترتيب قائمة المراقبة نفسها. */
  fun overLimitPackages(usageMillis: Map<String, Long>, watched: List<WatchedApp>): List<String> =
    watched
      .filter { app -> isReached(usageMillis[app.packageName] ?: 0L, app.limitMinutes) }
      .map { it.packageName }
}
