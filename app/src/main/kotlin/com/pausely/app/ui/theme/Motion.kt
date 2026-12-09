package com.pausely.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * إيقاع الحركة المختار من «المظهر»: تعبيري (١×)، هادي (أبطأ)، أو بدون حركة.
 * القيم عالمية وبتتقرأ وقت التركيب، فكل الأنيميشن الموجود في التطبيق بيتبعها
 * من غير ما نلمس أي شاشة.
 */
object PauselyMotionProfile {
  @Volatile var enabled: Boolean = true
  @Volatile var speed: Float = 1f

  /**
   * مدة نهائية: أقصر مدة ممكنة لو الحركة متوقفة، وإلا المدة × سرعة الإيقاع.
   * ممنوع صفر: المواصفات اللانهائية في Compose بتقسم على المدة وبتنهار.
   */
  fun ms(base: Int): Int =
    if (!enabled) MIN_MILLIS else (base * speed).toInt().coerceAtLeast(MIN_MILLIS)

  /** أقل من كده Compose بيتعامل معاه كأنيميشن مش موجود أصلًا. */
  private const val MIN_MILLIS = 1
}

/**
 * حركة التطبيق كلها من هنا: مدد قصيرة، منحنى واحد مُعتمَد، ومفيش حركة مستمرة
 * من غير سبب. أي أنيميشن جديد ياخد قيمه من الكائن ده عشان الإيقاع يفضل واحد
 * في كل الشاشات — ويحترم اختيار «بدون حركة» تلقائيًا.
 */
object PauselyMotion {
  /** رد الفعل على اللمس — لازم يبان فورًا. */
  val Instant: Int get() = PauselyMotionProfile.ms(90)

  /** تغييرات الحالة الصغيرة (شفافية، لون، سهم). */
  val Fast: Int get() = PauselyMotionProfile.ms(150)

  /** الحركة الافتراضية (دخول عنصر، تبديل تبويب). */
  val Base: Int get() = PauselyMotionProfile.ms(240)

  /** الحركة «الهادية»: أرقام كبيرة، لفّات، انتقالات شاشة كاملة. */
  val Calm: Int get() = PauselyMotionProfile.ms(380)

  /** دخول بطل الشاشة: أطول شوية عشان يبان متعمّد مش مستعجل. */
  val Reveal: Int get() = PauselyMotionProfile.ms(560)

  /** تسلسل ظهور القوائم: الفرق بين كل عنصر والذي بعده. */
  val Stagger: Long get() = PauselyMotionProfile.ms(60).toLong()

  /** نبضة الخلفية المحيطة: بطيئة جدًا، لدرجة إنها تتحس مش تتشاف. */
  val Ambient: Int get() = PauselyMotionProfile.ms(12_000)

  /** زحف هالات الخلفية (aurora) — الحركة المستمرة الوحيدة في التطبيق. */
  val Drift: Int get() = PauselyMotionProfile.ms(26_000)

  /** انتقال شاشة كاملة: بزغ + طلعة خفيفة. */
  val Page: Int get() = PauselyMotionProfile.ms(420)

  /** هل الحركة مفعّلة أصلًا؟ (المكوّنات اللي مش بتقبل مدة صفر بتسأل هنا) */
  val isEnabled: Boolean get() = PauselyMotionProfile.enabled

  val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
  val Emphasized: Easing = CubicBezierEasing(0.16f, 0.84f, 0.2f, 1f)
  val Exit: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

  fun <T> tween(durationMillis: Int = Base, easing: Easing = Emphasized): TweenSpec<T> =
    androidx.compose.animation.core.tween(
      durationMillis = PauselyMotionProfile.ms(durationMillis),
      easing = easing,
    )

  /** زنبرك للدخول: لو الحركة متوقفة بنقفز على الحالة النهائية على طول. */
  fun <T> spring(
    dampingRatio: Float = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
    stiffness: Float = androidx.compose.animation.core.Spring.StiffnessMediumLow,
  ) =
    if (!PauselyMotionProfile.enabled) snap<T>()
    else androidx.compose.animation.core.spring<T>(dampingRatio = dampingRatio, stiffness = stiffness)
}

/**
 * تغذية راجعة للمس: العنصر يتراجع قليلًا بدل ما يفضل ثابت. بيرجّع Modifier
 * عشان أي عنصر (Surface/Row/Box) يستخدمه من غير ما يتغيّر شكله.
 */
@Composable
fun Modifier.pressFeedback(
  interaction: MutableInteractionSource,
  scaleDown: Float = 0.975f,
): Modifier {
  if (!PauselyMotion.isEnabled) return this
  val pressed by interaction.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (pressed) scaleDown else 1f,
      animationSpec = spring(
        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
        stiffness = androidx.compose.animation.core.Spring.StiffnessHigh,
      ),
      label = "pressFeedback",
    )
  return graphicsLayer { scaleX = scale; scaleY = scale }
}
