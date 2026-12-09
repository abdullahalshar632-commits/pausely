package com.pausely.app

import android.os.Build
import android.text.TextUtils
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.AppearanceRepository
import com.pausely.app.data.AppearanceSettings
import com.pausely.app.data.FontScale
import com.pausely.app.data.OverlayTheme
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.ThemeMode
import com.pausely.app.ui.theme.ScrollFrictionTheme
import com.pausely.app.ui.theme.appearanceScheme

/** الوضع الخاص يحمي كل نوافذ التطبيق من لقطات الشاشة والمعاينة السريعة. */
@Composable
internal fun PrivateModeEffect(
  activity: MainActivity,
  advancedProtection: AdvancedProtectionRepository,
) {
  val privateMode by
    produceState(initialValue = false, advancedProtection) {
      advancedProtection.privateMode.collect { value = it }
    }
  LaunchedEffect(privateMode) {
    if (privateMode) {
      activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
      activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      activity.setRecentsScreenshotEnabled(!privateMode)
    }
  }
}

/** اختيار الشكل: الوضع (فاتح/غامق/حسب النظام)، حجم الخط، والقالب. */
internal class ThemeChoice(
  val themeMode: ThemeMode,
  val fontScale: FontScale,
  val appearance: AppearanceSettings,
)

@Composable
internal fun rememberThemeChoice(
  settings: SettingsRepository,
  appearanceRepository: AppearanceRepository,
): ThemeChoice {
  val themeMode by
    produceState(initialValue = ThemeMode.System, settings) {
      settings.themeMode.collect { value = it }
    }
  val fontScale by
    produceState(initialValue = FontScale.Medium, settings) {
      settings.fontScale.collect { value = it }
    }
  // الشكل المختار (قالب + ألوان + زوايا + حركة) بيسري على التطبيق كله.
  val appearance by
    produceState(initialValue = AppearanceSettings(), appearanceRepository) {
      appearanceRepository.settings.collect { value = it }
    }
  return ThemeChoice(themeMode = themeMode, fontScale = fontScale, appearance = appearance)
}

/** الاتجاه بيتبع لغة الواجهة: عربي من اليمين، وأي لغة تانية من الشمال. */
@Composable
internal fun rememberLayoutDirection(): LayoutDirection =
  if (
    TextUtils.getLayoutDirectionFromLocale(LocalConfiguration.current.locales[0]) ==
      View.LAYOUT_DIRECTION_RTL
  ) {
    LayoutDirection.Rtl
  } else {
    LayoutDirection.Ltr
  }

/** يطبّق اختيار المظهر على نوافذ النظام (Views بره Compose). */
internal fun syncWindowAppearance(
  activity: MainActivity,
  themeMode: ThemeMode,
  fontScale: FontScale,
  appearance: AppearanceSettings,
  darkTheme: Boolean,
) {
  // النوافذ العائمة (Views) مالهاش وصول لـ Compose، فبنسجّل الاختيار هنا.
  OverlayTheme.sync(activity.applicationContext, themeMode, fontScale, appearance)
  WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
    isAppearanceLightStatusBars = !darkTheme
    isAppearanceLightNavigationBars = !darkTheme
  }
  // شريط التنقّل بيلبس لون الخلفية نفسه، وإلا بيطلع شريط أبيض فاتح
  // تحت شاشة غامقة — أوضح حاجة بتكسر المزاج.
  @Suppress("DEPRECATION")
  activity.window.navigationBarColor = appearanceScheme(appearance, darkTheme).background.toArgb()
}

/** يطبّق الشكل والاتجاه على الشجرة كلها. */
@Composable
internal fun PauselyTheme(
  choice: ThemeChoice,
  darkTheme: Boolean,
  layoutDirection: LayoutDirection,
  content: @Composable () -> Unit,
) {
  CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
    ScrollFrictionTheme(
      darkTheme = darkTheme,
      fontScale = choice.fontScale.multiplier,
      appearance = choice.appearance,
    ) {
      Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        content()
      }
    }
  }
}
