package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.data.HistoryRepository
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** أقصى مدى للسجل: النظام بيحتفظ بأرقام الشبكة والاستخدام حوالي شهر. */
internal const val HISTORY_MAX_DAYS_BACK = 30L

@Composable
fun HistoryRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { HistoryRepository(context) }
  var day by remember { mutableStateOf(LocalDate.now()) }
  var record by remember { mutableStateOf<HistoryRepository.DayRecord?>(null) }
  var loading by remember { mutableStateOf(true) }

  LaunchedEffect(day) {
    loading = true
    record = withContext(Dispatchers.IO) { repository.load(day) }
    loading = false
  }

  HistoryScreen(
    day = day,
    record = record,
    loading = loading,
    onDayChange = { day = it },
    onBack = onBack,
  )
}

/** يوم واحد في السجل: اختيار التاريخ، مجموع اليوم، وبعدها كل تطبيق بوقته ونته. */
@Composable
internal fun HistoryScreen(
  day: LocalDate,
  record: HistoryRepository.DayRecord?,
  loading: Boolean,
  onDayChange: (LocalDate) -> Unit,
  onBack: () -> Unit,
) {
  val today = LocalDate.now()
  val oldest = today.minusDays(HISTORY_MAX_DAYS_BACK)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .safeDrawingPadding()
      .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.history_title),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    Spacer(Modifier.height(10.dp))
    HistoryDayNav(day = day, today = today, oldest = oldest, onDayChange = onDayChange)

    Spacer(Modifier.height(PauselySpacing.Xs))
    HistoryWeekChips(day = day, today = today, onDayChange = onDayChange)

    Spacer(Modifier.height(10.dp))
    when {
      loading -> LoadingHint()
      record == null || (record.rows.isEmpty() && record.sites.isEmpty()) ->
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = stringResource(R.string.history_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      else -> HistoryList(record)
    }
  }
}

/** تنقّل اليوم: أقدم / التاريخ / أحدث. */
@Composable
private fun HistoryDayNav(
  day: LocalDate,
  today: LocalDate,
  oldest: LocalDate,
  onDayChange: (LocalDate) -> Unit,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    OutlinedButton(
      onClick = { onDayChange(day.minusDays(1)) },
      enabled = day.isAfter(oldest),
    ) {
      Text(stringResource(R.string.history_oldest))
    }
    Text(
      text = dayLabel(day, today),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
      modifier = Modifier.weight(1f),
    )
    OutlinedButton(
      onClick = { onDayChange(day.plusDays(1)) },
      enabled = day.isBefore(today),
    ) {
      Text(stringResource(R.string.history_newer))
    }
  }
}

/** شرائح آخر ٧ أيام. */
@Composable
private fun HistoryWeekChips(day: LocalDate, today: LocalDate, onDayChange: (LocalDate) -> Unit) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
  ) {
    repeat(7) { offset ->
      val candidate = today.minusDays(offset.toLong())
      FilterChip(
        selected = candidate == day,
        onClick = { onDayChange(candidate) },
        label = { Text(shortDayLabel(candidate, today)) },
      )
    }
  }
}

/** محتوى اليوم: الإجمالي، التطبيقات، والمواقع لو موجودة. */
@Composable
private fun HistoryList(record: HistoryRepository.DayRecord) {
  LazyColumn(verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
    item(key = "totals") { HistoryTotalsCard(record) }
    item(key = "header") {
      Text(
        text = stringResource(R.string.history_apps_header),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = PauselySpacing.Xxs),
      )
    }
    items(record.rows, key = { it.packageName }) { row ->
      HistoryRow(row = row)
    }
    if (record.sites.isNotEmpty()) historySites(record)
    item(key = "limit") {
      Text(
        text = stringResource(R.string.history_limit_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
      )
    }
  }
}

/** قسم المواقع داخل قائمة اليوم. */
private fun LazyListScope.historySites(record: HistoryRepository.DayRecord) {
  item(key = "sites_header") {
    Text(
      text = stringResource(R.string.history_sites_header),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(top = PauselySpacing.Xs),
    )
  }
  items(record.sites, key = { "site_${it.domain}" }) { site ->
    HistorySiteRow(site = site)
  }
  item(key = "sites_hint") {
    Text(
      text = stringResource(R.string.history_sites_hint),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun HistoryTotalsCard(record: HistoryRepository.DayRecord) {
  // مجموع اليوم هو بطل الشاشة: لوحة زجاجية بتدرّج وحافة لونية.
  HeroPanel(
    modifier = Modifier.fillMaxWidth(),
    contentPadding = 0.dp,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = stringResource(R.string.history_total_time),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = durationText(record.totalMinutes),
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text =
          if (record.wifiBytes + record.mobileBytes > 0) {
            val parts = buildList {
              if (record.wifiBytes > 0) add(stringResource(R.string.net_wifi, bytesText(record.wifiBytes)))
              if (record.mobileBytes > 0) {
                add(stringResource(R.string.net_mobile, bytesText(record.mobileBytes)))
              }
            }
            parts.joinToString(" · ")
          } else {
            stringResource(R.string.history_no_net)
          },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun HistoryRow(row: HistoryRepository.AppDayRow) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
      HistoryThumbnail(packageName = row.packageName, label = row.label)
      Spacer(Modifier.width(PauselySpacing.Sm))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = row.label, style = MaterialTheme.typography.bodyLarge)
        val network = buildList {
          if (row.wifiBytes > 0) add(stringResource(R.string.net_wifi, bytesText(row.wifiBytes)))
          if (row.mobileBytes > 0) add(stringResource(R.string.net_mobile, bytesText(row.mobileBytes)))
        }
        if (network.isNotEmpty()) {
          Text(
            text = network.joinToString(" · "),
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

/** صف موقع: النطاق ووقت البقاء عليه في اليوم المختار. */
@Composable
private fun HistorySiteRow(site: HistoryRepository.SiteDayRow) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
      Text(
        text = site.domain,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = siteDurationText(site.millis),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun HistoryThumbnail(packageName: String, label: String) {
  val context = LocalContext.current
  val icon = remember(packageName) { AppIcons.icon(context, packageName) }
  AppThumbnail(icon = icon, fallback = label, size = 36)
}

@Composable
private fun dayLabel(day: LocalDate, today: LocalDate): String =
  when (day) {
    today -> stringResource(R.string.history_today)
    today.minusDays(1) -> stringResource(R.string.history_yesterday)
    else ->
      "${day.dayOfMonth} " +
        "${day.month.getDisplayName(
          java.time.format.TextStyle.FULL,
          com.pausely.app.data.AppLocale.current.locale,
        )} " +
        "${day.year}".arabicDigits()
  }

@Composable
private fun shortDayLabel(day: LocalDate, today: LocalDate): String =
  when (day) {
    today -> stringResource(R.string.history_today)
    today.minusDays(1) -> stringResource(R.string.history_yesterday)
    else -> "${day.dayOfMonth}/${day.monthValue}".arabicDigits()
  }
