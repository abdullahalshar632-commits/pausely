package com.pausely.app.ui

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.pausely.app.R
import com.pausely.app.data.SecurityRepository
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import kotlinx.coroutines.launch

/**
 * نافذة القفل: رقم سري (إنشاء أول مرة أو تحقّق)، وزر بصمة/وجه إن كان الجهاز يدعمها.
 *
 * ماذا يحمي؟ إيقاف حجب المواقع، وتمديد حد تطبيق («كمّل»). التطبيق لا يستطيع منع
 * تعطيل خدمة الوصول أو إلغاء التثبيت — هذا يحتاج Device Owner (يُشرح في الرد).
 */
@Composable
fun PinGateDialog(
  isSetup: Boolean,
  onDismiss: () -> Unit,
  onSubmit: (String) -> Unit,
  onBiometric: (() -> Unit)?,
  errorText: String?,
  // شرح مطابق للإجراء المحمي (صلاحيات، تجاوز طارئ، تعديل حدود… بدل نص عام).
  description: String? = null,
  // نص زر التأكيد حين لا يكون «فتح» ولا «حفظ» (مثل إيقاف الباسورد).
  confirmLabelRes: Int? = null,
) {
  var pin by remember { mutableStateOf("") }
  var confirm by remember { mutableStateOf("") }
  val tooShort = pin.length < SecurityRepository.MIN_PIN_LENGTH
  val mismatch = isSetup && confirm != pin
  val canSubmit = !tooShort && !mismatch

  AlertDialog(
    onDismissRequest = onDismiss,
    // نفس لغة البطاقات: سطح واحد، زاوية الحوار، ورمز صغير للسياق.
    shape = RoundedCornerShape(PauselyRadius.Dialog),
    // نفس لمسة الإشارة اللي على البطاقات، فالحوار بيمشي مع الخلفية.
    containerColor = auraSurfaceColor(),
    tonalElevation = 0.dp,
    title = { PinDialogTitle(isSetup = isSetup) },
    text = {
      PinDialogFields(
        isSetup = isSetup,
        pin = pin,
        onPinChange = { pin = it.filter(Char::isDigit).take(8) },
        confirm = confirm,
        onConfirmChange = { confirm = it.filter(Char::isDigit).take(8) },
        errorText = errorText,
        description = description,
        onBiometric = onBiometric,
      )
    },
    confirmButton = {
      Button(
        onClick = { onSubmit(pin) },
        enabled = canSubmit,
        shape = RoundedCornerShape(PauselyRadius.Button),
      ) {
        Text(
          stringResource(
            confirmLabelRes ?: (if (isSetup) R.string.lock_save else R.string.lock_open)
          )
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.lock_cancel)) }
    },
  )
}

/** جسم الحوار: الشرح، حقول الرقم السري، الخطأ، وبديل البصمة. */
@Composable
private fun PinDialogFields(
  isSetup: Boolean,
  pin: String,
  onPinChange: (String) -> Unit,
  confirm: String,
  onConfirmChange: (String) -> Unit,
  errorText: String?,
  description: String?,
  onBiometric: (() -> Unit)?,
) {
  val scheme = MaterialTheme.colorScheme
  Column(verticalArrangement = Arrangement.spacedBy(PauselySpacing.Sm)) {
    Text(
      text = description ?: stringResource(R.string.lock_desc),
      style = MaterialTheme.typography.bodySmall,
      color = scheme.onSurfaceVariant,
    )
    PinField(
      value = pin,
      onValueChange = onPinChange,
      labelRes = R.string.lock_pin_label,
      errorText = errorText,
    )
    if (isSetup) {
      PinField(
        value = confirm,
        onValueChange = onConfirmChange,
        labelRes = R.string.lock_pin_confirm,
      )
    }
    AnimatedVisibility(visible = errorText != null) {
      Text(
        text = errorText.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = scheme.error,
      )
    }
    if (onBiometric != null) {
      TextButton(onClick = onBiometric) {
        Icon(
          imageVector = Icons.Rounded.Fingerprint,
          contentDescription = null,
          modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.lock_use_biometric))
      }
    }
  }
}

/** عنوان الحوار: رمز القفل ونص «ضبط» أو «تأكيد». */
@Composable
private fun PinDialogTitle(isSetup: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      Modifier.size(38.dp).clip(CircleShape).background(scheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.Lock,
        contentDescription = null,
        tint = scheme.primary,
        modifier = Modifier.size(19.dp),
      )
    }
    Spacer(Modifier.width(PauselySpacing.Sm))
    Text(
      text = stringResource(
        if (isSetup) R.string.lock_setup_title else R.string.lock_verify_title
      ),
      style = MaterialTheme.typography.titleLarge,
    )
  }
}

/** حقل رقم سري مخفي جوه الحوار. */
@Composable
private fun PinField(
  value: String,
  onValueChange: (String) -> Unit,
  labelRes: Int,
  errorText: String? = null,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    label = { Text(stringResource(labelRes)) },
    singleLine = true,
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    textStyle = MaterialTheme.typography.titleMedium.copy(letterSpacing = 4.sp),
    shape = RoundedCornerShape(PauselyRadius.Button),
    modifier = Modifier.fillMaxWidth().shakeOnError(if (errorText != null) 1 else 0),
  )
}

/**
 * شاشة قفل التطبيق كاملة الشاشة: بتغطي كل المحتوى لحد ما المستخدم يتحقق
 * بالرقم السري أو البصمة. بتظهر في أول تشغيل وكل مرة التطبيق يرجع من الخلفية.
 */
@Composable
fun AppLockScreen(
  onSubmit: (String) -> Unit,
  onBiometric: (() -> Unit)?,
  errorText: String?,
  // خيار «مش عايز باسورد» وقت الدخول: بيفتح تأكيد بالرقم الحالي قبل الإيقاف.
  onDisablePin: (() -> Unit)? = null,
) {
  var pin by remember { mutableStateOf("") }
  val scheme = MaterialTheme.colorScheme
  // كل محاولة فاشلة بتزوّد الرقم، فالرجّة بتتكرر مع كل خطأ مش مرة واحدة بس.
  var errorNonce by remember { androidx.compose.runtime.mutableIntStateOf(0) }
  LaunchedEffect(errorText) { if (errorText != null) errorNonce++ }
  AppBackground {
    // imePadding: زر الفتح يفضل فوق الكيبورد بدل ما يتخبأ تحته.
    Column(
      modifier =
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 28.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Reveal(index = 0) { LockBadge() }
      Spacer(Modifier.height(PauselySpacing.Lg))
      Reveal(index = 1) { LockIntro() }
      Spacer(Modifier.height(PauselySpacing.Xl))
      Reveal(index = 2) {
        LockForm(
          pin = pin,
          onPinChange = { pin = it.filter(Char::isDigit).take(8) },
          errorText = errorText,
          errorNonce = errorNonce,
          onSubmit = onSubmit,
          onBiometric = onBiometric,
          onDisablePin = onDisablePin,
        )
      }
      Spacer(Modifier.height(PauselySpacing.Xl))
    }
  }
}

/** القفل الكبير في النص: هالة، حلقة بتلف، ودائرة القفل. */
@Composable
private fun LockBadge() {
  val scheme = MaterialTheme.colorScheme
  Box(contentAlignment = Alignment.Center) {
    SignalHalo(modifier = Modifier.size(190.dp), intensity = 0.28f)
    // حلقة ضوء بتلف حوالين القفل: إحساس «خزنة مقفولة»، مش أيقونة عايمة.
    OrbitRing(modifier = Modifier.size(148.dp))
    // حلقتان شعريتان: قفل متراكز، مش أيقونة عايمة.
    Box(
      Modifier.size(104.dp).clip(CircleShape)
        .background(scheme.surfaceContainerLow)
        .border(1.dp, scheme.outlineVariant, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.Lock,
        contentDescription = null,
        tint = scheme.primary,
        modifier = Modifier.size(34.dp),
      )
    }
  }
}

/** عنوان شاشة القفل وشرحها. */
@Composable
private fun LockIntro() {
  val scheme = MaterialTheme.colorScheme
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      text = stringResource(R.string.app_lock_title),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(PauselySpacing.Xxs))
    Text(
      text = stringResource(R.string.app_lock_body),
      style = MaterialTheme.typography.bodyMedium,
      color = scheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

/** حقل الرقم السري وزر الفتح وبديل البصمة/إيقاف الباسورد. */
@Composable
private fun LockForm(
  pin: String,
  onPinChange: (String) -> Unit,
  errorText: String?,
  errorNonce: Int,
  onSubmit: (String) -> Unit,
  onBiometric: (() -> Unit)?,
  onDisablePin: (() -> Unit)?,
) {
  val scheme = MaterialTheme.colorScheme
  Column(Modifier.fillMaxWidth()) {
    // الرسالة فوق الحقل: تحت الحقل بتغطيها لوحة الأرقام.
    AnimatedVisibility(visible = errorText != null) {
      Text(
        text = errorText.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = scheme.error,
        modifier = Modifier.padding(bottom = PauselySpacing.Xs, start = PauselySpacing.Xxs),
      )
    }
    LockPinInput(
      pin = pin,
      onPinChange = onPinChange,
      errorText = errorText,
      errorNonce = errorNonce,
      onSubmit = onSubmit,
    )
    Spacer(Modifier.height(PauselySpacing.Md))
    PrimaryAction(
      label = stringResource(R.string.lock_open),
      onClick = { onSubmit(pin) },
      enabled = pin.length >= SecurityRepository.MIN_PIN_LENGTH,
      modifier = Modifier.fillMaxWidth(),
    )
    if (onBiometric != null) {
      Spacer(Modifier.height(PauselySpacing.Xxs))
      TextButton(onClick = onBiometric, modifier = Modifier.fillMaxWidth()) {
        Icon(
          imageVector = Icons.Rounded.Fingerprint,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(PauselySpacing.Xs))
        Text(stringResource(R.string.lock_use_biometric))
      }
    }
    if (onDisablePin != null) {
      TextButton(onClick = onDisablePin, modifier = Modifier.fillMaxWidth()) {
        Text(
          text = stringResource(R.string.lock_disable_pin),
          style = MaterialTheme.typography.labelMedium,
          color = scheme.onSurfaceVariant,
        )
      }
    }
  }
}

/** حقل الرقم السري: مخفي، وبتتحرك عليه الرجّة مع كل محاولة فاشلة. */
@Composable
private fun LockPinInput(
  pin: String,
  onPinChange: (String) -> Unit,
  errorText: String?,
  errorNonce: Int,
  onSubmit: (String) -> Unit,
) {
  val scheme = MaterialTheme.colorScheme
  OutlinedTextField(
    value = pin,
    onValueChange = onPinChange,
    label = { Text(stringResource(R.string.lock_pin_label)) },
    singleLine = true,
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions =
      KeyboardOptions(
        keyboardType = KeyboardType.NumberPassword,
        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
      ),
    // علامة ✓ على الكيبورد تفتح على طول — مش لازم تدور على الزرار.
    keyboardActions = KeyboardActions(onDone = { onSubmit(pin) }),
    textStyle = MaterialTheme.typography.titleLarge.copy(letterSpacing = 6.sp),
    shape = RoundedCornerShape(PauselyRadius.Button),
    isError = errorText != null,
    modifier =
      Modifier.fillMaxWidth()
        .shakeOnError(errorNonce)
        .clip(RoundedCornerShape(PauselyRadius.Button))
        .background(scheme.surfaceContainerLow),
  )
}

/**
 * بوابة تفعيل/إيقاف المميزات: أي تغيير في تشغيل ميزة حماية بيعدي على الرقم السري
 * الأول، وبعد التحقق بيتنفّذ الطلب المعلّق مرة واحدة. لو مفيش رقم سري مضبوط،
 * فمفيش حاجة نتحقق منها والطلب بيتنفّذ فورًا.
 */
@Stable
class PinGate {
  internal var pending: (() -> Unit)? by mutableStateOf(null)
    private set
  internal var error: String? by mutableStateOf(null)
    private set

  /** يطلب تنفيذ تغيير على ميزة: بعد التحقق لو فيه رقم سري، وفورًا لو مفيش. */
  fun request(pinSet: Boolean?, action: () -> Unit) {
    if (pinSet != true) {
      action()
      return
    }
    error = null
    pending = action
  }

  internal fun confirm() {
    val action = pending
    pending = null
    error = null
    action?.invoke()
  }

  internal fun dismiss() {
    pending = null
    error = null
  }

  internal fun fail(message: String) {
    error = message
  }
}

@Composable
fun rememberPinGate(): PinGate = remember { PinGate() }

/** نافذة التحقق الخاصة بالبوابة: مش بتظهر غير لو فيه طلب معلّق وفيه رقم سري. */
@Composable
fun PinGateHost(
  gate: PinGate,
  pinSet: Boolean?,
  security: SecurityRepository,
  description: String? = null,
) {
  if (gate.pending == null || pinSet != true) return
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val wrongPin = stringResource(R.string.lock_wrong_pin)
  val biometricSuccess = remember(gate) { { gate.confirm() } }
  val biometric = rememberBiometricPrompt(onSuccess = biometricSuccess)
  PinGateDialog(
    isSetup = false,
    onDismiss = { gate.dismiss() },
    onSubmit = { pin ->
      scope.launch {
        if (security.verify(pin)) gate.confirm() else gate.fail(wrongPin)
      }
    },
    onBiometric = if (canUseBiometric(context)) biometric else null,
    errorText = gate.error,
    description = description,
  )
}

/** هل الجهاز يقدر يتحقق ببصمة/وجه؟ */
fun canUseBiometric(context: android.content.Context): Boolean =
  BiometricManager.from(context)
    .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
    BiometricManager.BIOMETRIC_SUCCESS

/** يعرض مطالبة البصمة/الوجه، وينادي onSuccess عند النجاح. */
@Composable
fun rememberBiometricPrompt(onSuccess: () -> Unit): () -> Unit {
  val context = LocalContext.current
  return remember(context, onSuccess) {
    {
      val activity = context as? FragmentActivity
      if (activity != null) {
        val prompt =
          BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
              override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
              }
            },
          )
        val info =
          BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(R.string.lock_biometric_title))
            .setNegativeButtonText(activity.getString(R.string.lock_cancel))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        prompt.authenticate(info)
      }
    }
  }
}
