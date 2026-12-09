package com.pausely.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.pausely.app.R
import com.pausely.app.data.SecurityRepository
import kotlinx.coroutines.launch

/**
 * حوارات القفل الخاصة بالرئيسية: حذف موقع مضاف، وإيقاف حجب المواقع.
 *
 * خرجت من `HomeRoute` عشان تفضل تربط الحالة بالشاشة؛ فحوى الحوار وآلية التحقق
 * (الرقم السري أول مرة، البصمة كبديل) هو نفسه بالحرف.
 */
@Composable
internal fun HomeGateDialogs(
  pinSet: Boolean?,
  pendingRemoveSite: String?,
  pendingGate: HomeGateAction?,
  pinError: String?,
  featureGate: PinGate,
  security: SecurityRepository,
  onRemoveSite: suspend (String) -> Unit,
  onApplyGate: () -> Unit,
  onDismissRemoveSite: () -> Unit,
  onDismissGate: () -> Unit,
  onPinError: (String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  // نصوص الحوار بتتحسب وقت التركيب عشان تتغير مع لغة الواجهة من غير ما نقرا Context جوه lambda.
  val pinExistsMessage = stringResource(R.string.lock_pin_exists)
  val wrongPinMessage = stringResource(R.string.lock_wrong_pin)

  /**
   * تحقق واحد للاثنين: لو مفيش رقم سري بعد، الحوار بينشئه (وما بيكتبش فوق رقم
   * اتعمل في نفس اللحظة من مسار تاني)، وإلا بيتحقق من الموجود.
   */
  fun verifyPin(pin: String, onVerified: suspend () -> Unit) {
    scope.launch {
      if (pinSet == false) {
        if (security.setPinIfUnset(pin) || security.verify(pin)) onVerified()
        else onPinError(pinExistsMessage)
      } else if (security.verify(pin)) {
        onVerified()
      } else {
        onPinError(wrongPinMessage)
      }
    }
  }

  val removingSite = pendingRemoveSite
  if (removingSite != null && pinSet != null) {
    val removeSite: suspend () -> Unit = {
      onRemoveSite(removingSite)
      onDismissRemoveSite()
    }
    PinGateDialog(
      isSetup = pinSet == false,
      onDismiss = onDismissRemoveSite,
      onSubmit = { pin -> verifyPin(pin, removeSite) },
      onBiometric =
        if (canUseBiometric(context))
          rememberBiometricPrompt(onSuccess = { scope.launch { removeSite() } })
        else null,
      errorText = pinError,
      description = stringResource(R.string.lock_desc_remove_site),
    )
  }

  if (pendingGate != null && pinSet != null) {
    val biometric = rememberBiometricPrompt(onSuccess = onApplyGate)
    PinGateDialog(
      // أول مرة (لا رقم سري بعد): إنشاء رقم. لو الحالة لسه بتتحمّل،
      // الحوار مش بيظهر أصلًا لحد ما نعرف هل فيه رقم موجود.
      isSetup = pinSet == false,
      onDismiss = onDismissGate,
      onSubmit = { pin -> verifyPin(pin) { onApplyGate() } },
      onBiometric = if (pinSet == true && canUseBiometric(context)) biometric else null,
      errorText = pinError,
      description = stringResource(R.string.lock_desc_blocking_off),
    )
  }

  PinGateHost(featureGate, pinSet, security, stringResource(R.string.lock_desc_features))
}
