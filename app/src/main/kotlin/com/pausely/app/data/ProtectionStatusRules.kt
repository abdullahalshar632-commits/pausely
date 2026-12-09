package com.pausely.app.data

/**
 * حالات الحماية الخمس زي ما الشاشة بتعرضها.
 *
 * الحالة مش «الخدمة شغالة/واقفة» بس: الخدمة بتفضل في الذاكرة بعد ما حلقة
 * المراقبة نفسها تموت، فالحقيقة بتتقاس من نبضة الفحص + اعتراض النظام لمحاولة
 * الإرجاع التلقائية.
 */
enum class ProtectionState {
  /** شغالة وبتنبض — الحالة اللي عايزينها. */
  Healthy,

  /** شغالة بس النبضة اتأخرت: الحلقة اتخنقت والخدمة بقت اسم من غير فعل. */
  Stale,

  /** شغالة من ثواني ولسه محصلش أول فحص (مش عطل). */
  Starting,

  /** واقفة فعلًا. */
  Stopped,

  /** واقفة، ومحاولة إرجاعها التلقائية اترفضت من النظام (أندرويد ١٢+). */
  RestartBlocked,
}

/**
 * قرار بطاقة الحماية — منطق نقي ومتستَّر، بدل شروط متكرّرة جوه الواجهة.
 *
 * «لسه محصلش فحص» مش عطل، عشان أول ثانيتين بعد التشغيل ما يبقاش لون أحمر كدّاب.
 *
 * كل الأوقات هنا وقت استيقاظ (`SystemClock.uptimeMillis`) مش ساعة حيطة: في
 * النوم العميق النبضة بتقف والحلقة نفسها بتقف معاها، فمقارنة بساعة حيطة كانت
 * بتقول «الحماية ماتت» الصبح وده غلط. والعيب الوحيد للوقت ده إنه بيبدأ من صفر
 * مع كل تشغيل للجهاز — وده اللي `checkedThisBoot` بتميّزه.
 */
object ProtectionStatusRules {

  /** النبضة كل دقيقة (وقت استيقاظ)؛ سكوت ٦ دقايق معناه إن الحلقة ماتت. */
  const val STALE_MINUTES = 6

  const val STALE_MILLIS = STALE_MINUTES * 60_000L

  fun state(
    running: Boolean,
    lastCheck: Long,
    restartBlocked: Boolean,
    now: Long,
  ): ProtectionState =
    when {
      running && !checkedThisBoot(lastCheck, now) -> ProtectionState.Starting
      // هنا النبضة من نفس التشغيل، يعني `lastCheck <= now` والفرق مش سالب.
      running && now - lastCheck > STALE_MILLIS -> ProtectionState.Stale
      running -> ProtectionState.Healthy
      restartBlocked -> ProtectionState.RestartBlocked
      else -> ProtectionState.Stopped
    }

  /** ٠ = مستحيل يكون وقت استيقاظ حقيقي، فمعناها «لسه محصلش أي فحص». */
  fun neverChecked(lastCheck: Long): Boolean = lastCheck <= 0L

  /**
   * فيه نبضة محفوظة من نفس تشغيل الجهاز؟ قيمة أحدث من عدّاد الاستيقاظ معناها
   * إن الجهاز اتفصل واتشغّل تاني، فالنبضة القديمة اتلغت ومش دليل على عطل.
   */
  fun checkedThisBoot(lastCheck: Long, now: Long): Boolean =
    !neverChecked(lastCheck) && lastCheck <= now

  /** العمر بالدقايق الكاملة للعرض، بحد أدنى صفر — عشان ما يطلعش سالب بعد إعادة التشغيل. */
  fun ageMinutes(lastCheck: Long, now: Long): Int =
    ((now - lastCheck).coerceAtLeast(0L) / 60_000L).toInt()
}
