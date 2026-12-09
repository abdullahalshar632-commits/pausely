package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pausely.app.R
import com.pausely.app.data.InstalledApp
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** واجهة بديلة داخل التطبيق: المستخدم يختار الأدوات المفيدة، وإحنا بنعرضها بس. */
@Composable
fun SmartLauncherRoute(onBack: () -> Unit, initialEditing: Boolean = false) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val repository = remember { InstalledAppsRepository(context) }
  val selected by settings.launcherApps.collectAsStateWithLifecycle(emptySet())
  var editing by rememberSaveable { mutableStateOf(initialEditing) }
  var installed by remember { mutableStateOf(emptyList<InstalledApp>()) }
  var loading by remember { mutableStateOf(false) }

  LaunchedEffect(editing) {
    if (!editing) return@LaunchedEffect
    loading = true
    installed =
      withContext(Dispatchers.IO) {
        repository.loadLaunchableApps().filter { it.hasLauncher }
      }
    loading = false
  }

  BackHandler {
    if (editing) editing = false else onBack()
  }

  if (editing) {
    LauncherEditor(
      apps = installed,
      selected = selected,
      loading = loading,
      onToggle = { packageName, checked ->
        settings.toggleLauncherApp(packageName, checked)
      },
      onDone = { editing = false },
    )
  } else {
    LauncherHome(
      selected = selected,
      labels = repository.labelsFor(selected),
      onEdit = { editing = true },
      onBack = onBack,
    )
  }
}

@Composable
private fun LauncherHome(
  selected: Set<String>,
  labels: Map<String, String>,
  onEdit: () -> Unit,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.digital_launcher_title),
      subtitle = stringResource(R.string.digital_launcher_desc),
      backLabel = stringResource(R.string.digital_launcher_back),
      onBack = onBack,
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().padding(top = PauselySpacing.Xxs),
    ) {
      TextButton(onClick = onEdit) {
        Text(stringResource(R.string.digital_launcher_edit))
      }
      Spacer(Modifier.weight(1f))
    }

    if (selected.isEmpty()) {
      LauncherEmptyCard(onEdit = onEdit)
    } else {
      LauncherAppList(selected = selected, labels = labels)
    }
  }
}

/** كارت "لسه مفيش تطبيقات" مع زر الاختيار. */
@Composable
private fun LauncherEmptyCard(onEdit: () -> Unit) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth().padding(top = PauselySpacing.Sm),
  ) {
    Column(
      modifier = Modifier.padding(PauselySpacing.Lg),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      Icon(
        imageVector = Icons.Rounded.Apps,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.size(42.dp),
      )
      Text(
        text = stringResource(R.string.digital_launcher_empty),
        style = MaterialTheme.typography.bodyMedium,
      )
      Button(onClick = onEdit) {
        Text(stringResource(R.string.digital_launcher_choose))
      }
    }
  }
}

/** قائمة تطبيقات المشغّل المختارة، مرتّبة بأسمائها. */
@Composable
private fun ColumnScope.LauncherAppList(selected: Set<String>, labels: Map<String, String>) {
  val context = LocalContext.current
  // رسالة الفشل بتتحسب وقت التركيب عشان تتغير مع لغة الواجهة.
  val launchFailedMessage = stringResource(R.string.digital_launcher_launch_failed)
  LazyColumn(
    modifier = Modifier.weight(1f).padding(top = PauselySpacing.Xs),
    verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
  ) {
    items(selected.sortedBy { labels[it] ?: it }) { packageName ->
      AppLaunchRow(
        packageName = packageName,
        label = labels[packageName] ?: packageName,
        onClick = { launchApp(context, packageName, launchFailedMessage) },
      )
    }
  }
}

/** صف تطبيق في محرّر الاختيار: مربع اختيار واسم. */
@Composable
private fun LauncherEditRow(app: InstalledApp, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
  ) {
    Checkbox(checked = checked, onCheckedChange = onCheckedChange)
    Spacer(Modifier.width(PauselySpacing.Xs))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = app.label,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = app.packageName,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** تشغيل تطبيق، وتوست لو مش موجود أو رفض التشغيل. */
private fun launchApp(context: Context, packageName: String, failedMessage: String) {
  val intent =
    context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  if (intent == null || runCatching { context.startActivity(intent) }.isFailure) {
    Toast.makeText(context, failedMessage, Toast.LENGTH_SHORT).show()
  }
}

@Composable
private fun AppLaunchRow(packageName: String, label: String, onClick: () -> Unit) {
  val context = LocalContext.current
  Surface(
    onClick = onClick,
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
    ) {
      val icon = AppIcons.icon(context, packageName)
      if (icon != null) {
        Image(
          bitmap = icon,
          contentDescription = null,
          modifier = Modifier.size(40.dp).clip(CircleShape),
        )
      } else {
        Box(
          modifier = Modifier.size(40.dp).clip(CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Apps,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
          )
        }
      }
      Spacer(Modifier.width(PauselySpacing.Sm))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = packageName,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun LauncherEditor(
  apps: List<InstalledApp>,
  selected: Set<String>,
  loading: Boolean,
  onToggle: suspend (String, Boolean) -> Unit,
  onDone: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.digital_launcher_pick_title),
      subtitle = stringResource(R.string.digital_launcher_pick_subtitle),
      backLabel = stringResource(R.string.digital_launcher_done),
      onBack = onDone,
    )
    if (loading) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = PauselySpacing.Sm))
      return@Column
    }
    if (apps.isEmpty()) {
      Text(
        text = stringResource(R.string.digital_launcher_no_apps),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = PauselySpacing.Lg),
      )
      return@Column
    }
    LazyColumn(
      modifier = Modifier.weight(1f).padding(top = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
    ) {
      items(apps, key = { it.packageName }) { app ->
        LauncherEditRow(
          app = app,
          checked = app.packageName in selected,
          onCheckedChange = { checked -> scope.launch { onToggle(app.packageName, checked) } },
        )
      }
    }
    Row(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
      Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.digital_launcher_done))
      }
    }
  }
}
