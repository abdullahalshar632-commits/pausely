package com.pausely.app.data

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration

/**
 * المظهر الفعلي للنوافذ العائمة.
 *
 * النوافذ بتترسم من خدمات (بلا Activity ولا Compose)، فمش بتقدر تقرأ DataStore
 * بشكل متزامن وقت البناء. بنحتفظ بنسخة صغيرة من الاختيار في SharedPreferences
 * (MainActivity بتكتبها كل ما المظهر يتغيّر)، وبنحسب «حسب النظام» وقت القراءة
 * عشان تفضل صح حتى لو التطبيق قافل.
 *
 * النسخة دي بتشيل **الشكل كله** مش الوضع الليلي بس: القالب ولون الإشارة ومزاج
 * السطح والزوايا والحركة والشعرات والهالة — عشان شاشة الاحتكاك ووقفة التمرير
 * وحدّ الفتح يبقوا نفس التطبيق، مش نسخة قديمة بلوحة ثابتة من أول تصميم.
 */
object OverlayTheme {
  private const val PREFS = "overlay_theme"
  private const val KEY_MODE = "mode"
  private const val KEY_FONT = "font"
  private const val KEY_PRESET = "preset"
  private const val KEY_ACCENT = "accent"
  private const val KEY_SURFACE = "surface"
  private const val KEY_CORNERS = "corners"
  private const val KEY_MOTION = "motion"
  private const val KEY_HAIRLINES = "hairlines"
  private const val KEY_GLOW = "glow"

  private fun prefs(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  /** يكتب الاختيار الحالي — بيتنادى من MainActivity عند كل تغيير. */
  fun sync(
    context: Context,
    mode: ThemeMode,
    fontScale: FontScale,
    appearance: AppearanceSettings,
  ) {
    prefs(context)
      .edit()
      .putString(KEY_MODE, mode.key)
      .putString(KEY_FONT, fontScale.key)
      .putString(KEY_PRESET, appearance.preset.id)
      .putString(KEY_ACCENT, appearance.accent.id)
      .putString(KEY_SURFACE, appearance.surface.id)
      .putString(KEY_CORNERS, appearance.corners.id)
      .putString(KEY_MOTION, appearance.motion.id)
      .putBoolean(KEY_HAIRLINES, appearance.hairlines)
      .putBoolean(KEY_GLOW, appearance.glow)
      .apply()
  }

  /** شكل التطبيق المختار كما تحفظه النوافذ العائمة. */
  fun appearance(context: Context): AppearanceSettings {
    val prefs = prefs(context)
    return AppearanceSettings(
      preset = ThemePreset.from(prefs.getString(KEY_PRESET, null)),
      accent = AccentTone.from(prefs.getString(KEY_ACCENT, null)),
      surface = SurfaceTone.from(prefs.getString(KEY_SURFACE, null)),
      corners = CornerStyle.from(prefs.getString(KEY_CORNERS, null)),
      motion = MotionStyle.from(prefs.getString(KEY_MOTION, null)),
      hairlines = prefs.getBoolean(KEY_HAIRLINES, true),
      glow = prefs.getBoolean(KEY_GLOW, true),
    )
  }

  /** مقياس خط النوافذ العائمة — نفس اختيار الإعدادات. */
  fun fontMultiplier(context: Context): Float =
    FontScale.fromKey(prefs(context).getString(KEY_FONT, null)).multiplier

  /** هل نرسم النافذة العائمة باللوحة الغامقة؟ */
  fun isDark(context: Context): Boolean =
    when (readMode(context)) {
      ThemeMode.Light -> false
      ThemeMode.Dark -> true
      ThemeMode.System ->
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
          Configuration.UI_MODE_NIGHT_YES
    }

  private fun readMode(context: Context): ThemeMode =
    ThemeMode.fromKey(prefs(context).getString(KEY_MODE, null))
}
