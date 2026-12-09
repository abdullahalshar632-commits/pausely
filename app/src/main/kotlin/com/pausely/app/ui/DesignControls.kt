package com.pausely.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch
import com.pausely.app.ui.theme.pressFeedback

private val SwitchWidth = 52.dp
private val SwitchHeight = 30.dp

/**
 * المفتاح (تشغيل/إيقاف) بتاع التطبيق، بدل سويتش Material الجاهز:
 *
 * - المسار مملّي بتدرّج عمودي خفيف وحافة شعرية، فبيقرا كسطح مش كشريط ملوّن.
 * - المقبض بيتمدّد شعرة في وسط الطريق وبعدين يرجع — نفس فكرة «التمدد» في
 *   الحركة الواقعية — فالحركة بتتحس كإن للشكل كتلة.
 * - عند التبديل بيطلع وميض دائري من مكان المقبض وبيتلاشى جوه المسار (مقصوص
 *   على شكل الحبة) — أثر لحظي بيقول «حصل حاجة» من غير ما يلفت.
 * - التبديل بيطلع نقرة لمس خفيفة (هابتيك) بدل ما يبقى صامت.
 *
 * كل الحركة من `PauselyMotion`؛ لو الحركة متوقفة القيمة بتتحط فورًا.
 */
@Composable
fun PauselySwitch(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val scheme = MaterialTheme.colorScheme
  // في RTL المقبض لازم يمشي ناحية اليسار زي أي عنصر في السطر — الشكل نفسه
  // متماثل، فالمراية على الـlayer كفاية ومش بتكلّف إعادة تخطيط.
  val mirror = LocalLayoutDirection.current == LayoutDirection.Rtl
  val haptic = LocalHapticFeedback.current
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val slide = remember { Animatable(if (checked) 1f else 0f) }
  // ١ = الوميض خالص ومش ظاهر؛ الحالة الابتدائية ١ عشان مايومضش أول ما الشاشة تفتح.
  val bloom = remember { Animatable(1f) }
  val first = remember { booleanArrayOf(true) }
  LaunchedEffect(checked) {
    if (first[0] || !PauselyMotion.isEnabled) {
      first[0] = false
      slide.snapTo(if (checked) 1f else 0f)
      bloom.snapTo(1f)
      return@LaunchedEffect
    }
    launch {
      bloom.snapTo(0f)
      bloom.animateTo(1f, tween(durationMillis = 420, easing = PauselyMotion.Standard))
    }
    slide.animateTo(
      targetValue = if (checked) 1f else 0f,
      // منحنى بيرجع شعرة زيادة فوق الهدف: المقبض بيستقر مش بيتوقف.
      animationSpec = tween(durationMillis = 300, easing = CubicBezierEasing(0.34f, 1.26f, 0.42f, 1f)),
    )
  }
  val pressScale by
    animateFloatAsState(
      targetValue = if (pressed && enabled) 0.94f else 1f,
      animationSpec = PauselyMotion.tween(PauselyMotion.Instant, PauselyMotion.Standard),
      label = "switchPress",
    )
  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .toggleable(
          value = checked,
          enabled = enabled,
          role = Role.Switch,
          interactionSource = interaction,
          indication = null,
          onValueChange = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onCheckedChange(it)
          },
        ),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(
      Modifier.size(SwitchWidth, SwitchHeight).graphicsLayer {
        scaleX = pressScale * if (mirror) -1f else 1f
        scaleY = pressScale
        alpha = if (enabled) 1f else 0.45f
      }
    ) {
      drawSwitchFace(slide.value.coerceIn(0f, 1f), 1f - bloom.value, scheme)
    }
  }
}

/** المسار: تدرّج عمودي خفيف + حافة شعرية + وميض بيطلع من مكان المقبض. */
private fun DrawScope.drawSwitchFace(t: Float, flash: Float, scheme: ColorScheme) {
  val w = size.width
  val h = size.height
  val radius = h / 2f
  val fill = lerp(scheme.surfaceContainerHighest, scheme.primary, t)
  drawRoundRect(
    brush = Brush.verticalGradient(listOf(lerp(fill, Color.White, 0.10f), fill)),
    cornerRadius = CornerRadius(radius),
    size = Size(w, h),
  )
  if (flash > 0f) {
    // القص على شكل الحبة: الوميض بيموت عند حدود المسار مش برّه.
    val cx = switchThumbCenterX(w, h, t)
    val accent = lerp(scheme.primary, scheme.onPrimary, t).copy(alpha = 0.34f * flash)
    clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(radius))) }) {
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(accent, Color.Transparent),
            center = Offset(cx, h / 2f),
            radius = h * 1.5f,
          ),
        radius = h * 1.5f,
        center = Offset(cx, h / 2f),
      )
    }
  }
  drawRoundRect(
    color = lerp(scheme.outlineVariant, scheme.primary, t),
    cornerRadius = CornerRadius(radius),
    size = Size(w, h),
    style = Stroke(width = 1.dp.toPx()),
  )
  drawSwitchThumb(w, h, t, scheme)
}

/** المقبض: بيتنقل وبيتمدّد شعرة في نص الطريق، وحافته الشعرية بتتلاشى مع التشغيل. */
private fun DrawScope.drawSwitchThumb(w: Float, h: Float, t: Float, scheme: ColorScheme) {
  val inset = h * 0.10f
  val thumb = h - inset * 2
  val cx = switchThumbCenterX(w, h, t)
  val width = thumb * (1f + 0.16f * sin(PI.toFloat() * t))
  val topLeft = Offset(cx - width / 2f, inset)
  drawRoundRect(
    color = lerp(scheme.surface, scheme.onPrimary, t),
    topLeft = topLeft,
    size = Size(width, thumb),
    cornerRadius = CornerRadius(thumb / 2f),
  )
  if (t < 1f) {
    drawRoundRect(
      color = scheme.outlineVariant.copy(alpha = (1f - t) * 0.9f),
      topLeft = topLeft,
      size = Size(width, thumb),
      cornerRadius = CornerRadius(thumb / 2f),
      style = Stroke(width = 1.dp.toPx()),
    )
  }
}

/** مركز المقبض أفقيًا عند تقدّم t: من أول المسار لآخره. */
private fun switchThumbCenterX(w: Float, h: Float, t: Float): Float {
  val inset = h * 0.10f
  val thumb = h - inset * 2
  return inset + thumb / 2f + (w - inset * 2 - thumb) * t
}

/**
 * سهم الأكورديون: أيقونة واحدة بتلف ١٨٠° بدل أيقونتين بيتبدلوا.
 *
 * التبديل بين ExpandMore وExpandLess بيرمي الشكل من حالته — العين بتشوف
 * "سهم جديد" مش "سهم اتحوّل". اللف هنا بيمشي على نفس منحنى الحركة، وبيرجع
 * شعرة زيادة عند الوقوف (نفس منحنى المقبض) فالحركة بتحس كإنها من نفس العائلة.
 * في «بدون حركة» السهم بيتحط في زاويته على طول.
 */
@Composable
fun PauselyChevron(
  expanded: Boolean,
  modifier: Modifier = Modifier,
  tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  val rotation by
    animateFloatAsState(
      targetValue = if (expanded) 180f else 0f,
      animationSpec =
        tween(
          durationMillis = if (expanded) 320 else 220,
          easing =
            if (expanded) CubicBezierEasing(0.34f, 1.26f, 0.42f, 1f) else PauselyMotion.Standard,
        ),
      label = "chevron",
    )
  Icon(
    imageVector = Icons.Rounded.ExpandMore,
    contentDescription = null,
    tint = tint,
    modifier = modifier.graphicsLayer { rotationZ = rotation },
  )
}

/**
 * الجسم اللي بيتفتح تحت سطر الأكورديون.
 *
 * الارتفاع بيتمدّد من فوق لتحت (مش بيقفز) والشفافية بتتبعه بنفس المدة، فالمحتوى
 * بيطلع مع البطاقة مش بعدها. الخروج أسرع شوية ومنحنى مختلف — القفل بيحس فوري،
 * والفتح بيحس متعمّد. كل المدد من `PauselyMotion`، فاختيار «بدون حركة» بيخلي
 * الفتح فوري من غير ما نكتب حالة تانية.
 */
@Composable
fun PauselyExpandable(
  expanded: Boolean,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  AnimatedVisibility(
    visible = expanded,
    modifier = modifier,
    enter =
      expandVertically(
        animationSpec = PauselyMotion.tween(PauselyMotion.Base, PauselyMotion.Emphasized),
        expandFrom = Alignment.Top,
      ) +
        fadeIn(
          animationSpec = PauselyMotion.tween(PauselyMotion.Base, PauselyMotion.Standard),
        ),
    exit =
      shrinkVertically(
        animationSpec = PauselyMotion.tween(PauselyMotion.Fast, PauselyMotion.Exit),
        shrinkTowards = Alignment.Top,
      ) +
        fadeOut(
          animationSpec = PauselyMotion.tween(PauselyMotion.Fast, PauselyMotion.Exit),
        ),
  ) {
    content()
  }
}

/**
 * الزر الأساسي: سطح إشارة بحافة علوية أفتح شعرة (لمعة داخلية بسيطة) وحركة
 * ضغط، والأيقونة بتتحرك لفوق شعرة لما الزر يبقى جاهز. مفيش ظل ولا جلو.
 */
@Composable
fun PrimaryAction(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  icon: ImageVector? = null,
) {
  val interaction = remember { MutableInteractionSource() }
  val scheme = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    enabled = enabled,
    interactionSource = interaction,
    shape = RoundedCornerShape(PauselyRadius.Button),
    color = if (enabled) Color.Transparent else scheme.surfaceContainerHigh,
    border = if (enabled) null else BorderStroke(1.dp, scheme.outlineVariant),
    modifier = modifier.heightIn(min = 54.dp).pressFeedback(interaction),
  ) {
    Box(contentAlignment = Alignment.Center) {
      if (enabled) {
        Box(
          Modifier.matchParentSize()
            .background(
              Brush.verticalGradient(
                0f to scheme.primary,
                0.55f to scheme.primary,
                1f to scheme.primary.copy(alpha = 0.88f),
              )
            )
        )
        // لمعة داخلية رفيعة على الحافة العليا — بتدّي السطح «جسم».
        Box(
          Modifier.align(Alignment.TopCenter).fillMaxWidth().height(1.dp)
            .background(Color.White.copy(alpha = 0.22f))
        )
        ButtonGloss()
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = PauselySpacing.Md),
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.titleMedium,
          color = if (enabled) scheme.onPrimary else scheme.onSurfaceVariant,
        )
        if (icon != null) {
          Spacer(Modifier.width(PauselySpacing.Xs))
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) scheme.onPrimary else scheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

/**
 * لمعان بيمرّ على الزر كل ثواني: طبقة متحركة بـ`graphicsLayer`، مفيش إعادة
 * رسم للنص أو اللون. BoxScope عشان الطبقة تاخد مقاس الزر من غير ما تدخل في
 * حسابه.
 */
@Composable
private fun BoxScope.ButtonGloss() {
  val phase = loopPhase(from = -0.6f, to = 1.6f, period = 5_600, label = "buttonGloss")
  Box(
    Modifier.matchParentSize()
      .graphicsLayer { translationX = phase * size.width }
      .background(
        Brush.horizontalGradient(
          listOf(
            Color.Transparent,
            Color.White.copy(alpha = 0.16f),
            Color.Transparent,
          )
        )
      )
  )
}

/**
 * يرجّع العنصر يمين وشمال شعرة واحدة لما يحصل خطأ — بدل رسالة تقفش لوحدها.
 * [nonce] رقم بيتزوّد مع كل محاولة فاشلة، فكل محاولة جديدة بترجّع الحركة.
 */
@Composable
fun Modifier.shakeOnError(nonce: Int, distance: Float = 9f): Modifier {
  val shift = remember { Animatable(0f) }
  LaunchedEffect(nonce) {
    if (nonce > 0) {
      shift.snapTo(0f)
      shift.animateTo(
        0f,
        keyframes {
          durationMillis = 420
          -distance at 50 using PauselyMotion.Standard
          distance at 120 using PauselyMotion.Standard
          -distance * 0.6f at 190
          distance * 0.35f at 270
          0f at 420
        },
      )
    }
  }
  return graphicsLayer { translationX = shift.value }
}
