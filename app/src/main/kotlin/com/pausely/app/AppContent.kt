package com.pausely.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pausely.app.ui.AnalysisRoute
import com.pausely.app.ui.AppBackground
import com.pausely.app.ui.AppBottomBar
import com.pausely.app.ui.AppPickerRoute
import com.pausely.app.ui.AttentionHubRoute
import com.pausely.app.ui.DisciplineHubRoute
import com.pausely.app.ui.HistoryRoute
import com.pausely.app.ui.HomeRoute
import com.pausely.app.ui.LifeRoute
import com.pausely.app.ui.MainDestinations
import com.pausely.app.ui.PermissionsRoute
import com.pausely.app.ui.ProtectionHubRoute
import com.pausely.app.ui.SettingsRoute
import com.pausely.app.ui.theme.PauselyMotion

/** الشاشات اللي البار السفلي بيظهر فيها، بنفس ترتيب [MainDestinations]. */
internal val BOTTOM_BAR_SCREENS =
  listOf(
    AppScreen.Home,
    AppScreen.Analysis,
    AppScreen.Life,
    AppScreen.DisciplineHub,
    AppScreen.AttentionHub,
    AppScreen.ProtectionHub,
    AppScreen.History,
  )

/** انتقال الصفحات: بزوغ من ٣٪ أصغر مع طلعة خفيفة، والخارجة بتكبر شعرة. */
internal fun pageTransition() =
  (
    fadeIn(tween(PauselyMotion.Page, easing = PauselyMotion.Emphasized)) +
      scaleIn(
        tween(PauselyMotion.Page, easing = PauselyMotion.Emphasized),
        initialScale = 0.965f,
      ) +
      slideInVertically(tween(PauselyMotion.Page, easing = PauselyMotion.Emphasized)) { height ->
        height / 26
      }
  ) togetherWith
    (fadeOut(tween(PauselyMotion.Fast)) +
      scaleOut(tween(PauselyMotion.Base), targetScale = 1.012f))

/** المحتوى الرئيسي: العمود الآمن، الشاشة الحالية، والبار السفلي. */
@Composable
internal fun AppContent(state: ShellState) {
  AppBackground {
    // الحواف الآمنة بتتطبّق مرة واحدة على العمود كله وبتتستهلك،
    // فالبار السفلي والشاشات ما بيعيدوش حسبة شريط الحالة/التنقّل.
    Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
      Box(modifier = Modifier.weight(1f)) {
        ScreenSwitcher(state = state)
      }
      // البار السفلي بيظهر في الأقسام الأساسية بس، ويختفي في الصفحات
      // الفرعية — بالانزلاق مش بالاختفاء المفاجئ.
      val bottomIndex = BOTTOM_BAR_SCREENS.indexOf(state.screen)
      AnimatedVisibility(
        visible = bottomIndex >= 0,
        enter =
          fadeIn(tween(PauselyMotion.Base, easing = PauselyMotion.Emphasized)) +
            slideInVertically(
              tween(PauselyMotion.Calm, easing = PauselyMotion.Emphasized)
            ) { height -> height },
        exit =
          fadeOut(tween(PauselyMotion.Fast)) +
            slideOutVertically(tween(PauselyMotion.Base)) { height -> height },
      ) {
        AppBottomBar(
          destinations = MainDestinations,
          selected = bottomIndex.coerceAtLeast(0),
          onSelect = {
            // اختيار «الانضباط» من البار يفتحه من أوله، مش على التعافي.
            state.startAtRecovery = false
            state.screen = BOTTOM_BAR_SCREENS[it]
          },
        )
      }
    }
  }
}

/** الشاشة الحالية بأنيميشن الانتقال. */
@Composable
internal fun ScreenSwitcher(state: ShellState) {
  AnimatedContent(
    targetState = state.screen,
    transitionSpec = {
      if (!PauselyMotion.isEnabled) {
        EnterTransition.None togetherWith ExitTransition.None
      } else pageTransition()
    },
    label = "screen",
  ) { current ->
    when (current) {
      AppScreen.Home ->
        HomeRoute(
          onOpenRecovery = {
            state.startAtRecovery = true
            state.screen = AppScreen.DisciplineHub
          },
          onOpenSettings = { state.screen = AppScreen.Settings },
        )
      AppScreen.Settings -> SettingsRoute(onBack = { state.screen = AppScreen.Home })
      AppScreen.Picker -> AppPickerRoute(onDone = { state.screen = AppScreen.Home })
      AppScreen.History -> HistoryRoute(onBack = { state.screen = AppScreen.Home })
      AppScreen.Analysis -> AnalysisRoute(onBack = { state.screen = AppScreen.Home })
      AppScreen.AttentionHub -> AttentionHubRoute(onBack = { state.screen = AppScreen.Home })
      AppScreen.Life ->
        LifeRoute(
          onBack = { state.screen = AppScreen.Home },
          onEditApps = { state.screen = AppScreen.Picker },
        )
      AppScreen.DisciplineHub ->
        DisciplineHubRoute(
          onBack = { state.screen = AppScreen.Home },
          startAtRecovery = state.startAtRecovery,
        )
      AppScreen.ProtectionHub -> ProtectionHubRoute(onBack = { state.screen = AppScreen.Home })
      AppScreen.Permissions -> PermissionsRoute(onBack = { state.screen = state.permissionsReturn })
    }
  }
}
