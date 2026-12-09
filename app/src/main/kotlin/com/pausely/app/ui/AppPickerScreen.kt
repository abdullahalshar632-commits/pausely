package com.pausely.app.ui

import com.pausely.app.ui.theme.PauselySpacing
import android.net.VpnService
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.MinTouchTarget
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.R
import com.pausely.app.data.InstalledApp
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.WatchedApp
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.service.DnsFilterService
import com.pausely.app.service.NetBlockService
import com.pausely.app.util.activityOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DEFAULT_LIMIT_MINUTES = 30
private const val TEST_LIMIT_MINUTES = 1

/**
 * يقرأ حد التطبيق: أرقام عربية/فارسية تتحول لاتينية، والفاضي أو غير الصالح
 * يأخذ الحد الافتراضي بدل ما التطبيق يختفي من القائمة بعد الحفظ.
 */
private fun parseLimitMinutes(text: String): Int {
  val ascii =
    text.trim().map { ch ->
      when (ch) {
        in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
        in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
        else -> ch
      }
    }
      .joinToString("")
      .filter { it.isDigit() }
  val value = ascii.toIntOrNull() ?: DEFAULT_LIMIT_MINUTES
  return value.coerceIn(1, 24 * 60)
}

/** رمز نتيجة حوار موافقة VPN (ثابت وصغير — not derived from a string key). */
private const val NET_BLOCK_CONSENT = 1010

/**
 * الاختيار يبدأ من المحفوظ إن وُجد، وإلا يُحدَّد مسبقًا التطبيقات المستهدفة الموجودة على الجهاز (FR-03).
 * القيمة المخزّنة نصية حتى يسمح للمستخدم بالكتابة والمسح بحرية، وتُحوَّل عند الحفظ.
 */
@Composable
fun AppPickerRoute(onDone: () -> Unit) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val advanced = remember { AdvancedProtectionRepository(context) }
  val appsRepository = remember { InstalledAppsRepository(context) }
  val scope = rememberCoroutineScope()

  val installed by
    produceState<List<InstalledApp>?>(null) {
      value = withContext(Dispatchers.IO) { appsRepository.loadLaunchableApps() }
    }
  val saved by produceState<List<WatchedApp>?>(null) { value = settings.watchedApps.first() }
  val netBlocked by
    settings.netBlockedApps.collectAsStateWithLifecycle(initialValue = emptySet())
  val netBlock = rememberNetBlockConsent(context, settings, advanced, scope)

  var selection by remember { mutableStateOf<Map<String, String>?>(null) }
  var query by remember { mutableStateOf("") }

  LaunchedEffect(saved, installed) { selection = initialPickerSelection(selection, saved, installed) }

  BackHandler(onBack = onDone)

  val allApps = installed
  val currentSelection = selection
  AppPickerScreen(
    apps = filterPickerApps(allApps.orEmpty(), query),
    loading = allApps == null || currentSelection == null,
    selection = currentSelection.orEmpty(),
    query = query,
    onQueryChange = { query = it },
    onToggle = { packageName, isSelected ->
      selection = togglePickerApp(selection, packageName, isSelected)
    },
    onLimitChange = { packageName, text ->
      selection = (selection ?: emptyMap()) + (packageName to text)
    },
    netBlocked = netBlocked,
    onNetBlockChange = netBlock::change,
    onBack = onDone,
    onApplyTestLimit = {
      selection = (selection ?: emptyMap()).mapValues { TEST_LIMIT_MINUTES.toString() }
    },
    onSave = {
      // كل تطبيق مختار يتسجل حتى لو الحد فاضي أو مكتوب بأرقام عربية:
      // قبل كده كان بيتحذف بصمت، فيختفي من «المختارة» بعد الحفظ.
      val apps = pickedWatchedApps(selection)
      scope.launch {
        settings.setWatchedApps(apps)
        onDone()
      }
    },
  )

  val waiting = netBlock.conflict
  if (waiting != null) {
    TunnelConflictDialog(
      onDismiss = { netBlock.conflict = null },
      onConfirm = {
        netBlock.conflict = null
        netBlock.request(waiting)
      },
    )
  }
}

/** الاختيار المبدئي: المحفوظ إن وُجد، وإلا التطبيقات المستهدفة بحدّها الافتراضي. */
private fun initialPickerSelection(
  current: Map<String, String>?,
  saved: List<WatchedApp>?,
  installed: List<InstalledApp>?,
): Map<String, String>? {
  if (current != null) return current
  val savedApps = saved ?: return null
  val allApps = installed ?: return null
  return if (savedApps.isEmpty()) {
    allApps
      .filter { it.isTargeted }
      .associate { it.packageName to DEFAULT_LIMIT_MINUTES.toString() }
  } else {
    savedApps.associate { it.packageName to it.limitMinutes.toString() }
  }
}

private fun filterPickerApps(apps: List<InstalledApp>, query: String): List<InstalledApp> =
  apps.filter { app -> query.isBlank() || app.label.contains(query.trim(), ignoreCase = true) }

private fun togglePickerApp(
  selection: Map<String, String>?,
  packageName: String,
  isSelected: Boolean,
): Map<String, String> {
  val current = selection ?: emptyMap()
  return if (isSelected) {
    current + (packageName to (current[packageName] ?: DEFAULT_LIMIT_MINUTES.toString()))
  } else {
    current - packageName
  }
}

private fun pickedWatchedApps(selection: Map<String, String>?): List<WatchedApp> =
  (selection ?: emptyMap()).map { (packageName, text) -> WatchedApp(packageName, parseLimitMinutes(text)) }

/** حوار تعارض النفق: حماية DNS وحجب الشبكة مش بيشتغلوا مع بعض على أندرويد. */
@Composable
private fun TunnelConflictDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.tunnel_conflict_title)) },
    text = { Text(stringResource(R.string.tunnel_conflict_body_netblock)) },
    confirmButton = {
      TextButton(onClick = onConfirm) { Text(stringResource(R.string.tunnel_conflict_confirm)) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.lock_cancel)) }
    },
  )
}

/**
 * موافقة النفق (VPN) الخاصة بحجب الشبكة: طلب، انتظار نتيجة نشاط النظام، ثم حفظ
 * الحجب مع إطفاء علم DNS — نفق واحد بس على أندرويد.
 */
private class NetBlockConsentState(
  private val context: android.content.Context,
  private val settings: SettingsRepository,
  private val advanced: AdvancedProtectionRepository,
  private val scope: kotlinx.coroutines.CoroutineScope,
) {
  var pending by mutableStateOf<String?>(null)
  var conflict by mutableStateOf<String?>(null)

  /** يشغّل حجب الشبكة لتطبيق، ويوقّف حماية DNS الأول لو كانت هي اللي على النفق. */
  fun request(packageName: String) {
    val consent = VpnService.prepare(context)
    if (consent == null) {
      commit(packageName)
      return
    }
    pending = packageName
    // نشاط النظام يرجّع نتيجة عبر startActivityForResult فقط؛ بـ startActivity
    // الحوار كان يظهر ويُغلق فورًا فلا تُمنح الموافقة أبدًا.
    val activity = activityOf(context)
    val started =
      activity != null &&
        runCatching {
            ActivityCompat.startActivityForResult(activity, consent, NET_BLOCK_CONSENT, null)
            true
          }
          .getOrDefault(false)
    if (!started) runCatching { context.startActivity(consent) }
    // لو المستخدم قفل الحوار بدون موافقة، نوضّح له ما حدث بدل مفتاح صامت.
    scope.launch {
      delay(4_000)
      if (pending != null && VpnService.prepare(context) != null) {
        pending = null
        Toast.makeText(context, R.string.net_block_needs_consent, Toast.LENGTH_LONG).show()
      }
    }
  }

  /** بعد موافقة النظام: نحفظ الحجب للتطبيق اللي كان مستني الموافقة. */
  fun resume() {
    val packageName = pending
    if (packageName != null && VpnService.prepare(context) == null) {
      pending = null
      commit(packageName)
    }
  }

  /** مفتاح الحجب في القائمة: إطفاء فوري، أو موافقة نفق، أو تنبيه تعارض. */
  fun change(packageName: String, blocked: Boolean) {
    if (!blocked) {
      scope.launch {
        settings.setNetBlocked(packageName, false)
        NetBlockService.sync(context, settings.netBlockedApps.first())
      }
    } else if (DnsFilterService.isRunning()) {
      // النفق مشغول بحماية DNS: مانوقفها من غير ما نقول.
      conflict = packageName
    } else {
      request(packageName)
    }
  }

  private fun commit(packageName: String) {
    scope.launch {
      settings.setNetBlocked(packageName, true)
      // نفق واحد بس: نطفي علم DNS كمان، وإلا BootReceiver يرجّعه بعد
      // إعادة التشغيل ويقتل حجب الشبكة من غير ما المستخدم يعرف.
      advanced.setDnsProtection(false)
      DnsFilterService.stop(context)
      NetBlockService.sync(context, settings.netBlockedApps.first())
    }
  }
}

@Composable
private fun rememberNetBlockConsent(
  context: android.content.Context,
  settings: SettingsRepository,
  advanced: AdvancedProtectionRepository,
  scope: kotlinx.coroutines.CoroutineScope,
): NetBlockConsentState {
  val state = remember(context) { NetBlockConsentState(context, settings, advanced, scope) }
  // موافقة VPN لمرة واحدة: نفتح نشاط النظام مباشرة ونتحقق عند العودة.
  LifecycleResumeEffect(Unit) {
    state.resume()
    onPauseOrDispose { }
  }
  return state
}

@Composable
internal fun AppPickerScreen(
  apps: List<InstalledApp>,
  loading: Boolean,
  selection: Map<String, String>,
  query: String,
  onQueryChange: (String) -> Unit,
  onToggle: (String, Boolean) -> Unit,
  onLimitChange: (String, String) -> Unit,
  netBlocked: Set<String>,
  onNetBlockChange: (String, Boolean) -> Unit,
  onBack: () -> Unit,
  onApplyTestLimit: () -> Unit,
  onSave: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scheme = MaterialTheme.colorScheme
  AppBackground(modifier = modifier) {
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
      PickerHeader(count = selection.size, onBack = onBack)
      OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        leadingIcon = {
          Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
        },
        placeholder = { Text(stringResource(R.string.picker_search)) },
        singleLine = true,
        shape = RoundedCornerShape(PauselyRadius.Button),
        modifier = Modifier.fillMaxWidth().padding(horizontal = PauselySpacing.Lg),
      )

      Spacer(Modifier.height(PauselySpacing.Sm))

      if (loading) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else {
        PickerList(
          apps = apps,
          selection = selection,
          netBlocked = netBlocked,
          onToggle = onToggle,
          onLimitChange = onLimitChange,
          onNetBlockChange = onNetBlockChange,
          modifier = Modifier.weight(1f),
        )
      }

      Surface(color = scheme.background, modifier = Modifier.fillMaxWidth()) {
        PickerFooter(onApplyTestLimit = onApplyTestLimit, onSave = onSave)
      }
    }
  }
}

/** رأس الشاشة: الرجوع، والعنوان، وعدد المختار. */
@Composable
private fun PickerHeader(count: Int, onBack: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(horizontal = PauselySpacing.Lg, vertical = 14.dp),
  ) {
    FilledIconButton(
      onClick = onBack,
      shape = CircleShape,
      colors =
        IconButtonDefaults.filledIconButtonColors(
          containerColor = scheme.surfaceContainerHigh,
          contentColor = scheme.onSurface,
        ),
      modifier = Modifier.size(MinTouchTarget),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = stringResource(R.string.onboarding_back),
        modifier = Modifier.size(18.dp),
      )
    }
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(text = stringResource(R.string.picker_title), style = MaterialTheme.typography.titleLarge)
      Text(
        text = stringResource(R.string.picker_selected_count, count),
        style = MaterialTheme.typography.labelSmall,
        color = scheme.onSurfaceVariant,
      )
    }
  }
}

/** قائمة التطبيقات القابلة للاختيار. */
@Composable
private fun PickerList(
  apps: List<InstalledApp>,
  selection: Map<String, String>,
  netBlocked: Set<String>,
  onToggle: (String, Boolean) -> Unit,
  onLimitChange: (String, String) -> Unit,
  onNetBlockChange: (String, Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    contentPadding =
      androidx.compose.foundation.layout.PaddingValues(
        start = PauselySpacing.Lg,
        end = PauselySpacing.Lg,
        bottom = 84.dp,
      ),
  ) {
    items(apps, key = { it.packageName }) { app ->
      AppRow(
        app = app,
        limitText = selection[app.packageName],
        netBlocked = app.packageName in netBlocked,
        onToggle = { selected -> onToggle(app.packageName, selected) },
        onLimitChange = { text -> onLimitChange(app.packageName, text) },
        onNetBlockChange = { blocked -> onNetBlockChange(app.packageName, blocked) },
      )
    }
  }
}

/** شريط الحفظ تحت الشاشة. */
@Composable
private fun PickerFooter(onApplyTestLimit: () -> Unit, onSave: () -> Unit) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(horizontal = PauselySpacing.Lg, vertical = PauselySpacing.Sm),
  ) {
    TextButton(onClick = onApplyTestLimit) {
      Text(stringResource(R.string.picker_test_limit), style = MaterialTheme.typography.labelLarge)
    }
    Button(
      onClick = onSave,
      shape = RoundedCornerShape(PauselyRadius.Button),
      modifier = Modifier.weight(1f).heightIn(min = 50.dp),
    ) {
      Text(stringResource(R.string.picker_save), style = MaterialTheme.typography.titleSmall)
    }
  }
}

@Composable
private fun AppRow(
  app: InstalledApp,
  limitText: String?,
  netBlocked: Boolean,
  onToggle: (Boolean) -> Unit,
  onLimitChange: (String) -> Unit,
  onNetBlockChange: (Boolean) -> Unit,
) {
  val context = LocalContext.current
  val scheme = MaterialTheme.colorScheme
  val selected = limitText != null
  val icon = remember(app.packageName) { AppIcons.icon(context, app.packageName) }

  Surface(
    shape = RoundedCornerShape(PauselyRadius.Card),
    color = if (selected) scheme.primaryContainer.copy(alpha = 0.40f) else scheme.surfaceContainerLow,
    border = BorderStroke(
      1.dp,
      if (selected) scheme.primary.copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.4f),
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier.fillMaxWidth().clickable { onToggle(!selected) }
            .padding(horizontal = PauselySpacing.Sm, vertical = 10.dp),
      ) {
        AppThumbnail(icon = icon, fallback = app.label, size = 40)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(text = app.label, style = MaterialTheme.typography.bodyLarge)
          if (app.isTargeted) {
            Text(
              text = stringResource(R.string.picker_targeted),
              style = MaterialTheme.typography.labelSmall,
              color = scheme.primary,
            )
          }
        }
        SelectionDot(selected = selected, size = 24.dp)
      }

      if (selected) {
        AppRowOptions(
          limitText = limitText,
          netBlocked = netBlocked,
          onLimitChange = onLimitChange,
          onNetBlockChange = onNetBlockChange,
        )
      }
    }
  }
}

/** الحد اليومي، ومفتاح حجب الشبكة للتطبيق المختار. */
@Composable
private fun AppRowOptions(
  limitText: String?,
  netBlocked: Boolean,
  onLimitChange: (String) -> Unit,
  onNetBlockChange: (Boolean) -> Unit,
) {
  val scheme = MaterialTheme.colorScheme
  Row(
    verticalAlignment = Alignment.Bottom,
    modifier =
      Modifier.fillMaxWidth()
        .padding(start = 62.dp, end = PauselySpacing.Sm, bottom = PauselySpacing.Sm),
  ) {
    Column {
      Text(
        text = stringResource(R.string.picker_limit_label),
        style = MaterialTheme.typography.labelSmall,
        color = scheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(PauselySpacing.Xxs))
      OutlinedTextField(
        value = limitText.orEmpty(),
        onValueChange = onLimitChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(PauselyRadius.Chip),
        textStyle = MaterialTheme.typography.titleMedium,
        modifier = Modifier.width(110.dp),
      )
    }
    Spacer(Modifier.weight(1f))
    Column(horizontalAlignment = Alignment.End) {
      Text(
        text = stringResource(R.string.net_block_label),
        style = MaterialTheme.typography.labelSmall,
        color = scheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(PauselySpacing.Xxs))
      PauselySwitch(checked = netBlocked, onCheckedChange = onNetBlockChange)
    }
  }
}
