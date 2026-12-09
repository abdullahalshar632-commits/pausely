package com.pausely.app.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pausely.app.R
import com.pausely.app.data.InstalledApp
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.OpenLimitRules
import com.pausely.app.data.OpenLimitSettings
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.util.arabicDigits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * التحكم الذكي في فتح التطبيقات: حد يومي لكل تطبيق، وبعده انتظار متزايد.
 * كل القيم محلية في DataStore، والتنفيذ نفسه في MonitorService.
 */
@Composable
fun OpenLimitRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val appsRepository = remember { InstalledAppsRepository(context) }
  val security = remember { SecurityRepository(context) }
  val scope = rememberCoroutineScope()
  val pinSet by security.pinIsSet.collectAsStateWithLifecycle(initialValue = null as Boolean?)
  // تشغيل/إيقاف الحدّ نفسه ميزة: بيعدي على الرقم السري الأول.
  val gate = rememberPinGate()

  val enabled by settings.openLimitEnabled.collectAsStateWithLifecycle(false)
  val limits by settings.openLimits.collectAsStateWithLifecycle(emptyMap())
  val counts by settings.openLimitCountsToday.collectAsStateWithLifecycle(emptyMap())

  var adding by remember { mutableStateOf(false) }
  val labels = remember(limits) { appsRepository.labelsFor(limits.keys) }

  BackHandler(onBack = onBack)

  if (adding) {
    AddAppDialog(
      appsRepository = appsRepository,
      existing = limits.keys,
      onDismiss = { adding = false },
      onPick = { app ->
        adding = false
        scope.launch { settings.setOpenLimit(app.packageName, OpenLimitRules.DEFAULT_LIMIT) }
      },
    )
  }

  OpenLimitScreenBody(
    enabled = enabled,
    limits = limits,
    counts = counts,
    labels = labels,
    settings = settings,
    gate = gate,
    pinSet = pinSet,
    scope = scope,
    onBack = onBack,
    onAdd = { adding = true },
  )

  PinGateHost(gate, pinSet, security, stringResource(R.string.lock_desc_features))
}

/** الشاشة نفسها: مفتاح الحد، التطبيقات، مدة الانتظار، ثم المعاينة. */
@Composable
private fun OpenLimitScreenBody(
  enabled: Boolean,
  limits: Map<String, Int>,
  counts: Map<String, Int>,
  labels: Map<String, String>,
  settings: SettingsRepository,
  gate: PinGate,
  pinSet: Boolean?,
  scope: CoroutineScope,
  onBack: () -> Unit,
  onAdd: () -> Unit,
) {
  val initialSeconds by settings.openLimitInitialSeconds.collectAsStateWithLifecycle(10)
  val multiplier by settings.openLimitMultiplier.collectAsStateWithLifecycle(2.0)
  val maxSeconds by settings.openLimitMaxSeconds.collectAsStateWithLifecycle(300)
  val progressive by settings.openLimitProgressive.collectAsStateWithLifecycle(true)

  Column(
    modifier =
      Modifier.fillMaxSize().safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.open_limit_title),
      subtitle = stringResource(R.string.open_limit_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    LazyColumn(
      modifier = Modifier.weight(1f).padding(top = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      openLimitList(
        enabled = enabled,
        limits = limits,
        counts = counts,
        labels = labels,
        initialSeconds = initialSeconds,
        multiplier = multiplier,
        maxSeconds = maxSeconds,
        progressive = progressive,
        settings = settings,
        gate = gate,
        pinSet = pinSet,
        scope = scope,
        onAdd = onAdd,
      )
    }
  }
}

/** محتوى القائمة: من المفتاح الرئيسي لحد معاينة أول ٤ محاولات. */
private fun LazyListScope.openLimitList(
  enabled: Boolean,
  limits: Map<String, Int>,
  counts: Map<String, Int>,
  labels: Map<String, String>,
  initialSeconds: Int,
  multiplier: Double,
  maxSeconds: Int,
  progressive: Boolean,
  settings: SettingsRepository,
  gate: PinGate,
  pinSet: Boolean?,
  scope: CoroutineScope,
  onAdd: () -> Unit,
) {
  openLimitMaster(
    enabled = enabled,
    onToggle = { value ->
      gate.request(pinSet) { scope.launch { settings.setOpenLimitEnabled(value) } }
    },
  )
  openLimitApps(
    limits = limits,
    counts = counts,
    labels = labels,
    onLimitChange = { packageName, value ->
      scope.launch { settings.setOpenLimit(packageName, value) }
    },
    onRemove = { packageName -> scope.launch { settings.setOpenLimit(packageName, null) } },
    onAdd = onAdd,
  )
  openLimitDelay(
    initialSeconds = initialSeconds,
    multiplier = multiplier,
    maxSeconds = maxSeconds,
    onInitial = { scope.launch { settings.setOpenLimitInitialSeconds(it) } },
    onMultiplier = { scope.launch { settings.setOpenLimitMultiplier(it) } },
    onMax = { scope.launch { settings.setOpenLimitMaxSeconds(it) } },
  )
  openLimitProgressive(
    progressive = progressive,
    onToggle = { scope.launch { settings.setOpenLimitProgressive(it) } },
  )
  openLimitFootnotes(
    preview =
      OpenLimitSettings(
        enabled = enabled,
        limits = limits,
        initialSeconds = initialSeconds,
        multiplier = multiplier,
        maxSeconds = maxSeconds,
        progressive = progressive,
      )
  )
}

/** مفتاح الحدّ نفسه (بيعدي على الرقم السري). */
private fun LazyListScope.openLimitMaster(enabled: Boolean, onToggle: (Boolean) -> Unit) {
  item {
    SwitchCard(
      icon = Icons.Rounded.TouchApp,
      title = stringResource(R.string.open_limit_master_title),
      description = stringResource(R.string.open_limit_master_desc),
      checked = enabled,
      onCheckedChange = onToggle,
    )
  }
}

/** قائمة التطبيقات المحدودة + زر الإضافة. */
private fun LazyListScope.openLimitApps(
  limits: Map<String, Int>,
  counts: Map<String, Int>,
  labels: Map<String, String>,
  onLimitChange: (String, Int) -> Unit,
  onRemove: (String) -> Unit,
  onAdd: () -> Unit,
) {
  item { SectionLabel(text = stringResource(R.string.open_limit_apps_section)) }

  if (limits.isEmpty()) {
    item {
      Text(
        text = stringResource(R.string.open_limit_apps_empty),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }

  items(limits.keys.sortedBy { labels[it] ?: it }) { packageName ->
    AppLimitRow(
      label = labels[packageName] ?: packageName,
      limit = limits[packageName] ?: OpenLimitRules.DEFAULT_LIMIT,
      used = counts[packageName] ?: 0,
      onLimitChange = { value -> onLimitChange(packageName, value) },
      onRemove = { onRemove(packageName) },
    )
  }

  item {
    Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
      Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text(stringResource(R.string.open_limit_add_app))
    }
  }
}

/** مدة الانتظار: الأولية، المضاعف، والحد الأقصى. */
private fun LazyListScope.openLimitDelay(
  initialSeconds: Int,
  multiplier: Double,
  maxSeconds: Int,
  onInitial: (Int) -> Unit,
  onMultiplier: (Double) -> Unit,
  onMax: (Int) -> Unit,
) {
  item { SectionLabel(text = stringResource(R.string.open_limit_delay_section)) }

  item {
    val context = LocalContext.current
    ChoiceRow(
      title = stringResource(R.string.open_limit_initial),
      options = OpenLimitRules.INITIAL_CHOICES,
      selected = initialSeconds,
      label = { waitText(context, it) },
      onSelected = onInitial,
    )
  }
  item {
    ChoiceRow(
      title = stringResource(R.string.open_limit_multiplier),
      options = OpenLimitRules.MULTIPLIER_CHOICES,
      selected = multiplier,
      label = { "×${formatMultiplier(it)}".arabicDigits() },
      onSelected = onMultiplier,
    )
  }
  item {
    val context = LocalContext.current
    ChoiceRow(
      title = stringResource(R.string.open_limit_max),
      options = OpenLimitRules.MAX_CHOICES,
      selected = maxSeconds,
      label = { waitText(context, it) },
      onSelected = onMax,
    )
  }
}

/** مفتاح التصعيد التدريجي. */
private fun LazyListScope.openLimitProgressive(progressive: Boolean, onToggle: (Boolean) -> Unit) {
  item {
    SwitchCard(
      icon = Icons.Rounded.TouchApp,
      title = stringResource(R.string.open_limit_progressive_title),
      description = stringResource(R.string.open_limit_progressive_desc),
      checked = progressive,
      onCheckedChange = onToggle,
    )
  }
}

/** معاينة أول ٤ محاولات وملاحظة الإعفاءات. */
private fun LazyListScope.openLimitFootnotes(preview: OpenLimitSettings) {
  item {
    val context = LocalContext.current
    Text(
      text =
        stringResource(
          R.string.open_limit_preview,
          (1..4)
            .map { attempt -> waitText(context, OpenLimitRules.delaySeconds(preview, attempt)) }
            .joinToString(" · "),
        ),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }

  item {
    Text(
      text = stringResource(R.string.open_limit_exempt_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = PauselySpacing.Sm),
    )
  }
}

@Composable
private fun AppLimitRow(
  label: String,
  limit: Int,
  used: Int,
  onLimitChange: (Int) -> Unit,
  onRemove: () -> Unit,
) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Xs),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            stringResource(R.string.open_limit_today_count, used, limit).arabicDigits(),
          style = MaterialTheme.typography.labelSmall,
          color =
            if (used >= limit) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IconButton(
        onClick = { if (limit > OpenLimitRules.MIN_LIMIT) onLimitChange(limit - 1) },
        enabled = limit > OpenLimitRules.MIN_LIMIT,
      ) {
        Icon(
          Icons.Rounded.Remove,
          contentDescription = stringResource(R.string.open_limit_decrease),
        )
      }
      Text(
        text = "$limit".arabicDigits(),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      IconButton(
        onClick = { if (limit < OpenLimitRules.MAX_LIMIT) onLimitChange(limit + 1) },
        enabled = limit < OpenLimitRules.MAX_LIMIT,
      ) {
        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.open_limit_increase))
      }
      IconButton(onClick = onRemove) {
        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.open_limit_remove))
      }
    }
  }
}

@Composable
private fun ChoiceRow(
  title: String,
  options: List<Int>,
  selected: Int,
  label: (Int) -> String,
  onSelected: (Int) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(text = title, style = MaterialTheme.typography.labelLarge)
    Row(
      modifier = Modifier.horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      options.forEach { option ->
        FilterChip(
          selected = option == selected,
          onClick = { onSelected(option) },
          label = { Text(label(option)) },
        )
      }
    }
  }
}

@Composable
private fun ChoiceRow(
  title: String,
  options: List<Double>,
  selected: Double,
  label: (Double) -> String,
  onSelected: (Double) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(text = title, style = MaterialTheme.typography.labelLarge)
    Row(
      modifier = Modifier.horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      options.forEach { option ->
        FilterChip(
          selected = option == selected,
          onClick = { onSelected(option) },
          label = { Text(label(option)) },
        )
      }
    }
  }
}

@Composable
private fun SwitchCard(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
    ) {
      Box(
        modifier =
          Modifier.size(34.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
      }
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      PauselySwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = Modifier.semantics { contentDescription = title },
      )
    }
  }
}

@Composable
private fun AddAppDialog(
  appsRepository: InstalledAppsRepository,
  existing: Set<String>,
  onDismiss: () -> Unit,
  onPick: (InstalledApp) -> Unit,
) {
  val installed by
    produceState<List<InstalledApp>?>(initialValue = null) {
      value = withContext(Dispatchers.IO) { appsRepository.loadBlockableApps() }
    }
  var query by remember { mutableStateOf("") }
  val apps =
    installed
      ?.filter { it.packageName !in existing }
      ?.filter { it.label.contains(query, ignoreCase = true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.open_limit_add_app_dialog)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          singleLine = true,
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          modifier = Modifier.fillMaxWidth(),
        )
        when {
          apps == null ->
            Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(Modifier.size(22.dp))
            }
          apps.isEmpty() ->
            Text(
              text = stringResource(R.string.open_limit_no_apps_found),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          else ->
            LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
              items(apps, key = { it.packageName }) { app ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier =
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onPick(app) },
                ) {
                  Text(text = app.label, style = MaterialTheme.typography.bodyMedium)
                }
              }
            }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.open_limit_close)) }
    },
  )
}

private fun waitText(context: Context, seconds: Int): String =
  if (seconds < 60) context.getString(R.string.open_limit_seconds, seconds).arabicDigits()
  else context.getString(R.string.open_limit_minutes, (seconds + 59) / 60).arabicDigits()

private fun formatMultiplier(value: Double): String =
  if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
