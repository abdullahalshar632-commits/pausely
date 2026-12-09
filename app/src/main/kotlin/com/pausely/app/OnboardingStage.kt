package com.pausely.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.pausely.app.data.AppLocale
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.ThemeMode
import com.pausely.app.ui.LandingRoute
import com.pausely.app.ui.LanguageIntroScreen
import com.pausely.app.ui.OnboardingQuestionsRoute
import com.pausely.app.ui.RealityCheckRoute
import com.pausely.app.ui.ThemeIntroScreen
import com.pausely.app.ui.WelcomeRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * خطوات ما قبل الإعداد: لغة ← استقبال ← صلاحيات ← رقم الواقع ← مظهر ← أسئلة.
 *
 * اختيار المظهر اتأخر لبعد الرقم: الرقم هو أول حاجة ليها معنى للمستخدم، وما
 * يصحّش يستنى اختيار شكل التطبيق. المظهر بيسبق الأسئلة عشان أول صورة للرئيسية
 * تطلع بالشكل اللي اختاره.
 */
internal enum class OnboardingStage {
  Language,
  Theme,
  Landing,
  Permissions,
  RealityCheck,
  Questions,
}

/** خطوات ما قبل الإعداد. */
@Composable
internal fun OnboardingContent(
  settings: SettingsRepository,
  scope: CoroutineScope,
  themeMode: ThemeMode,
  stage: OnboardingStage?,
  onStageChange: (OnboardingStage) -> Unit,
  onLockOpened: () -> Unit,
) {
  val context = LocalContext.current
  // استئناف الإعداد من حيث توقّف: لو الاسم محفوظ، لا نعيد سؤاله.
  // أول ما يدخل: يختار اللغة، بعدين المظهر، وبعدها يكمّل الإعداد عادي.
  val current = stage ?: OnboardingStage.Language
  when (current) {
    OnboardingStage.Language ->
      LanguageIntroScreen(
        // اللغة السارية فعلًا في الواجهة دلوقتي، مش قيمة الـDataStore.
        selected = AppLocale.current,
        onPick = { picked ->
          onStageChange(OnboardingStage.Landing)
          scope.launch {
            settings.setLanguage(picked)
            AppLocale.save(context, picked)
            AppLocale.findActivity(context)?.recreate()
          }
        },
      )
    OnboardingStage.Theme ->
      ThemeIntroScreen(
        selected = themeMode,
        onPick = { mode ->
          onStageChange(OnboardingStage.Questions)
          scope.launch { settings.setThemeMode(mode) }
        },
      )
    OnboardingStage.Landing ->
      LandingRoute(onContinue = { onStageChange(OnboardingStage.Permissions) })
    OnboardingStage.Permissions ->
      WelcomeRoute(onStart = { onStageChange(OnboardingStage.RealityCheck) })
    OnboardingStage.RealityCheck ->
      RealityCheckRoute(onContinue = { onStageChange(OnboardingStage.Theme) })
    OnboardingStage.Questions ->
      OnboardingQuestionsRoute(
        onFinish = {
          scope.launch {
            settings.setOnboardingDone(true)
            // المستخدم لسه ضابط كلمة السر بنفسه — مش منطقي نقفله فورًا.
            onLockOpened()
          }
        }
      )
  }
}
