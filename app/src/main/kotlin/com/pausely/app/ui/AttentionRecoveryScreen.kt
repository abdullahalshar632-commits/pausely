package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.LocalFontScale
import com.pausely.app.ui.theme.PauselySpacing
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.data.AttentionExercise
import com.pausely.app.data.AttentionRecoveryRepository
import com.pausely.app.data.AttentionRecoveryRules
import com.pausely.app.data.AttentionSession
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ATTENTION_DATE = DateTimeFormatter.ofPattern("dd/MM", Locale.US)

private data class AttentionCardData(
  val exercise: AttentionExercise,
  @StringRes val titleRes: Int,
  @StringRes val descRes: Int,
  val status: String,
)

/**
 * استعادة الانتباه: خمسة تمارين محلية، نتائجها مؤشرات سلوكية فقط.
 * لا ترسل شيئًا لأي سيرفر، ولا تدّعي قياسًا طبيًا أو تشخيصًا.
 */
@Composable
fun AttentionRecoveryRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { AttentionRecoveryRepository(context) }
  val sessions by repository.sessions.collectAsStateWithLifecycle(initialValue = emptyList())
  val scope = rememberCoroutineScope()
  var active by remember { mutableStateOf<AttentionExercise?>(null) }
  var lastResult by remember { mutableStateOf<AttentionSession?>(null) }

  fun finish(session: AttentionSession) {
    scope.launch { repository.record(session) }
    lastResult = session
    active = null
  }

  val result = lastResult
  if (result != null) {
    AttentionResultScreen(session = result, onDone = { lastResult = null })
    return
  }

  when (val current = active) {
    null ->
      AttentionDashboard(
        sessions = sessions,
        onStart = { active = it },
        onBack = onBack,
      )
    AttentionExercise.SpanTest ->
      SpanTestExercise(onComplete = { finish(it) }, onExit = { active = null })
    AttentionExercise.Reading -> {
      val completedLevels =
        sessions
          .filter { it.completed && it.kind == AttentionExercise.Reading }
          .filter { it.score >= AttentionRecoveryRules.READING_PASS_SCORE }
          .map { it.level }
          .toSet()
      ReadingExercise(
        level = AttentionRecoveryRules.readingLevel(completedLevels),
        onComplete = { finish(it) },
        onExit = { active = null },
      )
    }
    AttentionExercise.Distraction ->
      DistractionExercise(onComplete = { finish(it) }, onExit = { active = null })
    AttentionExercise.DeepFocus -> {
      val completedSessions =
        sessions.count { it.completed && it.kind == AttentionExercise.DeepFocus }
      DeepFocusExercise(
        minutes = AttentionRecoveryRules.focusMinutes(completedSessions),
        stage = AttentionRecoveryRules.focusStage(completedSessions),
        onComplete = { finish(it) },
        onExit = { active = null },
      )
    }
    AttentionExercise.MindfulScroll ->
      MindfulScrollExercise(onComplete = { finish(it) }, onExit = { active = null })
  }
}

@Composable
private fun AttentionDashboard(
  sessions: List<AttentionSession>,
  onStart: (AttentionExercise) -> Unit,
  onBack: () -> Unit,
) {
  val completed = sessions.filter { it.completed }
  val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
  val weekCount = completed.count { it.at >= weekAgo }
  val focusDone = completed.count { it.kind == AttentionExercise.DeepFocus }
  val readingPassed =
    completed
      .filter { it.kind == AttentionExercise.Reading }
      .filter { it.score >= AttentionRecoveryRules.READING_PASS_SCORE }
      .map { it.level }
      .toSet()
  val readingLevel = AttentionRecoveryRules.readingLevel(readingPassed)
  val focusStage = AttentionRecoveryRules.focusStage(focusDone)

  val cards = attentionCards(completed, readingLevel, focusStage, focusDone)

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.attention_title),
      subtitle = stringResource(R.string.attention_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    AttentionDashboardBody(
      cards = cards,
      completed = completed,
      weekCount = weekCount,
      readingLevel = readingLevel,
      focusStage = focusStage,
      onStart = onStart,
      modifier = Modifier.weight(1f),
    )
  }
}

/** بطاقات التمارين الخمسة بتقدّم كل واحد وحالته. */
@Composable
private fun attentionCards(
  completed: List<AttentionSession>,
  readingLevel: Int,
  focusStage: Int,
  focusDone: Int,
): List<AttentionCardData> =
  listOf(
    AttentionCardData(
      AttentionExercise.SpanTest,
      R.string.attention_span_title,
      R.string.attention_span_desc,
      lastScoreStatus(completed, AttentionExercise.SpanTest),
    ),
    AttentionCardData(
      AttentionExercise.Reading,
      R.string.attention_reading_title,
      R.string.attention_reading_desc,
      stringResource(R.string.attention_reading_status, readingLevel) +
        " • " +
        lastScoreStatus(completed, AttentionExercise.Reading),
    ),
    AttentionCardData(
      AttentionExercise.Distraction,
      R.string.attention_distraction_title,
      R.string.attention_distraction_desc,
      lastScoreStatus(completed, AttentionExercise.Distraction),
    ),
    AttentionCardData(
      AttentionExercise.DeepFocus,
      R.string.attention_focus_title,
      R.string.attention_focus_desc,
      stringResource(
        R.string.attention_focus_status,
        focusStage,
        AttentionRecoveryRules.focusMinutes(focusDone),
      ),
    ),
    AttentionCardData(
      AttentionExercise.MindfulScroll,
      R.string.attention_mindful_title,
      R.string.attention_mindful_desc,
      lastScoreStatus(completed, AttentionExercise.MindfulScroll),
    ),
  )

/** الجسم القابل للتمرير: التنبيه، التقدّم، التمارين، وآخر الجلسات. */
@Composable
private fun AttentionDashboardBody(
  cards: List<AttentionCardData>,
  completed: List<AttentionSession>,
  weekCount: Int,
  readingLevel: Int,
  focusStage: Int,
  onStart: (AttentionExercise) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.verticalScroll(rememberScrollState()).padding(top = PauselySpacing.Sm),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    DisclaimerCard()
    ProgressCard(weekCount = weekCount, readingLevel = readingLevel, focusStage = focusStage)
    SectionLabel(text = stringResource(R.string.attention_exercises))
    cards.forEachIndexed { index, card ->
      AttentionExerciseCard(index = index, card = card, onStart = onStart)
    }
    if (completed.isNotEmpty()) {
      Spacer(Modifier.height(PauselySpacing.Xxs))
      SectionLabel(text = stringResource(R.string.attention_recent))
      completed.take(5).forEach { session ->
        val kind = session.kind ?: return@forEach
        RecentSessionRow(session = session, titleRes = titleResFor(kind))
      }
    }
  }
}

@Composable
private fun DisclaimerCard() {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs)) {
      Text(
        text = stringResource(R.string.attention_disclaimer_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
      )
      Text(
        text = stringResource(R.string.attention_disclaimer),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
      )
    }
  }
}

@Composable
private fun ProgressCard(weekCount: Int, readingLevel: Int, focusStage: Int) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs)) {
      Text(
        text = stringResource(R.string.attention_progress_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(R.string.attention_week_sessions, weekCount),
        style = MaterialTheme.typography.bodySmall,
      )
      Text(
        text = stringResource(R.string.attention_reading_status, readingLevel),
        style = MaterialTheme.typography.bodySmall,
      )
      Text(
        text = stringResource(R.string.attention_focus_stage_short, focusStage),
        style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

@Composable
private fun AttentionExerciseCard(
  index: Int,
  card: AttentionCardData,
  onStart: (AttentionExercise) -> Unit,
) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth().clickable { onStart(card.exercise) },
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(14.dp),
    ) {
      Box(
        modifier =
          Modifier.size(34.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "${index + 1}",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
      }
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(card.titleRes),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(card.descRes),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = card.status,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      Spacer(Modifier.width(PauselySpacing.Xs))
      Button(onClick = { onStart(card.exercise) }) {
        Text(stringResource(R.string.attention_start))
      }
    }
  }
}

@Composable
private fun RecentSessionRow(session: AttentionSession, @StringRes titleRes: Int) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = PauselySpacing.Sm, vertical = 10.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(titleRes),
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = sessionDate(session.at),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = stringResource(R.string.attention_score_short, session.score),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

// ------------------------------------------------------------ النتيجة

@Composable
private fun AttentionResultScreen(session: AttentionSession, onDone: () -> Unit) {
  val kind = session.kind ?: AttentionExercise.SpanTest
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(titleResFor(kind)),
      subtitle = stringResource(R.string.attention_result_title),
      backLabel = stringResource(R.string.attention_finish),
      onBack = onDone,
    )
    Column(
      modifier =
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      ResultScoreCard(session = session)
      Text(
        text = stringResource(R.string.attention_result_note),
        style = MaterialTheme.typography.bodyMedium,
      )
      DisclaimerCard()
      Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.attention_again))
      }
    }
  }
}

/** بطاقة النتيجة: الرقم الكبير، والدقة (لو موجودة)، والمدة. */
@Composable
private fun ResultScoreCard(session: AttentionSession) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxWidth().padding(PauselySpacing.Lg),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = stringResource(R.string.attention_result_label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
      Text(
        text = stringResource(R.string.attention_score_short, session.score),
        style = MaterialTheme.typography.displayMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
      session.accuracy?.let {
        Text(
          text = stringResource(R.string.attention_result_accuracy, it),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
      Text(
        text =
          stringResource(R.string.attention_result_duration, formatDuration(session.durationSeconds)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}

// ------------------------------------------------------------ مساعدات

@Composable
private fun lastScoreStatus(
  completed: List<AttentionSession>,
  exercise: AttentionExercise,
): String {
  val score = completed.firstOrNull { it.kind == exercise }?.score
  return score?.let { stringResource(R.string.attention_last_score, it) }
    ?: stringResource(R.string.attention_not_tried)
}

internal fun attentionSession(
  exercise: AttentionExercise,
  level: Int,
  score: Int,
  accuracy: Int?,
  durationSeconds: Int,
): AttentionSession =
  AttentionSession(
    at = System.currentTimeMillis(),
    exercise = exercise.id,
    level = level,
    score = score.coerceIn(0, 100),
    accuracy = accuracy?.coerceIn(0, 100),
    durationSeconds = durationSeconds.coerceAtLeast(0),
  )

internal fun elapsedSeconds(startedAt: Long): Int =
  ((SystemClock.elapsedRealtime() - startedAt) / 1_000L).toInt().coerceAtLeast(1)

internal fun formatTimer(seconds: Int): String =
  String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60).arabicDigits()

@Composable
private fun formatDuration(seconds: Int): String =
  if (seconds < 60) stringResource(R.string.duration_seconds, seconds).arabicDigits()
  else stringResource(R.string.duration_minutes, seconds / 60).arabicDigits()

private fun sessionDate(at: Long): String =
  Instant.ofEpochMilli(at)
    .atZone(ZoneId.systemDefault())
    .toLocalDate()
    .format(ATTENTION_DATE)
    .arabicDigits()

@StringRes
private fun titleResFor(exercise: AttentionExercise): Int =
  when (exercise) {
    AttentionExercise.SpanTest -> R.string.attention_span_title
    AttentionExercise.Reading -> R.string.attention_reading_title
    AttentionExercise.Distraction -> R.string.attention_distraction_title
    AttentionExercise.DeepFocus -> R.string.attention_focus_title
    AttentionExercise.MindfulScroll -> R.string.attention_mindful_title
  }
