package com.pausely.app

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.AppLocale
import com.pausely.app.data.AppearanceRepository
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.ThemeMode
import com.pausely.app.service.MonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/** تنقّل بسيط بحالة واحدة بدل مكتبة تنقّل — شاشات قليلة لا تستحق اعتماديّة إضافية. */
internal enum class AppScreen {
  Home,
  Picker,
  History,
  Analysis,
  DisciplineHub,
  AttentionHub,
  Life,
  ProtectionHub,
  Permissions,
  Settings,
}

/**
 * FragmentActivity (لا ComponentActivity) لأن `BiometricPrompt` يتطلبها.
 */
class MainActivity : FragmentActivity() {

  /** اللغة المختارة بتتطبق قبل أي قراءة موارد، فكل الشاشات بتفتح بيها من أول لحظة. */
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.localized(newBase))
  }


  /**
   * طلبات «كمّل» المحمية القادمة من خدمة المراقبة.
   * لازم تبقى Flow: الخدمة بتفتح النشاط وهو موجود بالفعل، فـ onCreate مش بتتنادى
   * تاني وطلب القفل كان بيضيع — فيرجع المستخدم للشاشة الرئيسية بدون باسورد.
   */
  internal val unlockRequests = MutableStateFlow<String?>(null)

  /** طلب فتح تطبيق محظور بالكامل — يتحقق منه الباسورد قبل منح أي وصول. */
  internal val blockedUnlockRequests = MutableStateFlow<String?>(null)

  /** اتأكد الباسورد واتمدد الوقت؟ لو لا، إغلاق الشاشة لازم يلغي الإمهال. */
  private var unlockGranted = false

  override fun onDestroy() {
    if (!unlockGranted && (unlockRequests.value != null || blockedUnlockRequests.value != null)) {
      MonitorService.clearUnlockGuard(this)
    }
    super.onDestroy()
  }

  override fun onNewIntent(intent: android.content.Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    unlockRequests.value = intent.getStringExtra(EXTRA_UNLOCK_CONTINUE)
    blockedUnlockRequests.value = intent.getStringExtra(EXTRA_UNLOCK_BLOCKED_APP)
  }

  /** «كمّل» بعد الرقم السري: تمديد فوري وتسجيل القرار زي المسار العادي. */
  internal suspend fun grantContinue(state: ShellState, settings: SettingsRepository) {
    val packageName = state.pendingContinue ?: return
    settings.snoozeNow(packageName)
    // «كمّل» بعد الرقم السري لازم يتسجّل زي العادي، وإلا القفل الذكي
    // ما كانش هيشتغل عند المستخدمين اللي مفعّلين رقم سري.
    settings.recordSnoozeDecision(packageName, settings.smartBlockEnabled.first())
    unlockGranted = true
    state.pendingContinue = null
    unlockRequests.value = null
    finish()
  }

  /** فتح تطبيق محظور بالكامل بعد الرقم السري. */
  internal suspend fun grantBlockedApp(
    state: ShellState,
    settings: SettingsRepository,
    packageName: String,
  ) {
    settings.unlockBlockedApp(packageName)
    unlockGranted = true
    state.pendingBlockedApp = null
    state.blockedPinError = null
    blockedUnlockRequests.value = null
    finish()
  }

  /** الرجوع للرئيسية بدل فتح التطبيق المحظور. */
  internal fun leaveBlockedApp(state: ShellState) {
    state.pendingBlockedApp = null
    blockedUnlockRequests.value = null
    MonitorService.clearUnlockGuard(this)
    startActivity(
      android.content.Intent(android.content.Intent.ACTION_MAIN)
        .addCategory(android.content.Intent.CATEGORY_HOME)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    finish()
  }

  /** إلغاء طلب «كمّل» من غير رقم سري: نظّف الحراسة قبل الإغلاق. */
  internal fun cancelContinueUnlock() {
    unlockRequests.value = null
    MonitorService.clearUnlockGuard(this)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge()
    val settings = SettingsRepository(applicationContext)
    val appearanceRepository = AppearanceRepository(applicationContext)
    val security = SecurityRepository(applicationContext)
    val advancedProtection = AdvancedProtectionRepository(applicationContext)
    unlockRequests.value = intent?.getStringExtra(EXTRA_UNLOCK_CONTINUE)
    blockedUnlockRequests.value = intent?.getStringExtra(EXTRA_UNLOCK_BLOCKED_APP)

    setContent {
      PauselyApp(
        activity = this,
        settings = settings,
        appearanceRepository = appearanceRepository,
        security = security,
        advancedProtection = advancedProtection,
      )
    }
  }

  companion object {
    /** يُمرَّر من شاشة الاحتكاك/الإشعار: بعد فتح القفل يُمدَّد حد هذا التطبيق. */
    const val EXTRA_UNLOCK_CONTINUE = "unlock_continue_package"

    /** يُمرَّر من قفل التطبيقات المحظورة: بعد الرقم السري يُفتح التطبيق مؤقتًا. */
    const val EXTRA_UNLOCK_BLOCKED_APP = "unlock_blocked_package"
  }
}

/** جذر التطبيق: الوضع الخاص، المظهر، اتجاه الواجهة، وسطح المواد. */
@Composable
private fun PauselyApp(
  activity: MainActivity,
  settings: SettingsRepository,
  appearanceRepository: AppearanceRepository,
  security: SecurityRepository,
  advancedProtection: AdvancedProtectionRepository,
) {
  PrivateModeEffect(activity = activity, advancedProtection = advancedProtection)
  val choice = rememberThemeChoice(settings, appearanceRepository)
  val themeMode = choice.themeMode
  val darkTheme =
    when (themeMode) {
      ThemeMode.Light -> false
      ThemeMode.Dark -> true
      ThemeMode.System -> isSystemInDarkTheme()
    }
  // أيقونات شريط الحالة لازم تنقلب مع المظهر، وإلا بتختفي على الخلفية الفاتحة.
  SideEffect {
    syncWindowAppearance(activity, themeMode, choice.fontScale, choice.appearance, darkTheme)
  }
  PauselyTheme(
    choice = choice,
    darkTheme = darkTheme,
    layoutDirection = rememberLayoutDirection(),
  ) {
    PauselyShell(
      activity = activity,
      settings = settings,
      security = security,
      themeMode = themeMode,
    )
  }
}

@Composable
private fun PauselyShell(
  activity: MainActivity,
  settings: SettingsRepository,
  security: SecurityRepository,
  themeMode: ThemeMode,
) {
  val scope = rememberCoroutineScope()
  val state = remember { ShellState() }
  // rememberSaveable: اختيار اللغة بيعمل recreate، ولازم نرجع على خطوة المظهر
  // بعد ما الواجهة تتولد من جديد بدل ما نسأله عن اللغة تاني.
  var stage by rememberSaveable { mutableStateOf<OnboardingStage?>(null) }
  val flags = rememberShellFlags(settings, security)
  val onboardingDone = flags.onboardingDone
  val userName = flags.userName
  val privacyAccepted = flags.privacyAccepted
  // null = لم تُقرأ الحالة بعد، فلا نقرّر قبلها (وإلا تخطّينا القفل).
  val pinSet = flags.pinSet
  val wrongPin = stringResource(R.string.lock_wrong_pin)
  val existingPin = stringResource(R.string.lock_pin_exists)

  ShellEffects(activity, settings, state, onboardingDone, pinSet, scope)

  val bio = rememberShellBiometrics(activity, settings, state, scope)

  // رجوع النظام من أي شاشة داخلية يرجع للرئيسية. الشاشات اللي عندها
  // BackHandler خاص بيها بتغلب الهاندلر ده لأنه بيتسجل بعديه.
  BackHandler(enabled = onboardingDone == true && state.screen != AppScreen.Home) {
    state.screen = AppScreen.Home
  }

  Box(modifier = Modifier.fillMaxSize()) {
    ShellBody(
      state = state,
      settings = settings,
      scope = scope,
      themeMode = themeMode,
      stage = stage,
      onStageChange = { stage = it },
      flags = flags,
    )
    ShellDialogs(
      activity = activity,
      settings = settings,
      security = security,
      state = state,
      scope = scope,
      onboardingDone = onboardingDone,
      privacyAccepted = privacyAccepted,
      stage = stage,
      pinSet = pinSet,
      wrongPin = wrongPin,
      existingPin = existingPin,
      biometric = bio.continueUnlock,
      blockedBiometric = bio.blocked,
      appUnlockBiometric = bio.appUnlock,
    )
  }
}

/** المحتوى حسب الحالة: إعداد، تطبيق، أو انتظار القراءة. */
@Composable
private fun ShellBody(
  state: ShellState,
  settings: SettingsRepository,
  scope: CoroutineScope,
  themeMode: ThemeMode,
  stage: OnboardingStage?,
  onStageChange: (OnboardingStage) -> Unit,
  flags: ShellFlags,
) {
  when {
    flags.onboardingDone == null || flags.userName == null -> Box(Modifier.fillMaxSize())
    flags.onboardingDone == true -> AppContent(state = state)
    else ->
      OnboardingContent(
        settings = settings,
        scope = scope,
        themeMode = themeMode,
        stage = stage,
        onStageChange = onStageChange,
        onLockOpened = { state.appUnlocked = true },
      )
  }
}
