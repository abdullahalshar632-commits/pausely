package com.pausely.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.util.arabicDigits
import kotlin.math.floor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * ظهور متتابع: كل عنصر بيطلع بشعرة لفوق مع تلاشي، والتأخير بيزيد مع ترتيبه.
 * ده الدخول الوحيد في الشاشة — مفيش عناصر طايرة من كل ناحية.
 */
@Composable
fun Reveal(
  index: Int = 0,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  // «بدون حركة»: العنصر بيظهر جاهز على طول بدل ما يستنى تتابع الدخول.
  if (!PauselyMotion.isEnabled) {
    content()
    return
  }
  var appeared by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { appeared = true }
  val delay = (index * PauselyMotion.Stagger).toInt()
  AnimatedVisibility(
    visible = appeared,
    modifier = modifier,
    enter =
      fadeIn(
        androidx.compose.animation.core.tween(
          durationMillis = PauselyMotion.Reveal,
          delayMillis = delay,
          easing = PauselyMotion.Emphasized,
        )
      ) +
        slideInVertically(
          androidx.compose.animation.core.tween(
            durationMillis = PauselyMotion.Reveal,
            delayMillis = delay,
            easing = PauselyMotion.Emphasized,
          )
        ) { height -> height / 6 } +
        androidx.compose.animation.scaleIn(
          initialScale = 0.97f,
          animationSpec =
            androidx.compose.animation.core.tween(
              durationMillis = PauselyMotion.Reveal,
              delayMillis = delay,
              easing = PauselyMotion.Emphasized,
            ),
        ),
  ) {
    content()
  }
}

/** هالة ناعمة حوالين رقم أو رمز بطل — لون الإشارة بس، بتتنفّس. */
@Composable
fun SignalHalo(
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
  intensity: Float = 0.22f,
) {
  val breathe = loopPhase(from = 0.45f, to = 1f, period = 4_800, reverse = true, label = "halo")
  Box(
    modifier
      .graphicsLayer { alpha = breathe }
      .drawWithCache {
        val radius = size.minDimension / 2f
        // المركز الافتراضي للفرشاة = مركز مساحة الرسم نفسه.
        val brush =
          Brush.radialGradient(
            colors = listOf(color.copy(alpha = intensity), Color.Transparent),
            radius = radius,
          )
        onDrawBehind { drawCircle(brush = brush, radius = radius) }
      }
  )
}

/** نقطة حيّة: نقطة مصمتة وحوالينها هالة بتتوسّع وتتلاشى — إشارة إن ده الآن. */
@Composable
fun BreathingDot(
  color: Color = MaterialTheme.colorScheme.primary,
  dotSize: Dp = 6.dp,
  modifier: Modifier = Modifier,
) {
  val pulse = loopPhase(from = 0f, to = 1f, period = 2_400, label = "dot")
  Box(modifier.size(dotSize * 3), contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) {
      drawCircle(
        color = color.copy(alpha = 0.30f * (1f - pulse)),
        radius = dotSize.toPx() * (0.5f + pulse * 1.4f),
      )
    }
    Box(Modifier.size(dotSize).clip(CircleShape).background(color))
  }
}

private const val BLOOM_PETALS = 6
private const val BLOOM_STAGGER_MILLIS = 35L

/**
 * برعم الإشارة: قلب ثابت وست ورقات حواليه — بتتفتّح لما الحالة تكون سليمة
 * وبتنضم لتوتة صغيرة لما تقع. الشكل والحركة من «Bloom Toggle» في ui-moments
 * (MIT): كل ورقة متثبتة من تحت عند القلب ومائلة ٦٠° عن اللي قبلها، والفتح
 * بيتأخّر ٣٥ms لكل ورقة، فالشكل «بيتفتّح» ورقة ورقة بدل ما ينط مفتوح.
 */
@Composable
fun BloomPetals(
  open: Boolean,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
) {
  val petals = remember { List(BLOOM_PETALS) { Animatable(0f) } }
  val target = if (open) 1f else 0f
  LaunchedEffect(target) {
    coroutineScope {
      petals.forEachIndexed { index, petal ->
        launch {
          delay(index * BLOOM_STAGGER_MILLIS)
          petal.animateTo(
            targetValue = target,
            animationSpec =
              tween(
                durationMillis = if (open) 360 else 280,
                easing = PauselyMotion.Emphasized,
              ),
          )
        }
      }
    }
  }
  Canvas(modifier) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val petalWidth = size.minDimension * 0.21f
    val petalHeight = size.minDimension * 0.36f
    petals.forEachIndexed { index, petal ->
      val progress = petal.value
      // الورقة سايبة من المركز بمسافة بتزيد وهي بتفتّح: قلب البرعم فاضي،
      // فالورقات بتتقري واحدة واحدة بدل ما تلحم في بقعة واحدة. وفي وضع
      // القفل المسافة بتبقى صفر فيبقى الشكل توتة صغيرة مضمومة.
      val gap = size.minDimension * 0.10f * progress
      rotate(degrees = index * (360f / BLOOM_PETALS), pivot = center) {
        val width = petalWidth * (0.55f + 0.45f * progress)
        val height = petalHeight * (0.45f + 0.55f * progress)
        drawOval(
          color = color.copy(alpha = 0.55f + 0.45f * progress),
          topLeft = Offset(center.x - width / 2f, center.y - gap - height),
          size = Size(width, height),
        )
      }
    }
  }
}

/**
 * أرقام عدّاد (Odometer): كل رقم في أسطوانة، ولما القيمة تتغيّر الأسطوانة بتلف
 * مسافة الأرقام اللي بينهم بدل ما النص ينط من قيمة لقيمة — الرقم بيقرا كجهاز
 * قياس، وإنه بيتحرّك في اتجاه الزيادة أو النقصان. الشكل والتوقيت من
 * «Odometer Stepper» في ui-moments (MIT): المنحنى بيرجع شعرة زيادة فوق الهدف
 * (settle) والرقم ٩ بيكمّل لـ٠ في نفس اللفة.
 *
 * الأرقام بتترسم لوحدها على Canvas مش كـText، عشان الأسطوانة تتحرّك بنص بكسل
 * من غير ما الكومبوزر يعيد قياس النص كل فريم.
 */
@Composable
fun OdometerNumber(
  value: Int,
  style: TextStyle,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.onSurface,
) {
  val measurer = rememberTextMeasurer()
  val glyphs = remember { (0..9).map { it.arabicDigits() } }
  // كل رقم بياخد عرض أوسع رقم: الخانة مبتتغيّرش عرضها وهي بتلف، فمفيش رجّة
  // أفقية في السطر.
  val layouts = remember(style, measurer) { glyphs.map { measurer.measure(AnnotatedString(it), style) } }
  val density = LocalDensity.current
  val cellWidth = with(density) { layouts.maxOf { it.size.width }.toDp() }
  val cellHeight = with(density) { layouts.maxOf { it.size.height }.toDp() }
  val digits = remember(value) { value.toString().map { it - '0' } }
  // آخر قيمة من غير ما نعمل recomposition زيادة: بنقراها في التركيب وبنكتبها
  // بعده، فالاتجاه بيتحسب صح في نفس الفريم.
  val last = remember { intArrayOf(value) }
  val rising = value >= last[0]
  SideEffect { last[0] = value }
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(modifier.semantics { contentDescription = value.arabicDigits() }) {
      digits.forEach { digit ->
        OdometerReel(
          digit = digit,
          rising = rising,
          layouts = layouts,
          cellWidth = cellWidth,
          cellHeight = cellHeight,
          color = color,
        )
      }
    }
  }
}

/** أسطوانة رقم واحدة: بتحتفظ بمكانها على العجلة وبتلف للرقم الجديد. */
@Composable
private fun OdometerReel(
  digit: Int,
  rising: Boolean,
  layouts: List<TextLayoutResult>,
  cellWidth: Dp,
  cellHeight: Dp,
  color: Color,
) {
  // المكان على العجلة بوحدات الأرقام: ٣٫٤ يعني الرقم ٣ طالع منه ٠٫٤ للرقم اللي بعده.
  // بتبدأ من الصفر عشان أول ما البطاقة تظهر الرقم يلف لفوق لحد قيمته — بدل ما
  // يظهر جاهز؛ ولما القيمة تتغيّر بعد كده بتلف من مكانها.
  val wheel = remember { Animatable(0f) }
  LaunchedEffect(digit) {
    val base = floor(wheel.value)
    val currentDigit = ((base.toInt() % 10) + 10) % 10
    val steps =
      if (rising) ((digit - currentDigit) + 10) % 10 else ((currentDigit - digit) + 10) % 10
    if (steps == 0) return@LaunchedEffect
    val target = if (rising) base + steps else base - steps
    if (!PauselyMotion.isEnabled) {
      wheel.snapTo(((target % 10f) + 10f) % 10f)
      return@LaunchedEffect
    }
    wheel.animateTo(
      targetValue = target,
      // خطوة أطول للفرق الكبير: ٩٠ms لكل رقم زيادة، بحد أقصى هادي.
      animationSpec =
        tween(
          durationMillis = (240 + steps * 90).coerceAtMost(620),
          easing = CubicBezierEasing(0.22f, 1.24f, 0.42f, 1f),
        ),
    )
    // بعد اللفة العجلة بترجع لمدى ٠–٩ عشان متكبرش مع كل تغيير.
    wheel.snapTo(((wheel.value % 10f) + 10f) % 10f)
  }
  Canvas(Modifier.width(cellWidth).height(cellHeight)) {
    val line = size.height
    val current = wheel.value
    val base = floor(current)
    val fraction = current - base
    val first = ((base.toInt() % 10) + 10) % 10
    val second = (first + 1) % 10
    clipRect {
      drawText(layouts[first], topLeft = Offset(0f, -fraction * line), color = color)
      drawText(layouts[second], topLeft = Offset(0f, (1f - fraction) * line), color = color)
    }
  }
}

/**
 * علامة صح بترسم نفسها لما العنصر يتعلّم كمكتمل — المسار بيتكشف من أوله
 * لآخره في ٣٦٠ms بخط بأطراف مدوّرة. الفكرة من «Hold to Confirm» في ui-moments
 * (MIT) اللي بيرسم علامة الصح بـstroke-dashoffset بعد ما التأكيد يخلص.
 */
@Composable
fun CheckStroke(
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
) {
  val animated = remember { Animatable(if (PauselyMotion.isEnabled) 0f else 1f) }
  LaunchedEffect(Unit) {
    if (PauselyMotion.isEnabled) {
      animated.animateTo(1f, tween(360, easing = PauselyMotion.Emphasized))
    } else {
      animated.snapTo(1f)
    }
  }
  Canvas(modifier) {
    val w = size.width
    val h = size.height
    val path =
      Path().apply {
        moveTo(w * 0.14f, h * 0.54f)
        lineTo(w * 0.40f, h * 0.79f)
        lineTo(w * 0.88f, h * 0.24f)
      }
    val measure = PathMeasure().apply { setPath(path, false) }
    val segment = Path()
    measure.getSegment(0f, measure.length * animated.value, segment, true)
    drawPath(
      path = segment,
      color = color,
      style =
        androidx.compose.ui.graphics.drawscope.Stroke(
          width = size.minDimension * 0.14f,
          cap = StrokeCap.Round,
          join = StrokeJoin.Round,
        ),
    )
  }
}

/**
 * قيمة حركة لانهائية آمنة: «بدون حركة» بترجّع القيمة الأولى على طول،
 * فالعنصر بيثبت مكانه بدل ما يفضل يلف في الخلفية.
 */
@Composable
internal fun loopPhase(
  from: Float,
  to: Float,
  period: Int,
  label: String,
  reverse: Boolean = false,
  easing: Easing = LinearEasing,
): Float {
  if (!PauselyMotion.isEnabled || systemAnimationsOff()) return from
  val transition = rememberInfiniteTransition(label = label)
  val value by
    transition.animateFloat(
      initialValue = from,
      targetValue = to,
      animationSpec =
        infiniteRepeatable(
          animation = PauselyMotion.tween(period, easing),
          repeatMode = if (reverse) RepeatMode.Reverse else RepeatMode.Restart,
        ),
      label = label,
    )
  return value
}

/**
 * «إزالة الحركة» في إعدادات أندرويد بتخلي مدة أي أنيميشن صفر، وبعدها مواصفات
 * Compose اللانهائية بتقسم على صفر وتنهار (`ArithmeticException`). فلو النظام
 * مطفّي الحركة، بنتعامل معاه زي اختيار «بدون حركة» بالظبط: الحركات المستمرة
 * بتتشال من الشجرة بدل ما تتولّد بمدة صفر.
 */
@Composable
internal fun systemAnimationsOff(): Boolean {
  val resolver = LocalContext.current.contentResolver
  val scale =
    remember(resolver) {
      runCatching {
          Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }
        .getOrDefault(1f)
    }
  return scale <= 0.01f
}
