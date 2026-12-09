package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.util.hourOfDayLabel
import com.pausely.app.data.ContextMode
import com.pausely.app.data.DigitalEnvironmentRules
import com.pausely.app.data.NotificationDigestRepository
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.util.Permissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val DIGEST_HOUR_CHOICES = (0..23).toList()

/**
 * مركز البيئة الرقمية: كل شيء محلي، والسياق يدوي بدل تتبع الموقع/الشبكة.
 * الشاشة نفسها لا تبدأ أي خدمة إضافية؛ الخدمات تقرأ الإعدادات من DataStore.
 */
@Composable
fun DigitalEnvironmentRoute(
  onBack: () -> Unit,
  onOpenOpenLimit: () -> Unit = {},
  onEditApps: () -> Unit = {},
) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val digestRepository = remember { NotificationDigestRepository(context) }
  val security = remember { SecurityRepository(context) }
  val scope = rememberCoroutineScope()
  val pinSet by security.pinIsSet.collectAsStateWithLifecycle(initialValue = null as Boolean?)
  // تفعيل/إيقاف أي ميزة بيعدي على الرقم السري الأول.
  val gate = rememberPinGate()

  val launcherApps by settings.launcherApps.collectAsStateWithLifecycle(emptySet())
  val permissions = rememberEnvPermissions(context)

  var launcherOpen by rememberSaveable { mutableStateOf(false) }
  var launcherStartEditing by rememberSaveable { mutableStateOf(false) }

  BackHandler {
    if (launcherOpen) launcherOpen = false else onBack()
  }

  if (launcherOpen) {
    SmartLauncherRoute(
      onBack = { launcherOpen = false },
      initialEditing = launcherStartEditing,
    )
    return
  }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.digital_env_title),
      subtitle = stringResource(R.string.digital_env_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    DigitalEnvironmentList(
      settings = settings,
      digestRepository = digestRepository,
      gate = gate,
      pinSet = pinSet,
      scope = scope,
      launcherApps = launcherApps,
      permissions = permissions,
      onOpenOpenLimit = onOpenOpenLimit,
      onEditApps = onEditApps,
      onOpenLauncher = { editing ->
        launcherStartEditing = editing
        launcherOpen = true
      },
    )
  }

  PinGateHost(gate, pinSet, security, stringResource(R.string.lock_desc_features))
}

/** صلاحيات النظام اللي بتفتح ميزات البيئة الرقمية (تُقرأ عند كل رجوع). */
private class EnvPermissions(val accessibilityOn: Boolean, val notificationAccess: Boolean)

@Composable
private fun rememberEnvPermissions(context: Context): EnvPermissions {
  var notificationAccess by remember { mutableStateOf(hasNotificationAccess(context)) }
  var accessibilityOn by remember { mutableStateOf(Permissions.hasBrowserService(context)) }
  // المستخدم بيرجع من إعدادات النظام: نعيد فحص الصلاحيات بدل عرض حالة قديمة.
  LifecycleResumeEffect(Unit) {
    notificationAccess = hasNotificationAccess(context)
    accessibilityOn = Permissions.hasBrowserService(context)
    onPauseOrDispose { }
  }
  return EnvPermissions(accessibilityOn = accessibilityOn, notificationAccess = notificationAccess)
}

/** محتوى الشاشة القابل للتمرير: بطاقة لكل أداة. */
@Composable
private fun ColumnScope.DigitalEnvironmentList(
  settings: SettingsRepository,
  digestRepository: NotificationDigestRepository,
  gate: PinGate,
  pinSet: Boolean?,
  scope: CoroutineScope,
  launcherApps: Set<String>,
  permissions: EnvPermissions,
  onOpenOpenLimit: () -> Unit,
  onEditApps: () -> Unit,
  onOpenLauncher: (Boolean) -> Unit,
) {
  Column(
    modifier =
      Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = PauselySpacing.Sm),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    PrivacyCard()
    SectionLabel(text = stringResource(R.string.digital_env_tools))

    OpenLimitEntryCard(onOpen = onOpenOpenLimit)

    // تعديل التطبيقات والحدود وطريقة التدخل عند الوصول للحد: جوه البيئة الرقمية.
    AppPickerEntryCard(onEdit = { gate.request(pinSet) { onEditApps() } })

    EnvInterventionSection(settings = settings, gate = gate, pinSet = pinSet, scope = scope)
    EnvShortFormSection(
      settings = settings,
      gate = gate,
      pinSet = pinSet,
      scope = scope,
      accessibilityOn = permissions.accessibilityOn,
    )
    EnvDigestSection(
      settings = settings,
      digestRepository = digestRepository,
      gate = gate,
      pinSet = pinSet,
      scope = scope,
      notificationAccess = permissions.notificationAccess,
    )

    LauncherCard(
      launcherApps = launcherApps,
      onOpen = { onOpenLauncher(false) },
      onEdit = { onOpenLauncher(true) },
    )

    EnvScrollSection(settings = settings, gate = gate, pinSet = pinSet, scope = scope)
    EnvContextSection(settings = settings, gate = gate, pinSet = pinSet, scope = scope)

    Text(
      text = stringResource(R.string.digital_env_save_note),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(vertical = PauselySpacing.Xxs),
    )
    Spacer(Modifier.height(PauselySpacing.Xs))
  }
}

/** طريقة التدخل عند الوصول للحد + الحفظ بعد الرقم السري. */
@Composable
private fun EnvInterventionSection(
  settings: SettingsRepository,
  gate: PinGate,
  pinSet: Boolean?,
  scope: CoroutineScope,
) {
  val useOverlay by settings.useOverlay.collectAsStateWithLifecycle(true)
  InterventionCard(
    useOverlay = useOverlay,
    onToggle = { value -> gate.request(pinSet) { scope.launch { settings.setUseOverlay(value) } } },
  )
}

/** منع الفيديو القصير: بيتقفل لو صلاحية الخدمة مقفولة. */
@Composable
private fun EnvShortFormSection(
  settings: SettingsRepository,
  gate: PinGate,
  pinSet: Boolean?,
  scope: CoroutineScope,
  accessibilityOn: Boolean,
) {
  val shortFormEnabled by settings.shortFormShieldEnabled.collectAsStateWithLifecycle(false)
  // صحة الكشف: كام اتمنع النهارده وكام عدّى من غير منع.
  val shortFormHealth by
    settings.shortFormHealth.collectAsStateWithLifecycle(
      initialValue = SettingsRepository.ShortFormHealth(0, 0)
    )
  val context = LocalContext.current
  ShortFormCard(
    enabled = shortFormEnabled,
    health = shortFormHealth,
    accessibilityOn = accessibilityOn,
    onToggle =
      if (accessibilityOn) {
        { value ->
          gate.request(pinSet) { scope.launch { settings.setShortFormShieldEnabled(value) } }
        }
      } else {
        null
      },
    onOpenAccessibility = { Permissions.openAccessibilitySettings(context) },
  )
}

/** الموجز اليومي: الساعات المختارة، والمسح بيتوقف مع إيقاف الميزة. */
@Composable
private fun EnvDigestSection(
  settings: SettingsRepository,
  digestRepository: NotificationDigestRepository,
  gate: PinGate,
  pinSet: Boolean?,
  scope: CoroutineScope,
  notificationAccess: Boolean,
) {
  val context = LocalContext.current
  val digestEnabled by settings.notificationDigestEnabled.collectAsStateWithLifecycle(false)
  val digestHours by settings.notificationDigestHours.collectAsStateWithLifecycle(emptySet())
  DigestCard(
    enabled = digestEnabled,
    hours = digestHours,
    notificationAccess = notificationAccess,
    onToggle =
      if (notificationAccess) {
        { value ->
          gate.request(pinSet) {
            scope.launch {
              settings.setNotificationDigestEnabled(value)
              if (!value) digestRepository.clear()
            }
          }
        }
      } else {
        null
      },
    onOpenAccessibility = { openNotificationAccessSettings(context) },
    hourLabel = { hourLabel(context, it) },
    onToggleHour = { hour ->
      val next = if (hour in digestHours) digestHours - hour else digestHours + hour
      scope.launch { settings.setNotificationDigestHours(next) }
    },
  )
}

/** تدخّل التمرير اللانهائي: المدة المختارة بتتطبق على كل التطبيقات. */
@Composable
private fun EnvScrollSection(
  settings: SettingsRepository,
  gate: PinGate,
  pinSet: Boolean?,
  scope: CoroutineScope,
) {
  val scrollEnabled by settings.scrollInterruptionEnabled.collectAsStateWithLifecycle(false)
  val scrollMinutes by settings.scrollInterruptionMinutes.collectAsStateWithLifecycle(8)
  ScrollCard(
    enabled = scrollEnabled,
    minutes = scrollMinutes,
    onToggle = { value ->
      gate.request(pinSet) { scope.launch { settings.setScrollInterruptionEnabled(value) } }
    },
    onMinutes = { scope.launch { settings.setScrollInterruptionMinutes(it) } },
  )
}

/** الحجب حسب السياق (الموقع/الشبكة). */
@Composable
private fun EnvContextSection(
  settings: SettingsRepository,
  gate: PinGate,
  pinSet: Boolean?,
  scope: CoroutineScope,
) {
  val context = LocalContext.current
  val contextEnabled by settings.contextBlockingEnabled.collectAsStateWithLifecycle(false)
  val contextMode by settings.contextMode.collectAsStateWithLifecycle(ContextMode.Off)
  ContextCard(
    enabled = contextEnabled,
    mode = contextMode,
    modeLabel = { contextModeLabel(context, it) },
    onToggle = { value ->
      gate.request(pinSet) { scope.launch { settings.setContextBlockingEnabled(value) } }
    },
    onMode = { scope.launch { settings.setContextMode(it) } },
  )
}

@Composable
private fun PrivacyCard() {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.Top,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
    ) {
      Box(
        modifier =
          Modifier.size(32.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Contrast,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(Modifier.width(10.dp))
      Text(
        text = stringResource(R.string.digital_env_privacy),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun EnvCard(
  icon: ImageVector,
  title: String,
  description: String,
  checked: Boolean? = null,
  onCheckedChange: ((Boolean) -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit = {},
) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      EnvCardHeader(
        icon = icon,
        title = title,
        checked = checked,
        onCheckedChange = onCheckedChange,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      content()
    }
  }
}

@Composable
private fun <T> OptionChips(
  options: List<T>,
  selected: T,
  label: (T) -> String,
  onSelected: (T) -> Unit,
) {
  Row(
    modifier = Modifier.horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    options.forEach { value ->
      FilterChip(
        selected = value == selected,
        onClick = { onSelected(value) },
        label = { Text(label(value)) },
      )
    }
  }
}

private fun hasNotificationAccess(context: Context): Boolean =
  Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
    ?.split(':')
    ?.any { it.contains(context.packageName) } == true

private fun openNotificationAccessSettings(context: Context) {
  runCatching {
    context.startActivity(
      Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
  }
}

// «٥ ص» بدل «5:00»: أرقام عربية بالكامل ومن غير ما النص يتكسّر على سطرين.
private fun hourLabel(context: Context, hour: Int): String = hourOfDayLabel(context, hour)

private fun contextModeLabel(context: Context, mode: ContextMode): String =
  context.getString(
    when (mode) {
      ContextMode.Home -> R.string.digital_context_home
      ContextMode.Work -> R.string.digital_context_work
      ContextMode.Commute -> R.string.digital_context_commute
      ContextMode.Evening -> R.string.digital_context_evening
      ContextMode.Off -> R.string.digital_context_off
    }
  )

/** رأس البطاقة: الأيقونة، العنوان، حالة التشغيل، والمفتاح. */
@Composable
private fun EnvCardHeader(
  icon: ImageVector,
  title: String,
  checked: Boolean?,
  onCheckedChange: ((Boolean) -> Unit)?,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier =
        Modifier.size(34.dp).clip(CircleShape)
          .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.size(19.dp),
      )
    }
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      if (checked != null) {
        Text(
          text =
            if (checked) stringResource(R.string.digital_env_on)
            else stringResource(R.string.digital_env_off),
          style = MaterialTheme.typography.labelSmall,
          color =
            if (checked) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    if (onCheckedChange != null) {
      PauselySwitch(
        checked = checked == true,
        onCheckedChange = onCheckedChange,
        modifier =
          Modifier.semantics {
            contentDescription = title
          },
      )
    }
  }
}

/** مدخل «حد الفتح اليومي». */
@Composable
private fun OpenLimitEntryCard(onOpen: () -> Unit) {
  EnvCard(
    icon = Icons.Rounded.TouchApp,
    title = stringResource(R.string.open_limit_entry_title),
    description = stringResource(R.string.open_limit_entry_desc),
  ) {
    Button(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.open_limit_entry_open))
    }
  }
}

/** مدخل تعديل التطبيقات والحدود. */
@Composable
private fun AppPickerEntryCard(onEdit: () -> Unit) {
  EnvCard(
    icon = Icons.Rounded.Edit,
    title = stringResource(R.string.picker_title),
    description = stringResource(R.string.lock_desc_edit_apps),
  ) {
    Button(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.home_edit))
    }
  }
}

/** طريقة التدخل عند الوصول للحد: نافذة احتكاك أو إشعار. */
@Composable
private fun InterventionCard(useOverlay: Boolean, onToggle: (Boolean) -> Unit) {
  EnvCard(
    icon = Icons.Rounded.HourglassEmpty,
    title = stringResource(R.string.home_intervention_label),
    description = stringResource(R.string.digital_friction_desc),
    checked = useOverlay,
    onCheckedChange = onToggle,
  ) {
    Text(
      text = stringResource(
        if (useOverlay) R.string.home_intervention_friction
        else R.string.home_intervention_notification
      ),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** حماية الفيديو القصير + صحة الكشف + طلب صلاحية الوصول. */
@Composable
private fun ShortFormCard(
  enabled: Boolean,
  health: SettingsRepository.ShortFormHealth,
  accessibilityOn: Boolean,
  onToggle: ((Boolean) -> Unit)?,
  onOpenAccessibility: () -> Unit,
) {
  EnvCard(
    icon = Icons.Rounded.PlayCircle,
    title = stringResource(R.string.digital_short_title),
    description = stringResource(R.string.digital_short_desc),
    checked = enabled,
    onCheckedChange = onToggle,
  ) {
    Text(
      text = stringResource(R.string.digital_short_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (enabled) ShortFormHealthNote(health)
    if (!accessibilityOn) ShortFormAccessNote(onOpenAccessibility = onOpenAccessibility)
  }
}

/** كام اتمنع النهارده وكام عدّى من غير منع، مع تحذير لو الكشف شكله باظ. */
@Composable
private fun ShortFormHealthNote(health: SettingsRepository.ShortFormHealth) {
  Text(
    text =
      stringResource(
        R.string.digital_short_health,
        health.blockedToday,
        health.uncoveredToday,
      ),
    style = MaterialTheme.typography.labelMedium,
    color =
      if (health.detectionLooksBroken) MaterialTheme.colorScheme.error
      else MaterialTheme.colorScheme.onSurfaceVariant,
  )
  if (health.detectionLooksBroken) {
    Text(
      text = stringResource(R.string.digital_short_health_hint),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** تنبيه إن صلاحية الاستخدام مقفولة + زر فتح إعدادات النظام. */
@Composable
private fun ShortFormAccessNote(onOpenAccessibility: () -> Unit) {
  Surface(
    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = stringResource(R.string.digital_short_access_off),
      style = MaterialTheme.typography.bodySmall,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = PauselySpacing.Xs),
    )
  }
  OutlinedButton(onClick = onOpenAccessibility, modifier = Modifier.fillMaxWidth()) {
    Text(stringResource(R.string.digital_short_open_settings))
  }
}

/** ملخص الإشعارات اليومي: الحالة، الوصول، واختيار الساعات. */
@Composable
private fun DigestCard(
  enabled: Boolean,
  hours: Set<Int>,
  notificationAccess: Boolean,
  onToggle: ((Boolean) -> Unit)?,
  onOpenAccessibility: () -> Unit,
  hourLabel: (Int) -> String,
  onToggleHour: (Int) -> Unit,
) {
  EnvCard(
    icon = Icons.Rounded.Notifications,
    title = stringResource(R.string.digital_digest_title),
    description = stringResource(R.string.digital_digest_desc),
    checked = enabled,
    onCheckedChange = onToggle,
  ) {
    Surface(
      color =
        if (notificationAccess) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
      shape = MaterialTheme.shapes.small,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text =
          stringResource(
            if (notificationAccess) R.string.digital_digest_access_on
            else R.string.digital_digest_access_off
          ),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = PauselySpacing.Xs),
      )
    }
    if (!notificationAccess) {
      OutlinedButton(onClick = onOpenAccessibility, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.digital_digest_open_settings))
      }
    }
    Text(
      text = stringResource(R.string.digital_digest_times),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    DigestHourChips(hours = hours, hourLabel = hourLabel, onToggleHour = onToggleHour)
    if (hours.isEmpty()) {
      Text(
        text = stringResource(R.string.digital_digest_no_times),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }
  }
}

/** شرائح الساعات المتاحة للملخص. */
@Composable
private fun DigestHourChips(
  hours: Set<Int>,
  hourLabel: (Int) -> String,
  onToggleHour: (Int) -> Unit,
) {
  Row(
    modifier = Modifier.horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    DIGEST_HOUR_CHOICES.forEach { hour ->
      FilterChip(
        selected = hour in hours,
        onClick = { onToggleHour(hour) },
        label = { Text(hourLabel(hour), maxLines = 1, softWrap = false) },
      )
    }
  }
}

/** مدخل المشغّل الذكي. */
@Composable
private fun LauncherCard(
  launcherApps: Set<String>,
  onOpen: () -> Unit,
  onEdit: () -> Unit,
) {
  EnvCard(
    icon = Icons.Rounded.Apps,
    title = stringResource(R.string.digital_launcher_title),
    description = stringResource(R.string.digital_launcher_desc),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
      Button(onClick = onOpen, modifier = Modifier.weight(1f)) {
        Text(stringResource(R.string.digital_launcher_open))
      }
      OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
        Text(
          text =
            if (launcherApps.isEmpty()) stringResource(R.string.digital_launcher_choose)
            else stringResource(R.string.digital_launcher_edit),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (launcherApps.isEmpty()) {
      Text(
        text = stringResource(R.string.digital_launcher_empty),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp),
      )
    }
  }
}

/** حد التمرير اللانهائي ودقايقه. */
@Composable
private fun ScrollCard(
  enabled: Boolean,
  minutes: Int,
  onToggle: (Boolean) -> Unit,
  onMinutes: (Int) -> Unit,
) {
  // أسماء خيارات الوقت بتتحسب وقت التركيب، ونفس الشيء لـ"التالي"، عشان تتغير مع لغة الواجهة.
  val scrollLimitLabels =
    DigitalEnvironmentRules.SCROLL_LIMITS.associateWith {
      stringResource(R.string.digital_env_minutes, it)
    }
  EnvCard(
    icon = Icons.Rounded.AllInclusive,
    title = stringResource(R.string.digital_scroll_title),
    description = stringResource(R.string.digital_scroll_desc),
    checked = enabled,
    onCheckedChange = onToggle,
  ) {
    Text(
      text = stringResource(R.string.digital_scroll_limit),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OptionChips(
      options = DigitalEnvironmentRules.SCROLL_LIMITS,
      selected = minutes,
      label = { scrollLimitLabels.getValue(it) },
      onSelected = onMinutes,
    )
  }
}

/** الحظر حسب السياق (بيت/شغل/طريق…). */
@Composable
private fun ContextCard(
  enabled: Boolean,
  mode: ContextMode,
  modeLabel: (ContextMode) -> String,
  onToggle: (Boolean) -> Unit,
  onMode: (ContextMode) -> Unit,
) {
  EnvCard(
    icon = Icons.Rounded.Place,
    title = stringResource(R.string.digital_context_title),
    description = stringResource(R.string.digital_context_desc),
    checked = enabled,
    onCheckedChange = onToggle,
  ) {
    Text(
      text = stringResource(R.string.digital_context_mode),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OptionChips(
      options = ContextMode.entries,
      selected = mode,
      label = modeLabel,
      onSelected = onMode,
    )
  }
}
