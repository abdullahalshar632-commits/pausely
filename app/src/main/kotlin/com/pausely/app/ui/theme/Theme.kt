package com.pausely.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.pausely.app.data.AppearanceSettings

/** مقياس الخط الحالي — للنصوص اللي بتترسم خارج الهرم الطباعي (رموز/أرقام كبيرة). */
val LocalFontScale = staticCompositionLocalOf { 1f }

/** شكل التطبيق المختار — بيسأله اللي محتاج يعرف «الحركة متوقفة؟» أو «الهالة شغالة؟». */
val LocalAppearance = staticCompositionLocalOf { AppearanceSettings() }

/** زوايا من سلّم PauselyRadius، بعد معامل الشكل اللي اختاره المستخدم. */
private fun appShapes(): Shapes =
  Shapes(
    extraSmall = RoundedCornerShape(PauselyRadius.Chip),
    small = RoundedCornerShape(PauselyRadius.Button),
    medium = RoundedCornerShape(PauselyRadius.Card),
    large = RoundedCornerShape(PauselyRadius.Hero),
    extraLarge = RoundedCornerShape(PauselyRadius.Dialog),
  )

/**
 * ثيم التطبيق: الوضع (فاتح/غامق) × قالب المستخدم × تعديلاته الفردية.
 *
 * الحاجات العالمية (مقياس الزوايا وإيقاع الحركة) بتتحدّث هنا قبل تركيب الشجرة،
 * فكل مكوّن بيقرأ منها بياخد القيمة الجديدة من غير أي تعديل في الشاشات.
 */
@Composable
fun ScrollFrictionTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  /** مقياس الخط المختار من الإعدادات (١ = المتوسط). */
  fontScale: Float = 1f,
  appearance: AppearanceSettings = AppearanceSettings(),
  content: @Composable () -> Unit,
) {
  val colorScheme = remember(appearance, darkTheme) { appearanceScheme(appearance, darkTheme) }
  PauselyRadiusScale.factor = appearance.corners.factor
  val shapes = remember(appearance.corners) { appShapes() }
  PauselyMotionProfile.enabled = appearance.motion.enabled
  PauselyMotionProfile.speed = appearance.motion.speed

  CompositionLocalProvider(
    LocalFontScale provides fontScale,
    LocalAppearance provides appearance,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = scaledTypography(fontScale),
      shapes = shapes,
      content = content,
    )
  }
}
