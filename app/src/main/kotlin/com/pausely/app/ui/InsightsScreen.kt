package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.util.hourOfDayLabel
import com.pausely.app.data.ScreenTimeInsightsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val INSIGHTS_DAYS = 7

@Composable
fun InsightsRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { ScreenTimeInsightsRepository(context) }
  var insights by remember { mutableStateOf<ScreenTimeInsightsRepository.Insights?>(null) }
  var loading by remember { mutableStateOf(true) }

  LaunchedEffect(Unit) {
    insights = withContext(Dispatchers.IO) { repository.load(INSIGHTS_DAYS) }
    loading = false
  }

  InsightsScreen(insights = insights, loading = loading, onBack = onBack)
}

/** تحليلات وقت الشاشة: أكثر تطبيق، أكثر ساعة، الفتحات، متوسط الجلسة، والمقارنة. */
@Composable
internal fun InsightsScreen(
  insights: ScreenTimeInsightsRepository.Insights?,
  loading: Boolean,
  onBack: () -> Unit,
) {
  val data = insights
  Column(
    modifier = Modifier
      .fillMaxSize()
      .safeDrawingPadding()
      .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.insights_title),
      subtitle = stringResource(R.string.insights_subtitle, data?.days ?: INSIGHTS_DAYS),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    Spacer(Modifier.height(PauselySpacing.Sm))
    when {
      loading -> LoadingHint()
      data == null || data.totalMillis <= 0 -> Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        EmptyState(title = stringResource(R.string.insights_no_data))
      }
      else ->
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          item(key = "top_app") {
            data.topApp?.let { TopAppCard(top = it, totalMillis = data.totalMillis) }
          }

          item(key = "peak_hour") {
            data.peakHour?.let { PeakHourCard(hour = it, data = data) }
          }

          item(key = "opens") { OpensCard(data = data) }

          item(key = "avg_session") { AvgSessionCard(data = data) }

          item(key = "compare") { CompareCard(data = data) }

          item(key = "list_header") {
            Text(
              text = stringResource(R.string.insights_list_header),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(top = PauselySpacing.Xxs),
            )
          }
          items(data.topApps.take(5), key = { it.packageName }) { app ->
            InsightAppRow(app = app)
          }
        }
    }
  }
}

/** أكثر تطبيق استخدامًا ونسبته من الإجمالي. */
@Composable
private fun TopAppCard(
  top: ScreenTimeInsightsRepository.AppInsight,
  totalMillis: Long,
) {
  InsightCard(title = stringResource(R.string.insights_top_app)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      InsightThumbnail(packageName = top.packageName, label = top.label)
      Spacer(Modifier.width(PauselySpacing.Sm))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = top.label,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = durationText((top.millis / 60_000L).toInt()),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = stringResource(
          R.string.insights_share,
          ((top.millis * 100.0) / totalMillis).toInt(),
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

/** أعلى ساعة استخدام مع شريط الـ٢٤ ساعة. */
@Composable
private fun PeakHourCard(hour: Int, data: ScreenTimeInsightsRepository.Insights) {
  InsightCard(title = stringResource(R.string.insights_peak_hour)) {
    Text(
      text = peakHourText(hour),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      text = durationText((data.hourlyMillis[hour] / 60_000L).toInt()),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(PauselySpacing.Xs))
    HourlyBars(hourlyMillis = data.hourlyMillis, peakHour = hour)
  }
}

/** إجمالي عدد الفتحات وأكتر تطبيق اتفتح. */
@Composable
private fun OpensCard(data: ScreenTimeInsightsRepository.Insights) {
  InsightCard(title = stringResource(R.string.insights_opens)) {
    Text(
      text = stringResource(R.string.insights_opens_value, data.totalOpens),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
    )
    val mostOpened = data.topApps.maxByOrNull { it.opens }
    if (mostOpened != null && mostOpened.opens > 0) {
      Text(
        text = stringResource(
          R.string.insights_more_opens,
          mostOpened.label,
          mostOpened.opens,
        ),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Text(
      text = stringResource(R.string.insights_opens_hint),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** متوسط طول الجلسة. */
@Composable
private fun AvgSessionCard(data: ScreenTimeInsightsRepository.Insights) {
  InsightCard(title = stringResource(R.string.insights_avg_session)) {
    Text(
      text = sessionText(data.avgSessionMillis),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = stringResource(R.string.insights_avg_session_hint),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** مقارنة بالفترة السابقة: الوقت والفتحات. */
@Composable
private fun CompareCard(data: ScreenTimeInsightsRepository.Insights) {
  InsightCard(title = stringResource(R.string.insights_compare)) {
    Text(
      text = stringResource(
        R.string.insights_total_period,
        durationText((data.totalMillis / 60_000L).toInt()),
      ),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = changeText(data.totalChangePercent),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = changeColor(data.totalChangePercent),
    )
    Text(
      text = stringResource(
        R.string.insights_prev_period,
        durationText((data.previousTotalMillis / 60_000L).toInt()),
      ),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (data.previousOpens > 0 && data.opensChangePercent != null) {
      Text(
        text = stringResource(
          R.string.insights_opens_change,
          changeText(data.opensChangePercent),
        ),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** صف تطبيق في قائمة الأكثر استخدامًا. */
@Composable
private fun InsightAppRow(app: ScreenTimeInsightsRepository.AppInsight) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
      InsightThumbnail(packageName = app.packageName, label = app.label)
      Spacer(Modifier.width(PauselySpacing.Sm))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = app.label, style = MaterialTheme.typography.bodyLarge)
        Text(
          text = stringResource(
            R.string.insights_app_detail,
            app.opens,
            sessionText(app.avgSessionMillis),
          ),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = durationText((app.millis / 60_000L).toInt()),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun InsightCard(title: String, content: @Composable ColumnScope.() -> Unit) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      content()
    }
  }
}

/** شريط ٢٤ عمودًا: ارتفاع كل ساعة بنسبة أطول ساعة، والساعة الأعلى بلون مميّز. */
@Composable
private fun HourlyBars(hourlyMillis: List<Long>, peakHour: Int) {
  val max = hourlyMillis.maxOrNull() ?: 0L
  if (max <= 0) return
  Row(
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    verticalAlignment = Alignment.Bottom,
    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
  ) {
    hourlyMillis.forEachIndexed { hour, millis ->
      val fraction = (millis.toFloat() / max).coerceIn(0f, 1f)
      Box(
        modifier =
          Modifier.weight(1f)
            .height((4 + 40 * fraction).dp)
            .clip(RoundedCornerShape(2.dp))
            .background(
              if (hour == peakHour) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            )
      )
    }
  }
}

@Composable
private fun InsightThumbnail(packageName: String, label: String) {
  val context = LocalContext.current
  val icon = remember(packageName) { AppIcons.icon(context, packageName) }
  AppThumbnail(icon = icon, fallback = label, size = 36)
}

/** «١٠ م – ١١ م» للساعة الأعلى استخدامًا. */
@Composable
private fun peakHourText(hour: Int): String =
  stringResource(R.string.insights_hour_range, hourLabel(hour), hourLabel((hour + 1) % 24))

@Composable
private fun hourLabel(hour: Int): String = hourOfDayLabel(LocalContext.current, hour)

@Composable
private fun sessionText(millis: Long): String {
  val totalSeconds = (millis / 1000).toInt()
  val minutes = totalSeconds / 60
  val seconds = totalSeconds % 60
  return if (minutes <= 0) stringResource(R.string.insights_seconds, seconds)
  else stringResource(R.string.insights_minutes_seconds, minutes, seconds)
}

@Composable
private fun changeText(percent: Int?): String =
  when {
    percent == null -> stringResource(R.string.insights_no_prev)
    percent > 0 -> stringResource(R.string.insights_change_up, percent)
    percent < 0 -> stringResource(R.string.insights_change_down, -percent)
    else -> stringResource(R.string.insights_change_same)
  }

@Composable
private fun changeColor(percent: Int?) =
  when {
    percent == null -> MaterialTheme.colorScheme.onSurfaceVariant
    percent > 0 -> MaterialTheme.colorScheme.error
    percent < 0 -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }
