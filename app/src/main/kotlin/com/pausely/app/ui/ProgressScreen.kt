package com.pausely.app.ui

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import android.widget.Toast
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.FileProvider
import com.pausely.app.data.ComplianceStats
import com.pausely.app.data.FrictionLogCsv
import com.pausely.app.data.FrictionLogRepository
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.ProgressRepository
import com.pausely.app.data.ProgressRepository.Metric
import com.pausely.app.data.WeeklyLetter
import com.pausely.app.util.Permissions
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import java.io.File
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PROGRESS_DATE = DateTimeFormatter.ofPattern("d/M/yyyy")

@Composable
fun ProgressRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { ProgressRepository(context) }
  val frictionLog = remember { FrictionLogRepository(context) }
  val apps = remember { InstalledAppsRepository(context) }
  var snapshot by remember { mutableStateOf<ProgressRepository.Snapshot?>(null) }
  var compliance by remember { mutableStateOf<ComplianceStats?>(null) }
  var topAppLabel by remember { mutableStateOf<String?>(null) }
  var loading by remember { mutableStateOf(true) }
  val shareChooser = stringResource(R.string.weekly_letter_share_chooser)
  val exportChooser = stringResource(R.string.friction_export_chooser)
  val scope = rememberCoroutineScope()

  LaunchedEffect(Unit) {
    snapshot = withContext(Dispatchers.IO) { repository.load() }
    val week = withContext(Dispatchers.IO) { frictionLog.week() }
    compliance = week
    topAppLabel =
      week.topApp?.let { app ->
        withContext(Dispatchers.IO) { apps.labelsFor(listOf(app.packageName))[app.packageName] }
      }
    loading = false
  }

  ProgressScreen(
    snapshot = snapshot,
    compliance = compliance,
    topAppLabel = topAppLabel,
    loading = loading,
    onBack = onBack,
    onOpenUsage = { Permissions.openUsageAccessSettings(context) },
    onShareWeek = {
      compliance?.let { stats -> shareWeeklyLetter(context, stats, topAppLabel, shareChooser) }
    },
    onExportLog = { scope.launch { shareFrictionLog(context, frictionLog, exportChooser) } },
  )
}

/** خطاب الأسبوع كنص جاهز للمشاركة. */
private fun shareWeeklyLetter(
  context: Context,
  stats: ComplianceStats,
  topAppLabel: String?,
  chooser: String,
) {
  val text = WeeklyLetter.build(context, stats, topAppLabel)
  val send =
    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
  context.startActivity(Intent.createChooser(send, chooser))
}

/** ملف CSV لأحداث سجل الاحتكاك، بيتفتح في شيت المشاركة. */
private suspend fun shareFrictionLog(
  context: Context,
  frictionLog: FrictionLogRepository,
  chooser: String,
) {
  val events = withContext(Dispatchers.IO) { frictionLog.recent() }
  if (events.isEmpty()) {
    Toast.makeText(context, R.string.friction_export_empty, Toast.LENGTH_SHORT).show()
    return
  }
  val file =
    withContext(Dispatchers.IO) {
      File(context.cacheDir, "pausely-friction-${LocalDate.now()}.csv")
        .apply { writeText(FrictionLogCsv.build(events)) }
    }
  val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
  val send = Intent(Intent.ACTION_SEND).setType("text/csv")
  send.putExtra(Intent.EXTRA_STREAM, uri)
  send.putExtra(Intent.EXTRA_SUBJECT, file.name)
  // بعض تطبيقات المشاركة بتتجاهل المنحة على EXTRA_STREAM وبتقرأ الـClipData
  // بس، فالشيت كان بيطلع من غير الملف. بنحط الـURI في الاتنين.
  send.setClipData(ClipData.newRawUri(file.name, uri))
  send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  context.startActivity(Intent.createChooser(send, chooser))
}

/** نفس authority المعلن في AndroidManifest (FileProvider). */
private const val AUTHORITY_SUFFIX = ".files"

/**
 * لوحة التقدم العلمي. الأرقام كلها متوسطات يومية على ٧ أيام، والمقارنة
 * الأساسية هي أول ٧ أيام مقابل آخر ٧ أيام عند محطة ٣٠/٦٠/٩٠.
 */
@Composable
internal fun ProgressScreen(
  snapshot: ProgressRepository.Snapshot?,
  loading: Boolean,
  onBack: () -> Unit,
  onOpenUsage: () -> Unit = {},
  compliance: ComplianceStats? = null,
  topAppLabel: String? = null,
  onShareWeek: () -> Unit = {},
  onExportLog: () -> Unit = {},
) {
  val data = snapshot
  var selectedMetric by remember { mutableStateOf(Metric.ScreenTime) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .safeDrawingPadding()
      .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.progress_title),
      subtitle = stringResource(R.string.progress_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    if (loading || data == null) {
      LoadingHint()
      return@Column
    }

    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(top = PauselySpacing.Sm, bottom = 22.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item(key = "coverage") { CoverageCard(data, onOpenUsage) }
      item(key = "compliance") {
        ComplianceCard(compliance, topAppLabel, onShareWeek, onExportLog)
      }
      item(key = "chart") {
        ChartCard(
          data = data,
          selectedMetric = selectedMetric,
          onMetricSelected = { selectedMetric = it },
        )
      }
      item(key = "baseline") { BaselineCard() }
      items(data.checkpoints, key = { "checkpoint-${it.days}" }) { checkpoint ->
        CheckpointCard(checkpoint, data.daysTracked)
      }
      item(key = "scientific-note") { ScientificNoteCard() }
    }
  }
}

@Composable
private fun CoverageCard(data: ProgressRepository.Snapshot, onOpenUsage: () -> Unit) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
    ) {
      Text(
        text = stringResource(R.string.progress_started, formatDate(data.startDate)),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(R.string.progress_days_tracked, data.daysTracked),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      data.dataFrom?.let { from ->
        Text(
          text = stringResource(R.string.progress_data_from, formatDate(from)),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = stringResource(R.string.progress_focus_days, data.focusDays) + " · " +
          stringResource(R.string.progress_reading_days, data.readingDays),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!data.usageAccess) {
        Text(
          text = stringResource(R.string.progress_usage_off),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
        )
        TextButton(onClick = onOpenUsage, contentPadding = PaddingValues(0.dp)) {
          Text(stringResource(R.string.progress_open_usage))
        }
      }
      if (data.dataFrom == null) {
        Text(
          text = stringResource(R.string.progress_no_data),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/**
 * أهم رقم في التطبيق: لما الشاشة تظهر، المستخدم بيقفل ولا بيكمّل؟
 * النسبة دى من سجل محلي بس (FrictionLogRepository) ومفيش فيها أي نصيحة كاذبة لو مفيش بيانات.
 */
@Composable
private fun ComplianceCard(
  stats: ComplianceStats?,
  topAppLabel: String?,
  onShare: () -> Unit,
  onExport: () -> Unit,
) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
    ) {
      Text(
        text = stringResource(R.string.compliance_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      ComplianceFigures(stats = stats, topAppLabel = topAppLabel)
      ComplianceActions(onShare = onShare, onExport = onExport)
    }
  }
}

/** أرقام نسبة الالتزام: النسبة نفسها، وتفصيلها، وأفضل يوم، وأكتر تطبيق. */
@Composable
private fun ComplianceFigures(stats: ComplianceStats?, topAppLabel: String?) {
  val rate = stats?.ratePercent
  if (stats == null || rate == null) {
    Text(
      text = stringResource(R.string.compliance_empty),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }
  Text(
    text = stringResource(R.string.compliance_percent, rate.arabicDigits()),
    style = MaterialTheme.typography.headlineMedium,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.primary,
  )
  Text(
    text =
      stringResource(
        R.string.compliance_headline,
        stats.locked.arabicDigits(),
        stats.shown.arabicDigits(),
      ),
    style = MaterialTheme.typography.bodySmall,
  )
  if (stats.continued > 0 || stats.alternatives > 0) {
    Text(
      text =
        stringResource(
          R.string.compliance_detail,
          stats.continued.arabicDigits(),
          stats.alternatives.arabicDigits(),
        ),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
  stats.bestDay?.let { day ->
    Text(
      text = stringResource(R.string.compliance_best_day, day.format(PROGRESS_DATE).arabicDigits()),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
  topAppLabel?.let { label ->
    Text(
      text = stringResource(R.string.compliance_top_app, label),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** زرّا المشاركة والتصدير. */
@Composable
private fun ComplianceActions(onShare: () -> Unit, onExport: () -> Unit) {
  Row(horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Sm)) {
    TextButton(onClick = onShare, contentPadding = PaddingValues(0.dp)) {
      Text(stringResource(R.string.compliance_share))
    }
    TextButton(onClick = onExport, contentPadding = PaddingValues(0.dp)) {
      Text(stringResource(R.string.friction_export_action))
    }
  }
}

@Composable
private fun ChartCard(
  data: ProgressRepository.Snapshot,
  selectedMetric: Metric,
  onMetricSelected: (Metric) -> Unit,
) {
  val baseline = data.baseline.firstOrNull { it.metric == selectedMetric }?.value
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      Text(
        text = stringResource(R.string.progress_chart_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      ) {
        Metric.entries.forEach { metric ->
          FilterChip(
            selected = metric == selectedMetric,
            onClick = { onMetricSelected(metric) },
            label = { Text(metricLabel(metric)) },
          )
        }
      }
      ProgressLineChart(
        days = data.daily,
        metric = selectedMetric,
        baseline = baseline,
        trackingStart = data.startDate,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Sm),
      ) {
        Legend(
          color = MaterialTheme.colorScheme.primary,
          label = stringResource(R.string.progress_legend_smooth),
        )
        Legend(
          color = MaterialTheme.colorScheme.secondary,
          label = stringResource(R.string.progress_legend_baseline),
        )
      }
      Text(
        text = stringResource(R.string.progress_chart_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun BaselineCard() {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = stringResource(R.string.progress_baseline_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(R.string.progress_baseline_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
      Text(
        text = stringResource(R.string.progress_data_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}

@Composable
private fun CheckpointCard(
  checkpoint: ProgressRepository.Checkpoint,
  daysTracked: Int,
) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      CheckpointHeader(checkpoint = checkpoint)

      if (!checkpoint.available) {
        LinearProgressIndicator(
          progress = { (daysTracked.toFloat() / checkpoint.days.coerceAtLeast(1)).coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth().height(6.dp),
        )
      } else if (checkpoint.metrics.all { it.after == null }) {
        Text(
          text = stringResource(R.string.progress_checkpoint_no_data),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        ComparisonTable(checkpoint = checkpoint)
      }
    }
  }
}

/** عنوان المحطة وحالتها: خلصت ولا فاضل كام يوم. */
@Composable
private fun CheckpointHeader(checkpoint: ProgressRepository.Checkpoint) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
      text = stringResource(R.string.progress_checkpoint, checkpoint.days),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.weight(1f),
    )
    Text(
      text =
        if (checkpoint.available) stringResource(R.string.progress_checkpoint_done)
        else stringResource(R.string.progress_checkpoint_wait, checkpoint.daysRemaining),
      style = MaterialTheme.typography.labelSmall,
      color =
        if (checkpoint.available) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** جدول «الأساس / بعد / التغيير» لكل مؤشر في المحطة. */
@Composable
private fun ComparisonTable(checkpoint: ProgressRepository.Checkpoint) {
  val baselineDays = checkpoint.metrics.maxOfOrNull { it.baselineDays } ?: 0
  val afterDays = checkpoint.metrics.maxOfOrNull { it.afterDays } ?: 0
  Text(
    text = stringResource(R.string.progress_sample_days, baselineDays, afterDays),
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  ComparisonHeaderRow()
  checkpoint.metrics.forEach { comparison -> MetricRow(comparison) }
}

/** سطر عناوين الأعمدة الأربعة. */
@Composable
private fun ComparisonHeaderRow() {
  Row(verticalAlignment = Alignment.CenterVertically) {
    ComparisonColumn(
      text = stringResource(R.string.progress_col_metric),
      weight = 1.25f,
      align = TextAlign.Start,
    )
    ComparisonColumn(text = stringResource(R.string.progress_col_baseline), weight = 0.8f)
    ComparisonColumn(text = stringResource(R.string.progress_col_after), weight = 0.8f)
    ComparisonColumn(text = stringResource(R.string.progress_col_change), weight = 0.65f)
  }
}

/** عمود واحد في جدول المقارنة. */
@Composable
private fun RowScope.ComparisonColumn(
  text: String,
  weight: Float,
  align: TextAlign = TextAlign.End,
) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = align,
    modifier = Modifier.weight(weight),
  )
}

@Composable
private fun MetricRow(comparison: ProgressRepository.MetricComparison) {
  val color =
    when (comparison.improved) {
      true -> MaterialTheme.colorScheme.primary
      false -> MaterialTheme.colorScheme.error
      null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
      text = metricLabel(comparison.metric),
      style = MaterialTheme.typography.labelSmall,
      modifier = Modifier.weight(1.25f),
    )
    Text(
      text = metricValue(comparison.metric, comparison.baseline),
      style = MaterialTheme.typography.labelSmall,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(0.8f),
    )
    Text(
      text = metricValue(comparison.metric, comparison.after),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(0.8f),
    )
    Text(
      text = percentChange(comparison.percentChange),
      style = MaterialTheme.typography.labelSmall,
      color = color,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(0.65f),
    )
  }
}

@Composable
private fun ScientificNoteCard() {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f)
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
    ) {
      Text(
        text = stringResource(R.string.progress_scientific_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )
      Text(
        text = stringResource(R.string.progress_scientific_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )
    }
  }
}

@Composable
private fun Legend(color: androidx.compose.ui.graphics.Color, label: String) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier =
        Modifier.width(16.dp).height(3.dp).background(color, RoundedCornerShape(2.dp))
    )
    Spacer(Modifier.width(5.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun ProgressLineChart(
  days: List<ProgressRepository.DailyProgress>,
  metric: Metric,
  baseline: Double?,
  trackingStart: LocalDate,
) {
  val points = remember(days, metric) { smoothedPoints(days, metric) }
  if (points.size < 2) {
    Box(
      modifier = Modifier.fillMaxWidth().height(150.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = stringResource(R.string.progress_chart_empty),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    return
  }

  val maxValue = maxOf(points.maxOf { it.value }, baseline ?: 0.0, 1.0)
  val startDate = points.first().date
  val endDate = points.last().date
  val totalDays = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(1).toFloat()
  val colors =
    ChartColors(
      line = MaterialTheme.colorScheme.primary,
      baseline = MaterialTheme.colorScheme.secondary,
      grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
      marker = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f),
    )

  Canvas(modifier = Modifier.fillMaxWidth().height(170.dp)) {
    drawProgressChart(
      points = points,
      maxValue = maxValue,
      startDate = startDate,
      endDate = endDate,
      totalDays = totalDays,
      baseline = baseline,
      trackingStart = trackingStart,
      colors = colors,
    )
  }

  ChartAxis(startDate = startDate, endDate = endDate)
}

/** ألوان الخط والشبكة وخط الأساس وعلامات المحطات. */
private class ChartColors(
  val line: androidx.compose.ui.graphics.Color,
  val baseline: androidx.compose.ui.graphics.Color,
  val grid: androidx.compose.ui.graphics.Color,
  val marker: androidx.compose.ui.graphics.Color,
)

/** يرسم الشبكة، وخط الأساس، وعلامات ٣٠/٦٠/٩٠ يوم، والخط نفسه. */
private fun DrawScope.drawProgressChart(
  points: List<ChartPoint>,
  maxValue: Double,
  startDate: LocalDate,
  endDate: LocalDate,
  totalDays: Float,
  baseline: Double?,
  trackingStart: LocalDate,
  colors: ChartColors,
) {
  val left = 8.dp.toPx()
  val right = size.width - 8.dp.toPx()
  val top = 10.dp.toPx()
  val bottom = size.height - 12.dp.toPx()
  val width = (right - left).coerceAtLeast(1f)
  val height = (bottom - top).coerceAtLeast(1f)

  fun x(date: LocalDate): Float =
    left + (ChronoUnit.DAYS.between(startDate, date).toFloat() / totalDays) * width

  fun y(value: Double): Float = bottom - (value / maxValue).toFloat().coerceIn(0f, 1f) * height

  repeat(4) { index ->
    val yLine = top + height * index / 3f
    drawLine(color = colors.grid, start = Offset(left, yLine), end = Offset(right, yLine), strokeWidth = 1f)
  }

  baseline?.let { base ->
    drawLine(
      color = colors.baseline.copy(alpha = 0.7f),
      start = Offset(left, y(base)),
      end = Offset(right, y(base)),
      strokeWidth = 2f,
      pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
    )
  }

  listOf(30, 60, 90).forEach { checkpoint ->
    val date = trackingStart.plusDays(checkpoint.toLong())
    if (!date.isBefore(startDate) && !date.isAfter(endDate)) {
      val xLine = x(date)
      drawLine(
        color = colors.marker,
        start = Offset(xLine, top),
        end = Offset(xLine, bottom),
        strokeWidth = 1f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 7f)),
      )
    }
  }

  val path = Path()
  points.forEachIndexed { index, point ->
    val px = x(point.date)
    val py = y(point.value)
    if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
  }
  drawPath(
    path = path,
    color = colors.line,
    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
  points.forEach { point ->
    drawCircle(
      color = colors.line,
      radius = 2.6.dp.toPx(),
      center = Offset(x(point.date), y(point.value)),
    )
  }
}

/** تاريخا بداية ونهاية الرسم تحت المحور. */
@Composable
private fun ChartAxis(startDate: LocalDate, endDate: LocalDate) {
  Row(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = formatDate(startDate),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = formatDate(endDate),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

private data class ChartPoint(val date: LocalDate, val value: Double)

/** متوسط متحرك ٧ أيام؛ يتجاهل الأيام اللي مفيش لها قيمة أصلًا. */
private fun smoothedPoints(
  days: List<ProgressRepository.DailyProgress>,
  metric: Metric,
): List<ChartPoint> =
  days.mapNotNull { day ->
    val windowStart = day.date.minusDays(6)
    val values =
      days
        .filter { it.date in windowStart..day.date }
        .mapNotNull { it.value(metric) }
    if (values.isEmpty()) null else ChartPoint(day.date, values.average())
  }

@Composable
private fun metricLabel(metric: Metric): String =
  stringResource(
    when (metric) {
      Metric.ScreenTime -> R.string.progress_metric_screen
      Metric.SocialMedia -> R.string.progress_metric_social
      Metric.FocusSessions -> R.string.progress_metric_focus
      Metric.AppOpenings -> R.string.progress_metric_opens
      Metric.ReadingTime -> R.string.progress_metric_reading
    }
  )

@Composable
private fun metricValue(metric: Metric, value: Double?): String {
  val rounded = value?.roundToInt() ?: return "—"
  return when (metric) {
    Metric.ScreenTime,
    Metric.SocialMedia,
    Metric.ReadingTime -> minutesText(rounded)
    Metric.FocusSessions -> stringResource(R.string.progress_unit_sessions_day, rounded)
    Metric.AppOpenings -> stringResource(R.string.progress_unit_opens_day, rounded)
  }
}

@Composable
private fun minutesText(minutes: Int): String {
  val safe = minutes.coerceAtLeast(0)
  return when {
    safe < 60 -> stringResource(R.string.progress_unit_minutes, safe)
    safe % 60 == 0 -> stringResource(R.string.progress_unit_hours, safe / 60)
    else -> stringResource(R.string.progress_unit_hours_minutes, safe / 60, safe % 60)
  }
}

@Composable
private fun percentChange(percent: Int?): String =
  when {
    percent == null -> "—"
    percent > 0 -> stringResource(R.string.progress_change_up, percent)
    percent < 0 -> stringResource(R.string.progress_change_down, -percent)
    else -> stringResource(R.string.progress_change, 0)
  }

@Composable
private fun formatDate(date: LocalDate): String =
  remember(date) { date.format(PROGRESS_DATE).arabicDigits() }
