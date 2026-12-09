package com.pausely.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.data.AlternativesRepository
import com.pausely.app.data.FocusRepository
import com.pausely.app.data.HobbyCatalog
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.RecoveryScore
import com.pausely.app.data.ScreenTimeInsightsRepository
import com.pausely.app.data.UsefulActivities
import com.pausely.app.data.UsefulActivity
import androidx.core.content.ContextCompat
import com.pausely.app.data.NetworkUsageRepository
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.AppLocale
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.SiteUsageRepository
import com.pausely.app.data.UsageLimitRules
import com.pausely.app.data.UsageRepository
import com.pausely.app.service.SiteCategorizer
import com.pausely.app.service.BrowserWatchService
import com.pausely.app.service.DetoxDnd
import com.pausely.app.util.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.withContext

/** تبويب المواقع: مواقع النهارده + قائمة حجب يضيفها المستخدم بنفسه. */
@Composable
internal fun SitesTab(
  rows: List<SiteUsageRow>,
  serviceEnabled: Boolean,
  onEnableService: () -> Unit,
  blockEnabled: Boolean,
  onToggleBlock: () -> Unit,
  userSites: Set<String>,
  onAddSite: (String) -> Unit,
  onRemoveSite: (String) -> Unit,
) {
  val context = LocalContext.current
  var siteDialogOpen by remember { mutableStateOf(false) }
  var siteInput by remember { mutableStateOf("") }
  var siteInvalid by remember { mutableStateOf(false) }
  // بدون استثناء البطارية سامسونج بتقتل خدمة الوصول، فتتوقف المواقع عن التسجيل.
  val batteryExempt = remember(context) { Permissions.hasBatteryExemption(context) }

  // التبويب كله يتمرر: قائمة المواقع بتيجي بعد كروت الحجب/الإضافة، ولو الشاشة
  // قصيرة أو المواقع كتير كانت الصفوف تطلع تحت الشاشة ومفيش طريقة توصلها.
  Column(modifier = Modifier.fillMaxWidth()) {
    SitesNote()

    // حجب المواقع المخلة: الإيقاف يحتاج رقمًا سريًا/بصمة حتى لا يُلغى بضغطة عابرة.
    SitesBlockCard(blockEnabled = blockEnabled, onToggleBlock = onToggleBlock)
    Spacer(Modifier.height(PauselySpacing.Xs))

    // إضافة موقع بالرابط: يتخزن كـ نطاق نقي، ويتحجب زي القائمة الجاهزة،
    // وبيقدر المستخدم يشيله بأي وقت من نفس المكان. الحقل في حوار لأن الكيبورد
    // كان بيضغط محتوى التبويب ويخفي زر الإضافة نفسه.
    SitesUserListCard(
      userSites = userSites,
      onOpenAdd = { siteDialogOpen = true },
      onRemoveSite = onRemoveSite,
    )
    Spacer(Modifier.height(PauselySpacing.Xs))

    SitesServiceRow(
      serviceEnabled = serviceEnabled,
      batteryExempt = batteryExempt,
      onOpenBatteryExemption = { Permissions.openBatteryExemptionSettings(context) },
      onEnableService = onEnableService,
    )
    Spacer(Modifier.height(PauselySpacing.Xs))
    SitesTodayHeader()
    SitesAddDialogBlock(
      open = siteDialogOpen,
      value = siteInput,
      invalid = siteInvalid,
      onValueChange = {
        siteInput = it
        siteInvalid = false
      },
      onDismiss = {
        siteDialogOpen = false
        siteInput = ""
        siteInvalid = false
      },
      onConfirm = {
        val host = SettingsRepository.normalizeSite(siteInput)
        if (host == null) {
          siteInvalid = true
        } else {
          onAddSite(host)
          siteDialogOpen = false
          siteInput = ""
          siteInvalid = false
        }
      },
    )
    SitesRowsList(rows)
  }
}

/** سطر شرح التبويب في أول الصفحة. */
@Composable
private fun SitesNote() {
  Text(
    text = stringResource(R.string.sites_note),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  Spacer(Modifier.height(PauselySpacing.Xs))
}

/** عنوان «النهارده» وملاحظة تقدير الشبكة. */
@Composable
private fun SitesTodayHeader() {
  Text(
    text = stringResource(R.string.sites_today_title),
    style = MaterialTheme.typography.titleSmall,
  )
  Text(
    text = stringResource(R.string.sites_net_note),
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  Spacer(Modifier.height(6.dp))
}

/** إظهار حوار إضافة الموقع لما يكون مفتوح. */
@Composable
private fun SitesAddDialogBlock(
  open: Boolean,
  value: String,
  invalid: Boolean,
  onValueChange: (String) -> Unit,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  if (open) {
    AddSiteDialog(
      value = value,
      invalid = invalid,
      onValueChange = onValueChange,
      onDismiss = onDismiss,
      onConfirm = onConfirm,
    )
  }
}

/** قائمة المواقع النهاردة أو رسالة «مفيش بيانات». */
@Composable
private fun SitesRowsList(rows: List<SiteUsageRow>) {
  if (rows.isEmpty()) {
    Text(
      text = stringResource(R.string.sites_empty),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth().padding(vertical = PauselySpacing.Xl),
    )
  } else {
    // صفوف عادية جوه العمود القابل للتمرير: LazyColumn بلا وزن كان بياخد ارتفاعه
    // الكامل ويدفع باقي الصفحة تحت الشاشة، فما كانش ينفع تشوف المواقع ولا تتمرر.
    rows.forEach { row ->
      SiteUsageRowCard(row)
      Spacer(Modifier.height(PauselySpacing.Xs))
    }
  }
}

/** حوار إضافة موقع: النطاق يتخزن نقيًا (بلا https أو مسار). */
@Composable
internal fun AddSiteDialog(
  value: String,
  invalid: Boolean,
  onValueChange: (String) -> Unit,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.sites_add_title)) },
    text = {
      Column {
        OutlinedTextField(
          value = value,
          onValueChange = onValueChange,
          singleLine = true,
          placeholder = { Text(stringResource(R.string.sites_add_hint)) },
        )
        if (invalid) {
          Spacer(Modifier.height(6.dp))
          Text(
            text = stringResource(R.string.sites_add_invalid),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onConfirm) { Text(stringResource(R.string.sites_add_action)) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.sites_cancel)) }
    },
  )
}

/** سطر الشبكة: الأجزاء غير الصفرية فقط، وإلا سطر فارغ لا يُعرض. */
@Composable
internal fun netSummary(
  wifiBytes: Long,
  mobileBytes: Long,
  recentWifiBytes: Long = 0L,
  recentMobileBytes: Long = 0L,
): String {
  val parts = buildList {
    if (wifiBytes > 0) add(stringResource(R.string.net_wifi, bytesText(wifiBytes)))
    if (mobileBytes > 0) add(stringResource(R.string.net_mobile, bytesText(mobileBytes)))
  }
  if (parts.isNotEmpty()) return parts.joinToString(" · ")

  // مفيش استهلاك من نص الليل: نعرض آخر ٢٤ ساعة بدل صفر مضلِّل.
  val recent = buildList {
    if (recentWifiBytes > 0) add(stringResource(R.string.net_wifi, bytesText(recentWifiBytes)))
    if (recentMobileBytes > 0) add(stringResource(R.string.net_mobile, bytesText(recentMobileBytes)))
  }
  return if (recent.isNotEmpty()) {
    stringResource(R.string.net_recent, recent.joinToString(" · "))
  } else {
    ""
  }
}

/** رقم عشري واحد بفاصل اللغة الحالية: ٥٨٫٤ في العربي و58.4 في الإنجليزي. */
internal fun oneDecimal(value: Double): String {
  val format = java.text.NumberFormat.getNumberInstance(com.pausely.app.data.AppLocale.current.locale)
  format.maximumFractionDigits = 1
  format.minimumFractionDigits = 1
  return format.format(value)
}

/** زيارة أقصر من دقيقة تُعرض «أقل من دقيقة» بدل صفر. */
@Composable
internal fun siteDurationText(millis: Long): String {
  val minutes = (millis / 60_000L).toInt()
  return if (minutes < 1) stringResource(R.string.duration_less_than_minute)
  else durationText(minutes)
}

/** بطاقة التقسيم: الإجمالي + شريط ملوّن + ثلاث خانات مختصرة. */
@Composable
internal fun BreakdownCard(
  breakdown: UsageRepository.SessionBreakdown,
  totalMinutes: Int,
) {
  val scheme = MaterialTheme.colorScheme
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(R.string.home_total_today),
        style = MaterialTheme.typography.labelMedium,
        color = scheme.onSurfaceVariant,
      )
      Text(
        text = durationText(totalMinutes),
        style = MaterialTheme.typography.headlineMedium,
      )

      BreakdownBar(breakdown = breakdown)
      BreakdownLegends(breakdown = breakdown)
    }
  }
}

@Composable
internal fun BreakdownLegend(
  color: Color,
  title: String,
  minutes: Int,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(7.dp).clip(CircleShape).background(color))
      Spacer(Modifier.width(5.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
    Spacer(Modifier.height(2.dp))
    Text(text = durationText(minutes), style = MaterialTheme.typography.titleSmall)
  }
}

@Composable
internal fun WatchedRowCard(row: WatchedUsage, modifier: Modifier = Modifier) {
  val progress by animateFloatAsState(targetValue = row.progress, label = "progress")
  val scheme = MaterialTheme.colorScheme
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        AppThumbnail(icon = row.icon, fallback = row.label)
        Spacer(Modifier.width(PauselySpacing.Sm))
        Column(modifier = Modifier.weight(1f)) {
          Text(text = row.label, style = MaterialTheme.typography.titleSmall)
          Spacer(Modifier.height(2.dp))
          Text(
            text = stringResource(R.string.usage_format, row.usedMinutes, row.limitMinutes),
            style = MaterialTheme.typography.labelSmall,
            color = if (row.isOverLimit) scheme.error else scheme.onSurfaceVariant,
          )
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (row.isOverLimit) scheme.errorContainer else scheme.primaryContainer,
        ) {
          Text(
            text =
              if (row.isOverLimit) stringResource(R.string.usage_over_limit)
              else stringResource(R.string.percent_value, (row.progress * 100).toInt()),
            style = MaterialTheme.typography.labelSmall,
            color = if (row.isOverLimit) scheme.onErrorContainer else scheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = PauselySpacing.Xs, vertical = PauselySpacing.Xxs),
          )
        }
      }
      Spacer(Modifier.height(9.dp))
      Box(
        modifier =
          Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
            .background(scheme.surfaceContainerHighest)
      ) {
        if (progress > 0f) {
          Box(
            modifier =
              Modifier.fillMaxHeight().fillMaxWidth(progress)
                .align(Alignment.CenterStart)
                .background(if (row.isOverLimit) scheme.error else scheme.primary)
          )
        }
      }
    }
  }
}

/** صف صغير في قائمة مختصرة: أيقونة + اسم + سهم، من غير كارت كبير لكل ميزة. */
@Composable
internal fun CompactToolRow(
  icon: ImageVector,
  tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  label: String,
  onClick: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier =
      Modifier.fillMaxWidth().clickable(onClick = onClick).padding(
        horizontal = PauselySpacing.Sm,
        vertical = PauselySpacing.Xs,
      ),
  ) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(PauselySpacing.Xs))
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = "←",
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
internal fun CompactToolRowDivider() {
  Box(
    Modifier.fillMaxWidth().padding(start = PauselySpacing.Xxxl, end = PauselySpacing.Sm).height(1.dp)
      .background(MaterialTheme.colorScheme.outlineVariant)
  )
}

@Composable
internal fun OtherAppRow(row: OtherAppUsage, modifier: Modifier = Modifier) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth(), colors = CardDefaults.cardColors(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
      AppThumbnail(icon = row.icon, fallback = row.label, size = 36)
      Spacer(Modifier.width(PauselySpacing.Sm))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = row.label, style = MaterialTheme.typography.bodyLarge)
        val network =
          netSummary(row.wifiBytes, row.mobileBytes, row.recentWifiBytes, row.recentMobileBytes)
        if (network.isNotEmpty()) {
          Text(
            text = network,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Text(
        text = durationText(row.usedMinutes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** كارت حجب المواقع المخلة وتشغيله/إيقافه. */
@Composable
private fun SitesBlockCard(blockEnabled: Boolean, onToggleBlock: () -> Unit) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Xs),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.block_toggle_label),
          style = MaterialTheme.typography.bodyLarge,
        )
        Text(
          text =
            stringResource(
              if (blockEnabled) R.string.block_toggle_on else R.string.block_toggle_off
            ),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      PauselySwitch(checked = blockEnabled, onCheckedChange = { onToggleBlock() })
    }
  }
}

/** المواقع اللي ضافها المستخدم بنفسه، مع حذف لكل واحد. */
@Composable
private fun SitesUserListCard(
  userSites: Set<String>,
  onOpenAdd: () -> Unit,
  onRemoveSite: (String) -> Unit,
) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = stringResource(R.string.sites_add_title),
          style = MaterialTheme.typography.labelLarge,
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onOpenAdd) {
          Text(stringResource(R.string.sites_add_action))
        }
      }
      if (userSites.isEmpty()) {
        Text(
          text = stringResource(R.string.sites_add_empty),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        userSites.sorted().forEach { site ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = site,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onRemoveSite(site) }) {
              Text(stringResource(R.string.sites_remove))
            }
          }
        }
      }
    }
  }
}

/** سطر حالة خدمة المواقع: شغالة (مع استثناء البطارية) أو زرار التفعيل. */
@Composable
private fun SitesServiceRow(
  serviceEnabled: Boolean,
  batteryExempt: Boolean,
  onOpenBatteryExemption: () -> Unit,
  onEnableService: () -> Unit,
) {
  if (serviceEnabled) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = stringResource(R.string.sites_service_on),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.weight(1f),
      )
      if (!batteryExempt) {
        TextButton(onClick = onOpenBatteryExemption) {
          Text(
            text = stringResource(R.string.sites_battery_action),
            style = MaterialTheme.typography.labelSmall,
          )
        }
      }
    }
  } else {
    Button(onClick = onEnableService) { Text(stringResource(R.string.sites_enable)) }
  }
}

/** صف موقع: النطاق، تصنيفه، ومدة الاستخدام مع تقدير الشبكة. */
@Composable
private fun SiteUsageRowCard(row: SiteUsageRow) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = row.domain, style = MaterialTheme.typography.bodyLarge)
        // تصنيف الموقع: المستخدم يعرف الفئة اللي بيتفرج عليها قبل ما يحجبها.
        Text(
          text = stringResource(SiteCategorizer.of(row.domain).labelRes),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = siteDurationText(row.millis),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (row.estimatedBytes > 0) {
          Text(
            text = stringResource(
              R.string.sites_net_estimate,
              bytesText(row.estimatedBytes),
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

/** شريط التقسيم الملوّن: قصير/متوسط/طويل بنسب الوقت. */
@Composable
private fun BreakdownBar(breakdown: UsageRepository.SessionBreakdown) {
  val scheme = MaterialTheme.colorScheme
  if (breakdown.totalMillis <= 0) {
    Box(
      Modifier.fillMaxWidth().height(10.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(scheme.surfaceContainerHighest)
    )
  } else {
    Row(modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp))) {
      if (breakdown.shortMillis > 0) {
        Box(
          Modifier.weight(breakdown.shortMillis.toFloat()).fillMaxHeight()
            .background(MaterialTheme.colorScheme.primary)
        )
      }
      if (breakdown.mediumMillis > 0) {
        Box(
          Modifier.weight(breakdown.mediumMillis.toFloat()).fillMaxHeight()
            .background(MaterialTheme.colorScheme.secondary)
        )
      }
      if (breakdown.longMillis > 0) {
        Box(
          Modifier.weight(breakdown.longMillis.toFloat()).fillMaxHeight()
            .background(MaterialTheme.colorScheme.tertiary)
        )
      }
    }
  }
}

/** ثلاث خانات التقسيم تحت الشريط. */
@Composable
private fun BreakdownLegends(breakdown: UsageRepository.SessionBreakdown) {
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    BreakdownLegend(
      color = MaterialTheme.colorScheme.primary,
      title = stringResource(R.string.bucket_short),
      minutes = (breakdown.shortMillis / 60_000L).toInt(),
      modifier = Modifier.weight(1f),
    )
    BreakdownLegend(
      color = MaterialTheme.colorScheme.secondary,
      title = stringResource(R.string.bucket_medium),
      minutes = (breakdown.mediumMillis / 60_000L).toInt(),
      modifier = Modifier.weight(1f),
    )
    BreakdownLegend(
      color = MaterialTheme.colorScheme.tertiary,
      title = stringResource(R.string.bucket_long),
      minutes = (breakdown.longMillis / 60_000L).toInt(),
      modifier = Modifier.weight(1f),
    )
  }
}
