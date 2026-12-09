package com.pausely.app.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyRadius
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.data.RelapseReason
import com.pausely.app.data.RelapseRecoveryRepository
import com.pausely.app.data.RelapseRecoveryRules
import com.pausely.app.data.UrgeReason
import com.pausely.app.data.UrgeReasonRepository
import com.pausely.app.data.UrgeReasonStats
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * نظام التعافي من الانتكاسة:
 * - كشف الخروج من حدود التطبيقات بدون تصفير أي إنجاز.
 * - دفتر أسباب محلي + خطة عودة تتولّد حسب السبب.
 * - قياس سرعة الرجوع والمراجعة الأسبوعية.
 */
@Composable
fun RelapseRecoveryRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { RelapseRecoveryRepository(context) }
  val scope = rememberCoroutineScope()
  var snapshot by remember { mutableStateOf<RelapseRecoveryRepository.Snapshot?>(null) }
  var loading by remember { mutableStateOf(true) }
  var refreshKey by remember { mutableStateOf(0) }

  // لو المستخدم خرج من شاشة التطبيق ورجع بعد استخدام تطبيق آخر، نعيد الحساب.
  LifecycleResumeEffect(Unit) {
    refreshKey++
    onPauseOrDispose {}
  }

  LaunchedEffect(refreshKey) {
    loading = true
    snapshot = withContext(Dispatchers.IO) { repository.load() }
    loading = false
  }

  fun reload() {
    scope.launch {
      snapshot = withContext(Dispatchers.IO) { repository.load() }
    }
  }

  RelapseRecoveryScreen(
    snapshot = snapshot,
    loading = loading,
    onBack = onBack,
    onSaveJournal = { date, reasons, note ->
      scope.launch {
        repository.saveJournal(date, reasons, note)
        reload()
      }
    },
    onToggleStep = { date, stepId, done ->
      scope.launch {
        repository.toggleStep(date, stepId, done)
        reload()
      }
    },
    onSaveWeeklyNote = { weekStart, note ->
      scope.launch {
        repository.saveWeeklyNote(weekStart, note)
        reload()
      }
    },
  )
}

@Composable
internal fun RelapseRecoveryScreen(
  snapshot: RelapseRecoveryRepository.Snapshot?,
  loading: Boolean,
  onBack: () -> Unit,
  onSaveJournal: (LocalDate, Set<RelapseReason>, String) -> Unit,
  onToggleStep: (LocalDate, String, Boolean) -> Unit,
  onSaveWeeklyNote: (LocalDate, String) -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.recovery_title),
      subtitle = stringResource(R.string.recovery_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    Spacer(Modifier.height(PauselySpacing.Sm))
    when {
      loading && snapshot == null -> LoadingHint()
      snapshot == null -> LoadingHint()
      else ->
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(bottom = 18.dp),
        ) {
          item(key = "hero") { RecoveryHeroCard(snapshot) }
          item(key = "resilience") { ResilienceCard(snapshot) }
          item(key = "no_shame") { NoShameCard(snapshot) }
          item(key = "protocol") { ProtocolCard(snapshot, onToggleStep) }
          item(key = "journal") { JournalCard(snapshot, onSaveJournal) }
          item(key = "weekly") { WeeklyReflectionCard(snapshot, onSaveWeeklyNote) }
        }
    }
  }
}

@Composable
private fun RecoveryHeroCard(snapshot: RelapseRecoveryRepository.Snapshot) {
  val relapse = snapshot.activeRelapse
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = PauselySpacing.Md, vertical = 15.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      HeroHeadline(relapseDate = relapse?.date, today = snapshot.today)
      HeroText(snapshot = snapshot, hasRelapse = relapse != null)

      if (!snapshot.usageAccess) {
        Text(
          text = stringResource(R.string.recovery_no_access),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

/** رأس بطاقة التعافي: الرمز، والعنوان، ومتى كانت آخر مرة. */
@Composable
private fun HeroHeadline(relapseDate: LocalDate?, today: LocalDate) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier =
        Modifier.clip(RoundedCornerShape(PauselyRadius.Chip))
          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
          .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
      Icon(
        imageVector = if (relapseDate == null) Icons.Rounded.Spa else Icons.Rounded.Favorite,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
    }
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text =
          stringResource(
            if (relapseDate == null) R.string.recovery_no_active_title
            else R.string.recovery_active_title
          ),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text =
          if (relapseDate == today) stringResource(R.string.recovery_active_today)
          else stringResource(R.string.recovery_active_past, dateText(relapseDate ?: today)),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
      )
    }
  }
}

/** شرح الحالة، وتفصيلها لو فيه رجوع شغّال. */
@Composable
private fun HeroText(snapshot: RelapseRecoveryRepository.Snapshot, hasRelapse: Boolean) {
  Text(
    text =
      stringResource(
        if (hasRelapse) R.string.recovery_active_body else R.string.recovery_no_active_body
      ),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onPrimaryContainer,
  )
  if (!hasRelapse) return
  Text(
    text =
      stringResource(
        R.string.recovery_active_detail,
        snapshot.relapseMinutes,
        snapshot.relapseAppLabel ?: stringResource(R.string.recovery_no_value),
        snapshot.bestStreak,
      ),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onPrimaryContainer,
  )
}

@Composable
private fun ResilienceCard(snapshot: RelapseRecoveryRepository.Snapshot) {
  val average = snapshot.stats.averageReturnDays
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SectionLabel(text = stringResource(R.string.recovery_stat_return))
      Row(
        horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
        modifier = Modifier.fillMaxWidth(),
      ) {
        RecoveryMetric(
          title = stringResource(R.string.recovery_stat_best),
          value = stringResource(R.string.recovery_days_value, snapshot.bestStreak),
          modifier = Modifier.weight(1f),
        )
        RecoveryMetric(
          title = stringResource(R.string.recovery_stat_committed),
          value = stringResource(R.string.recovery_days_value, snapshot.lifetimeCommittedDays),
          modifier = Modifier.weight(1f),
        )
        RecoveryMetric(
          title = stringResource(R.string.recovery_stat_return),
          value =
            when {
              average != null -> stringResource(R.string.recovery_days_value, average.roundToInt())
              snapshot.stats.ongoingRelapseDays > 0 -> "…"
              else -> stringResource(R.string.recovery_no_value)
            },
          modifier = Modifier.weight(1f),
        )
      }
      Text(
        text =
          when {
            snapshot.stats.ongoingRelapseDays > 0 ->
              stringResource(R.string.recovery_ongoing_return)
            snapshot.stats.lastReturnDays != null ->
              stringResource(R.string.recovery_last_return, snapshot.stats.lastReturnDays)
            else -> stringResource(R.string.recovery_no_returns)
          },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun RecoveryMetric(title: String, value: String, modifier: Modifier = Modifier) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(PauselyRadius.Chip))
        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
        .padding(horizontal = PauselySpacing.Xs, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = value,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.primary,
      textAlign = TextAlign.Center,
    )
    Text(
      text = title,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun NoShameCard(snapshot: RelapseRecoveryRepository.Snapshot) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.Security,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.recovery_no_shame_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        text = "✓ ${stringResource(R.string.recovery_no_shame_best)}",
        style = MaterialTheme.typography.bodySmall,
      )
      Text(
        text = "✓ ${stringResource(R.string.recovery_no_shame_committed)}",
        style = MaterialTheme.typography.bodySmall,
      )
      if (snapshot.currentStreak == 0 && snapshot.activeRelapse != null) {
        Text(
          text = "✓ ${stringResource(R.string.recovery_no_shame_returns)}",
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

@Composable
private fun ProtocolCard(
  snapshot: RelapseRecoveryRepository.Snapshot,
  onToggleStep: (LocalDate, String, Boolean) -> Unit,
) {
  val date = snapshot.journalDate
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Text(
        text = stringResource(R.string.recovery_plan_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = stringResource(R.string.recovery_plan_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (snapshot.protocol.isEmpty()) {
        Text(
          text = stringResource(R.string.recovery_no_plan),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        ProtocolProgress(protocol = snapshot.protocol, completedSteps = snapshot.completedSteps)
        snapshot.protocol.forEach { stepId ->
          ProtocolStep(
            stepId = stepId,
            checked = stepId in snapshot.completedSteps,
            onToggle = { onToggleStep(date, stepId, it) },
          )
        }
      }
    }
  }
}

/** شريط تقدّم الخطة وسطر «كام خطوة خلصت». */
@Composable
private fun ProtocolProgress(protocol: List<String>, completedSteps: Set<String>) {
  val done = completedSteps.count { it in protocol }
  StepProgress(
    progress = done.toFloat() / protocol.size,
    modifier = Modifier.padding(top = 2.dp),
  )
  Text(
    text =
      if (done == protocol.size) {
        stringResource(R.string.recovery_plan_done)
      } else {
        stringResource(R.string.recovery_plan_progress, done, protocol.size)
      },
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** خطوة واحدة في خطة اليوم. */
@Composable
private fun ProtocolStep(stepId: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Checkbox(checked = checked, onCheckedChange = onToggle)
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(stepTitleRes(stepId)),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
        color =
          if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = stringResource(stepBodyRes(stepId)),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun JournalCard(
  snapshot: RelapseRecoveryRepository.Snapshot,
  onSaveJournal: (LocalDate, Set<RelapseReason>, String) -> Unit,
) {
  val date = snapshot.journalDate
  val context = LocalContext.current
  var selected by remember { mutableStateOf(snapshot.journal?.reasons.orEmpty()) }
  var note by remember { mutableStateOf(snapshot.journal?.note.orEmpty()) }

  LaunchedEffect(date, snapshot.journal) {
    selected = snapshot.journal?.reasons.orEmpty()
    note = snapshot.journal?.note.orEmpty()
  }

  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Text(
        text = stringResource(R.string.recovery_journal_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = stringResource(R.string.recovery_journal_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = stringResource(R.string.recovery_journal_for, dateText(date)),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )

      ReasonChips(
        selected = selected,
        onToggle = { reason ->
          selected = if (reason in selected) selected - reason else selected + reason
        },
      )

      NoteField(
        value = note,
        placeholderRes = R.string.recovery_journal_note,
        onValueChange = { note = it },
      )
      SaveRow(
        labelRes = R.string.recovery_journal_save,
        savedRes = R.string.recovery_journal_saved,
        enabled = selected.isNotEmpty() || note.isNotBlank(),
        saved = snapshot.journal != null,
        onSave = { onSaveJournal(date, selected, note) },
      )

      JournalRecent(entries = snapshot.recentEntries)
    }
  }
}

/** شرائح أسباب الرجوع (اختيار متعدد). */
@Composable
private fun ReasonChips(selected: Set<RelapseReason>, onToggle: (RelapseReason) -> Unit) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
  ) {
    RelapseReason.entries.forEach { reason ->
      FilterChip(
        selected = reason in selected,
        onClick = { onToggle(reason) },
        label = { Text(stringResource(reasonLabelRes(reason))) },
      )
    }
  }
}

/** حقل ملاحظة قصيرة (٤٠٠ حرف كحد أقصى). */
@Composable
private fun NoteField(value: String, placeholderRes: Int, onValueChange: (String) -> Unit) {
  OutlinedTextField(
    value = value,
    onValueChange = { onValueChange(it.take(400)) },
    modifier = Modifier.fillMaxWidth(),
    minLines = 2,
    maxLines = 4,
    placeholder = { Text(stringResource(placeholderRes)) },
    shape = RoundedCornerShape(PauselyRadius.Button),
  )
}

/** زر الحفظ + علامة «محفوظ» جنبه. */
@Composable
private fun SaveRow(
  labelRes: Int,
  savedRes: Int,
  enabled: Boolean,
  saved: Boolean,
  onSave: () -> Unit,
) {
  Row(horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
    Button(onClick = onSave, enabled = enabled) { Text(stringResource(labelRes)) }
    if (saved) {
      Text(
        text = stringResource(savedRes),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.align(Alignment.CenterVertically),
      )
    }
  }
}

/** آخر مدخلات الدفتر، أو سطر «لسه مفيش». */
@Composable
private fun JournalRecent(entries: List<RelapseRecoveryRepository.JournalEntry>) {
  Spacer(Modifier.height(2.dp))
  Text(
    text = stringResource(R.string.recovery_journal_recent),
    style = MaterialTheme.typography.titleSmall,
    fontWeight = FontWeight.SemiBold,
  )
  if (entries.isEmpty()) {
    Text(
      text = stringResource(R.string.recovery_journal_empty),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }
  entries.forEach { entry -> JournalEntryRow(entry = entry) }
}

/** مدخل واحد: التاريخ والأسباب والملاحظة. */
@Composable
private fun JournalEntryRow(entry: RelapseRecoveryRepository.JournalEntry) {
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(PauselyRadius.Chip))
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
        .padding(horizontal = 10.dp, vertical = PauselySpacing.Xs),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = dateText(entry.date),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = entry.reasons.map { stringResource(reasonLabelRes(it)) }.joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.End,
      )
    }
    if (entry.note.isNotBlank()) {
      Text(
        text = entry.note,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** أرقام الأسبوع: الملتزم والمقارنة والفتحات وأكتر سبب. */
@Composable
private fun WeeklyFigures(
  snapshot: RelapseRecoveryRepository.Snapshot,
  urgeStats: UrgeReasonStats,
) {
  val weekly = snapshot.weekly
  Text(
    text = stringResource(R.string.recovery_weekly_progress, weekly.committedDays, weekly.trackedDays),
    style = MaterialTheme.typography.bodyMedium,
    fontWeight = FontWeight.SemiBold,
  )
  Text(
    text =
      stringResource(
        R.string.recovery_weekly_compare,
        weekly.committedDays,
        weekly.previousCommittedDays,
      ),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  Text(
    text = stringResource(R.string.recovery_weekly_exits, weekly.relapseDays),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  val topReason = weekly.topReason?.let { stringResource(reasonLabelRes(it)) }
  Text(
    text =
      topReason?.let { stringResource(R.string.recovery_weekly_top_reason, it) }
        ?: stringResource(R.string.recovery_weekly_no_reason),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  urgeStats.top?.let { topUrge ->
    Text(
      text =
        stringResource(
          R.string.recovery_weekly_top_urge,
          stringResource(urgeLabelRes(topUrge)),
          urgeStats.topCount,
        ),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun WeeklyReflectionCard(
  snapshot: RelapseRecoveryRepository.Snapshot,
  onSaveWeeklyNote: (LocalDate, String) -> Unit,
) {
  val weekly = snapshot.weekly
  val context = LocalContext.current
  var note by remember { mutableStateOf(snapshot.weeklyNote) }
  // أسباب الفتح الحقيقية (من شاشة الاحتكاك) — جنب أسباب الرجوع.
  val urgeRepository = remember { UrgeReasonRepository(context) }
  var urgeStats by remember { mutableStateOf(UrgeReasonStats()) }

  LaunchedEffect(weekly.weekStart) {
    urgeStats =
      withContext(Dispatchers.IO) { urgeRepository.stats(weekly.weekStart, LocalDate.now()) }
  }

  LaunchedEffect(weekly.weekStart, snapshot.weeklyNote) {
    note = snapshot.weeklyNote
  }

  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Text(
        text = stringResource(R.string.recovery_weekly_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = stringResource(R.string.recovery_weekly_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      WeeklyFigures(snapshot = snapshot, urgeStats = urgeStats)

      NoteField(
        value = note,
        placeholderRes = R.string.recovery_weekly_note,
        onValueChange = { note = it },
      )
      SaveRow(
        labelRes = R.string.recovery_weekly_save,
        savedRes = R.string.recovery_weekly_saved,
        enabled = note.isNotBlank(),
        saved = snapshot.weeklyNote.isNotBlank(),
        onSave = { onSaveWeeklyNote(weekly.weekStart, note) },
      )
      Text(
        text = stringResource(R.string.recovery_weekly_range, dateText(weekly.weekStart)),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun dateText(date: LocalDate): String =
  "${date.dayOfMonth}/${date.monthValue}".arabicDigits()

private fun urgeLabelRes(reason: UrgeReason): Int =
  when (reason) {
    UrgeReason.Boredom -> R.string.urge_reason_bored
    UrgeReason.Habit -> R.string.urge_reason_habit
    UrgeReason.Escape -> R.string.urge_reason_escape
    UrgeReason.Other -> R.string.urge_reason_other
  }

private fun reasonLabelRes(reason: RelapseReason): Int =
  when (reason) {
    RelapseReason.Boredom -> R.string.recovery_reason_boredom
    RelapseReason.Stress -> R.string.recovery_reason_stress
    RelapseReason.Notification -> R.string.recovery_reason_notification
    RelapseReason.LateNight -> R.string.recovery_reason_late_night
    RelapseReason.NoAlternative -> R.string.recovery_reason_no_alternative
    RelapseReason.Emotional -> R.string.recovery_reason_emotional
    RelapseReason.Automatic -> R.string.recovery_reason_automatic
  }

private fun stepTitleRes(id: String): Int =
  when (id) {
    "pause" -> R.string.recovery_step_pause_title
    "name" -> R.string.recovery_step_name_title
    "decompress" -> R.string.recovery_step_decompress_title
    "mute" -> R.string.recovery_step_mute_title
    "wind_down" -> R.string.recovery_step_wind_down_title
    "ready" -> R.string.recovery_step_ready_title
    "reachable" -> R.string.recovery_step_reachable_title
    "write" -> R.string.recovery_step_write_title
    "signal" -> R.string.recovery_step_signal_title
    "alternative" -> R.string.recovery_step_alternative_title
    "return" -> R.string.recovery_step_return_title
    else -> R.string.recovery_step_restart_title
  }

private fun stepBodyRes(id: String): Int =
  when (id) {
    "pause" -> R.string.recovery_step_pause_body
    "name" -> R.string.recovery_step_name_body
    "decompress" -> R.string.recovery_step_decompress_body
    "mute" -> R.string.recovery_step_mute_body
    "wind_down" -> R.string.recovery_step_wind_down_body
    "ready" -> R.string.recovery_step_ready_body
    "reachable" -> R.string.recovery_step_reachable_body
    "write" -> R.string.recovery_step_write_body
    "signal" -> R.string.recovery_step_signal_body
    "alternative" -> R.string.recovery_step_alternative_body
    "return" -> R.string.recovery_step_return_body
    else -> R.string.recovery_step_restart_body
  }
