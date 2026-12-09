package com.pausely.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.pausely.app.data.AccentTone
import com.pausely.app.data.AppearanceSettings
import com.pausely.app.data.SurfaceTone
import com.pausely.app.data.ThemePreset

/**
 * مصنع ألوان الشكل: القالب بيحدّد ورقة الخلفية ولون الإشارة والدفء، والباقي
 * (سلّم الأسطح، النصوص، الشعرات، الحاويات) بيتولّد منه بنسب محسوبة — عشان
 * ٧ قوالب + ٩ ألوان إشارة يفضلوا كلهم بنفس الجودة والتباين.
 *
 * ممنوع هنا لون عشوائي: كل درجة إمّا من القالب مباشرة أو خلط بنسبة ثابتة مع
 * الخلفية/النص، فالنتيجة متوقّعة وثابتة.
 */
private data class PresetColors(
  val bgLight: Color,
  val bgDark: Color,
  val accentLight: Color,
  val accentDark: Color,
  val warmLight: Color,
  val warmDark: Color,
)

/** ألوان القالب بالترتيب: خلفية فاتح/غامق، إشارة فاتح/غامق، دافي فاتح/غامق. */
private fun presetPalette(
  bgLight: Long,
  bgDark: Long,
  accentLight: Long,
  accentDark: Long,
  warmLight: Long,
  warmDark: Long,
): PresetColors =
  PresetColors(
    bgLight = Color(bgLight),
    bgDark = Color(bgDark),
    accentLight = Color(accentLight),
    accentDark = Color(accentDark),
    warmLight = Color(warmLight),
    warmDark = Color(warmDark),
  )

private fun presetColors(preset: ThemePreset): PresetColors =
  when (preset) {
    ThemePreset.Pausely ->
      presetPalette(0xFFF7F5EF, 0xFF080B09, 0xFF06614A, 0xFF7BEBC8, 0xFF875612, 0xFFF0B871)
    ThemePreset.Midnight ->
      presetPalette(0xFFF2F4F9, 0xFF06090F, 0xFF1F4FD8, 0xFF9CBBFF, 0xFF9A5410, 0xFFFFC27A)
    ThemePreset.Paper ->
      presetPalette(0xFFFBF6EA, 0xFF12100A, 0xFF7A4A28, 0xFFF1C49B, 0xFF8A6A2F, 0xFFE8C77A)
    ThemePreset.Slate ->
      presetPalette(0xFFF3F4F6, 0xFF0A0C0E, 0xFF35546A, 0xFFA9C7DA, 0xFF6A5A45, 0xFFC9B79A)
    ThemePreset.Rose ->
      presetPalette(0xFFFDF4F3, 0xFF100A0C, 0xFFA32C50, 0xFFFFA3BF, 0xFF8A5A3F, 0xFFF2BE9C)
    ThemePreset.Aurora ->
      presetPalette(0xFFF1F7F6, 0xFF04090E, 0xFF0B6B6B, 0xFF6BF0DE, 0xFF4B47A8, 0xFFB7ABFF)
    // «طرفية» مش أخضر دافي زي Pausely: أخضر عشبي مشبع على سطح بارد رمادي-أخضر،
    // و«اللون الثاني» عندها بارد كمان (مفيش دفء خالص) — عشان تفضل مميزة في الوضعين.
    ThemePreset.Terminal ->
      presetPalette(0xFFEFF3EF, 0xFF030604, 0xFF0A7A38, 0xFF47F58C, 0xFF3E5E50, 0xFF9FE8C0)
  }

/** ألوان الإشارة الاختيارية: (فاتح، غامق). */
private fun accentColors(accent: AccentTone): Pair<Color, Color>? =
  when (accent) {
    AccentTone.Auto -> null
    AccentTone.Mint -> Color(0xFF0E7C63) to Color(0xFF7BEBC8)
    AccentTone.Emerald -> Color(0xFF0B6B3A) to Color(0xFF6EE7A0)
    AccentTone.Ocean -> Color(0xFF12557F) to Color(0xFF7CC8F0)
    AccentTone.Indigo -> Color(0xFF2F3F9E) to Color(0xFFA8B4FF)
    AccentTone.Violet -> Color(0xFF6B31A8) to Color(0xFFD3B4FF)
    AccentTone.Rose -> Color(0xFFA32C50) to Color(0xFFFF9EBB)
    AccentTone.Amber -> Color(0xFF8A5A12) to Color(0xFFF5C06A)
    AccentTone.Clay -> Color(0xFF8A4A32) to Color(0xFFF0B49B)
    AccentTone.Lime -> Color(0xFF4F6B0F) to Color(0xFFD6F06A)
  }

/** مزاج السطح: خلط خفيف جدًا مع دفء/برودة، أو تغميق. */
private fun toneBackground(base: Color, tone: SurfaceTone, dark: Boolean): Color =
  when (tone) {
    SurfaceTone.Default -> base
    SurfaceTone.Warm ->
      lerp(base, if (dark) Color(0xFF3A2817) else Color(0xFFFFD9A8), if (dark) 0.10f else 0.35f)
    SurfaceTone.Cool ->
      lerp(base, if (dark) Color(0xFF0E2438) else Color(0xFFDCE9F5), if (dark) 0.14f else 0.55f)
    SurfaceTone.Dim -> lerp(base, Color.Black, if (dark) 0.55f else 0.06f)
  }

private fun textOn(background: Color): Color =
  if (background.luminance() > 0.45f) Color(0xFF0B0F0C) else Color(0xFFF2F5F1)

/** درجة سطح بين الخلفية والنص — العمق كله من هنا، مفيش ظلال. */
private fun step(bg: Color, fg: Color, amount: Float): Color = lerp(bg, fg, amount)

/**
 * درجات مستخرجة من الخلفية والنص والإشارة — نفس النِسب للوضعين، فالوضع الغامق
 * والفاتح بيفضلوا نفس الشخصية.
 */
private class Tones(
  val background: Color,
  val ink: Color,
  val primary: Color,
  val warm: Color,
  private val dark: Boolean,
  private val hairlines: Boolean,
) {
  val onPrimary = if (primary.luminance() > 0.5f) Color(0xFF05100B) else Color(0xFFF7FBF8)
  val primaryContainer = lerp(background, primary, if (dark) 0.26f else 0.14f)
  val onPrimaryContainer =
    if (dark) lerp(primary, Color.White, 0.55f) else lerp(primary, Color.Black, 0.15f)
  val secondary = lerp(background, ink, if (dark) 0.62f else 0.55f)
  val secondaryContainer = lerp(background, ink, if (dark) 0.16f else 0.09f)
  val tertiaryContainer = lerp(background, warm, if (dark) 0.24f else 0.13f)
  val onTertiaryContainer = if (dark) lerp(warm, Color.White, 0.5f) else lerp(warm, Color.Black, 0.2f)

  val surface = step(background, ink, if (dark) 0.03f else 0.02f)
  val surfaceLowest = step(background, Color.Black, if (dark) 0.45f else 0.03f)
  val surfaceLow = step(background, ink, if (dark) 0.055f else 0.035f)
  val surfaceContainer = step(background, ink, if (dark) 0.08f else 0.055f)
  val surfaceHigh = step(background, ink, if (dark) 0.115f else 0.075f)
  val surfaceHighest = step(background, ink, if (dark) 0.16f else 0.10f)
  val onSurfaceVariant = step(background, ink, if (dark) 0.62f else 0.60f)
  val outline = step(background, ink, if (dark) 0.34f else 0.32f)
  // «بدون خطوط» = شعرات شفافة، فالكروت والفواصل تختفي من كل الشاشات مرة واحدة.
  val outlineVariant =
    if (hairlines) step(background, ink, if (dark) 0.13f else 0.12f) else Color.Transparent
}

fun appearanceScheme(appearance: AppearanceSettings, dark: Boolean): ColorScheme {
  val preset = presetColors(appearance.preset)
  val background = toneBackground(if (dark) preset.bgDark else preset.bgLight, appearance.surface, dark)
  val accent = accentColors(appearance.accent)
  val primary = if (dark) accent?.second ?: preset.accentDark else accent?.first ?: preset.accentLight
  val warm = if (dark) preset.warmDark else preset.warmLight
  val ink = textOn(background)

  val tones = Tones(background, ink, primary, warm, dark, appearance.hairlines)
  val error = if (dark) Color(0xFFF08C80) else Color(0xFFB0352A)

  return if (dark) darkScheme(tones, error) else lightScheme(tones, error)
}

/** مخطط الوضع الغامق: نفس الدرجات مع أسطح مظللة وخطوط خافتة. */
private fun darkScheme(tones: Tones, error: Color): ColorScheme =
  darkColorScheme(
    primary = tones.primary,
    onPrimary = tones.onPrimary,
    primaryContainer = tones.primaryContainer,
    onPrimaryContainer = tones.onPrimaryContainer,
    inversePrimary = tones.primaryContainer,
    secondary = tones.secondary,
    onSecondary = tones.background,
    secondaryContainer = tones.secondaryContainer,
    onSecondaryContainer = tones.ink,
    tertiary = tones.warm,
    onTertiary = tones.background,
    tertiaryContainer = tones.tertiaryContainer,
    onTertiaryContainer = tones.onTertiaryContainer,
    error = error,
    onError = Color(0xFF2B0A06),
    errorContainer = lerp(tones.background, error, 0.22f),
    onErrorContainer = lerp(error, Color.White, 0.6f),
    background = tones.background,
    onBackground = tones.ink,
    surface = tones.surface,
    onSurface = tones.ink,
    surfaceVariant = tones.surfaceHigh,
    onSurfaceVariant = tones.onSurfaceVariant,
    outline = tones.outline,
    outlineVariant = tones.outlineVariant,
    surfaceDim = tones.surfaceLowest,
    surfaceBright = tones.surfaceHighest,
    surfaceContainerLowest = tones.surfaceLowest,
    surfaceContainerLow = tones.surfaceLow,
    surfaceContainer = tones.surfaceContainer,
    surfaceContainerHigh = tones.surfaceHigh,
    surfaceContainerHighest = tones.surfaceHighest,
    inverseSurface = tones.ink,
    inverseOnSurface = tones.background,
  )

/** مخطط الوضع الفاتح: أسطح أفتح وأدوات أعلى تباينًا. */
private fun lightScheme(tones: Tones, error: Color): ColorScheme =
  lightColorScheme(
    primary = tones.primary,
    onPrimary = tones.onPrimary,
    primaryContainer = tones.primaryContainer,
    onPrimaryContainer = tones.onPrimaryContainer,
    inversePrimary = lerp(tones.primary, Color.Black, 0.1f),
    secondary = tones.secondary,
    onSecondary = Color.White,
    secondaryContainer = tones.secondaryContainer,
    onSecondaryContainer = tones.ink,
    tertiary = tones.warm,
    onTertiary = Color.White,
    tertiaryContainer = tones.tertiaryContainer,
    onTertiaryContainer = tones.onTertiaryContainer,
    error = error,
    onError = Color.White,
    errorContainer = lerp(tones.background, error, 0.12f),
    onErrorContainer = lerp(error, Color.Black, 0.25f),
    background = tones.background,
    onBackground = tones.ink,
    surface = tones.surface,
    onSurface = tones.ink,
    surfaceVariant = tones.surfaceHigh,
    onSurfaceVariant = tones.onSurfaceVariant,
    outline = tones.outline,
    outlineVariant = tones.outlineVariant,
    surfaceDim = step(tones.background, Color.Black, 0.06f),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = tones.surfaceLow,
    surfaceContainer = tones.surfaceContainer,
    surfaceContainerHigh = tones.surfaceHigh,
    surfaceContainerHighest = tones.surfaceHighest,
    inverseSurface = tones.ink,
    inverseOnSurface = tones.background,
  )

/**
 * ألوان بطاقة القالب في المعرض: خلفية + إشارة + دافئ، على الوضع اللي
 * القالب اتصمم عليه — فالمعرض بيوريك ٧ شخصيات مختلفة بدل ٧ بطاقات شبه بعض.
 */
fun presetSwatch(preset: ThemePreset): Triple<Color, Color, Color> {
  val colors = presetColors(preset)
  val dark = preset.nativeDark
  return Triple(
    if (dark) colors.bgDark else colors.bgLight,
    if (dark) colors.accentDark else colors.accentLight,
    if (dark) colors.warmDark else colors.warmLight,
  )
}

/** لون الإشارة المعروض في صف الاختيار. */
fun accentSwatch(accent: AccentTone, preset: ThemePreset, dark: Boolean): Color {
  val colors = presetColors(preset)
  return accentColors(accent)?.let { if (dark) it.second else it.first }
    ?: if (dark) colors.accentDark else colors.accentLight
}
