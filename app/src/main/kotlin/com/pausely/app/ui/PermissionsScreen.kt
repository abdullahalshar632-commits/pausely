package com.pausely.app.ui

import com.pausely.app.ui.theme.PauselySpacing
import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyRadius
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pausely.app.R
import com.pausely.app.data.SecurityRepository
import com.pausely.app.security.DeviceAdminGuard
import com.pausely.app.util.Permissions
import com.pausely.app.util.activityOf
import kotlinx.coroutines.launch

/** صلاحية واحدة كما تظهر في شاشة التحكم. */
private data class PermissionEntry(
  @StringRes val titleRes: Int,
  @StringRes val descriptionRes: Int,
  val icon: ImageVector,
  val tint: Color,
  val granted: Boolean,
  val required: Boolean,
  val openSettings: () -> Unit,
)

/**
 * تحكم دائم في صلاحيات التطبيق.
 *
 * أندرويد لا يسمح لأي تطبيق بمنح أو سحب صلاحياته الخاصة بنفسه، لذلك كل تبديل
 * محمي بالرقم السري ثم يفتح شاشة النظام الصحيحة. الحالة تُقرأ من النظام عند
 * كل عودة، فلا تظهر قيمة قديمة بعد تغييرها من الإعدادات.
 */
@Composable
fun PermissionsRoute(onBack: () -> Unit) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.permissions_manage_title),
      subtitle = stringResource(R.string.permissions_manage_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    Spacer(Modifier.height(10.dp))
    PermissionsBody(
      onBack = onBack,
      modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
    )
  }
}

/** نفس قسم الصلاحيات بالكامل، من غير رأس — بيتعرض جوه الإعدادات. */
@Composable
fun PermissionsSection(onBack: () -> Unit, modifier: Modifier = Modifier) {
  PermissionsBody(onBack = onBack, modifier = modifier)
}

@Composable
private fun PermissionsBody(onBack: () -> Unit, modifier: Modifier) {
  val context = LocalContext.current
  val security = remember { SecurityRepository(context) }
  val pinSet by
    security.pinIsSet.collectAsStateWithLifecycle(initialValue = null as Boolean?)

  val state = rememberLivePermissionState()
  var pendingEntry by remember { mutableStateOf<PermissionEntry?>(null) }
  var pinError by remember { mutableStateOf<String?>(null) }

  BackHandler(onBack = onBack)

  fun applyPending() {
    val entry = pendingEntry ?: return
    pendingEntry = null
    pinError = null
    entry.openSettings()
  }

  val biometric = rememberBiometricPrompt(onSuccess = { applyPending() })

  val coreEntries = corePermissionEntries(state = state, context = context)
  val advancedEntries = advancedPermissionEntries(state = state, context = context)
  // كل الصلاحيات اللي بيراقبها كشف التلاعب في قائمة واحدة: الخمسة الأساسية
  // والأربعة المتقدمة. كل واحدة ليها مفتاح مستقل وراء الرقم السري.
  val tamperEntries = coreEntries + advancedEntries

  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    PermissionsSummaryCard(state = state)
    PermissionsPinNote()
    TamperHeader(count = tamperEntries.size)
    tamperEntries.forEach { entry ->
      PermissionControlCard(
        entry = entry,
        onToggle = {
          pinError = null
          pendingEntry = entry
        },
      )
    }

    // الصلاحيات مش كل القصة: تشغيل الخدمة تلقائيًا على أجهزة الشركات.
    OemGuideCard()
  }

  if (pendingEntry != null) {
    PermissionGate(
      pinSet = pinSet,
      pinError = pinError,
      biometric = if (pinSet == true && canUseBiometric(context)) biometric else null,
      security = security,
      onDismiss = { pendingEntry = null },
      onError = { pinError = it },
      applyPending = { applyPending() },
    )
  }
}

/** كارت "كام صلاحية من ٥" وشريط التقدم. */
@Composable
private fun PermissionsSummaryCard(state: PermissionState) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = stringResource(R.string.permissions_manage_count, state.grantedCount, 5),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = if (state.allGranted) "✓" else "!",
          style = MaterialTheme.typography.titleLarge,
          color =
            if (state.allGranted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.error,
        )
      }
      LinearProgressIndicator(
        progress = { state.grantedCount / 5f },
        modifier = Modifier.fillMaxWidth(),
      )
      Text(
        text = stringResource(R.string.permissions_manage_android_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
      )
    }
  }
}

/** تنبيه إن التغيير محمي برقم سري. */
@Composable
private fun PermissionsPinNote() {
  Surface(
    shape = RoundedCornerShape(PauselyRadius.Button),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = stringResource(R.string.permissions_manage_pin_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = PauselySpacing.Sm, vertical = 10.dp),
    )
  }
}

/** عنوان قسم صلاحيات كشف التلاعب وعدّها. */
@Composable
private fun TamperHeader(count: Int) {
  Column(
    modifier = Modifier.padding(top = PauselySpacing.Xs),
    verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = stringResource(R.string.permissions_tamper_permissions_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = stringResource(R.string.permissions_tamper_permissions_count, count),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Text(
      text = stringResource(R.string.permissions_tamper_permissions_note),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** حوار الرقم السري قبل أي تغيير في الصلاحيات (مع البصمة لو متاحة). */
@Composable
private fun PermissionGate(
  pinSet: Boolean?,
  pinError: String?,
  biometric: (() -> Unit)?,
  security: SecurityRepository,
  onDismiss: () -> Unit,
  onError: (String) -> Unit,
  applyPending: () -> Unit,
) {
  if (pinSet == null) return
  val scope = rememberCoroutineScope()
  // نصوص الحوار بتتحسب وقت التركيب عشان تتغير مع لغة الواجهة من غير ما نقرا Context جوه lambda.
  val pinExistsMessage = stringResource(R.string.lock_pin_exists)
  val wrongPinMessage = stringResource(R.string.lock_wrong_pin)
  PinGateDialog(
    isSetup = pinSet == false,
    onDismiss = onDismiss,
    onSubmit = { pin ->
      scope.launch {
        if (pinSet == false) {
          // لو جهاز تاني/مسار تاني ضبط رقم في نفس اللحظة، ما نكتبش فوقه.
          if (security.setPinIfUnset(pin) || security.verify(pin)) applyPending()
          else onError(pinExistsMessage)
        } else if (security.verify(pin)) {
          applyPending()
        } else {
          onError(wrongPinMessage)
        }
      }
    },
    onBiometric = biometric,
    errorText = pinError,
    description = stringResource(R.string.lock_desc_permissions),
  )
}

/** الخمسة الأساسية: الاستخدام، العرض، الإشعارات، الخدمة، البطارية. */
@Composable
private fun corePermissionEntries(state: PermissionState, context: Context): List<PermissionEntry> =
  listOf(
    PermissionEntry(
      titleRes = R.string.permission_usage_title,
      descriptionRes = R.string.permission_usage_desc,
      icon = Icons.Rounded.QueryStats,
      tint = MaterialTheme.colorScheme.primary,
      granted = state.usageAccess,
      required = true,
      openSettings = { Permissions.openUsageAccessSettings(context) },
    ),
    PermissionEntry(
      titleRes = R.string.permission_overlay_title,
      descriptionRes = R.string.permission_overlay_desc,
      icon = Icons.Rounded.Layers,
      tint = MaterialTheme.colorScheme.secondary,
      granted = state.overlay,
      required = true,
      openSettings = { Permissions.openOverlaySettings(context) },
    ),
    PermissionEntry(
      titleRes = R.string.permission_notifications_title,
      descriptionRes = R.string.permission_notifications_desc,
      icon = Icons.Rounded.Notifications,
      tint = MaterialTheme.colorScheme.tertiary,
      granted = state.notifications,
      required = false,
      openSettings = {
        if (!state.notifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          Permissions.requestRuntimePermission(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
          Permissions.openNotificationSettings(context)
        }
      },
    ),
    PermissionEntry(
      titleRes = R.string.permission_accessibility_title,
      descriptionRes = R.string.permission_accessibility_desc,
      icon = Icons.Rounded.AccessibilityNew,
      tint = MaterialTheme.colorScheme.secondary,
      granted = state.browserService,
      required = false,
      openSettings = { Permissions.openAccessibilitySettings(context) },
    ),
    PermissionEntry(
      titleRes = R.string.permission_battery_title,
      descriptionRes = R.string.permission_battery_desc,
      icon = Icons.Rounded.BatteryChargingFull,
      tint = MaterialTheme.colorScheme.tertiary,
      granted = state.batteryExempt,
      required = false,
      openSettings = {
        if (state.batteryExempt) Permissions.openBatteryOptimizationList(context)
        else Permissions.openBatteryExemptionSettings(context)
      },
    ),
  )

// صلاحيات اختيارية لكنها بتفعّل الحماية المتقدمة (حذف، DNS، ملخص إشعارات، ديتوكس).
// نفس قاعدة القفل بالرقم السري، ومش داخلة في عدّاد الصلاحيات الأساسية.

/** صلاحيات اختيارية بتفعّل الحماية المتقدمة (حذف، DNS، ملخص إشعارات، ديتوكس). */
@Composable
private fun advancedPermissionEntries(
  state: PermissionState,
  context: Context,
): List<PermissionEntry> =
  listOf(
    PermissionEntry(
      titleRes = R.string.permission_admin_title,
      descriptionRes = R.string.permission_admin_desc,
      icon = Icons.Rounded.Security,
      tint = MaterialTheme.colorScheme.primary,
      granted = state.deviceAdmin,
      required = false,
      openSettings = {
        val target =
          if (state.deviceAdmin) DeviceAdminGuard.removalIntent()
          else DeviceAdminGuard.requestIntent(context)
        runCatching {
          val activity = activityOf(context)
          if (activity != null) activity.startActivity(target)
          else context.startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
      },
    ),
    PermissionEntry(
      titleRes = R.string.permission_notification_access_title,
      descriptionRes = R.string.permission_notification_access_desc,
      icon = Icons.Rounded.NotificationsActive,
      tint = MaterialTheme.colorScheme.tertiary,
      granted = state.notificationListener,
      required = false,
      openSettings = { Permissions.openNotificationListenerSettings(context) },
    ),
    PermissionEntry(
      titleRes = R.string.permission_dnd_title,
      descriptionRes = R.string.permission_dnd_desc,
      icon = Icons.Rounded.DoNotDisturbOn,
      tint = MaterialTheme.colorScheme.secondary,
      granted = state.dndAccess,
      required = false,
      openSettings = { Permissions.openDndAccessSettings(context) },
    ),
    PermissionEntry(
      titleRes = R.string.permission_vpn_title,
      descriptionRes = R.string.permission_vpn_desc,
      icon = Icons.Rounded.VpnKey,
      tint = MaterialTheme.colorScheme.secondary,
      granted = state.vpnConsent,
      required = false,
      openSettings = { Permissions.openVpnAccess(context) },
    ),
  )

// كل الصلاحيات اللي بيراقبها كشف التلاعب في قائمة واحدة: الخمسة الأساسية
// والأربعة المتقدمة. كل واحدة ليها مفتاح مستقل وراء الرقم السري.

@Composable
private fun PermissionControlCard(entry: PermissionEntry, onToggle: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  val titleText = stringResource(entry.titleRes)
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      PermissionCardHead(entry = entry, titleText = titleText, onToggle = onToggle)
      Text(
        text = stringResource(entry.descriptionRes),
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
      )
      PermissionCardFoot(entry = entry)
    }
  }
}

/** أيقونة الصلاحية وحالتها والمفتاح. */
@Composable
private fun PermissionCardHead(entry: PermissionEntry, titleText: String, onToggle: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(
      imageVector = entry.icon,
      contentDescription = null,
      tint = entry.tint,
      modifier = Modifier.size(24.dp),
    )
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = titleText,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(
          if (entry.granted) R.string.permission_granted else R.string.permission_not_granted
        ),
        style = MaterialTheme.typography.labelSmall,
        color = if (entry.granted) scheme.primary else scheme.error,
      )
    }
    PauselySwitch(
      checked = entry.granted,
      onCheckedChange = { onToggle() },
      modifier =
        Modifier.semantics {
          contentDescription = titleText
        },
    )
  }
}

/** علامة «إلزامي/اختياري» وعلامة «ممنوح». */
@Composable
private fun PermissionCardFoot(entry: PermissionEntry) {
  val scheme = MaterialTheme.colorScheme
  Row(verticalAlignment = Alignment.CenterVertically) {
    Surface(
      shape = CircleShape,
      color = if (entry.required) scheme.secondaryContainer else scheme.surfaceContainerHigh,
    ) {
      Text(
        text = stringResource(
          if (entry.required) R.string.permission_required else R.string.permission_optional
        ),
        style = MaterialTheme.typography.labelSmall,
        color = if (entry.required) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = PauselySpacing.Xs, vertical = 3.dp),
      )
    }
    Spacer(Modifier.weight(1f))
    if (entry.granted) {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = null,
        tint = scheme.primary,
        modifier = Modifier.size(16.dp),
      )
      Spacer(Modifier.width(5.dp))
      Text(
        text = stringResource(R.string.permission_granted),
        style = MaterialTheme.typography.labelMedium,
        color = scheme.primary,
      )
    }
  }
}
