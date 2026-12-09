package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pausely.app.R
import com.pausely.app.data.AccentTone
import com.pausely.app.data.AppearanceSettings
import com.pausely.app.data.CornerStyle
import com.pausely.app.data.MotionStyle
import com.pausely.app.data.SurfaceTone
import com.pausely.app.data.ThemeMode
import com.pausely.app.data.ThemePreset
import com.pausely.app.ui.theme.MinTouchTarget
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.ui.theme.accentSwatch
import com.pausely.app.ui.theme.presetSwatch

/**
 * «المظهر»: معاينة حيّة فوق، وبعدها الوضع، والقوالب الجاهزة، والتخصيص.
 * كل اختيار بيتحفظ فورًا وبيتطبق على كل التطبيق — المعاينة نفسها بتتغيّر
 * وقت اللمس، فالمستخدم بيشوف النتيجة قبل ما يسيب الشاشة.
 */
@Composable
internal fun AppearanceSettingsPage(
  mode: ThemeMode,
  appearance: AppearanceSettings,
  onModePick: (ThemeMode) -> Unit,
  onPreset: (ThemePreset) -> Unit,
  onAccent: (AccentTone) -> Unit,
  onSurface: (SurfaceTone) -> Unit,
  onCorners: (CornerStyle) -> Unit,
  onMotion: (MotionStyle) -> Unit,
  onHairlines: (Boolean) -> Unit,
  onGlow: (Boolean) -> Unit,
  onReset: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    ThemePreviewCard()
    AppearanceModeCard(mode = mode, onModePick = onModePick)
    AppearancePresetsCard(appearance = appearance, onPreset = onPreset)
    AppearanceColorsCard(appearance = appearance, onAccent = onAccent, onSurface = onSurface)
    AppearanceShapeCard(appearance = appearance, onCorners = onCorners, onMotion = onMotion)
    AppearanceTogglesCard(
      hairlines = appearance.hairlines,
      glow = appearance.glow,
      onHairlines = onHairlines,
      onGlow = onGlow,
      onReset = onReset,
    )

    Text(
      text = stringResource(R.string.theme_live_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = PauselySpacing.Xxs),
    )
  }
}

/** اختيار الوضع: فاتح/غامق/حسب النظام. */
@Composable
private fun AppearanceModeCard(mode: ThemeMode, onModePick: (ThemeMode) -> Unit) {
  AppearanceCard {
    SectionHeading(
      title = stringResource(R.string.theme_mode_label),
      body = stringResource(R.string.settings_appearance_note),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
      ThemeMode.entries.forEach { option ->
        PillChoice(
          label = stringResource(option.labelRes()),
          selected = option == mode,
          onClick = { onModePick(option) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

/** القوالب الجاهزة (قالب + ألوان ثابتة لكل قالب). */
@Composable
private fun AppearancePresetsCard(appearance: AppearanceSettings, onPreset: (ThemePreset) -> Unit) {
  AppearanceCard {
    SectionHeading(
      title = stringResource(R.string.theme_presets_title),
      body = stringResource(R.string.theme_presets_body),
    )
    Row(
      horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    ) {
      ThemePreset.entries.forEach { preset ->
        PresetCard(
          preset = preset,
          selected = preset == appearance.preset,
          onClick = { onPreset(preset) },
        )
      }
    }
  }
}

/** الألوان: لون الإشارة ودرجة الخلفية. */
@Composable
private fun AppearanceColorsCard(
  appearance: AppearanceSettings,
  onAccent: (AccentTone) -> Unit,
  onSurface: (SurfaceTone) -> Unit,
) {
  AppearanceCard {
    SectionHeading(
      title = stringResource(R.string.theme_custom_title),
      body = stringResource(R.string.theme_custom_body),
    )

    GroupLabel(stringResource(R.string.theme_accent_label))
    Row(
      horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    ) {
      AccentTone.entries.forEach { tone ->
        AccentDot(
          tone = tone,
          preset = appearance.preset,
          selected = tone == appearance.accent,
          onClick = { onAccent(tone) },
        )
      }
    }

    GroupLabel(stringResource(R.string.theme_surface_label))
    Row(horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
      SurfaceTone.entries.forEach { tone ->
        PillChoice(
          label = stringResource(tone.labelRes()),
          selected = tone == appearance.surface,
          onClick = { onSurface(tone) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

/** الشكل: الزوايا وأسلوب الحركة. */
@Composable
private fun AppearanceShapeCard(
  appearance: AppearanceSettings,
  onCorners: (CornerStyle) -> Unit,
  onMotion: (MotionStyle) -> Unit,
) {
  AppearanceCard {
    GroupLabel(stringResource(R.string.theme_corners_label))
    Row(horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
      CornerStyle.entries.forEach { style ->
        PillChoice(
          label = stringResource(style.labelRes()),
          selected = style == appearance.corners,
          onClick = { onCorners(style) },
          modifier = Modifier.weight(1f),
        )
      }
    }

    Spacer(Modifier.height(PauselySpacing.Xxs))
    GroupLabel(stringResource(R.string.theme_motion_label))
    MotionStyle.entries.forEach { style ->
      MotionRow(
        style = style,
        selected = style == appearance.motion,
        onClick = { onMotion(style) },
      )
    }
    Text(
      text = stringResource(R.string.theme_motion_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** مفاتيح الشعرات والإضاءة + إرجاع الافتراضي. */
@Composable
private fun AppearanceTogglesCard(
  hairlines: Boolean,
  glow: Boolean,
  onHairlines: (Boolean) -> Unit,
  onGlow: (Boolean) -> Unit,
  onReset: () -> Unit,
) {
  AppearanceCard {
    Spacer(Modifier.height(PauselySpacing.Xxs))
    ToggleRow(
      label = stringResource(R.string.theme_hairlines_label),
      checked = hairlines,
      onCheckedChange = onHairlines,
    )
    ToggleRow(
      label = stringResource(R.string.theme_glow_label),
      checked = glow,
      onCheckedChange = onGlow,
    )

    TextButton(
      onClick = onReset,
      modifier = Modifier.align(Alignment.End).padding(top = PauselySpacing.Xxs),
    ) {
      Icon(
        imageVector = Icons.Rounded.RestartAlt,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(PauselySpacing.Xxs))
      Text(stringResource(R.string.theme_reset))
    }
  }
}

/** معاينة حيّة: نفس مكوّنات الشاشات الحقيقية، بألوان وزوايا الاختيار الحالي. */
@Composable
private fun ThemePreviewCard() {
  val scheme = MaterialTheme.colorScheme
  Card(
    border = BorderStroke(1.dp, scheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    // معاينة القالب بتلبس نفس لغة السطح الجديدة (لمسة إشارة فوق الحافة)،
    // فالمستخدم بيشوف شكل الغسلة قبل ما يختار.
    colors = CardDefaults.cardColors(containerColor = auraSurfaceColor()),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(PauselySpacing.Md),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      PreviewScore()
      PreviewActions()
    }
  }
}

/** عنوان المعاينة، نقطة الإشارة، والدرجة مع شريط التقدم. */
@Composable
private fun PreviewScore() {
  val scheme = MaterialTheme.colorScheme
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
      text = stringResource(R.string.theme_preview_title),
      style = MaterialTheme.typography.labelMedium,
      color = scheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    Box(
      modifier =
        Modifier.size(8.dp).clip(CircleShape).background(scheme.primary)
    )
  }
  Row(verticalAlignment = Alignment.Bottom) {
    Text(
      text = "٧٦",
      style = MaterialTheme.typography.displaySmall,
      fontWeight = FontWeight.SemiBold,
      color = scheme.primary,
    )
    Spacer(Modifier.width(PauselySpacing.Xs))
    Text(
      text = stringResource(R.string.attention_score_short, 76),
      style = MaterialTheme.typography.labelSmall,
      color = scheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 6.dp),
    )
  }
  LinearProgressIndicator(
    progress = { 0.72f },
    color = scheme.primary,
    trackColor = scheme.surfaceContainerHighest,
    modifier =
      Modifier.fillMaxWidth().height(6.dp)
        .clip(RoundedCornerShape(PauselyRadius.Chip)),
  )
}

/** زر وشريحة في المعاينة: شكل الزرار وشكل الزوايا قبل الاختيار. */
@Composable
private fun PreviewActions() {
  val scheme = MaterialTheme.colorScheme
  Row(
    horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Button(
      onClick = {},
      shape = RoundedCornerShape(PauselyRadius.Button),
      colors = ButtonDefaults.buttonColors(containerColor = scheme.primary),
      contentPadding =
        androidx.compose.foundation.layout.PaddingValues(
          horizontal = PauselySpacing.Md,
          vertical = PauselySpacing.Xs,
        ),
      modifier = Modifier.height(MinTouchTarget),
    ) {
      Text("Pausely", style = MaterialTheme.typography.labelLarge)
    }
    Surface(
      shape = RoundedCornerShape(PauselyRadius.Chip),
      color = scheme.surfaceContainerHighest,
      modifier = Modifier.height(MinTouchTarget),
    ) {
      Box(Modifier.padding(horizontal = PauselySpacing.Md), contentAlignment = Alignment.Center) {
        Text(
          text = stringResource(R.string.theme_corners_label),
          style = MaterialTheme.typography.labelSmall,
          color = scheme.onSurfaceVariant,
        )
      }
    }
  }
}

/** بطاقة قالب: ثلاث شرائح لون (سطح/إشارة/دافئ) + اسم القالب. */
@Composable
private fun PresetCard(preset: ThemePreset, selected: Boolean, onClick: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  val (background, accent, warm) = presetSwatch(preset)
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(PauselyRadius.Card),
    color =
      if (selected) scheme.primaryContainer.copy(alpha = 0.55f) else scheme.surfaceContainerLowest,
    border =
      BorderStroke(
        1.dp,
        if (selected) scheme.primary.copy(alpha = 0.6f) else scheme.outlineVariant,
      ),
    modifier = Modifier.width(146.dp),
  ) {
    Column(modifier = Modifier.padding(PauselySpacing.Xs + 2.dp)) {
      Box(
        modifier =
          Modifier.fillMaxWidth().height(54.dp)
            .clip(RoundedCornerShape(PauselyRadius.Chip))
            .background(background)
            .border(
              width = 1.dp,
              color = scheme.outlineVariant,
              shape = RoundedCornerShape(PauselyRadius.Chip),
            )
      ) {
        Row(
          modifier = Modifier.align(Alignment.BottomStart).padding(PauselySpacing.Xs),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Box(Modifier.size(16.dp, 20.dp).clip(RoundedCornerShape(4.dp)).background(accent))
          Box(Modifier.size(16.dp, 20.dp).clip(RoundedCornerShape(4.dp)).background(warm))
        }
      }
      Spacer(Modifier.height(PauselySpacing.Xxs + 2.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = stringResource(preset.labelRes()),
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
          color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        if (selected) {
          Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = scheme.primary,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

/** دايرة لون الإشارة؛ «لون القالب» بتاخد حلقة صغيرة عشان تتعرف وسط الألوان. */
@Composable
private fun AccentDot(
  tone: AccentTone,
  preset: ThemePreset,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val scheme = MaterialTheme.colorScheme
  val color = accentSwatch(tone, preset, scheme.background.luminanceIsDark())
  val label = stringResource(tone.labelRes())
  Box(
    modifier =
      Modifier.size(MinTouchTarget)
        .semantics { contentDescription = label }
        .clickable { onClick() },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.size(if (tone == AccentTone.Auto) 26.dp else 30.dp)
          .clip(CircleShape)
          .background(color)
          .border(
            width = if (selected) 3.dp else 1.dp,
            color = if (selected) scheme.onSurface else scheme.outlineVariant,
            shape = CircleShape,
          )
    )
    if (tone == AccentTone.Auto) {
      Box(
        modifier =
          Modifier.size(30.dp).clip(CircleShape)
            .border(1.dp, scheme.onSurface.copy(alpha = 0.25f), CircleShape)
      )
    }
  }
}

@Composable
private fun MotionRow(style: MotionStyle, selected: Boolean, onClick: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(PauselyRadius.Chip),
    color =
      if (selected) scheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent,
    border =
      BorderStroke(
        1.dp,
        if (selected) scheme.primary.copy(alpha = 0.5f) else scheme.outlineVariant,
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = PauselySpacing.Sm, vertical = PauselySpacing.Xs),
    ) {
      Text(
        text = stringResource(style.labelRes()),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = style.speedLabelRes(),
        style = MaterialTheme.typography.labelSmall,
        color = scheme.onSurfaceVariant,
      )
      if (selected) {
        Spacer(Modifier.width(PauselySpacing.Xs))
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = null,
          tint = scheme.primary,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth().padding(vertical = PauselySpacing.Xxs),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
    PauselySwitch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun PillChoice(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scheme = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(PauselyRadius.Chip),
    color =
      if (selected) scheme.primary.copy(alpha = 0.16f) else Color.Transparent,
    border =
      BorderStroke(
        1.dp,
        if (selected) scheme.primary.copy(alpha = 0.6f) else scheme.outlineVariant,
      ),
    modifier = modifier.height(MinTouchTarget),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = PauselySpacing.Xxs),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) scheme.primary else scheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun AppearanceCard(content: @Composable ColumnScope.() -> Unit) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    AuraSurface {
      Column(
        modifier = Modifier.padding(PauselySpacing.Sm + 2.dp),
        verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
        content = content,
      )
    }
  }
}

@Composable
private fun SectionHeading(title: String, body: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      text = body,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun GroupLabel(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = PauselySpacing.Xxs),
  )
}

/** الخلفية غامقة؟ العمق بيتقاس باللمعان مش بالوضع، فالقالب الليلي في الوضع الفاتح بياخد نصوصه صح. */
private fun Color.luminanceIsDark(): Boolean = luminance() < 0.45f



internal fun ThemeMode.labelRes(): Int =
  when (this) {
    ThemeMode.System -> R.string.theme_system
    ThemeMode.Light -> R.string.theme_light
    ThemeMode.Dark -> R.string.theme_dark
  }

internal fun ThemePreset.labelRes(): Int =
  when (this) {
    ThemePreset.Pausely -> R.string.preset_pausely
    ThemePreset.Midnight -> R.string.preset_midnight
    ThemePreset.Paper -> R.string.preset_paper
    ThemePreset.Slate -> R.string.preset_slate
    ThemePreset.Rose -> R.string.preset_rose
    ThemePreset.Aurora -> R.string.preset_aurora
    ThemePreset.Terminal -> R.string.preset_terminal
  }

internal fun AccentTone.labelRes(): Int =
  when (this) {
    AccentTone.Auto -> R.string.accent_auto
    AccentTone.Mint -> R.string.accent_mint
    AccentTone.Emerald -> R.string.accent_emerald
    AccentTone.Ocean -> R.string.accent_ocean
    AccentTone.Indigo -> R.string.accent_indigo
    AccentTone.Violet -> R.string.accent_violet
    AccentTone.Rose -> R.string.accent_rose
    AccentTone.Amber -> R.string.accent_amber
    AccentTone.Clay -> R.string.accent_clay
    AccentTone.Lime -> R.string.accent_lime
  }

internal fun SurfaceTone.labelRes(): Int =
  when (this) {
    SurfaceTone.Default -> R.string.surface_default
    SurfaceTone.Warm -> R.string.surface_warm
    SurfaceTone.Cool -> R.string.surface_cool
    SurfaceTone.Dim -> R.string.surface_dim
  }

internal fun CornerStyle.labelRes(): Int =
  when (this) {
    CornerStyle.Sharp -> R.string.corners_sharp
    CornerStyle.Soft -> R.string.corners_soft
    CornerStyle.Round -> R.string.corners_round
    CornerStyle.Pill -> R.string.corners_pill
  }

internal fun MotionStyle.labelRes(): Int =
  when (this) {
    MotionStyle.Expressive -> R.string.motion_expressive
    MotionStyle.Calm -> R.string.motion_calm
    MotionStyle.None -> R.string.motion_none
  }

@Composable
private fun MotionStyle.speedLabelRes(): String =
  when (this) {
    MotionStyle.Expressive -> "1×"
    MotionStyle.Calm -> "1.75×"
    MotionStyle.None -> "0"
  }
