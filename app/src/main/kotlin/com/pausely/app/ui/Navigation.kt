package com.pausely.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pausely.app.R
import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing

/**
 * ترتيب البار السفلي: الرئيسية، تحليلات، مركز حياة، انضباط، انتباه، حماية، سجل.
 * الترتيب مصدر الحقيقة الوحيد — الشاشات بتتربط بالاندكس في MainActivity.
 */
val MainDestinations: List<BottomDestination> =
  listOf(
    BottomDestination(R.string.nav_home, Icons.Rounded.Home),
    BottomDestination(R.string.analysis_title, Icons.Rounded.Insights),
    BottomDestination(R.string.life_title, Icons.Rounded.AutoAwesome),
    BottomDestination(R.string.discipline_hub_title, Icons.Rounded.LocalFireDepartment),
    BottomDestination(R.string.boost_title, Icons.Rounded.Psychology),
    BottomDestination(R.string.protection_hub_title, Icons.Rounded.Security),
    BottomDestination(R.string.history_open, Icons.Rounded.History),
  )

/**
 * البار السفلي: شريط طائر مستدير، ومؤشّر واحد بيتزحلق بين العناصر بنابض
 * (مش كل عنصر بيولّع لوحده)، والأيقونة المختارة بتكبر شعرة مع لمسة اهتزاز.
 */
@Composable
fun AppBottomBar(
  destinations: List<BottomDestination>,
  selected: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val scheme = MaterialTheme.colorScheme
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val indicatorSize: Dp = 42.dp
  // سقف حجم التسمية = حجم الستايل نفسه، فالمقياس بيتحرك مع إعداد حجم الخط.
  val labelStyle = MaterialTheme.typography.labelSmall
  val labelMaxSize = labelStyle.fontSize.takeIf { it.isSp } ?: 11.sp

  Surface(
    shape = RoundedCornerShape(PauselyRadius.Card + 8.dp),
    color = scheme.surfaceContainerLow,
    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
    shadowElevation = 10.dp,
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = PauselySpacing.Sm, vertical = PauselySpacing.Xs)
        // شريط النظام تحت لازم ياخد مساحته، وإلا التسميات تتحقص تحته.
        .navigationBarsPadding(),
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
      val slot = maxWidth / destinations.size
      val targetX =
        if (rtl) maxWidth - slot * (selected + 1) + (slot - indicatorSize) / 2
        else slot * selected + (slot - indicatorSize) / 2
      val indicatorX by
        androidx.compose.animation.core.animateDpAsState(
          targetValue = targetX,
          animationSpec =
            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
          label = "bottomIndicator",
        )

      BottomBarIndicator(indicatorX = indicatorX, indicatorSize = indicatorSize)

      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        destinations.forEachIndexed { index, destination ->
          BottomBarItem(
            destination = destination,
            active = index == selected,
            labelStyle = labelStyle,
            labelMaxSize = labelMaxSize,
            onClick = { onSelect(index) },
          )
        }
      }
    }
  }
}

/**
 * طبقة المؤشّر بتترسم في اتجاه LTR صريح: الإحداثي محسوب من الشمال، فالحركة
 * مضمونة في العربي والإنجليزي من غير قلب تاني.
 */
@Composable
private fun BoxWithConstraintsScope.BottomBarIndicator(indicatorX: Dp, indicatorSize: Dp) {
  val scheme = MaterialTheme.colorScheme
  androidx.compose.runtime.CompositionLocalProvider(
    LocalLayoutDirection provides LayoutDirection.Ltr
  ) {
    Box(Modifier.matchParentSize()) {
      // هالة ناعمة تحت المؤشّر — العمق هنا، مش ظل على كل عنصر.
      Box(
        Modifier.offset(x = indicatorX - 6.dp)
          .size(indicatorSize + 12.dp)
          .drawWithCache {
            val brush =
              Brush.radialGradient(
                colors =
                  listOf(
                    scheme.primary.copy(alpha = 0.16f),
                    scheme.primary.copy(alpha = 0.05f),
                    Color.Transparent,
                  ),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = size.minDimension / 2f,
              )
            onDrawBehind { drawCircle(brush) }
          }
      )
      // المؤشّر نفسه: دايرة بلون الإشارة الهادئ، بتتحرك بنابض بين العناصر.
      Box(
        Modifier.offset(x = indicatorX)
          .size(indicatorSize)
          .clip(CircleShape)
          .background(
            Brush.verticalGradient(
              listOf(
                scheme.primaryContainer.copy(alpha = 0.95f),
                scheme.primaryContainer.copy(alpha = 0.7f),
              )
            )
          )
      )
    }
  }
}

/** عنصر واحد في الشريط: أيقونة بتكبر شويّة لما يبقى نشط، وتسمية بتصغر لحد ما تدخل. */
@Composable
private fun RowScope.BottomBarItem(
  destination: BottomDestination,
  active: Boolean,
  labelStyle: TextStyle,
  labelMaxSize: TextUnit,
  onClick: () -> Unit,
) {
  val scheme = MaterialTheme.colorScheme
  val haptic = LocalHapticFeedback.current
  val label = stringResource(destination.labelRes)
  val tint by
    animateColorAsState(
      targetValue = if (active) scheme.primary else scheme.onSurfaceVariant,
      animationSpec = tween(PauselyMotion.Fast),
      label = "bottomTint",
    )
  val iconScale by
    animateFloatAsState(
      targetValue = if (active) 1.1f else 1f,
      animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
      label = "bottomIcon",
    )
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier =
      Modifier.weight(1f).clip(RoundedCornerShape(PauselyRadius.Chip))
        .clickable {
          if (!active) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
          }
        }
        .padding(vertical = 4.dp)
        .semantics { contentDescription = label },
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.size(36.dp),
    ) {
      Icon(
        imageVector = destination.icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(21.dp).graphicsLayer {
          scaleX = iconScale
          scaleY = iconScale
        },
      )
    }
    Spacer(Modifier.height(2.dp))
    BottomBarLabel(
      label = label,
      tint = tint,
      active = active,
      labelStyle = labelStyle,
      labelMaxSize = labelMaxSize,
    )
  }
}

/** تسمية العنصر: بتصغر لحد ما تدخل في خانتها بدل ما تتقطع أو تزاحم جارتها. */
@Composable
private fun BottomBarLabel(
  label: String,
  tint: Color,
  active: Boolean,
  labelStyle: TextStyle,
  labelMaxSize: TextUnit,
) {
  Text(
    text = label,
    style = labelStyle,
    color = tint,
    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
    maxLines = 1,
    softWrap = false,
    overflow = TextOverflow.Ellipsis,
    textAlign = TextAlign.Center,
    // هامش صغير جوه الخانة: التسمية بتاخد أقل من عرضها، فما بينها وبين
    // جارتها فاصل بدل ما يلزقوا في بعض (الروسي كان كده قبل التصغير).
    modifier = Modifier.padding(horizontal = 3.dp),
    // التسميات الطويلة (روسي: «Дисциплина»، ألماني…) بتصغر لحد ما تدخل في
    // خانتها بدل ما تتقطع أو تزاحم جارتها، والقوائم القصيرة بتفضل بحجم
    // الـlabelSmall زي ما هو.
    autoSize =
      TextAutoSize.StepBased(
        minFontSize = 7.sp,
        maxFontSize = labelMaxSize,
        stepSize = 0.25.sp,
      ),
  )
}

/**
 * محتوى القسم جوه التابات: التبديل بين التابات فمفيش وميض — الصفحة الجديدة
 * بتطلع من تحت شعرة وتتلاشى، والصفحة القديمة بتختفي بسرعة. نفس الإيقاع في
 * كل الأقسام (تحليلات، مركز الحياة، الانضباط، الانتباه، الحماية).
 */
@Composable
fun SectionPage(
  index: Int,
  modifier: Modifier = Modifier,
  content: @Composable (Int) -> Unit,
) {
  AnimatedContent(
    targetState = index,
    modifier = modifier,
    transitionSpec = {
      (
        fadeIn(tween(PauselyMotion.Base, easing = PauselyMotion.Emphasized)) +
          slideInVertically(tween(PauselyMotion.Base, easing = PauselyMotion.Emphasized)) {
            it / 22
          }
      ) togetherWith fadeOut(tween(PauselyMotion.Fast))
    },
    label = "sectionPage",
  ) { current -> content(current) }
}

/**
 * بار الأقسام العلوي: أقسام القسم الحالي (تحليل يوم، وقت شاشة…) كشرائح أفقية
 * قابلة للتمرير، والتشريحة المختارة بتكبر شعرة وبتبقى بلون الإشارة.
 */
@Composable
fun SectionTabs(
  labels: List<Int>,
  selected: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val scheme = MaterialTheme.colorScheme
  val haptic = LocalHapticFeedback.current
  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier =
      modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Xs),
  ) {
    labels.forEachIndexed { index, labelRes ->
      val active = index == selected
      val container by
        animateColorAsState(
          targetValue = if (active) scheme.primary else scheme.surfaceContainerLow,
          animationSpec = tween(PauselyMotion.Fast),
          label = "tabContainer",
        )
      val content by
        animateColorAsState(
          targetValue = if (active) scheme.onPrimary else scheme.onSurfaceVariant,
          animationSpec = tween(PauselyMotion.Fast),
          label = "tabContent",
        )
      val scale by
        animateFloatAsState(
          targetValue = if (active) 1.03f else 1f,
          animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
          label = "tabScale",
        )
      Surface(
        onClick = {
          if (!active) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelect(index)
          }
        },
        shape = RoundedCornerShape(PauselyRadius.Chip),
        color = container,
        border = if (active) null else BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
      ) {
        Text(
          text = stringResource(labelRes),
          style = MaterialTheme.typography.labelMedium,
          color = content,
          fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
      }
    }
  }
}
