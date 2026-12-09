package com.pausely.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pausely.app.R
import com.pausely.app.data.AppearanceRepository
import com.pausely.app.data.AppearanceSettings
import com.pausely.app.data.FontScale
import com.pausely.app.data.Language
import com.pausely.app.data.AppLocale
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.ThemeMode
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** أقسام الإعدادات: الرئيسية وكل قسم لوحده. */
private enum class SettingsPage { Hub, Account, Appearance, Language, Font, Permissions }

/**
 * الإعدادات: صفحة رئيسية فيها الأقسام بس، وكل قسم بيفتح صفحته.
 * الصلاحيات بتفضل في ملفها (PermissionsScreen) ومتوصّلة هنا كقسم.
 */
@Composable
fun SettingsRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val appearanceRepository = remember { AppearanceRepository(context) }
  val security = remember { SecurityRepository(context) }
  val scope = rememberCoroutineScope()
  val values = rememberSettingsValues(settings, appearanceRepository, security)
  val pinFlow = remember { SettingsPinFlow() }

  var page by rememberSaveable { mutableStateOf(SettingsPage.Hub) }
  var showNameDialog by remember { mutableStateOf(false) }

  val wrongPin = stringResource(R.string.lock_wrong_pin)

  SettingsFrame(
    page = page,
    onBack = onBack,
    onLeavePage = { page = SettingsPage.Hub },
  ) {
    SettingsPages(
      page = page,
      values = values,
      pinFlow = pinFlow,
      settings = settings,
      appearanceRepository = appearanceRepository,
      scope = scope,
      onOpen = { page = it },
      onEditName = { showNameDialog = true },
      onTogglePassword = { wantPassword ->
        pinFlow.pinError = null
        pinFlow.pinSaved = false
        pinFlow.pinDisabled = false
        if (wantPassword) pinFlow.showNewPin = true else pinFlow.disablePinRequest = true
      },
      onChangePassword = {
        pinFlow.pinError = null
        pinFlow.pinSaved = false
        pinFlow.verifyCurrentPin = true
      },
      onBackToHub = { page = SettingsPage.Hub },
    )
  }

  if (showNameDialog) {
    UsernameDialog(
      current = values.userName,
      onSave = { name ->
        scope.launch { settings.setUserName(name) }
        showNameDialog = false
      },
      onDismiss = { showNameDialog = false },
    )
  }

  SettingsPinDialogs(
    pinSet = values.pinSet,
    flow = pinFlow,
    wrongPin = wrongPin,
    biometric = if (canUseBiometric(context)) rememberBiometricPrompt(onSuccess = {}) else null,
    security = security,
    scope = scope,
  )
}

/** حالة حوارات الرقم السري في الإعدادات (تغيير/إنشاء/إيقاف). */
private class SettingsPinFlow {
  var verifyCurrentPin by mutableStateOf(false)
  var showNewPin by mutableStateOf(false)
  var pinError by mutableStateOf<String?>(null)
  var pinSaved by mutableStateOf(false)
  var pinDisabled by mutableStateOf(false)
  // طلب إيقاف الباسورد: الإيقاف نفسه محمي بالباسورد الحالي.
  var disablePinRequest by mutableStateOf(false)
}

/** قيم الشاشة المجموعة من المستودعات (وضع/مظهر/خط/لغة/اسم/رقم سري). */
private class SettingsValues(
  val mode: ThemeMode,
  val appearance: AppearanceSettings,
  val fontScale: FontScale,
  val language: Language,
  val userName: String,
  val pinSet: Boolean?,
)

@Composable
private fun rememberSettingsValues(
  settings: SettingsRepository,
  appearanceRepository: AppearanceRepository,
  security: SecurityRepository,
): SettingsValues {
  val mode by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.System)
  val fontScale by settings.fontScale.collectAsStateWithLifecycle(initialValue = FontScale.Medium)
  val language by settings.language.collectAsStateWithLifecycle(initialValue = Language.System)
  val userName by settings.userName.collectAsStateWithLifecycle(initialValue = "")
  val appearance by
    appearanceRepository.settings.collectAsStateWithLifecycle(initialValue = AppearanceSettings())
  val pinSet by security.pinIsSet.collectAsStateWithLifecycle(initialValue = null as Boolean?)
  return SettingsValues(mode, appearance, fontScale, language, userName, pinSet)
}

/** الإطار: العنوان حسب القسم، والرجوع بيرجّع للرئيسية الأول. */
@Composable
private fun SettingsFrame(
  page: SettingsPage,
  onBack: () -> Unit,
  onLeavePage: () -> Unit,
  content: @Composable () -> Unit,
) {
  // الرجوع من أي قسم بيرجّع للرئيسية، ومن الرئيسية بيخرج من الإعدادات.
  BackHandler(enabled = page != SettingsPage.Hub) { onLeavePage() }
  val goBack = { if (page == SettingsPage.Hub) onBack() else onLeavePage() }

  val title = stringResource(if (page == SettingsPage.Hub) R.string.settings_title else page.titleRes())
  val subtitle =
    if (page == SettingsPage.Hub) stringResource(R.string.settings_subtitle) else null

  Column(
    modifier =
      Modifier.fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = title,
      subtitle = subtitle,
      backLabel = stringResource(R.string.history_back),
      onBack = goBack,
    )
    Spacer(Modifier.height(10.dp))
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      content()
    }
  }
}

/** محتوى القسم الحالي. */
@Composable
private fun SettingsPages(
  page: SettingsPage,
  values: SettingsValues,
  pinFlow: SettingsPinFlow,
  settings: SettingsRepository,
  appearanceRepository: AppearanceRepository,
  scope: CoroutineScope,
  onOpen: (SettingsPage) -> Unit,
  onEditName: () -> Unit,
  onTogglePassword: (Boolean) -> Unit,
  onChangePassword: () -> Unit,
  onBackToHub: () -> Unit,
) {
  when (page) {
    SettingsPage.Hub ->
      SettingsHubPage(
        mode = values.mode,
        appearance = values.appearance,
        fontScale = values.fontScale,
        language = values.language,
        userName = values.userName,
        pinSet = values.pinSet,
        onOpen = onOpen,
      )

    SettingsPage.Account ->
      SettingsAccountPage(
        userName = values.userName,
        pinSet = values.pinSet,
        pinSaved = pinFlow.pinSaved,
        pinDisabled = pinFlow.pinDisabled,
        onEditName = onEditName,
        onTogglePassword = onTogglePassword,
        onChangePassword = onChangePassword,
      )

    else ->
      SettingsPreferencesPage(
        page = page,
        values = values,
        settings = settings,
        appearanceRepository = appearanceRepository,
        scope = scope,
        onBackToHub = onBackToHub,
      )
  }
}

/** أقسام التفضيلات: المظهر، اللغة، الخط، والصلاحيات. */
@Composable
private fun SettingsPreferencesPage(
  page: SettingsPage,
  values: SettingsValues,
  settings: SettingsRepository,
  appearanceRepository: AppearanceRepository,
  scope: CoroutineScope,
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  when (page) {
    SettingsPage.Appearance ->
      AppearanceSettingsPage(
        mode = values.mode,
        appearance = values.appearance,
        onModePick = { option -> scope.launch { settings.setThemeMode(option) } },
        onPreset = { scope.launch { appearanceRepository.setPreset(it) } },
        onAccent = { scope.launch { appearanceRepository.setAccent(it) } },
        onSurface = { scope.launch { appearanceRepository.setSurface(it) } },
        onCorners = { scope.launch { appearanceRepository.setCorners(it) } },
        onMotion = { scope.launch { appearanceRepository.setMotion(it) } },
        onHairlines = { scope.launch { appearanceRepository.setHairlines(it) } },
        onGlow = { scope.launch { appearanceRepository.setGlow(it) } },
        onReset = { scope.launch { appearanceRepository.reset() } },
      )

    SettingsPage.Language ->
      SettingsLanguagePage(
        language = values.language,
        onPick = { option ->
          // المرآة الفورية الأول، وبعد ما الـDataStore يخلص نعيد إنشاء النشاط:
          // إعادة الإنشاء بتلغي الـscope، فلو الحفظ جوا الـlaunch اتلغى الاختيار.
          AppLocale.save(context, option)
          scope.launch {
            settings.setLanguage(option)
            AppLocale.findActivity(context)?.recreate()
          }
        },
      )

    SettingsPage.Font ->
      SettingsFontPage(
        fontScale = values.fontScale,
        onPick = { option -> scope.launch { settings.setFontScale(option) } },
      )

    SettingsPage.Permissions ->
      PermissionsSection(onBack = onBackToHub, modifier = Modifier.fillMaxWidth())

    else -> Unit
  }
}

/** حوارات الرقم السري: تغيير، إنشاء، وإيقاف — كلها على نفس الحالة. */
@Composable
private fun SettingsPinDialogs(
  pinSet: Boolean?,
  flow: SettingsPinFlow,
  wrongPin: String,
  biometric: (() -> Unit)?,
  security: SecurityRepository,
  scope: CoroutineScope,
) {
  if (flow.verifyCurrentPin && pinSet != null) {
    ChangePinGate(flow = flow, wrongPin = wrongPin, biometric = biometric, security = security, scope = scope)
  }
  if (flow.showNewPin) {
    NewPinGate(flow = flow, security = security, scope = scope)
  }
  if (flow.disablePinRequest && pinSet != null) {
    DisablePinGate(flow = flow, wrongPin = wrongPin, security = security, scope = scope)
  }
}

/** تأكيد الرقم الحالي قبل تغييره. */
@Composable
private fun ChangePinGate(
  flow: SettingsPinFlow,
  wrongPin: String,
  biometric: (() -> Unit)?,
  security: SecurityRepository,
  scope: CoroutineScope,
) {
  PinGateDialog(
    isSetup = false,
    onDismiss = { flow.verifyCurrentPin = false },
    onSubmit = { pin ->
      scope.launch {
        if (security.verify(pin)) {
          flow.pinError = null
          flow.verifyCurrentPin = false
          flow.showNewPin = true
        } else {
          flow.pinError = wrongPin
        }
      }
    },
    onBiometric = biometric,
    errorText = flow.pinError,
    description = stringResource(R.string.settings_password_current),
  )
}

/** إنشاء رقم سري جديد. */
@Composable
private fun NewPinGate(
  flow: SettingsPinFlow,
  security: SecurityRepository,
  scope: CoroutineScope,
) {
  PinGateDialog(
    isSetup = true,
    onDismiss = { flow.showNewPin = false },
    onSubmit = { pin ->
      scope.launch {
        security.changePin(pin)
        flow.showNewPin = false
        flow.pinSaved = true
      }
    },
    onBiometric = null,
    errorText = null,
    description = stringResource(R.string.settings_password_new),
  )
}

/** إيقاف الباسورد: محمي بالرقم الحالي. */
@Composable
private fun DisablePinGate(
  flow: SettingsPinFlow,
  wrongPin: String,
  security: SecurityRepository,
  scope: CoroutineScope,
) {
  PinGateDialog(
    isSetup = false,
    onDismiss = {
      flow.disablePinRequest = false
      flow.pinError = null
    },
    onSubmit = { pin ->
      scope.launch {
        if (security.verify(pin)) {
          security.clearPin()
          flow.disablePinRequest = false
          flow.pinError = null
          flow.pinSaved = false
          flow.pinDisabled = true
        } else {
          flow.pinError = wrongPin
        }
      }
    },
    onBiometric = null,
    errorText = flow.pinError,
    description = stringResource(R.string.settings_password_disable_body),
    confirmLabelRes = R.string.lock_disable_pin,
  )
}

/** الصفحة الرئيسية: صف لكل قسم، بقيمته الحالية، ويدخل على صفحته. */
@Composable
private fun SettingsHubPage(
  mode: ThemeMode,
  appearance: AppearanceSettings,
  fontScale: FontScale,
  language: Language,
  userName: String,
  pinSet: Boolean?,
  onOpen: (SettingsPage) -> Unit,
) {
  val name = userName.ifBlank { stringResource(R.string.settings_username_empty) }
  val password = stringResource(
    if (pinSet == true) R.string.settings_password_on else R.string.settings_password_off
  )

  SettingsCard {
    SettingsNavRow(
      icon = Icons.Rounded.Person,
      label = stringResource(R.string.settings_account_title),
      value = "$name · $password",
      onClick = { onOpen(SettingsPage.Account) },
    )
    Spacer(Modifier.height(PauselySpacing.Xs))
    SettingsNavRow(
      icon = Icons.Rounded.Palette,
      label = stringResource(R.string.settings_appearance_title),
      value =
        stringResource(appearance.preset.labelRes()) + " · " + stringResource(mode.labelRes()),
      onClick = { onOpen(SettingsPage.Appearance) },
    )
    Spacer(Modifier.height(PauselySpacing.Xs))
    SettingsNavRow(
      icon = Icons.Rounded.Translate,
      label = stringResource(R.string.settings_language_title),
      value = stringResource(language.labelRes),
      onClick = { onOpen(SettingsPage.Language) },
    )
    Spacer(Modifier.height(PauselySpacing.Xs))
    SettingsNavRow(
      icon = Icons.Rounded.FormatSize,
      label = stringResource(R.string.settings_font_title),
      value = stringResource(fontScale.label()),
      onClick = { onOpen(SettingsPage.Font) },
    )
    Spacer(Modifier.height(PauselySpacing.Xs))
    SettingsNavRow(
      icon = Icons.Rounded.Security,
      label = stringResource(R.string.permissions_manage_title),
      value = null,
      onClick = { onOpen(SettingsPage.Permissions) },
    )
  }
}

/** قسم الحساب: الاسم، ومفتاح كلمة المرور مع تغييرها. */
@Composable
private fun SettingsAccountPage(
  userName: String,
  pinSet: Boolean?,
  pinSaved: Boolean,
  pinDisabled: Boolean,
  onEditName: () -> Unit,
  onTogglePassword: (Boolean) -> Unit,
  onChangePassword: () -> Unit,
) {
  SettingsCard {
    SettingsActionRow(
      icon = Icons.Rounded.Person,
      label = stringResource(R.string.settings_username_label),
      value = userName.ifBlank { stringResource(R.string.settings_username_empty) },
      action = stringResource(R.string.settings_username_change),
      onClick = onEditName,
    )
    Spacer(Modifier.height(PauselySpacing.Xs))
    // مفتاح تشغيل/إيقاف الباسورد. التشغيل بيفتح «رقم جديد»، والإيقاف بيمر
    // على الباسورد الحالي — عشان محدش يقفله من غير ما يعرفه.
    SettingsToggleRow(
      icon = Icons.Rounded.Lock,
      label = stringResource(R.string.settings_password_label),
      value =
        if (pinSet == true) stringResource(R.string.settings_password_on)
        else stringResource(R.string.settings_password_off),
      checked = pinSet == true,
      onCheckedChange = onTogglePassword,
    )
    if (pinSet == true) {
      TextButton(onClick = onChangePassword, modifier = Modifier.align(Alignment.End)) {
        Text(stringResource(R.string.settings_password_change))
      }
    }
    if (pinDisabled) {
      Spacer(Modifier.height(PauselySpacing.Xs))
      Text(
        text = stringResource(R.string.settings_password_disabled),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }
    if (pinSaved) {
      Spacer(Modifier.height(PauselySpacing.Xs))
      Text(
        text = stringResource(R.string.settings_password_saved),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }
    Spacer(Modifier.height(PauselySpacing.Sm))
    Text(
      text = stringResource(R.string.settings_password_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun SettingsLanguagePage(language: Language, onPick: (Language) -> Unit) {
  SettingsCard {
    Text(
      text = stringResource(R.string.settings_language_body),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(PauselySpacing.Sm))
    Column(verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
      Language.entries.forEach { option ->
        ChoiceRow(
          selected = option == language,
          label = stringResource(option.labelRes),
          onClick = { onPick(option) },
        )
      }
    }
  }
}

@Composable
private fun SettingsFontPage(fontScale: FontScale, onPick: (FontScale) -> Unit) {
  SettingsCard {
    Text(
      text = stringResource(R.string.settings_font_body),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(PauselySpacing.Sm))
    Column(verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
      FontScale.entries.forEach { option ->
        ChoiceRow(
          selected = option == fontScale,
          label = stringResource(option.label()),
          onClick = { onPick(option) },
          leading = {
            // «أ» بحجم الخيار نفسه: المستخدم بيشوف الفرق قبل ما يختار.
            Text(
              text = "أ",
              fontSize = (11 + option.ordinal * 3).sp,
              fontWeight = FontWeight.SemiBold,
              color =
                if (option == fontScale) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
        )
      }
    }
    Spacer(Modifier.height(PauselySpacing.Sm))
    Text(
      text = stringResource(R.string.settings_font_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

private fun SettingsPage.titleRes(): Int =
  when (this) {
    SettingsPage.Hub -> R.string.settings_title
    SettingsPage.Account -> R.string.settings_account_title
    SettingsPage.Appearance -> R.string.settings_appearance_title
    SettingsPage.Language -> R.string.settings_language_title
    SettingsPage.Font -> R.string.settings_font_title
    SettingsPage.Permissions -> R.string.permissions_manage_title
  }

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    AuraSurface {
      Column(modifier = Modifier.padding(PauselySpacing.Sm + 2.dp), content = content)
    }
  }
}

/** صف تنقّل: أيقونة + عنوان/قيمة + سهم يدخل على صفحة القسم. */
@Composable
private fun SettingsNavRow(
  icon: ImageVector,
  label: String,
  value: String?,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(PauselyRadius.Chip),
    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = PauselySpacing.Sm, vertical = PauselySpacing.Sm),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(PauselySpacing.Xs))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
        )
        if (value != null) {
          Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }
      }
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}

/** صف إجراء: أيقونة + «العنوان / القيمة» + زر نصّي للإجراء. */
@Composable
private fun SettingsActionRow(
  icon: ImageVector,
  label: String,
  value: String,
  action: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(PauselyRadius.Chip),
    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = PauselySpacing.Sm, vertical = PauselySpacing.Sm),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(PauselySpacing.Xs))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = value,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
      Text(
        text = action,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

/** صف مفتاح: أيقونة + عنوان وحالته + Switch، بنفس هيئة صفوف الإعدادات. */
@Composable
private fun SettingsToggleRow(
  icon: ImageVector,
  label: String,
  value: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(PauselyRadius.Chip),
    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = PauselySpacing.Sm, vertical = PauselySpacing.Xs),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(PauselySpacing.Xs))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = value,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
      PauselySwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
  }
}

@Composable
private fun UsernameDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
  var text by remember { mutableStateOf(current) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.settings_username_label)) },
    text = {
      OutlinedTextField(
        value = text,
        onValueChange = { if (it.length <= 24) text = it },
        singleLine = true,
        label = { Text(stringResource(R.string.settings_username_hint)) },
        shape = RoundedCornerShape(PauselyRadius.Chip),
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onSave(text.trim()) },
        enabled = text.trim().isNotEmpty(),
      ) { Text(stringResource(R.string.settings_username_save)) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.lock_cancel)) }
    },
  )
}

@Composable
private fun ChoiceRow(
  selected: Boolean,
  label: String,
  onClick: () -> Unit,
  leading: @Composable (() -> Unit)? = null,
) {
  val scheme = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(PauselyRadius.Chip),
    color =
      if (selected) scheme.primaryContainer.copy(alpha = 0.6f)
      else scheme.surfaceContainerLowest.copy(alpha = 0f),
    border = BorderStroke(1.dp, if (selected) scheme.primary.copy(alpha = 0.45f) else scheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = PauselySpacing.Sm, vertical = PauselySpacing.Sm),
    ) {
      leading?.invoke()
      if (leading != null) Spacer(Modifier.width(PauselySpacing.Xs))
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
      )
      if (selected) {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = null,
          tint = scheme.primary,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

private fun FontScale.label(): Int =
  when (this) {
    FontScale.Small -> R.string.font_small
    FontScale.Medium -> R.string.font_medium
    FontScale.Large -> R.string.font_large
    FontScale.Huge -> R.string.font_huge
  }
