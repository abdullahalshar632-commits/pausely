package com.pausely.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.MinTouchTarget
import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.ui.theme.pressFeedback

/** خط شعري ١dp — الفاصل الأساسي في التطبيق بدل الظلال والكروت المتكررة. */
@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.outlineVariant) {
  Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/**
 * لما القسم بيبقى مفتوح جوه بار تابات، التابات نفسها بتبقى العنوان فوق المحتوى،
 * فبنمنع رأس الصفحة الداخلي بدل ما يطلع عنوانين متتاليين.
 */
val LocalHideScreenTopBar = androidx.compose.runtime.staticCompositionLocalOf { false }

/** رأس موحّد لكل الشاشات الفرعية: زر رجوع مربّع + عنوان + سطر شرح. */
@Composable
fun ScreenTopBar(
  title: String,
  subtitle: String? = null,
  backLabel: String,
  onBack: () -> Unit,
) {
  if (LocalHideScreenTopBar.current) return
  val interaction = remember { MutableInteractionSource() }
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Surface(
      onClick = onBack,
      interactionSource = interaction,
      shape = RoundedCornerShape(PauselyRadius.Button),
      color = Color.Transparent,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.size(MinTouchTarget).pressFeedback(interaction),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = backLabel,
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(20.dp),
        )
      }
    }
    Spacer(Modifier.width(PauselySpacing.Sm))
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, style = MaterialTheme.typography.headlineSmall)
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/** عنوان قسم: تسمية صغيرة وخط شعري بيكمّلها لحد آخر الشاشة. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.width(PauselySpacing.Xs))
    Box(
      Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant)
    )
  }
}

/**
 * زر سريع في شبكة الرئيسية: أيقونة بلون النص الثانوي + اسم قصير، داخل إطار
 * شعري من غير تعبئة. الأيقونة مش بتاخد لون خاص: اللون في الشاشة محجوز
 * للمقياس والقيمة اللي تستاهل، والباقي كروم هادي. بيتقلّص بلطف عند اللمس.
 */
@Composable
fun FeatureTile(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  val interaction = remember { MutableInteractionSource() }
  Surface(
    onClick = onClick,
    interactionSource = interaction,
    shape = RoundedCornerShape(PauselyRadius.Button),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.heightIn(min = 84.dp).pressFeedback(interaction),
  ) {
    Column(
      horizontalAlignment = Alignment.Start,
      verticalArrangement = Arrangement.SpaceBetween,
      modifier =
        Modifier.fillMaxSize()
          .padding(horizontal = PauselySpacing.Sm, vertical = PauselySpacing.Sm),
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        textAlign = TextAlign.Start,
      )
    }
  }
}

/** علامة Pausely: مربّع حاد بلون الشاشة وداخله شريطا إيقاف بلون الإشارة. */
@Composable
fun BrandMark(size: Dp = 72.dp, modifier: Modifier = Modifier) {
  val scheme = MaterialTheme.colorScheme
  Box(
    modifier =
      modifier.size(size).clip(RoundedCornerShape(size * 0.28f))
        .background(
          Brush.verticalGradient(
            0f to scheme.surfaceContainerHigh,
            1f to scheme.surfaceContainerLow,
          )
        )
        .border(
          1.dp,
          scheme.outlineVariant.copy(alpha = 0.9f),
          RoundedCornerShape(size * 0.28f),
        )
        .padding(size * 0.06f),
    contentAlignment = Alignment.Center,
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(size * 0.09f)) {
      repeat(2) {
        Box(
          Modifier.size(width = size * 0.1f, height = size * 0.32f)
            .clip(RoundedCornerShape(size * 0.04f))
            .background(
              Brush.verticalGradient(
                0f to scheme.primary,
                1f to scheme.primary.copy(alpha = 0.72f),
              )
            )
        )
      }
    }
  }
}

/**
 * لوحة بطل: زجاج مصقول — فوق تدرّج من درجة السطح، وحافة بتدرّج لوني رفيع
 * (إشارة ← شعرة ← دافئ)، ولمعة داخلية أعلى الحافة. دي اللوحة اللي بتستقبل
 * رقم أو تحية كبيرة، عشان اللحظة المهمة تبان مصنوعة.
 */
@Composable
fun HeroPanel(
  modifier: Modifier = Modifier,
  shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(PauselyRadius.Hero),
  contentPadding: Dp = PauselySpacing.Md,
  content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
  val scheme = MaterialTheme.colorScheme
  val dark = scheme.background.luminance() < 0.4f
  // الحافة أخضر على أخضر (نفس لون الإشارة بدرجات): الكهرماني الدافي على أسود
  // بيطلع بنّي طيني وبيكسر نضارة الهالة ورا البطاقة.
  val edge =
    Brush.linearGradient(
      listOf(
        scheme.primary.copy(alpha = if (dark) 0.45f else 0.35f),
        scheme.outlineVariant.copy(alpha = 0.55f),
        scheme.primary.copy(alpha = if (dark) 0.24f else 0.22f),
      )
    )
  Box(
    modifier
      .clip(shape)
      .background(
        Brush.verticalGradient(
          listOf(
            if (dark) scheme.surfaceContainer else Color.White,
            if (dark) scheme.surfaceContainerLowest else scheme.surfaceContainerLow,
          )
        )
      )
      .border(1.dp, edge, shape)
  ) {
    // لمعة زجاجية: في الغامق شعرة بيضا، وفي الفاتح لمسة إشارة — لأن الأبيض
    // فوق الورق مش بيبان أصلًا.
    Box(
      Modifier.align(Alignment.TopCenter).fillMaxWidth().height(96.dp)
        .background(
          Brush.verticalGradient(
            0f to
              if (dark) scheme.primary.copy(alpha = 0.05f)
              else scheme.primary.copy(alpha = 0.07f),
            1f to Color.Transparent,
          )
        )
    )
    Column(modifier = Modifier.padding(contentPadding), content = content)
  }
}

/**
 * علامة Pausely وهي «حيّة»: قوس ضوء بيلف حواليها بهدوء مع هالة بتتنفّس.
 * بتستخدم مرة واحدة في الشاشة المهمة (الدخول/الاستقبال)، مش في كل رأس.
 */
@Composable
fun KineticMark(size: Dp = 72.dp, modifier: Modifier = Modifier) {
  val scheme = MaterialTheme.colorScheme
  val angle = loopPhase(from = 0f, to = 360f, period = 8_400, label = "markAngle")
  val halo =
    loopPhase(from = 0.7f, to = 1f, period = 3_800, reverse = true, label = "markHalo")
  Box(modifier = modifier.size(size * 1.9f), contentAlignment = Alignment.Center) {
    SignalHalo(modifier = Modifier.size(size * 1.9f), intensity = 0.30f * halo)
    Box(Modifier.size(size * 1.55f).graphicsLayer { rotationZ = angle }) {
      Canvas(Modifier.fillMaxSize()) {
        val stroke = 1.6.dp.toPx()
        drawArc(
          brush =
            Brush.sweepGradient(
              listOf(
                Color.Transparent,
                scheme.primary.copy(alpha = 0.85f),
                scheme.tertiary.copy(alpha = 0.35f),
                Color.Transparent,
              )
            ),
          startAngle = 0f,
          sweepAngle = 230f,
          useCenter = false,
          style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round),
          topLeft = Offset(stroke, stroke),
          size = Size(this.size.width - stroke * 2, this.size.height - stroke * 2),
        )
      }
    }
    BrandMark(size = size)
  }
}

/**
 * حلقة ضوء بتلف ببطء حوالين رمز بطل (قفل، علامة) — بتقول «شغّال» من غير
 * ما تضيف عنصر جديد للقراءة.
 */
@Composable
fun OrbitRing(
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
) {
  val angle = loopPhase(from = 0f, to = 360f, period = 9_600, label = "orbitAngle")
  Box(modifier.graphicsLayer { rotationZ = angle }) {
    Canvas(Modifier.fillMaxSize()) {
      val stroke = 1.4.dp.toPx()
      drawArc(
        brush =
          Brush.sweepGradient(
            listOf(
              Color.Transparent,
              color.copy(alpha = 0.85f),
              Color.Transparent,
            )
          ),
        startAngle = 0f,
        sweepAngle = 170f,
        useCenter = false,
        style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round),
        topLeft = Offset(stroke, stroke),
        size = Size(size.width - stroke * 2, size.height - stroke * 2),
      )
    }
  }
}

/** فاصل شعري وفوقه شعرة ضوء بتمر عليه مرة كل فترة — حركة هادية جدًا للرأس. */
@Composable
fun SweepDivider(
  modifier: Modifier = Modifier,
  track: Color = MaterialTheme.colorScheme.outlineVariant,
  light: Color = MaterialTheme.colorScheme.primary,
) {
  val phase = loopPhase(from = 0f, to = 1f, period = 7_200, label = "sweepPhase")
  Canvas(modifier.fillMaxWidth().height(1.5.dp)) {
    drawLine(
      color = track,
      start = Offset(0f, size.height / 2f),
      end = Offset(size.width, size.height / 2f),
      strokeWidth = size.height,
    )
    val band = size.width * 0.22f
    val start = -band + (size.width + band * 2) * phase
    drawRect(
      brush =
        Brush.horizontalGradient(
          listOf(Color.Transparent, light.copy(alpha = 0.75f), Color.Transparent),
          startX = start,
          endX = start + band,
        ),
      topLeft = Offset(start, 0f),
      size = Size(band, size.height),
    )
  }
}

/** شريط تقدّم بسيط بلا نقاط Material الافتراضية، ويتعبّأ من اليمين في RTL. */
@Composable
fun StepProgress(progress: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
  val scheme = MaterialTheme.colorScheme
  val animated by
    animateFloatAsState(
      targetValue = progress.coerceIn(0f, 1f),
      animationSpec = PauselyMotion.tween(PauselyMotion.Calm),
      label = "stepProgress",
    )
  Box(
    modifier = modifier.fillMaxWidth().height(height)
      .background(scheme.surfaceContainerHighest)
  ) {
    Box(
      modifier =
        Modifier.fillMaxHeight().fillMaxWidth(animated).background(scheme.primary)
    )
  }
}

/** حلقة تقدّم دائرية للنتيجة الكبيرة. */
@Composable
fun ProgressRing(
  progress: Float,
  modifier: Modifier = Modifier,
  trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
  color: Color = MaterialTheme.colorScheme.primary,
  strokeWidth: Float = 8f,
  content: @Composable () -> Unit,
) {
  val animated by
    animateFloatAsState(
      progress.coerceIn(0f, 1f),
      PauselyMotion.tween(PauselyMotion.Calm),
      label = "ring",
    )
  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val stroke = strokeWidth.dp.toPx()
      val inset = stroke / 2
      drawArc(
        color = trackColor,
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = false,
        style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round),
        topLeft = Offset(inset, inset),
        size = Size(size.width - stroke, size.height - stroke),
      )
      drawArc(
        color = color,
        startAngle = -90f,
        sweepAngle = 360f * animated,
        useCenter = false,
        style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round),
        topLeft = Offset(inset, inset),
        size = Size(size.width - stroke, size.height - stroke),
      )
    }
    content()
  }
}

/**
 * مقياس شرائط أفقي: بديل الحلقة الدائرية في الرئيسية. كل شريحة = نسبة من
 * النتيجة، وكل رابعة أطول — زي مؤشّر جهاز قياس، ويتعبّأ من اليمين في العربية.
 */
@Composable
fun MetricScale(
  progress: Float,
  modifier: Modifier = Modifier,
  ticks: Int = 30,
  height: Dp = 26.dp,
  activeColor: Color = MaterialTheme.colorScheme.primary,
  // المسار خطوة سطح هادية، مش بوردر: المقياس هو اللحظة الملوّنة الوحيدة.
  trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
  val animated by
    animateFloatAsState(
      targetValue = progress.coerceIn(0f, 1f),
      animationSpec = PauselyMotion.tween(PauselyMotion.Calm),
      label = "metricScale",
    )
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  Canvas(modifier.fillMaxWidth().height(height)) {
    val gap = 2.dp.toPx()
    val tickWidth = ((size.width - gap * (ticks - 1)) / ticks).coerceAtLeast(1f)
    val active = (animated * ticks).toInt()
    repeat(ticks) { index ->
      val tall = index % 4 == 0
      val tickHeight = if (tall) size.height else size.height * 0.58f
      val slot = if (rtl) ticks - 1 - index else index
      drawRoundRect(
        color = if (index < active) activeColor else trackColor,
        topLeft = Offset(slot * (tickWidth + gap), size.height - tickHeight),
        size = Size(tickWidth, tickHeight),
        cornerRadius = CornerRadius(tickWidth / 2f, tickWidth / 2f),
      )
    }
  }
}

/** شريحة معلومة صغيرة (أيقونة + عنوان + قيمة) بإطار شعري. */
@Composable
fun StatChip(
  icon: ImageVector,
  title: String,
  value: String,
  tint: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(PauselyRadius.Chip),
    color = Color.Transparent,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = PauselySpacing.Sm, vertical = PauselySpacing.Xs),
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(PauselySpacing.Xs))
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.titleSmall)
      }
    }
  }
}

/**
 * حالة فراغ محسوبة: شرطة قصيرة + سطر شرح، مش رسالة تايهة في نص الشاشة.
 * بتتكرّر بنفس الشكل في كل الشاشات عشان الفراغ يبان مقصود.
 */
@Composable
fun EmptyState(title: String, note: String? = null, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = PauselySpacing.Xl),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      Modifier.size(width = 26.dp, height = 2.dp)
        .background(MaterialTheme.colorScheme.outline)
    )
    Spacer(Modifier.height(PauselySpacing.Sm))
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    if (!note.isNullOrBlank()) {
      Spacer(Modifier.height(PauselySpacing.Xxs))
      Text(
        text = note,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        textAlign = TextAlign.Center,
      )
    }
  }
}

/** نقطة ملوّنة صغيرة للأساطير (legend) — حجم ثابت ومحوّطة بحد شعري. */
@Composable
fun LegendDot(color: Color, modifier: Modifier = Modifier) {
  Box(modifier.size(8.dp).clip(CircleShape).background(color))
}
