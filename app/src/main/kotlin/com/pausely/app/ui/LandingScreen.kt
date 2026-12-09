package com.pausely.app.ui

import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pausely.app.R
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.ui.theme.LocalFontScale
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.util.arabicDigits
import kotlinx.coroutines.launch

/** شاشة الاستقبال: غلاف تحريري — ترويسة كبيرة فوق، وتوقيع المستخدم تحت. */
@Composable
fun LandingRoute(onContinue: () -> Unit) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val security = remember { SecurityRepository(context) }
  val scope = rememberCoroutineScope()
  var name by remember { mutableStateOf("") }
  var pin by remember { mutableStateOf("") }
  var pinConfirm by remember { mutableStateOf("") }
  val canContinue =
    name.isNotBlank() &&
      pin.length >= SecurityRepository.MIN_PIN_LENGTH &&
      pin == pinConfirm

  LandingScreen(
    name = name,
    pin = pin,
    pinConfirm = pinConfirm,
    canContinue = canContinue,
    onNameChange = { name = it },
    onPinChange = { pin = it.filter(Char::isDigit).take(8) },
    onPinConfirmChange = { pinConfirm = it.filter(Char::isDigit).take(8) },
    onContinue = {
      val trimmed = name.trim()
      if (canContinue) {
        scope.launch {
          settings.setUserName(trimmed)
          // أول ما يدخل كلمة السر هنا، قفل التطبيق بيتفعّل فورًا.
          security.setPinIfUnset(pin)
          onContinue()
        }
      }
    },
  )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun LandingScreen(
  name: String,
  pin: String,
  pinConfirm: String,
  canContinue: Boolean,
  onNameChange: (String) -> Unit,
  onPinChange: (String) -> Unit,
  onPinConfirmChange: (String) -> Unit,
  onContinue: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AppBackground(modifier = modifier) {
    // الكيبورد بياخد نص الشاشة تقريبًا، والعنوان الكبير (١٥٠dp) كان بياخد الباقي
    // فتطلع خانات الرقم السري بره الشاشة ويفضل زر «يلا نبدأ» معطّل من غير ما
    // المستخدم يعرف ليه. وقت الكتابة بنشيل الغلاف ونضيّق الحاشية، فالاسم والرقم
    // السري والزر كلهم بيبانوا فوق الكيبورد.
    val imeVisible = WindowInsets.isImeVisible
    Column(
      modifier =
        Modifier.fillMaxSize()
          .safeDrawingPadding()
          .imePadding()
          .padding(horizontal = PauselySpacing.Xl),
    ) {
      Column(
        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
      ) {
        LandingTopRow()

        if (imeVisible) {
          Spacer(Modifier.height(PauselySpacing.Sm))
        } else {
          Spacer(Modifier.height(PauselySpacing.Lg))

          LandingHero()

          Spacer(Modifier.height(PauselySpacing.Lg))
        }

        LandingCredentials(
          name = name,
          pin = pin,
          pinConfirm = pinConfirm,
          onNameChange = onNameChange,
          onPinChange = onPinChange,
          onPinConfirmChange = onPinConfirmChange,
        )
      }

      // ---- التوقيع: الزر ثابت تحت، والحاشية تحته ----
      LandingFooter(
        canContinue = canContinue,
        onContinue = onContinue,
        compact = imeVisible,
      )
    }
  }
}

/** سطر علوي: الاسم · الخطوة — بخط رفيع يفصل بينهم. */
@Composable
private fun LandingTopRow() {
  val scheme = MaterialTheme.colorScheme
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth().padding(top = PauselySpacing.Sm),
  ) {
    Text(
      text = stringResource(R.string.landing_title),
      style = MaterialTheme.typography.labelSmall,
      color = scheme.primary,
      letterSpacing = 2.sp,
    )
    Spacer(Modifier.width(PauselySpacing.Sm))
    Hairline(modifier = Modifier.weight(1f), color = scheme.outlineVariant.copy(alpha = 0.7f))
    Spacer(Modifier.width(PauselySpacing.Sm))
    Text(
      text = stringResource(R.string.setup_step, 1, 3).arabicDigits(),
      style = MaterialTheme.typography.labelSmall,
      color = scheme.onSurfaceVariant,
    )
  }
}

/** الغلاف: علامة صغيرة بهالة، عنوان كبير، وسطر إشارة. */
@Composable
private fun LandingHero() {
  val scheme = MaterialTheme.colorScheme
  Reveal(index = 0) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      KineticMark(size = 40.dp)
      Spacer(Modifier.width(PauselySpacing.Sm))
      Row(verticalAlignment = Alignment.CenterVertically) {
        BreathingDot(dotSize = 5.dp)
        Spacer(Modifier.width(PauselySpacing.Xs))
        Text(
          text = stringResource(R.string.landing_tagline),
          color = scheme.primary,
          style = MaterialTheme.typography.titleSmall,
        )
      }
    }
  }

  Spacer(Modifier.height(PauselySpacing.Md))

  Reveal(index = 1) {
    Column {
      Text(
        text = stringResource(R.string.landing_title),
        color = scheme.onBackground,
        fontSize = (38 * LocalFontScale.current).sp,
        lineHeight = (44 * LocalFontScale.current).sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (0.5).sp,
      )
      Spacer(Modifier.height(PauselySpacing.Xs))
      Text(
        text = stringResource(R.string.landing_subtitle),
        color = scheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        lineHeight = 23.sp,
      )
    }
  }
}

/** الاسم وكلمة السر وتأكيدها. */
@Composable
private fun LandingCredentials(
  name: String,
  pin: String,
  pinConfirm: String,
  onNameChange: (String) -> Unit,
  onPinChange: (String) -> Unit,
  onPinConfirmChange: (String) -> Unit,
) {
  Reveal(index = 2) {
    Column {
      SheetField(
        value = name,
        onValueChange = onNameChange,
        label = stringResource(R.string.landing_name_label),
        placeholder = stringResource(R.string.landing_name_hint),
        big = true,
        imeAction = ImeAction.Next,
      )
    }
  }

  Reveal(index = 3) {
    Column {
      Spacer(Modifier.height(PauselySpacing.Md))
      SheetField(
        value = pin,
        onValueChange = onPinChange,
        label = stringResource(R.string.landing_pin_label),
        placeholder = stringResource(R.string.landing_pin_hint),
        numeric = true,
        imeAction = ImeAction.Next,
      )
      Spacer(Modifier.height(PauselySpacing.Xs))
      SheetField(
        value = pinConfirm,
        onValueChange = onPinConfirmChange,
        label = stringResource(R.string.lock_pin_confirm),
        placeholder = "••••",
        numeric = true,
        isError = pinConfirm.isNotEmpty() && pinConfirm != pin,
        imeAction = ImeAction.Done,
      )
    }
  }
}

/** التوقيع: زر المتابعة الثابت وحاشية الخصوصية. */
@Composable
private fun LandingFooter(
  canContinue: Boolean,
  onContinue: () -> Unit,
  compact: Boolean = false,
) {
  val scheme = MaterialTheme.colorScheme
  Reveal(index = 4) {
    Column {
      Spacer(Modifier.height(PauselySpacing.Sm))
      PrimaryAction(
        label = stringResource(R.string.landing_cta),
        onClick = onContinue,
        enabled = canContinue,
        icon = Icons.AutoMirrored.Rounded.ArrowForward,
        modifier = Modifier.fillMaxWidth(),
      )
      // وقت الكتابة السطر ده بياخد مساحة الكيبورد من الحقول، فبيختفي — والنص
      // نفسه ظاهر في شاشة الوعود اللي قبله.
      if (!compact) {
        Spacer(Modifier.height(PauselySpacing.Sm))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = scheme.primary,
            modifier = Modifier.size(13.dp),
          )
          Spacer(Modifier.size(6.dp))
          Text(
            text = stringResource(R.string.landing_privacy),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
          )
        }
      }
      Spacer(Modifier.height(PauselySpacing.Sm))
    }
  }
}

/**
 * حقل «ورقة»: تسمية صغيرة فوق، والسطح نفسه هو الإطار (درجة سطح + خط شعري)،
 * والخط بيتحوّل للون الإشارة لما يركز. مفيش حقل عايم بدون سياق.
 */
@Composable
private fun SheetField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  placeholder: String,
  numeric: Boolean = false,
  isError: Boolean = false,
  big: Boolean = false,
  imeAction: ImeAction = ImeAction.Next,
) {
  val scheme = MaterialTheme.colorScheme
  val focusManager = LocalFocusManager.current
  val shape = RoundedCornerShape(PauselyRadius.Button)
  val borderColor =
    when {
      isError -> scheme.error.copy(alpha = 0.75f)
      value.isNotEmpty() -> scheme.primary.copy(alpha = 0.55f)
      else -> scheme.outlineVariant.copy(alpha = 0.8f)
    }
  Column(Modifier.fillMaxWidth()) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = scheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      placeholder = {
        Text(
          text = placeholder,
          style =
            if (big) MaterialTheme.typography.titleLarge
            else MaterialTheme.typography.bodyMedium,
          color = scheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
      },
      textStyle =
        if (big) MaterialTheme.typography.titleLarge
        else MaterialTheme.typography.bodyLarge,
      singleLine = true,
      shape = shape,
      visualTransformation =
        if (numeric) PasswordVisualTransformation()
        else androidx.compose.ui.text.input.VisualTransformation.None,
      keyboardOptions =
        KeyboardOptions(
          keyboardType = if (numeric) KeyboardType.NumberPassword else KeyboardType.Text,
          imeAction = imeAction,
        ),
      // «التالي» بينقل للحقل اللي بعده بدل ما الكيبورد يتقفل ويضيّع الخطوة.
      keyboardActions =
        KeyboardActions(
          onNext = { focusManager.moveFocus(FocusDirection.Down) },
          onDone = { focusManager.clearFocus() },
        ),
      modifier =
        Modifier.fillMaxWidth()
          .clip(shape)
          .background(scheme.surfaceContainerLow)
          .border(BorderStroke(1.dp, borderColor), shape),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = Color.Transparent,
          unfocusedBorderColor = Color.Transparent,
          disabledBorderColor = Color.Transparent,
          errorBorderColor = Color.Transparent,
          focusedContainerColor = Color.Transparent,
          unfocusedContainerColor = Color.Transparent,
          errorContainerColor = Color.Transparent,
          cursorColor = scheme.primary,
        ),
    )
  }
}
