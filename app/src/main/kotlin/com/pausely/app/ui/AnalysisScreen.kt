package com.pausely.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pausely.app.R
import com.pausely.app.data.ScreenTimeInsightsRepository
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.util.hourOfDayLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** أقسام التحليلات: اليومي، وقت الشاشة، السلوكي، والتقدم — من مكان واحد. */
/**
 * كل التحليلات في مكان واحد: المدخل الرئيسي فيه أربع أقسام، وكل قسم
 * بيفتح شاشته الكاملة. الرجوع من أي قسم بيرجّع للمدخل.
 */
@Composable
fun AnalysisRoute(onBack: () -> Unit) {
  var tab by rememberSaveable { mutableStateOf(0) }

  Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
    ScreenTopBar(
      title = stringResource(R.string.analysis_title),
      subtitle = stringResource(R.string.analysis_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    SectionTabs(labels = ANALYSIS_TABS, selected = tab, onSelect = { tab = it })
    androidx.compose.runtime.CompositionLocalProvider(LocalHideScreenTopBar provides true) {
      SectionPage(index = tab, modifier = Modifier.weight(1f)) { current ->
        when (current) {
          0 -> DailyAnalysisRoute(onBack = onBack)
          1 -> InsightsRoute(onBack = onBack)
          2 -> AddictionInsightsRoute(onBack = onBack)
          else -> ProgressRoute(onBack = onBack)
        }
      }
    }
  }
}

private val ANALYSIS_TABS =
  listOf(
    R.string.analysis_section_daily,
    R.string.analysis_section_insights,
    R.string.analysis_section_behavior,
    R.string.analysis_section_progress,
  )

/** تحليل اليوم: أرقام النهارده لوحدها، ومقارنة بأمس. */
@Composable
private fun DailyAnalysisRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { ScreenTimeInsightsRepository(context) }
  var insights by remember { mutableStateOf<ScreenTimeInsightsRepository.Insights?>(null) }
  var loading by remember { mutableStateOf(true) }

  LaunchedEffect(Unit) {
    insights = withContext(Dispatchers.IO) { repository.load(1) }
    loading = false
  }

  DailyAnalysisScreen(insights = insights, loading = loading, onBack = onBack)
}

@Composable
internal fun DailyAnalysisScreen(
  insights: ScreenTimeInsightsRepository.Insights?,
  loading: Boolean,
  onBack: () -> Unit,
) {
  val data = insights
  Column(
    modifier =
      Modifier.fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.analysis_section_daily),
      subtitle = stringResource(R.string.daily_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    Spacer(Modifier.height(PauselySpacing.Sm))
    when {
      loading -> LoadingHint()
      data == null || data.totalMillis <= 0 ->
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = stringResource(R.string.daily_no_data),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      else ->
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          item(key = "total") { DailyTotalCard(data = data) }

          item(key = "top_app") {
            data.topApp?.let { DailyTopAppCard(top = it, totalMillis = data.totalMillis) }
          }

          item(key = "peak_hour") {
            data.peakHour?.let { DailyPeakHourCard(hour = it, data = data) }
          }

          item(key = "opens") { DailyOpensCard(data = data) }

          item(key = "avg_session") { DailyAvgSessionCard(data = data) }

          if (data.topApps.size > 1) dailyAppsList(data)
        }
    }
  }
}

/** إجمالي النهارده ومقارنته بإمبارح. */
@Composable
private fun DailyTotalCard(data: ScreenTimeInsightsRepository.Insights) {
  DailyCard(title = stringResource(R.string.daily_total)) {
    Text(
      text = durationText((data.totalMillis / 60_000L).toInt()),
      style = MaterialTheme.typography.headlineMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.primary,
    )
    Text(
      text = stringResource(
        R.string.daily_vs_yesterday,
        dailyChangeText(data.totalChangePercent),
      ),
      style = MaterialTheme.typography.labelMedium,
      color = dailyChangeColor(data.totalChangePercent),
    )
  }
}

/** أكثر تطبيق النهارده ونسبته. */
@Composable
private fun DailyTopAppCard(top: ScreenTimeInsightsRepository.AppInsight, totalMillis: Long) {
  DailyCard(title = stringResource(R.string.insights_top_app)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      DailyThumbnail(packageName = top.packageName, label = top.label)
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

/** ساعة الذروة بنطاق الساعة ومدتها. */
@Composable
private fun DailyPeakHourCard(hour: Int, data: ScreenTimeInsightsRepository.Insights) {
  val context = LocalContext.current
  DailyCard(title = stringResource(R.string.insights_peak_hour)) {
    Text(
      text = stringResource(
        R.string.insights_hour_range,
        hourOfDayLabel(context, hour),
        hourOfDayLabel(context, (hour + 1) % 24),
      ),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      text = durationText((data.hourlyMillis[hour] / 60_000L).toInt()),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** عدد الفتحات النهارده. */
@Composable
private fun DailyOpensCard(data: ScreenTimeInsightsRepository.Insights) {
  DailyCard(title = stringResource(R.string.insights_opens)) {
    Text(
      text = stringResource(R.string.insights_opens_value, data.totalOpens),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
    )
  }
}

/** متوسط طول الجلسة النهارده. */
@Composable
private fun DailyAvgSessionCard(data: ScreenTimeInsightsRepository.Insights) {
  DailyCard(title = stringResource(R.string.insights_avg_session)) {
    Text(
      text = dailySessionText(data.avgSessionMillis),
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

/** عنوان قائمة التطبيقات وصفوفها. */
private fun LazyListScope.dailyAppsList(data: ScreenTimeInsightsRepository.Insights) {
  item(key = "apps_header") {
    Text(
      text = stringResource(R.string.daily_top_apps),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(top = PauselySpacing.Xxs),
    )
  }
  items(data.topApps.take(5), key = { it.packageName }) { app ->
    DailyAppRow(app = app)
  }
}

/** صف تطبيق في قائمة الأكثر استخدامًا. */
@Composable
private fun DailyAppRow(app: ScreenTimeInsightsRepository.AppInsight) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
      DailyThumbnail(packageName = app.packageName, label = app.label)
      Spacer(Modifier.width(PauselySpacing.Sm))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = app.label, style = MaterialTheme.typography.bodyLarge)
        Text(
          text = stringResource(
            R.string.insights_app_detail,
            app.opens,
            dailySessionText(app.avgSessionMillis),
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
private fun DailyCard(title: String, content: @Composable ColumnScope.() -> Unit) {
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

@Composable
private fun DailyThumbnail(packageName: String, label: String) {
  val context = LocalContext.current
  val icon = remember(packageName) { AppIcons.icon(context, packageName) }
  AppThumbnail(icon = icon, fallback = label, size = 36)
}

@Composable
private fun dailyChangeText(percent: Int?): String =
  when {
    percent == null -> stringResource(R.string.insights_no_prev)
    percent > 0 -> stringResource(R.string.insights_change_up, percent)
    percent < 0 -> stringResource(R.string.insights_change_down, -percent)
    else -> stringResource(R.string.insights_change_same)
  }

@Composable
private fun dailyChangeColor(percent: Int?) =
  when {
    percent == null -> MaterialTheme.colorScheme.onSurfaceVariant
    percent > 0 -> MaterialTheme.colorScheme.error
    percent < 0 -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }

@Composable
private fun dailySessionText(millis: Long): String {
  val totalSeconds = (millis / 1000).toInt()
  val minutes = totalSeconds / 60
  val seconds = totalSeconds % 60
  return if (minutes <= 0) stringResource(R.string.insights_seconds, seconds)
  else stringResource(R.string.insights_minutes_seconds, minutes, seconds)
}
