package com.pausely.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pausely.app.R
import com.pausely.app.data.Language
import com.pausely.app.data.ThemeMode
import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.util.arabicDigits

/**
 * أول شيئين في التطبيق: اللغة ثم المظهر — قبل أي صلاحية أو سؤال.
 *
 * بنفس منطق «الغلاف» في شاشة الاستقبال: سطر علوي، عنوان كبير، صفوف مسطّحة
 * بفواصل رفيعة، والاختيار بيتطبّق فورًا وبيمشي للخطوة اللي بعدها.
 */

/** اللغات المتاحة فعلًا: أي لغة لسه بتتترجم ما تظهرش هنا. */
internal val INTRO_LANGUAGES: List<Language> =
  Language.entries.filter { it != Language.System && it.translated }

@Composable
internal fun LanguageIntroScreen(
  selected: Language,
  onPick: (Language) -> Unit,
  modifier: Modifier = Modifier,
) {
  IntroScaffold(
    step = 1,
    total = 2,
    title = stringResource(R.string.intro_language_title),
    body = stringResource(R.string.intro_language_body),
    modifier = modifier,
  ) {
    INTRO_LANGUAGES.forEachIndexed { index, language ->
      Reveal(index = index) {
        IntroRow(
          label = stringResource(language.labelRes),
          selected = language == selected,
          onClick = { onPick(language) },
        )
      }
    }
  }
}

@Composable
internal fun ThemeIntroScreen(
  selected: ThemeMode,
  onPick: (ThemeMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  IntroScaffold(
    step = 2,
    total = 2,
    title = stringResource(R.string.intro_theme_title),
    body = stringResource(R.string.intro_theme_body),
    modifier = modifier,
  ) {
    Reveal(index = 0) {
      IntroRow(
        label = stringResource(R.string.theme_dark),
        icon = Icons.Rounded.DarkMode,
        selected = selected == ThemeMode.Dark,
        onClick = { onPick(ThemeMode.Dark) },
      )
    }
    Reveal(index = 1) {
      IntroRow(
        label = stringResource(R.string.theme_light),
        icon = Icons.Rounded.LightMode,
        selected = selected == ThemeMode.Light,
        onClick = { onPick(ThemeMode.Light) },
      )
    }
  }
}

/** سطر علوي: اسم التطبيق، خط شعري، رقم الخطوة، وشريط التقدم. */
@Composable
private fun IntroStepHeader(step: Int, total: Int) {
  val scheme = MaterialTheme.colorScheme
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth().padding(top = PauselySpacing.Lg),
  ) {
    Text(
      text = stringResource(R.string.landing_title),
      style = MaterialTheme.typography.labelSmall,
      color = scheme.primary,
      letterSpacing = 2.sp,
    )
    Spacer(Modifier.width(PauselySpacing.Sm))
    Hairline(modifier = Modifier.weight(1f), color = scheme.outlineVariant.copy(alpha = 0.7f))
    Spacer(Modifier.width(PauselySpacing.Sm))
    Text(
      text = stringResource(R.string.intro_step, step, total).arabicDigits(),
      style = MaterialTheme.typography.labelSmall,
      color = scheme.onSurfaceVariant,
    )
  }

  Spacer(Modifier.height(PauselySpacing.Xs))
  StepProgress(progress = step.toFloat() / total, height = 2.dp)
}

/** شعار الخطوة وعنوانها وشرحها. */
@Composable
private fun IntroTitles(title: String, body: String) {
  val scheme = MaterialTheme.colorScheme
  Reveal(index = 0) {
    Column {
      Row(verticalAlignment = Alignment.CenterVertically) {
        BreathingDot(dotSize = 5.dp)
        Spacer(Modifier.width(PauselySpacing.Xs))
        Text(
          text = stringResource(R.string.landing_tagline),
          style = MaterialTheme.typography.labelMedium,
          color = scheme.primary,
        )
      }
      Spacer(Modifier.height(PauselySpacing.Sm))
      Text(
        text = title,
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.height(PauselySpacing.Sm))
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun IntroScaffold(
  step: Int,
  total: Int,
  title: String,
  body: String,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  AppBackground(modifier = modifier) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .safeDrawingPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = PauselySpacing.Xl),
    ) {
      IntroStepHeader(step = step, total = total)
      Spacer(Modifier.height(PauselySpacing.Xl))
      IntroTitles(title = title, body = body)

      Spacer(Modifier.height(PauselySpacing.Lg))
      SweepDivider()
      content()
      Spacer(Modifier.height(PauselySpacing.Xl))
    }
  }
}

@Composable
private fun IntroRow(
  label: String,
  onClick: () -> Unit,
  selected: Boolean = false,
  icon: ImageVector? = null,
) {
  val scheme = MaterialTheme.colorScheme
  // الاختيار بيتحرّك، مابيظهرش فجأة: لون السطح وشرطة الإشارة على الحافة.
  val background by
    animateColorAsState(
      targetValue = if (selected) scheme.primary.copy(alpha = 0.08f) else Color.Transparent,
      animationSpec = PauselyMotion.tween(PauselyMotion.Base),
      label = "introRowBg",
    )
  val accentWidth by
    animateDpAsState(
      targetValue = if (selected) 3.dp else 0.dp,
      animationSpec = PauselyMotion.tween(PauselyMotion.Base, PauselyMotion.Emphasized),
      label = "introRowAccent",
    )
  Column(Modifier.fillMaxWidth()) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Sm),
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 60.dp)
          .background(background)
          .clickable { onClick() }
          .padding(vertical = PauselySpacing.Sm, horizontal = PauselySpacing.Xxs),
    ) {
      Box(
        Modifier.width(accentWidth).height(26.dp)
          .background(scheme.primary, RoundedCornerShape(2.dp))
      )
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
          modifier = Modifier.size(22.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) scheme.onSurface else scheme.onSurface.copy(alpha = 0.86f),
        modifier = Modifier.weight(1f),
      )
      if (selected) {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = null,
          tint = scheme.primary,
          modifier = Modifier.size(20.dp),
        )
      } else {
        Box(Modifier.size(20.dp))
      }
    }
    Hairline(color = scheme.outlineVariant.copy(alpha = 0.45f))
  }
}
