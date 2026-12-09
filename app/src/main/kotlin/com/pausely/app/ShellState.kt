package com.pausely.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.service.MonitorService
import com.pausely.app.ui.PermissionState
import com.pausely.app.ui.rememberBiometricPrompt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** حالة الواجهة العليا: الشاشة الحالية، الإعداد، والقفل. */
internal class ShellState {
  var screen by mutableStateOf(AppScreen.Home)

  // "التعافي" بيوصل للمدخل على صفحته، وباقي المداخل بتفتح على الرئيسية.
  var startAtRecovery by mutableStateOf(false)

  // شاشة الصلاحيات بتتفتح من أكتر من مكان، والرجوع بيرجّع للمكان الصح.
  var permissionsReturn by mutableStateOf(AppScreen.Home)
  var showPermissionsPrompt by mutableStateOf(false)

  // قفل التطبيق: يفتح مقفول في أول مرة، وكل مرة يرجع من الخلفية.
  // pinSet == null معناها «لسه بنقرأ»، فمبنقفلش قبل ما نعرف الحالة.
  var appUnlocked by mutableStateOf(false)
  var appLockError by mutableStateOf<String?>(null)

  // إيقاف الباسورد من شاشة الدخول: تأكيد بالرقم الحالي ثم يتحوّل لقفل مفتوح.
  var disablePinPrompt by mutableStateOf(false)
  var disablePinError by mutableStateOf<String?>(null)
  var pinError by mutableStateOf<String?>(null)
  var pendingContinue by mutableStateOf<String?>(null)
  var pendingBlockedApp by mutableStateOf<String?>(null)
  var blockedPinError by mutableStateOf<String?>(null)
}

/** أعلام الشل: حالة الإعداد، الاسم، رسالة الخصوصية، والرقم السري. */
internal class ShellFlags(
  val onboardingDone: Boolean?,
  val userName: String?,
  val privacyAccepted: Boolean?,
  val pinSet: Boolean?,
)

@Composable
internal fun rememberShellFlags(
  settings: SettingsRepository,
  security: SecurityRepository,
): ShellFlags {
  val onboardingDone by
    produceState<Boolean?>(initialValue = null, settings) {
      settings.onboardingDone.collect { value = it }
    }
  val userName by
    produceState<String?>(initialValue = null, settings) {
      settings.userName.collect { value = it }
    }
  // رسالة الخصوصية والصلاحيات: بتظهر مرة واحدة بس لأي مستخدم (جديد أو قديم).
  val privacyAccepted by
    produceState<Boolean?>(initialValue = null, settings) {
      settings.privacyAccepted.collect { value = it }
    }
  val pinSet by
    produceState<Boolean?>(initialValue = null, security) {
      security.pinIsSet.collect { value = it }
    }
  return ShellFlags(
    onboardingDone = onboardingDone,
    userName = userName,
    privacyAccepted = privacyAccepted,
    pinSet = pinSet,
  )
}

/** تأثيرات الشل: قفل الخروج، طلبات الفتح، وبدء المراقبة. */
@Composable
internal fun ShellEffects(
  activity: MainActivity,
  settings: SettingsRepository,
  state: ShellState,
  onboardingDone: Boolean?,
  pinSet: Boolean?,
  scope: CoroutineScope,
) {
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP) {
          // أي خروج بيقفل تاني — «فاتح واتقفل» = باسورد.
          state.appUnlocked = false
          state.appLockError = null
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // طلب «كمّل» المحمي: يُفتح التطبيق على شاشة القفل أولًا.
  val incomingUnlock by activity.unlockRequests.collectAsState()
  LaunchedEffect(incomingUnlock) {
    if (incomingUnlock != null) state.pendingContinue = incomingUnlock
  }

  // طلب فتح تطبيق محظور: نفس الباسورد، لكن بعد النجاح ياخد مهلة قصيرة.
  val incomingBlockedUnlock by activity.blockedUnlockRequests.collectAsState()
  LaunchedEffect(incomingBlockedUnlock) {
    if (incomingBlockedUnlock != null) {
      state.pendingBlockedApp = incomingBlockedUnlock
      state.showPermissionsPrompt = false
    }
  }

  // مستخدم بلا رقم سري: لا شيء يُفتح، فالتمديد مباشر (بعض الأجهزة
  // ترسل الإشعار قبل ضبط أي قفل).
  LaunchedEffect(pinSet, state.pendingContinue) {
    val packageName = state.pendingContinue ?: return@LaunchedEffect
    if (pinSet == false) {
      scope.launch {
        settings.snoozeNow(packageName)
        settings.recordSnoozeDecision(packageName, settings.smartBlockEnabled.first())
        state.pendingContinue = null
        activity.finish()
      }
    }
  }

  val context = LocalContext.current
  // المراقبة تبدأ بعد اكتمال التهيئة (FR-06)، والخدمة تتحقق بنفسها من القائمة.
  LaunchedEffect(onboardingDone) {
    if (onboardingDone == true) {
      MonitorService.start(context)
      // تنبيه البدء للصلاحيات الأساسية فقط (الاستخدام والعرض).
      // الاختياريات ليها شاشة الصلاحيات، ومش لازم نزعج المستخدم كل فتحة.
      val permissionState = PermissionState.read(context)
      if (permissionState.requiredMissingCount > 0) state.showPermissionsPrompt = true
    }
  }
}

/** أنظمة البصمة الثلاثة المنفصلة (قفل التطبيق، «كمّل»، وتطبيق محظور). */
internal class ShellBiometrics(
  val appUnlock: (() -> Unit)?,
  val continueUnlock: (() -> Unit)?,
  val blocked: (() -> Unit)?,
)

@Composable
internal fun rememberShellBiometrics(
  activity: MainActivity,
  settings: SettingsRepository,
  state: ShellState,
  scope: CoroutineScope,
): ShellBiometrics {
  val appUnlock =
    rememberBiometricPrompt(
      onSuccess = {
        state.appLockError = null
        state.appUnlocked = true
      }
    )
  val continueUnlock =
    rememberBiometricPrompt(
      onSuccess = { scope.launch { activity.grantContinue(state, settings) } }
    )
  val blocked =
    rememberBiometricPrompt(
      onSuccess = {
        state.pendingBlockedApp?.let { packageName ->
          scope.launch { activity.grantBlockedApp(state, settings, packageName) }
        }
      }
    )
  return ShellBiometrics(appUnlock = appUnlock, continueUnlock = continueUnlock, blocked = blocked)
}
