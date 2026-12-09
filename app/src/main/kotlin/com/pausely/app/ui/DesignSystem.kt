package com.pausely.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.LocalAppearance
import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.ui.theme.PauselyRadius

/**
 * خلفية التطبيق: سطح واحد مسطّح، وفوقه هالة إشارة بتتنفّس ببطء (نعناعي فوق،
 * وكهرماني دافئ تحت) — لمسة واحدة بس، عشان المحتوى هو اللي يقود.
 *
 * الهالة مرسومة مرة واحدة وبيتحرّك شفافيتها على الـlayer، مش بتعيد الرسم كل
 * فريم — الحركة تتحس ومش تكلّف.
 */
@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  val dark = scheme.background.luminance() < 0.4f
  // الشريط دايمًا «شعرة أغمق» من الخلفية: في الغامق بننزل لتحت، وفي الفاتح
  // بنغسل الورق بلمسة إشارة بدل رمادي ميت.
  val topBand = if (dark) scheme.surfaceContainerLowest else scheme.primary
  val topBandAlpha = if (dark) 0.4f else 0.055f
  Box(modifier = modifier.fillMaxSize().background(scheme.background)) {
    AmbientGlow()
    Box(
      Modifier.fillMaxWidth().height(170.dp)
        .background(
          Brush.verticalGradient(
            0f to topBand.copy(alpha = topBandAlpha),
            1f to Color.Transparent,
          )
        )
    )
    // فينييت: الأطراف تغمق شعرة، فالشاشة بتبقى «عميقة» مش مسطّحة. في الفاتح
    // بنستغنى عنه لأن الورق مفيهوش عمق، وبيبقى مجرد وسخ.
    if (dark) {
      Box(
        Modifier.fillMaxSize().drawWithCache {
          val brush =
            Brush.radialGradient(
              colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f)),
              center = Offset(size.width * 0.5f, size.height * 0.42f),
              radius = size.maxDimension * 0.82f,
            )
          onDrawBehind { drawRect(brush) }
        }
      )
    }
    content()
  }
}

/**
 * لمسة الهالة على سطح: غسلة إشارة باهتة من الحافة العليا بتتلاشى قبل نص السطح،
 * فالبطاقة والحوار بيبانوا جزء من الضوء اللي في الخلفية بدل صندوق مسطّح فوقه.
 */
@Composable
fun Modifier.signalAura(shape: Shape): Modifier {
  val scheme = MaterialTheme.colorScheme
  val dark = scheme.background.luminance() < 0.4f
  val tint = scheme.primary.copy(alpha = if (dark) 0.10f else 0.065f)
  val fade = if (dark) 0.4f else 0.28f
  return drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val brush = Brush.verticalGradient(0f to tint, fade to Color.Transparent)
    onDrawBehind { clipPath(path) { drawRect(brush) } }
  }
}

/** سطح البطاقة مع الهالة: طبقة الضوء جوّه الحواف، والمحتوى فوقها. */
@Composable
fun AuraSurface(
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(PauselyRadius.Card),
  content: @Composable () -> Unit,
) {
  Box(modifier) {
    Box(Modifier.matchParentSize().signalAura(shape))
    content()
  }
}

/** لون سطح بلمسة إشارة — للحوارات اللي مش بتقبل تدرّج على خلفيتها. */
@Composable
fun auraSurfaceColor(): Color {
  val scheme = MaterialTheme.colorScheme
  val dark = scheme.background.luminance() < 0.4f
  return lerp(scheme.surfaceContainerLow, scheme.primary, if (dark) 0.06f else 0.04f)
}

/**
 * الحقل الشفقي: شرائح ضوء واسعة مثبّتة على حروف الشاشة — غسيل من فوق بينزل
 * على الرأس والبطاقة الأولى، ولمسة أضعف تحت. الحركة «تنفّس» بس (حجم وشفافية
 * بحركة أقل من عشرة بكسل)، مفيش زحف عريض بيلف على الشاشة: الشكل بيفضل واقف
 * في مكانه والمستخدم بيحس إنه حيّ من غير ما عينه تتبعه.
 *
 * مفتاح «هالة الخلفية المتحركة» بيوقف الحركة ومش بيشيل الهالة: الخلفية
 * المسطّحة الفاضية هي اللي كانت بتخلي التصميم يبان «ساده» أول ما المفتاح يتقفل.
 */
@Composable
fun AmbientGlow(modifier: Modifier = Modifier, intensity: Float = 1f) {
  val scheme = MaterialTheme.colorScheme
  val appearance = LocalAppearance.current
  val animate = appearance.glow && PauselyMotion.isEnabled
  val dark = scheme.background.luminance() < 0.4f
  // على أسود، أي شفافية عالية بتتحوّل لبقعة بحدود واضحة؛ في الغامق بنسيب
  // «لمسة» لون بدل مساحة مصبوغة، والفاتح محتاج نسبة أقل أصلاً.
  // لون واحد بس (نعناعي): الكهرماني على أسود بيطلع بنّي طيني، والهالة لازم
  // تفضل أخضر نضيف. العمق بييجي من فرق الشفافية بين الطبقات.
  val signalAlpha =
    (if (dark) 0.20f else 0.065f) * intensity * (if (appearance.glow) 1f else 0.78f)
  val phase = auroraPhase(animate, 24_000, "auroraPhase")
  Box(
    modifier
      .fillMaxSize()
      .graphicsLayer {
        // تنفّس واحد للغسيل كله: ٢٫٥٪ في الحجم و١٠٪ في الشفافية. مفيش أي
        // انتقال مكاني، فمفيش شكل بيلف على الشاشة يشد العين.
        val scale = 0.985f + 0.03f * phase
        scaleX = scale
        scaleY = scale
        alpha = 0.88f + 0.12f * phase
      }
      .drawWithCache {
        // الإحداثيات بنسب من مساحة الرسم نفسها: الشكل بيفضل صح على أي مقاس
        // شاشة، ومفيش طبقات أكبر من الشاشة بتتاكل منها ذاكرة.
        val w = size.width
        val h = size.height
        val blooms =
          listOf(
            // الغسيل الأساسي: مركزه فوق الحد العلوي، فنصه اللي تحت هو اللي
            // بيبان — ضوء نازل على الرأس والبطاقة الأولى.
            softBloom(scheme.primary, signalAlpha, w * 0.5f, -h * 0.04f, w * 1f),
            // لمعة فوق ناحية اليمين: عمق تاني من غير دايرة باينة.
            softBloom(scheme.primary, signalAlpha * 0.55f, w * 1.06f, h * 0.16f, w * 0.7f),
            // لمسة تحت خلف البار السفلي — بتقفل الشاشة من تحت بهدوء.
            softBloom(scheme.primary, signalAlpha * 0.5f, w * 0.04f, h * 1.02f, w * 0.82f),
          )
        onDrawBehind {
          val native = drawContext.canvas.nativeCanvas
          blooms.forEach { bloom ->
            native.drawCircle(bloom.cx, bloom.cy, bloom.radius, bloom.gradient)
            native.drawCircle(bloom.cx, bloom.cy, bloom.radius, bloom.grain)
          }
        }
      }
  )
}

/**
 * بلاطة ضوضاء ١٢٨×١٢٨: بكسل من كل اتنين أبيض بشفافية ١/٢٥٥، والباقي شفاف.
 * مرسومة فوق الهالة بتمنع التدرّج البطيء إنه يتقطّع لشرائح (dithering يدوي،
 * لأن Paint.isDither بيشتغل في وضع ١٦ بت بس).
 */
private val auroraNoise: android.graphics.Bitmap by lazy {
  val size = 128
  val random = java.util.Random(7)
  val pixels = IntArray(size * size) { if (random.nextBoolean()) 0x01FFFFFF else 0 }
  android.graphics.Bitmap.createBitmap(pixels, size, size, android.graphics.Bitmap.Config.ARGB_8888)
}

/** شريحة ضوء واحدة: التدرّج، الحبيبات، ومركزها ونصف قطرها بالبكسل. */
private class SoftBloom(
  val cx: Float,
  val cy: Float,
  val radius: Float,
  val gradient: android.graphics.Paint,
  val grain: android.graphics.Paint,
)

/**
 * تبني فرشاة الهالة مرة واحدة مع الكاش: تدرّج أندرويد الأصلي بـ١٣ وقفة وهبوط
 * ناعم (smoothstep)، وفوقه حبيبات عشوائية بفرق درجة واحدة — هي اللي بتكسر
 * «شرائح» الـ٨ بت اللي بتظهر كخطوط على مساحة كبيرة (Paint.isDither بيشتغل
 * في وضع ١٦ بت بس).
 */
private fun softBloom(color: Color, alpha: Float, cx: Float, cy: Float, radius: Float): SoftBloom {
  val stops =
    floatArrayOf(0f, 0.08f, 0.16f, 0.25f, 0.34f, 0.43f, 0.52f, 0.61f, 0.70f, 0.78f, 0.85f, 0.92f, 1f)
  val colors =
    IntArray(stops.size) { i ->
      val t = stops[i]
      val falloff = 1f - t * t * (3f - 2f * t)
      color.copy(alpha = alpha * falloff).toArgb()
    }
  val gradient =
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
      shader =
        android.graphics.RadialGradient(
          cx,
          cy,
          radius,
          colors,
          stops,
          android.graphics.Shader.TileMode.CLAMP,
        )
      isDither = true
    }
  val grain =
    android.graphics.Paint().apply {
      shader =
        android.graphics.BitmapShader(
          auroraNoise,
          android.graphics.Shader.TileMode.REPEAT,
          android.graphics.Shader.TileMode.REPEAT,
        )
    }
  return SoftBloom(cx, cy, radius, gradient, grain)
}

/**
 * مرحلة تنفّس الهالة: متحركة، أو رقم ثابت لما المستخدم يقفل الحركة.
 * الدالة الشرطية هنا مقصودة: الحركة المستمرة بتتشال من الشجرة أصلًا، مش
 * بتتولّد بسرعة صفر — ده يوفّر إطار كل ثانية على شاشات ساكنة.
 */
@Composable
private fun auroraPhase(animate: Boolean, periodMillis: Int, label: String): Float {
  if (!animate || systemAnimationsOff()) return 0.55f
  val transition = rememberInfiniteTransition(label = label)
  val phase by
    transition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = PauselyMotion.tween(periodMillis, LinearEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = label,
    )
  return phase
}
