package com.pausely.app

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.ui.AppLockScreen
import com.pausely.app.ui.PinGateDialog
import com.pausely.app.ui.PermissionState
import com.pausely.app.ui.canUseBiometric
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** الحوارات اللي بتظهر فوق كل المحتوى. */
@Composable
internal fun ShellDialogs(
  activity: MainActivity,
  settings: SettingsRepository,
  security: SecurityRepository,
  state: ShellState,
  scope: CoroutineScope,
  onboardingDone: Boolean?,
  privacyAccepted: Boolean?,
  stage: OnboardingStage?,
  pinSet: Boolean?,
  wrongPin: String,
  existingPin: String,
  biometric: (() -> Unit)?,
  blockedBiometric: (() -> Unit)?,
  appUnlockBiometric: (() -> Unit)?,
) {
  PermissionsPromptGate(state = state, onboardingDone = onboardingDone)
  BlockedAppGate(
    activity = activity,
    settings = settings,
    security = security,
    state = state,
    scope = scope,
    pinSet = pinSet,
    wrongPin = wrongPin,
    existingPin = existingPin,
    biometric = blockedBiometric,
  )

  // اختيار اللغة والمظهر قبل التعهد: المستخدم لازم يقرأ التعهد بلغته،
  // ويشوفه بالمظهر اللي اختاره — مش أول ما يفتح التطبيق.
  val introPending =
    onboardingDone != true &&
      (stage == null || stage == OnboardingStage.Language || stage == OnboardingStage.Theme)
  if (privacyAccepted == false && !introPending) {
    com.pausely.app.ui.PrivacyPledgeRoute(
      onAccept = { scope.launch { settings.setPrivacyAccepted(true) } }
    )
  }

  // الشرط نفسه في `AppLockRules` — منطق نقي متستّر، لأن ظهوره اتشال بصمت
  // في تفكيك سابق وكان بيقفل الإعداد في نصه.
  AppLockGate(
    state = state,
    security = security,
    scope = scope,
    onboardingDone = onboardingDone,
    pinSet = pinSet,
    biometric = appUnlockBiometric,
    wrongPin = wrongPin,
  )
  DisablePinGate(state = state, security = security, scope = scope, pinSet = pinSet, wrongPin = wrongPin)
  ContinueGate(
    activity = activity,
    settings = settings,
    security = security,
    state = state,
    scope = scope,
    pinSet = pinSet,
    biometric = biometric,
    wrongPin = wrongPin,
  )
}

/** تنبيه الصلاحيات الناقصة بعد اكتمال التهيئة. */
@Composable
private fun PermissionsPromptGate(state: ShellState, onboardingDone: Boolean?) {
  if (
    !state.showPermissionsPrompt ||
      state.pendingContinue != null ||
      state.pendingBlockedApp != null ||
      onboardingDone != true
  ) {
    return
  }
  val context = LocalContext.current
  val missing = PermissionState.read(context)
  AlertDialog(
    onDismissRequest = { state.showPermissionsPrompt = false },
    title = { Text(stringResource(R.string.permissions_prompt_title)) },
    text = {
      Text(
        stringResource(
          R.string.permissions_prompt_body,
          missing.requiredMissingCount,
        )
      )
    },
    confirmButton = {
      TextButton(
        onClick = {
          state.showPermissionsPrompt = false
          state.permissionsReturn = AppScreen.Home
          state.screen = AppScreen.Permissions
        }
      ) { Text(stringResource(R.string.permissions_prompt_open)) }
    },
    dismissButton = {
      TextButton(onClick = { state.showPermissionsPrompt = false }) {
        Text(stringResource(R.string.permissions_prompt_later))
      }
    },
  )
}

/** قفل فتح تطبيق محظور بالكامل. */
@Composable
private fun BlockedAppGate(
  activity: MainActivity,
  settings: SettingsRepository,
  security: SecurityRepository,
  state: ShellState,
  scope: CoroutineScope,
  pinSet: Boolean?,
  wrongPin: String,
  existingPin: String,
  biometric: (() -> Unit)?,
) {
  if (state.pendingBlockedApp == null || pinSet == null) return
  val context = LocalContext.current
  val blockedPackage = state.pendingBlockedApp
  PinGateDialog(
    isSetup = pinSet == false,
    onDismiss = { activity.leaveBlockedApp(state) },
    onSubmit = { pin ->
      scope.launch {
        val packageName = blockedPackage ?: return@launch
        if (pinSet == false) {
          // إنشاء ذرّي حتى لا يكتب فوق رقم موجود لو الحالة كانت قديمة.
          if (security.setPinIfUnset(pin) || security.verify(pin)) {
            state.blockedPinError = null
            activity.grantBlockedApp(state, settings, packageName)
          } else {
            state.blockedPinError = existingPin
          }
        } else if (security.verify(pin)) {
          state.blockedPinError = null
          activity.grantBlockedApp(state, settings, packageName)
        } else {
          state.blockedPinError = wrongPin
        }
      }
    },
    onBiometric = if (pinSet == true && canUseBiometric(context)) biometric else null,
    errorText = state.blockedPinError,
    description = stringResource(R.string.lock_desc_blocked_app),
  )
}

/** قفل التطبيق نفسه: بيظهر فوق كل المحتوى أول ما يفتح أو يرجع من الخلفية. */
@Composable
private fun AppLockGate(
  state: ShellState,
  security: SecurityRepository,
  scope: CoroutineScope,
  onboardingDone: Boolean?,
  pinSet: Boolean?,
  biometric: (() -> Unit)?,
  wrongPin: String,
) {
  val visible =
    AppLockRules.shouldShow(
      pinSet = pinSet,
      onboardingDone = onboardingDone,
      appUnlocked = state.appUnlocked,
      pendingContinue = state.pendingContinue,
      pendingBlockedApp = state.pendingBlockedApp,
    )
  if (!visible) return
  val context = LocalContext.current
  AppLockScreen(
    onSubmit = { pin ->
      scope.launch {
        if (security.verify(pin)) {
          state.appLockError = null
          state.appUnlocked = true
        } else {
          state.appLockError = wrongPin
        }
      }
    },
    onBiometric = if (canUseBiometric(context)) biometric else null,
    errorText = state.appLockError,
    onDisablePin = {
      state.disablePinError = null
      state.disablePinPrompt = true
    },
  )
}

/** إيقاف الباسورد: تأكيد بالرقم الحالي ثم يتحوّل لقفل مفتوح. */
@Composable
private fun DisablePinGate(
  state: ShellState,
  security: SecurityRepository,
  scope: CoroutineScope,
  pinSet: Boolean?,
  wrongPin: String,
) {
  if (!state.disablePinPrompt || pinSet != true) return
  PinGateDialog(
    isSetup = false,
    onDismiss = {
      state.disablePinPrompt = false
      state.disablePinError = null
    },
    onSubmit = { pin ->
      scope.launch {
        if (security.verify(pin)) {
          // مفيش باسورد بعد كده: القفل يختفي فورًا من غير أي تأكيد تاني.
          security.clearPin()
          state.disablePinPrompt = false
          state.disablePinError = null
          state.appLockError = null
          state.appUnlocked = true
        } else {
          state.disablePinError = wrongPin
        }
      }
    },
    onBiometric = null,
    errorText = state.disablePinError,
    description = stringResource(R.string.lock_disable_pin_body),
    confirmLabelRes = R.string.lock_disable_pin,
  )
}

/** طلب «كمّل» المحمي: الرقم السري قبل التمديد. */
@Composable
private fun ContinueGate(
  activity: MainActivity,
  settings: SettingsRepository,
  security: SecurityRepository,
  state: ShellState,
  scope: CoroutineScope,
  pinSet: Boolean?,
  biometric: (() -> Unit)?,
  wrongPin: String,
) {
  if (state.pendingContinue == null || pinSet != true) return
  val context = LocalContext.current
  PinGateDialog(
    isSetup = false,
    onDismiss = {
      state.pendingContinue = null
      activity.cancelContinueUnlock()
      activity.finish()
    },
    onSubmit = { pin ->
      scope.launch {
        if (security.verify(pin)) {
          state.pinError = null
          activity.grantContinue(state, settings)
        } else {
          state.pinError = wrongPin
        }
      }
    },
    onBiometric = if (canUseBiometric(context)) biometric else null,
    errorText = state.pinError,
    description = stringResource(R.string.lock_desc_continue),
  )
}
