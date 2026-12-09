package com.pausely.app.ui

import com.pausely.app.ui.theme.PauselySpacing
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.MinTouchTarget
import com.pausely.app.ui.theme.PauselyRadius
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pausely.app.R
import com.pausely.app.data.InstalledApp
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import android.content.Context
import com.pausely.app.util.Permissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * قائمة التطبيقات المحظورة بالكامل.
 *
 * التعديل نفسه محمي بالرقم السري، والحظر يُنفَّذ من MonitorService حتى لو
 * المستخدم فتح التطبيق من اللانشر أو من الإشعارات.
 */
@Composable
fun AppBlocklistRoute(
  onBack: () -> Unit,
  onOpenPermissions: () -> Unit = {},
) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val appsRepository = remember { InstalledAppsRepository(context) }
  val security = remember { SecurityRepository(context) }
  val scope = rememberCoroutineScope()

  val pinSet by security.pinIsSet.collectAsStateWithLifecycle(initialValue = null as Boolean?)
  val saved by
    produceState<Set<String>?>(initialValue = null) { value = settings.fullyBlockedApps.first() }
  val installed by
    produceState<List<InstalledApp>?>(initialValue = null) {
      value = withContext(Dispatchers.IO) { appsRepository.loadBlockableApps() }
    }

  AppBlocklistScreen(
    context = context,
    settings = settings,
    security = security,
    scope = scope,
    pinSet = pinSet,
    saved = saved,
    installed = installed,
    onBack = onBack,
    onOpenPermissions = onOpenPermissions,
  )
}

/** شاشة الحظر الكامل: اختيار التطبيقات، والحفظ محمي بالرقم السري أو البصمة. */
@Composable
private fun AppBlocklistScreen(
  context: Context,
  settings: SettingsRepository,
  security: SecurityRepository,
  scope: CoroutineScope,
  pinSet: Boolean?,
  saved: Set<String>?,
  installed: List<InstalledApp>?,
  onBack: () -> Unit,
  onOpenPermissions: () -> Unit,
) {
  var selected by remember { mutableStateOf<Set<String>?>(null) }
  var query by remember { mutableStateOf("") }
  var showPinGate by remember { mutableStateOf(false) }
  var pinError by remember { mutableStateOf<String?>(null) }
  var permissionsReady by remember { mutableStateOf(hasBlockPermissions(context)) }

  LifecycleResumeEffect(Unit) {
    permissionsReady = hasBlockPermissions(context)
    onPauseOrDispose { }
  }

  LaunchedEffect(saved) {
    if (selected == null && saved != null) selected = saved
  }

  BackHandler(onBack = onBack)

  fun save() {
    val next = selected ?: return
    scope.launch {
      settings.setFullyBlockedApps(next)
      showPinGate = false
      pinError = null
      onBack()
    }
  }

  val biometric = rememberBiometricPrompt(onSuccess = { save() })
  // نصوص الحوار بتتحسب وقت التركيب عشان تتغير مع لغة الواجهة من غير ما نقرا Context جوه lambda.
  val pinExistsMessage = stringResource(R.string.lock_pin_exists)
  val wrongPinMessage = stringResource(R.string.lock_wrong_pin)

  BlocklistContent(
    permissionsReady = permissionsReady,
    selectedCount = selected?.size ?: 0,
    installed = installed,
    selection = selected,
    query = query,
    onQueryChange = { query = it },
    showSave = selected != saved,
    canSave = permissionsReady && selected != null && installed != null,
    onSave = {
      pinError = null
      showPinGate = true
    },
    onToggle = { packageName, value ->
      val current = selected ?: emptySet()
      selected = if (value) current + packageName else current - packageName
    },
    onOpenPermissions = onOpenPermissions,
    onBack = onBack,
  )

  BlockPinGate(
    visible = showPinGate,
    pinSet = pinSet,
    pinError = pinError,
    biometric = if (pinSet == true && canUseBiometric(context)) biometric else null,
    onDismiss = { showPinGate = false },
    onSubmit = { pin ->
      scope.launch {
        verifyPinForSave(
          pin = pin,
          pinSet = pinSet,
          security = security,
          onSuccess = { save() },
          onError = { pinError = it },
          pinExistsMessage = pinExistsMessage,
          wrongPinMessage = wrongPinMessage,
        )
      }
    },
  )
}

/** تأكيد الرقم السري قبل الحفظ: إنشاء ذرّي لو مفيش رقم، وإلا تحقّق. */
private suspend fun verifyPinForSave(
  pin: String,
  pinSet: Boolean?,
  security: SecurityRepository,
  onSuccess: () -> Unit,
  onError: (String) -> Unit,
  pinExistsMessage: String,
  wrongPinMessage: String,
) {
  when {
    // إنشاء ذرّي: لا يكتب فوق رقم موجود لو الحالة كانت قديمة.
    pinSet == false ->
      if (security.setPinIfUnset(pin) || security.verify(pin)) onSuccess()
      else onError(pinExistsMessage)
    security.verify(pin) -> onSuccess()
    else -> onError(wrongPinMessage)
  }
}

/** هيكل الشاشة: العنوان، تنبيه الصلاحيات، حالة الحظر، البحث، والقائمة. */
@Composable
private fun BlocklistContent(
  permissionsReady: Boolean,
  selectedCount: Int,
  installed: List<InstalledApp>?,
  selection: Set<String>?,
  query: String,
  onQueryChange: (String) -> Unit,
  showSave: Boolean,
  canSave: Boolean,
  onSave: () -> Unit,
  onToggle: (String, Boolean) -> Unit,
  onOpenPermissions: () -> Unit,
  onBack: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.app_block_title),
      subtitle = stringResource(R.string.app_block_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    Spacer(Modifier.height(10.dp))

    if (!permissionsReady) {
      BlockPermissionsCard(onOpenPermissions = onOpenPermissions)
      Spacer(Modifier.height(10.dp))
    }

    BlockStatusPanel(selectedCount = selectedCount)
    Spacer(Modifier.height(10.dp))

    BlockSearchRow(
      query = query,
      onQueryChange = onQueryChange,
      showSave = showSave,
      canSave = canSave,
      onSave = onSave,
    )
    Spacer(Modifier.height(10.dp))

    BlockableAppsList(
      apps = installed,
      selection = selection,
      query = query,
      onToggle = onToggle,
    )
  }
}

/** تنبيه الصلاحيات: من غيرها الحظر مش هيشتغل أصلًا. */
@Composable
private fun BlockPermissionsCard(onOpenPermissions: () -> Unit) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      Text(
        text = stringResource(R.string.app_block_permissions_needed),
        style = MaterialTheme.typography.bodySmall,
      )
      Button(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.app_block_open_permissions))
      }
    }
  }
}

/** شريط حالة الحظر: لوحة زجاجية زي بقية أبطال الشاشات. */
@Composable
private fun BlockStatusPanel(selectedCount: Int) {
  HeroPanel(
    modifier = Modifier.fillMaxWidth(),
    contentPadding = 0.dp,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Lock,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.app_block_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = stringResource(R.string.app_block_selected, selectedCount),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

/**
 * البحث وزر «حفظ»: الزر بيظهر جنب البحث لما فيه تعديل بس، مكانه فوق القائمة مش
 * تحتها، فالقائمة بتاخد الارتفاع كله لحد آخر صف من غير شريط يقتطعها.
 */
@Composable
private fun BlockSearchRow(
  query: String,
  onQueryChange: (String) -> Unit,
  showSave: Boolean,
  canSave: Boolean,
  onSave: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    modifier = Modifier.fillMaxWidth(),
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChange,
      leadingIcon = {
        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
      },
      placeholder = { Text(stringResource(R.string.picker_search)) },
      singleLine = true,
      shape = RoundedCornerShape(PauselyRadius.Button),
      modifier = Modifier.weight(1f),
    )
    if (showSave) {
      Button(
        onClick = onSave,
        enabled = canSave,
        shape = RoundedCornerShape(PauselyRadius.Button),
        modifier = Modifier.heightIn(min = MinTouchTarget),
      ) {
        Text(
          text = stringResource(R.string.picker_save),
          style = MaterialTheme.typography.titleSmall,
        )
      }
    }
  }
}

/** قائمة التطبيقات القابلة للحظر، مفلترة بالبحث. */
@Composable
private fun ColumnScope.BlockableAppsList(
  apps: List<InstalledApp>?,
  selection: Set<String>?,
  query: String,
  onToggle: (String, Boolean) -> Unit,
) {
  if (apps == null || selection == null) {
    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator()
    }
    return
  }

  val filtered =
    apps.filter { app -> query.isBlank() || app.label.contains(query.trim(), ignoreCase = true) }
  LazyColumn(
    modifier = Modifier.weight(1f),
    verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    contentPadding = PaddingValues(bottom = PauselySpacing.Sm),
  ) {
    items(filtered, key = { it.packageName }) { app ->
      BlockableAppRow(
        app = app,
        checked = app.packageName in selection,
        onCheckedChange = { value -> onToggle(app.packageName, value) },
      )
    }
  }
}

/** حوار تأكيد الحفظ بالرقم السري (أو البصمة لو متاحة). */
@Composable
private fun BlockPinGate(
  visible: Boolean,
  pinSet: Boolean?,
  pinError: String?,
  biometric: (() -> Unit)?,
  onDismiss: () -> Unit,
  onSubmit: (String) -> Unit,
) {
  if (!visible || pinSet == null) return
  PinGateDialog(
    isSetup = pinSet == false,
    onDismiss = onDismiss,
    onSubmit = onSubmit,
    onBiometric = biometric,
    errorText = pinError,
    description = stringResource(R.string.lock_desc_blocklist),
  )
}

private fun hasBlockPermissions(context: android.content.Context): Boolean =
  Permissions.hasUsageAccess(context) && Permissions.hasOverlay(context)

@Composable
private fun BlockableAppRow(
  app: InstalledApp,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val context = LocalContext.current
  val icon = remember(app.packageName) { AppIcons.icon(context, app.packageName) }
  Surface(
    shape = RoundedCornerShape(PauselyRadius.Card),
    color = if (checked) {
      MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.38f)
    } else {
      MaterialTheme.colorScheme.surfaceContainerLow
    },
    border = BorderStroke(
      1.dp,
      if (checked) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
      else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier.fillMaxWidth()
          .clickable { onCheckedChange(!checked) }
          .padding(horizontal = PauselySpacing.Sm, vertical = 10.dp),
    ) {
      AppThumbnail(icon = icon, fallback = app.label, size = 40)
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = app.label, style = MaterialTheme.typography.bodyLarge)
        Text(
          text = stringResource(
            if (app.isTargeted) R.string.app_block_targeted else R.string.app_block_row_hint
          ),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      PauselySwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier =
          Modifier.semantics {
            contentDescription = app.label
          },
      )
    }
  }
}
