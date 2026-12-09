package com.pausely.app.service

/**
 * عدّاد جلسة واحدة + وقفة إجبارية لتطبيق واحد (اعتراض التمرير اللانهائي).
 *
 * - الوقت بيتراكم بس طول ما التطبيق في المقدمة، فمش بيتحسب وقت إنت في تطبيق تاني.
 * - خروجة ورجوع سريع (أقل من [graceMillis]) بيكمّلوا نفس الجلسة، فمش ينفع
 *   المستخدم يطلع ويرجع كل شوية عشان يصفّر العدّاد ويستنى الحد من الأول.
 * - الوقفة مربوطة بالتطبيق نفسه: لو رجع له قبل ما تخلص، بتظهر تاني بالوقت الفاضل
 *   حتى لو كان قفل النافذة او خرج للرئيسية في النص.
 */
internal class SessionPauseGate(private val graceMillis: Long = DEFAULT_GRACE_MILLIS) {

  /** التطبيق اللي بنعدّ له دلوقتي (لو في المقدمة). */
  private var tracked: String? = null
  private var usedMillisValue = 0L
  private var lastTickAt = 0L

  /** آخر تطبيق خرج منه المستخدم ووقت الخروج، لمعرفة إذا الرجوع بيكمّل الجلسة. */
  private var leftFrom: String? = null
  private var leftAt = 0L

  private var pausedUntilValue = 0L
  private var pausedFor: String? = null

  /** الوقت المستهلك في الجلسة الحالية. */
  val usedMillis: Long
    get() = usedMillisValue

  /** نهاية الوقفة الحالية (بالمللي). */
  val pauseEndsAt: Long
    get() = pausedUntilValue

  /**
   * يحدّث العدّاد لنبضة واحدة. [applies] معناها إن التطبيق الأمامي داخل نطاق
   * الدرع (فيديو قصير أو تطبيق مشتت).
   */
  fun track(foreground: String, at: Long, applies: Boolean) {
    if (!applies) {
      if (tracked != null) {
        leftFrom = tracked
        leftAt = at
        tracked = null
        lastTickAt = 0L
      }
      return
    }
    if (tracked == foreground) {
      usedMillisValue += (at - lastTickAt).coerceAtLeast(0L)
      lastTickAt = at
      return
    }
    // رجوع لنفس التطبيق في نفس القعدة: كمّل العدّاد بدل ما يبدأ من الصفر.
    val sameSitting = leftFrom == foreground && leftAt != 0L && at - leftAt <= graceMillis
    if (!sameSitting) usedMillisValue = 0L
    tracked = foreground
    lastTickAt = at
    leftAt = 0L
  }

  fun isPaused(foreground: String, at: Long): Boolean =
    pausedFor == foreground && pausedUntilValue > at

  /** يبدأ الوقفة (أو يرجّع نهايتها لو هي شغالة) ويصفّر عدّاد الجلسة. */
  fun pause(foreground: String, at: Long, durationMillis: Long): Long {
    pausedFor = foreground
    if (pausedUntilValue <= at) pausedUntilValue = at + durationMillis
    usedMillisValue = 0L
    lastTickAt = if (tracked == foreground) at else 0L
    return pausedUntilValue
  }

  /** يصفّر العدّاد بس، بعد ما درع تاني خد وقفته — من غير ما يمسح وقفة سارية. */
  fun resetCounter(at: Long) {
    usedMillisValue = 0L
    lastTickAt = if (tracked != null) at else 0L
  }

  fun reset() {
    tracked = null
    usedMillisValue = 0L
    lastTickAt = 0L
    leftFrom = null
    leftAt = 0L
    pausedUntilValue = 0L
    pausedFor = null
  }

  private companion object {
    /** رجوع خلال دقيقة ونص يعتبر نفس القعدة؛ أكثر من كده جلسة جديدة. */
    const val DEFAULT_GRACE_MILLIS = 90_000L
  }
}
