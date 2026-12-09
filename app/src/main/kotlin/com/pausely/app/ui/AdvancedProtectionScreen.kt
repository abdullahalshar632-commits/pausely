package com.pausely.app.ui

import androidx.compose.material.icons.rounded.Security
import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import android.content.Intent
import android.content.Context
import android.net.VpnService
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyRadius
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.AdvancedProtectionRules
import com.pausely.app.data.ProtectionHealth
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.TamperEvent
import com.pausely.app.data.TamperKind
import com.pausely.app.security.DeviceAdminGuard
import com.pausely.app.security.TamperMonitor
import com.pausely.app.service.DnsFilterService
import com.pausely.app.service.NetBlockService
import com.pausely.app.util.activityOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AdvancedProtectionRoute(onBack: () -> Unit, onOpenPermissions: () -> Unit = {}) {
  val context = LocalContext.current
  val advanced = remember { AdvancedProtectionRepository(context) }
  val security = remember { SecurityRepository(context) }
  val scope = rememberCoroutineScope()
  // تشغيل/إيقاف ميزات الحماية بيعدي على الرقم السري الأول.
  val gate = rememberPinGate()
  val screen = remember { AdvancedScreenState(context, advanced, scope) }

  val values = rememberAdvancedValues(advanced, security)

  LifecycleResumeEffect(Unit) {
    screen.resume()
    onPauseOrDispose {}
  }

  LaunchedEffect(values.emergencyUntil, screen.refreshKey) {
    while (AdvancedProtectionRules.emergencyActive(values.emergencyUntil)) {
      screen.now = System.currentTimeMillis()
      delay(1_000)
    }
    screen.now = System.currentTimeMillis()
  }

  val biometric = rememberBiometricPrompt(onSuccess = { screen.activateEmergency() })

  AdvancedProtectionScreen(
    health = screen.health,
    adminActive = screen.adminActive,
    lastCheck = values.lastCheck,
    events = values.events,
    dnsEnabled = values.dnsEnabled,
    dnsBlocked = values.dnsBlocked,
    dnsError = screen.dnsError,
    privateMode = values.privateMode,
    emergencyUntil = values.emergencyUntil,
    now = screen.now,
    pinSet = values.pinSet,
    onBack = onBack,
    onOpenPermissions = onOpenPermissions,
    onRefresh = screen::refresh,
    onToggleAdmin = { screen.requestAdminChange(values.pinSet) },
    onDnsChange = { enabled -> screen.beginDnsChange(values.pinSet, gate, enabled) },
    onPrivateModeChange = { enabled ->
      gate.request(values.pinSet) { scope.launch { advanced.setPrivateMode(enabled) } }
    },
    onEmergencyClick = {
      screen.showEmergencyGate = true
      screen.emergencyError = null
    },
    onClearEmergency = { scope.launch { advanced.clearEmergency() } },
  )

  EmergencyDialogs(
    screen = screen,
    pinSet = values.pinSet,
    biometric = biometric,
    context = context,
    security = security,
    scope = scope,
  )
  AdminDnsDialogs(screen = screen, context = context, security = security, scope = scope)

  PinGateHost(gate, values.pinSet, security, stringResource(R.string.lock_desc_features))
}

/** قيم شاشة الحماية المتقدمة المجموعة من المستودعين. */
private class AdvancedValues(
  val privateMode: Boolean,
  val dnsEnabled: Boolean,
  val emergencyUntil: Long,
  val events: List<TamperEvent>,
  val lastCheck: Long,
  val dnsBlocked: Int,
  val pinSet: Boolean?,
)

@Composable
private fun rememberAdvancedValues(
  advanced: AdvancedProtectionRepository,
  security: SecurityRepository,
): AdvancedValues {
  val privateMode by advanced.privateMode.collectAsStateWithLifecycle(initialValue = false)
  val dnsEnabled by advanced.dnsProtection.collectAsStateWithLifecycle(initialValue = false)
  val emergencyUntil by advanced.emergencyUntil.collectAsStateWithLifecycle(initialValue = 0L)
  val events by advanced.tamperEvents.collectAsStateWithLifecycle(initialValue = emptyList())
  val lastCheck by advanced.lastCheck.collectAsStateWithLifecycle(initialValue = 0L)
  val dnsBlocked by advanced.dnsBlockedToday.collectAsStateWithLifecycle(initialValue = 0)
  val pinSet by
    produceState<Boolean?>(initialValue = null, security) {
      security.pinIsSet.collect { value = it }
    }
  return AdvancedValues(
    privateMode = privateMode,
    dnsEnabled = dnsEnabled,
    emergencyUntil = emergencyUntil,
    events = events,
    lastCheck = lastCheck,
    dnsBlocked = dnsBlocked,
    pinSet = pinSet,
  )
}

/**
 * حالة الشاشة اللي بتتغير مع الأحداث: صحة الحماية، مدير الجهاز، حالة نفق DNS،
 * والحوارات المفتوحة. بتتعاد بنفس القيم الأولية اللي كانت في الواجهة.
 */
private class AdvancedScreenState(
  private val context: Context,
  private val advanced: AdvancedProtectionRepository,
  private val scope: CoroutineScope,
) {
  var health by mutableStateOf<ProtectionHealth?>(TamperMonitor.read(context))
  var adminActive by mutableStateOf(DeviceAdminGuard.isActive(context))
  var refreshKey by mutableStateOf(0)
  var dnsPending by mutableStateOf(false)
  var dnsError by mutableStateOf(false)
  // تنبيه تعارض النفق: أندرويد بيسمح بـVPN واحد بس، فحجب الشبكة وحماية DNS متبادلين.
  var showDnsConflict by mutableStateOf(false)
  var showEmergencyGate by mutableStateOf(false)
  var emergencyError by mutableStateOf<String?>(null)
  var showAdminGate by mutableStateOf(false)
  var adminError by mutableStateOf<String?>(null)
  var now by mutableStateOf(System.currentTimeMillis())

  fun refresh() {
    scope.launch {
      health = withContext(Dispatchers.IO) { TamperMonitor.check(context) }
      adminActive = DeviceAdminGuard.isActive(context)
      refreshKey++
    }
  }

  fun activateEmergency() {
    scope.launch {
      advanced.activateEmergency()
      showEmergencyGate = false
      emergencyError = null
    }
  }

  fun openAdminSettings() {
    val target =
      if (adminActive) DeviceAdminGuard.removalIntent()
      else DeviceAdminGuard.requestIntent(context)
    runCatching { activityOf(context)?.startActivity(target) ?: context.startActivity(target) }
  }

  fun requestAdminChange(pinSet: Boolean?) {
    // تفعيل/إيقاف حماية الحذف تبديل صلاحية: بيتطلب الرقم السري زي باقي الصلاحيات.
    if (pinSet == true) {
      adminError = null
      showAdminGate = true
    } else {
      openAdminSettings()
    }
  }

  /** تعديل حماية DNS بعد الرقم السري: تشغيل، تعارض نفق، أو إيقاف. */
  fun beginDnsChange(pinSet: Boolean?, gate: PinGate, enabled: Boolean) {
    gate.request(pinSet) {
      when {
        !enabled -> disableDns()
        NetBlockService.isRunning() -> showDnsConflict = true
        else -> enableDns()
      }
    }
  }

  fun enableDns() {
    dnsError = false
    val consent = VpnService.prepare(context)
    if (consent != null) {
      dnsPending = true
      dnsError = false
      runCatching {
          val activity = activityOf(context)
          if (activity != null) {
            // شاشة موافقة VPN جزء من دورة نتيجة النشاط على بعض إصدارات Android.
            activity.startActivityForResult(consent, 9021)
          } else {
            context.startActivity(consent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
          }
        }
        .onFailure {
          Log.e("AdvancedProtection", "تعذّر فتح موافقة VPN", it)
          dnsPending = false
          dnsError = true
        }
      return
    }
    scope.launch {
      advanced.setDnsProtection(true)
      // نفق واحد بس: DNS بيوقف حجب الشبكة المختار لتطبيقات.
      NetBlockService.stop(context)
      DnsFilterService.start(context)
    }
  }

  fun disableDns() {
    scope.launch {
      advanced.setDnsProtection(false)
      DnsFilterService.stop(context)
    }
  }

  /** عند الرجوع من إعدادات النظام: نتحقق من موافقة النفق ونحدّث صحة الحماية. */
  fun resume() {
    if (dnsPending) {
      if (DnsFilterService.hasConsent(context)) {
        dnsPending = false
        dnsError = false
        if (NetBlockService.isRunning()) {
          // الموافقة اتأخدت بس النفق مشغول بحجب الشبكة: نسأل قبل ما نوقفه.
          showDnsConflict = true
        } else {
          scope.launch {
            advanced.setDnsProtection(true)
            NetBlockService.stop(context)
            DnsFilterService.start(context)
          }
        }
      } else {
        dnsPending = false
        dnsError = true
      }
    }
    refresh()
  }
}

/** حوارات التجاوز الطارئ: رقم سري لو موجود، وإلا تأكيد مباشر. */
@Composable
private fun EmergencyDialogs(
  screen: AdvancedScreenState,
  pinSet: Boolean?,
  biometric: (() -> Unit)?,
  context: Context,
  security: SecurityRepository,
  scope: CoroutineScope,
) {
  // نصوص الحوار بتتحسب وقت التركيب عشان تتغير مع لغة الواجهة من غير ما نقرا Context جوه lambda.
  val wrongPinMessage = stringResource(R.string.lock_wrong_pin)
  if (!screen.showEmergencyGate) return

  if (pinSet == true) {
    PinGateDialog(
      isSetup = false,
      onDismiss = { screen.showEmergencyGate = false },
      onSubmit = { pin ->
        scope.launch {
          if (security.verify(pin)) screen.activateEmergency()
          else screen.emergencyError = wrongPinMessage
        }
      },
      onBiometric = if (canUseBiometric(context)) biometric else null,
      errorText = screen.emergencyError,
      description = stringResource(R.string.lock_desc_emergency),
    )
  } else if (pinSet == false) {
    AlertDialog(
      onDismissRequest = { screen.showEmergencyGate = false },
      title = { Text(stringResource(R.string.advanced_emergency_title)) },
      text = { Text(stringResource(R.string.advanced_emergency_confirm)) },
      confirmButton = {
        TextButton(onClick = { screen.activateEmergency() }) {
          Text(stringResource(R.string.advanced_emergency_start))
        }
      },
      dismissButton = {
        TextButton(onClick = { screen.showEmergencyGate = false }) {
          Text(stringResource(R.string.lifestyle_goals_cancel))
        }
      },
    )
  }
}

/** حوارات حماية الحذف وتعطيل DNS. */
@Composable
private fun AdminDnsDialogs(
  screen: AdvancedScreenState,
  context: Context,
  security: SecurityRepository,
  scope: CoroutineScope,
) {
  // نصوص الحوار بتتحسب وقت التركيب عشان تتغير مع لغة الواجهة من غير ما نقرا Context جوه lambda.
  val wrongPinMessage = stringResource(R.string.lock_wrong_pin)

  if (screen.showAdminGate) {
    PinGateDialog(
      isSetup = false,
      onDismiss = { screen.showAdminGate = false },
      onSubmit = { pin ->
        scope.launch {
          if (security.verify(pin)) {
            screen.showAdminGate = false
            screen.adminError = null
            screen.openAdminSettings()
          } else {
            screen.adminError = wrongPinMessage
          }
        }
      },
      onBiometric =
        if (canUseBiometric(context))
          rememberBiometricPrompt(
            onSuccess = {
              screen.showAdminGate = false
              screen.openAdminSettings()
            }
          )
        else null,
      errorText = screen.adminError,
      description = stringResource(R.string.lock_desc_admin),
    )
  }

  if (screen.showDnsConflict) {
    AlertDialog(
      onDismissRequest = { screen.showDnsConflict = false },
      title = { Text(stringResource(R.string.tunnel_conflict_title)) },
      text = { Text(stringResource(R.string.tunnel_conflict_body_dns)) },
      confirmButton = {
        TextButton(
          onClick = {
            screen.showDnsConflict = false
            screen.enableDns()
          }
        ) {
          Text(stringResource(R.string.tunnel_conflict_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { screen.showDnsConflict = false }) {
          Text(stringResource(R.string.lock_cancel))
        }
      },
    )
  }
}

@Composable
private fun AdvancedProtectionScreen(
  health: ProtectionHealth?,
  adminActive: Boolean,
  lastCheck: Long,
  events: List<TamperEvent>,
  dnsEnabled: Boolean,
  dnsBlocked: Int,
  dnsError: Boolean,
  privateMode: Boolean,
  emergencyUntil: Long,
  now: Long,
  pinSet: Boolean?,
  onBack: () -> Unit,
  onOpenPermissions: () -> Unit,
  onRefresh: () -> Unit,
  onToggleAdmin: () -> Unit,
  onDnsChange: (Boolean) -> Unit,
  onPrivateModeChange: (Boolean) -> Unit,
  onEmergencyClick: () -> Unit,
  onClearEmergency: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.advanced_title),
      subtitle = stringResource(R.string.advanced_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    Spacer(Modifier.height(10.dp))

    LazyColumn(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(bottom = 18.dp),
    ) {
      advHero(health = health)
      advAdmin(adminActive = adminActive, onToggleAdmin = onToggleAdmin)
      advTamper(
        health = health,
        lastCheck = lastCheck,
        events = events,
        onRefresh = onRefresh,
        onOpenPermissions = onOpenPermissions,
      )
      advDns(
        dnsEnabled = dnsEnabled,
        dnsBlocked = dnsBlocked,
        dnsError = dnsError,
        onDnsChange = onDnsChange,
      )
      advPrivate(privateMode = privateMode, onPrivateModeChange = onPrivateModeChange)
      advEmergency(
        emergencyUntil = emergencyUntil,
        now = now,
        pinSet = pinSet,
        onEmergencyClick = onEmergencyClick,
        onClearEmergency = onClearEmergency,
      )
    }
  }
}

/** ملخّص الحماية: كام حماية مفعّلة من الإجمالي. */
private fun LazyListScope.advHero(health: ProtectionHealth?) {
  item(key = "hero") {
    Card(
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      shape = RoundedCornerShape(PauselyRadius.Card),
      colors =
        CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        ),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(PauselySpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.Security,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.advanced_hero_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              stringResource(
                R.string.advanced_health_count,
                health?.enabledCount ?: 0,
                TamperKind.entries.size,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
          )
        }
        Text(
          text = if (health?.enabledCount == TamperKind.entries.size) "✓" else "!",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

/** حماية الحذف (مدير الجهاز). */
private fun LazyListScope.advAdmin(adminActive: Boolean, onToggleAdmin: () -> Unit) {
  item(key = "uninstall") {
    ProtectionCard(
      icon = Icons.Rounded.AdminPanelSettings,
      title = stringResource(R.string.advanced_admin_title),
      body = stringResource(R.string.advanced_admin_body),
    ) {
      StatusLine(
        label = stringResource(R.string.advanced_admin_status),
        active = adminActive,
        activeText = stringResource(R.string.advanced_admin_active),
        inactiveText = stringResource(R.string.advanced_admin_inactive),
      )
      Text(
        text = stringResource(R.string.advanced_admin_limit),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedButton(onClick = onToggleAdmin, modifier = Modifier.fillMaxWidth()) {
        Text(
          stringResource(
            if (adminActive) R.string.advanced_admin_disable else R.string.advanced_admin_enable
          )
        )
      }
    }
  }
}

/** كشف العبث: حالة كل حماية، آخر فحص، وآخر الأحداث. */
private fun LazyListScope.advTamper(
  health: ProtectionHealth?,
  lastCheck: Long,
  events: List<TamperEvent>,
  onRefresh: () -> Unit,
  onOpenPermissions: () -> Unit,
) {
  item(key = "tamper") {
    ProtectionCard(
      icon = Icons.Rounded.Visibility,
      title = stringResource(R.string.advanced_tamper_title),
      body = stringResource(R.string.advanced_tamper_body),
    ) {
      TamperKind.entries.forEach { kind ->
        HealthRow(kind = kind, health = health)
      }
      if (lastCheck > 0L) {
        Text(
          text =
            stringResource(
              R.string.advanced_last_check,
              SimpleDateFormat("HH:mm", Locale.US).format(Date(lastCheck)).arabicDigits(),
            ),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.advanced_check_now))
      }
      if (events.isNotEmpty()) {
        Text(
          text = stringResource(R.string.advanced_events_title),
          style = MaterialTheme.typography.labelLarge,
          modifier = Modifier.padding(top = PauselySpacing.Xxs),
        )
        events.take(3).forEach { event -> TamperEventRow(event) }
      }
      OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.advanced_open_permissions))
      }
      Text(
        text = stringResource(R.string.advanced_open_permissions_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** حماية DNS (نفق النظام). */
private fun LazyListScope.advDns(
  dnsEnabled: Boolean,
  dnsBlocked: Int,
  dnsError: Boolean,
  onDnsChange: (Boolean) -> Unit,
) {
  item(key = "dns") {
    ProtectionCard(
      icon = Icons.Rounded.Public,
      title = stringResource(R.string.advanced_dns_title),
      body = stringResource(R.string.advanced_dns_body),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.advanced_dns_toggle),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = stringResource(R.string.advanced_dns_blocks, dnsBlocked),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        PauselySwitch(checked = dnsEnabled, onCheckedChange = onDnsChange)
      }
      Text(
        text = stringResource(
          if (dnsEnabled) R.string.advanced_dns_on else R.string.advanced_dns_off
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (dnsError) {
        Text(
          text = stringResource(R.string.advanced_dns_error),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
      Text(
        text = stringResource(R.string.advanced_dns_limit),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** الوضع الخاص: يمنع لقطات الشاشة والمعاينة السريعة. */
private fun LazyListScope.advPrivate(privateMode: Boolean, onPrivateModeChange: (Boolean) -> Unit) {
  item(key = "private") {
    ProtectionCard(
      icon = Icons.Rounded.Lock,
      title = stringResource(R.string.advanced_private_title),
      body = stringResource(R.string.advanced_private_body),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = stringResource(R.string.advanced_private_toggle),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.weight(1f),
        )
        PauselySwitch(checked = privateMode, onCheckedChange = onPrivateModeChange)
      }
      Text(
        text = stringResource(
          if (privateMode) R.string.advanced_private_on else R.string.advanced_private_off
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** التجاوز الطارئ: مؤقت بتنازل واضح. */
private fun LazyListScope.advEmergency(
  emergencyUntil: Long,
  now: Long,
  pinSet: Boolean?,
  onEmergencyClick: () -> Unit,
  onClearEmergency: () -> Unit,
) {
  val emergencyActive = AdvancedProtectionRules.emergencyActive(emergencyUntil, now)
  val remaining =
    ((emergencyUntil - now).coerceAtLeast(0L) / 60_000L).let { minutes ->
      if (minutes > 0L) minutes + 1 else 0L
    }

  item(key = "emergency") {
    ProtectionCard(
      icon = Icons.Rounded.Warning,
      title = stringResource(R.string.advanced_emergency_title),
      body = stringResource(R.string.advanced_emergency_body),
    ) {
      if (emergencyActive) {
        Text(
          text = stringResource(R.string.advanced_emergency_active, remaining),
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
        OutlinedButton(onClick = onClearEmergency, modifier = Modifier.fillMaxWidth()) {
          Text(stringResource(R.string.advanced_emergency_end))
        }
      } else {
        Button(
          onClick = onEmergencyClick,
          enabled = pinSet != null,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(stringResource(R.string.advanced_emergency_start))
        }
      }
      Text(
        text = stringResource(R.string.advanced_emergency_limit),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ProtectionCard(
  icon: ImageVector,
  title: String,
  body: String,
  content: @Composable () -> Unit,
) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(PauselySpacing.Xs))
        Column {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = body,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      content()
    }
  }
}

@Composable
private fun StatusLine(
  label: String,
  active: Boolean,
  activeText: String,
  inactiveText: String,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Text(
      text = if (active) activeText else inactiveText,
      style = MaterialTheme.typography.labelMedium,
      color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun HealthRow(kind: TamperKind, health: ProtectionHealth?) {
  val active = health?.isOn(kind) == true
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
      text = stringResource(tamperLabel(kind)),
      style = MaterialTheme.typography.bodySmall,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = stringResource(if (active) R.string.advanced_status_on else R.string.advanced_status_off),
      style = MaterialTheme.typography.labelSmall,
      color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
    )
  }
}

@Composable
private fun TamperEventRow(event: TamperEvent) {
  Text(
    text =
      stringResource(
        R.string.advanced_event_line,
        stringResource(tamperLabel(event.kind)),
        SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(event.atMillis)).arabicDigits(),
      ),
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Start,
  )
}

private fun tamperLabel(kind: TamperKind): Int =
  when (kind) {
    TamperKind.UsageAccess -> R.string.advanced_health_usage
    TamperKind.Overlay -> R.string.advanced_health_overlay
    TamperKind.Notifications -> R.string.advanced_health_notifications
    TamperKind.BrowserService -> R.string.advanced_health_browser
    TamperKind.BatteryExemption -> R.string.advanced_health_battery
    TamperKind.DeviceAdmin -> R.string.advanced_health_admin
    TamperKind.NotificationListener -> R.string.advanced_health_notification_listener
    TamperKind.DndAccess -> R.string.advanced_health_dnd
    TamperKind.VpnConsent -> R.string.advanced_health_vpn
  }

