package com.pausely.app.ui
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.ui.semantics.contentDescription
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import android.content.Context
import com.pausely.app.data.HobbyCatalog
import com.pausely.app.data.UsefulActivity
import java.util.Locale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** بدائل اليوم: اللي اختارها من شاشة الاحتكاك، وتأكيد إنه خلّصها. */
@Composable
internal fun ActivitiesCard(
  activities: List<UsefulActivity>,
  onMarkDone: (String) -> Unit,
  onLogActivity: () -> Unit,
  onEditHobbies: () -> Unit,
  onClose: (() -> Unit)? = null,
) {
  val pending = activities.filterNot { it.completed }
  val completed = activities.filter { it.completed }
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Button),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
      Text(
        text = stringResource(R.string.alternatives_card_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(R.string.alternatives_card_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (activities.isEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text(
          text = stringResource(R.string.alternatives_empty),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      ActivityRows(pending = pending, completed = completed, onMarkDone = onMarkDone)
      Spacer(Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
        OutlinedButton(onClick = onLogActivity, modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.alternatives_log_action),
            style = MaterialTheme.typography.labelMedium,
          )
        }
        OutlinedButton(onClick = onEditHobbies, modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.hobbies_title),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
      onClose?.let { close ->
        TextButton(onClick = close, modifier = Modifier.fillMaxWidth()) {
          Text(
            text = stringResource(R.string.hobbies_close),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }
  }
}

/** حوار اختيار نشاط عمله فعلًا (تسجيل مباشر كمكتمل). */
@Composable
internal fun ActivityPickerDialog(
  options: List<String>,
  onPick: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.alternatives_pick_title)) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        options.forEach { name ->
          OutlinedButton(onClick = { onPick(name) }, modifier = Modifier.fillMaxWidth()) {
            Text(text = name)
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.alternatives_close)) }
    },
  )
}

/** تعديل الهوايات من الشاشة الرئيسية (المستخدم اللي خلّص الإعداد قبل الميزة). */
@Composable
internal fun HobbiesDialog(
  current: List<String>,
  onSave: (List<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val selected = remember(current) { mutableStateOf(current.toList()) }
  var custom by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.hobbies_title)) },
    text = {
      HobbiesEditor(
        context = context,
        selected = selected.value,
        onSelectedChange = { selected.value = it },
        custom = custom,
        onCustomChange = { custom = it },
      )
    },
    confirmButton = {
      TextButton(onClick = { onSave(selected.value) }) {
        Text(stringResource(R.string.hobbies_save))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.lock_cancel)) }
    },
  )
}

/** جسم حوار الهوايات: التلميح، الجاهزة، الإضافة بالكتابة، وحذف الحرة. */
@Composable
private fun HobbiesEditor(
  context: Context,
  selected: List<String>,
  onSelectedChange: (List<String>) -> Unit,
  custom: String,
  onCustomChange: (String) -> Unit,
) {
  Column(
    modifier = Modifier.verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
  ) {
    Text(
      text = stringResource(R.string.hobbies_hint),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    HobbyPresets(
      context = context,
      selected = selected,
      onToggle = { key ->
        onSelectedChange(if (key in selected) selected - key else selected + key)
      },
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      OutlinedTextField(
        value = custom,
        onValueChange = { onCustomChange(it.take(40)) },
        label = { Text(stringResource(R.string.hobbies_add_label)) },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      Button(
        onClick = {
          val added = custom.trim()
          if (added.isNotEmpty()) onSelectedChange(selected + added)
          onCustomChange("")
        },
        enabled = custom.isNotBlank(),
      ) { Text(stringResource(R.string.hobbies_add_action)) }
    }
    // الهوايات الحره بس هى اللي بتتعرض كنص زي ما المستخدم كتبه.
    selected.filter { name -> !HobbyCatalog.isPreset(name) }.forEach { name ->
      OutlinedButton(
        onClick = { onSelectedChange(selected - name) },
        modifier = Modifier.fillMaxWidth(),
      ) { Text("✓ $name") }
    }
  }
}

@Composable
internal fun AllAppsTab(
  rows: List<OtherAppUsage>,
  mobileAccess: Boolean,
  onRequestMobilePermission: () -> Unit,
  networkAvailable: Boolean = true,
  loading: Boolean = false,
) {
  if (rows.isEmpty() && loading) {
    LoadingHint()
    return
  }
  if (rows.isEmpty()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = stringResource(R.string.home_all_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    return
  }

  val totalWifi = rows.sumOf { it.wifiBytes }
  val totalMobile = rows.sumOf { it.mobileBytes }
  val totalRecent = rows.sumOf { it.recentWifiBytes + it.recentMobileBytes }
  val hasSplit = totalWifi + totalMobile > 0

  Column(verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
    NetSummaryCard(
      totalWifi = totalWifi,
      totalMobile = totalMobile,
      totalRecent = totalRecent,
      hasSplit = hasSplit,
      networkAvailable = networkAvailable,
      mobileAccess = mobileAccess,
    )
    Text(
      text = stringResource(R.string.home_all_note),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 2.dp),
    )
    if (!mobileAccess) {
      OutlinedButton(onClick = onRequestMobilePermission, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.net_allow_mobile))
      }
    }
    rows.forEach { row -> OtherAppRow(row = row) }
  }
}

/** صورة التطبيق المصغّرة، وبالحرف الأول لو تعذّر الحصول على الأيقونة. */
@Composable
internal fun AppThumbnail(icon: ImageBitmap?, fallback: String, size: Int = 44) {
  val shape = RoundedCornerShape(size.dp / 3)
  if (icon != null) {
    Image(
      bitmap = icon,
      contentDescription = null,
      contentScale = ContentScale.Fit,
      modifier = Modifier.size(size.dp).clip(shape),
    )
  } else {
    Box(
      modifier =
        Modifier.size(size.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = fallback.take(1),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
internal fun bytesText(bytes: Long): String =
  when {
    bytes >= 1_000_000_000L ->
      stringResource(R.string.bytes_gb, oneDecimal(bytes / 1_000_000_000.0))
    bytes >= 1_000_000L -> stringResource(R.string.bytes_mb, oneDecimal(bytes / 1_000_000.0))
    bytes >= 1_000L ->
      stringResource(R.string.bytes_kb, String.format(Locale.US, "%.0f", bytes / 1_000.0))
    else -> stringResource(R.string.bytes_b, bytes.toInt()).arabicDigits()
  }

/** ٤٥ دقيقة، أو ٢ س ٥ د للفترات الطويلة. */
@Composable
internal fun durationText(minutes: Int): String =
  if (minutes < 60) stringResource(R.string.duration_minutes, minutes)
  else stringResource(R.string.duration_hours_minutes, minutes / 60, minutes % 60)

/** صفوف البدائل: اللي لسه، وبعدهم اللي خلّصه — بقرار واحد لكل صف. */
@Composable
private fun ActivityRows(
  pending: List<UsefulActivity>,
  completed: List<UsefulActivity>,
  onMarkDone: (String) -> Unit,
) {
  pending.forEach { activity ->
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text(
        text = activity.name,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.weight(1f),
      )
      TextButton(onClick = { onMarkDone(activity.name) }) {
        Text(stringResource(R.string.alternatives_mark_done))
      }
    }
  }
  completed.forEach { activity ->
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text(
        text = activity.name,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
      )
      CheckStroke(
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(13.dp),
      )
      Spacer(Modifier.width(5.dp))
      Text(
        text = stringResource(R.string.alternatives_done_label),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

/** أزرار الهوايات الجاهزة: المفتاح مستقر في التخزين، والعرض بلغة الواجهة. */
@Composable
private fun HobbyPresets(
  context: Context,
  selected: List<String>,
  onToggle: (String) -> Unit,
) {
  HOBBY_PRESETS.forEach { res ->
    val label = stringResource(res)
    val key = HobbyCatalog.key(context, res)
    val isOn = key in selected
    OutlinedButton(
      onClick = { onToggle(key) },
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(text = (if (isOn) "✓ " else "") + label)
    }
  }
}

/**
 * ملخص نت اليوم: wifi/موبايل، أو آخر ٢٤ ساعة لو مفيش استهلاك من نص الليل،
 * أو توضيح إن الجهاز نفسه مش بيسجّل شبكة — بدل صفر صامت.
 */
@Composable
private fun NetSummaryCard(
  totalWifi: Long,
  totalMobile: Long,
  totalRecent: Long,
  hasSplit: Boolean,
  networkAvailable: Boolean,
  mobileAccess: Boolean,
) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
    ) {
      Text(
        text = stringResource(R.string.net_summary_title),
        style = MaterialTheme.typography.titleSmall,
      )
      Text(
        text =
          when {
            hasSplit -> netSummary(totalWifi, totalMobile, 0L, 0L)
            totalRecent > 0 ->
              stringResource(R.string.net_summary_no_today, bytesText(totalRecent))
            networkAvailable -> stringResource(R.string.net_summary_empty)
            // الجهاز نفسه مش بيسجّل شبكة لأي تطبيق.
            else -> stringResource(R.string.net_unavailable_hint)
          },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!mobileAccess) {
        Text(
          text = stringResource(R.string.net_summary_mobile_hint),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
