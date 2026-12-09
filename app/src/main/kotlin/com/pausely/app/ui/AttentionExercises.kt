package com.pausely.app.ui

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pausely.app.R
import com.pausely.app.data.AttentionExercise
import com.pausely.app.data.AttentionRecoveryRules
import com.pausely.app.data.AttentionSession
import com.pausely.app.ui.theme.LocalFontScale
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * تمارين استعادة الانتباه: كلها محلية، ونتائجها مؤشرات سلوكية بس.
 * مفصولة عن اللوحة والنتيجة عشان الملفيفضل مقروء.
 */

// مش بنستخدم ✧/◇: قريبين بصريًا من هدف ✦، وده يخلي اختبار الانتباه غامض.
private val SPAN_DISTRACTORS = listOf("●", "▲", "■", "○", "✚", "▣")
private val DISTRACTION_NOISE =
  listOf(
    R.string.attention_noise_1,
    R.string.attention_noise_2,
    R.string.attention_noise_3,
    R.string.attention_noise_4,
  )

private val MINDFUL_CARDS =
  listOf(
    R.string.attention_mindful_1,
    R.string.attention_mindful_2,
    R.string.attention_mindful_3,
    R.string.attention_mindful_4,
    R.string.attention_mindful_5,
  )

private data class AttentionQuiz(
  @StringRes val questionRes: Int,
  val options: List<Int>,
  val answer: Int,
)

private data class AttentionPassage(
  @StringRes val titleRes: Int,
  @StringRes val bodyRes: Int,
  val questions: List<AttentionQuiz>,
)

@Composable
internal fun ExerciseFrame(
  title: String,
  subtitle: String,
  onExit: () -> Unit,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = title,
      subtitle = subtitle,
      backLabel = stringResource(R.string.attention_exit),
      onBack = onExit,
    )
    Column(
      modifier =
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      content = content,
    )
    Text(
      text = stringResource(R.string.attention_disclaimer),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(top = PauselySpacing.Xs),
    )
  }
}

// ------------------------------------------------------------ مدى الانتباه

@Composable
internal fun SpanTestExercise(onComplete: (AttentionSession) -> Unit, onExit: () -> Unit) {
  val trials = remember { (List(8) { true } + List(16) { false }).shuffled() }
  val targetCount = trials.count { it }
  val startedAt = remember { SystemClock.elapsedRealtime() }
  var index by remember { mutableStateOf(0) }
  var answered by remember { mutableStateOf(false) }
  var hits by remember { mutableStateOf(0) }
  var falseTaps by remember { mutableStateOf(0) }
  var finished by remember { mutableStateOf(false) }
  val isTarget = trials.getOrElse(index) { false }

  fun finish() {
    if (finished) return
    finished = true
    val accuracy = AttentionRecoveryRules.percent(hits, targetCount)
    val score = AttentionRecoveryRules.spanScore(hits, targetCount, falseTaps)
    onComplete(
      attentionSession(
        exercise = AttentionExercise.SpanTest,
        level = 1,
        score = score,
        accuracy = accuracy,
        durationSeconds = elapsedSeconds(startedAt),
      )
    )
  }

  fun advance() {
    if (index >= trials.lastIndex) finish()
    else {
      index++
      answered = false
    }
  }

  fun tap() {
    if (finished || answered) return
    answered = true
    if (isTarget) hits++ else falseTaps++
    advance()
  }

  LaunchedEffect(index, finished) {
    if (finished) return@LaunchedEffect
    delay(1_300)
    if (!answered) advance()
  }

  ExerciseFrame(
    title = stringResource(R.string.attention_span_title),
    subtitle = stringResource(R.string.attention_span_progress, index + 1, trials.size),
    onExit = onExit,
  ) {
    Text(
      text = stringResource(R.string.attention_span_hint),
      style = MaterialTheme.typography.bodyLarge,
    )
    LinearProgressIndicator(
      progress = { index.toFloat() / trials.size },
      modifier = Modifier.fillMaxWidth(),
    )
    Box(
      modifier =
        Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(PauselyRadius.Hero))
          .background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = if (isTarget) "✦" else SPAN_DISTRACTORS[index % SPAN_DISTRACTORS.size],
        fontSize = (64 * LocalFontScale.current).sp,
      )
    }
    Button(onClick = { tap() }, enabled = !finished, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.attention_span_tap))
    }
    Text(
      text = stringResource(R.string.attention_behavior_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

// ------------------------------------------------------------ تحمل القراءة

@Composable
internal fun ReadingExercise(
  level: Int,
  onComplete: (AttentionSession) -> Unit,
  onExit: () -> Unit,
) {
  val passages = remember { attentionPassages() }
  val safeLevel = level.coerceIn(1, passages.size)
  val passage = passages[safeLevel - 1]
  val startedAt = remember { SystemClock.elapsedRealtime() }
  var stage by remember(safeLevel) { mutableStateOf(0) }
  var picked by remember { mutableStateOf(-1) }
  var correct by remember { mutableStateOf(0) }

  fun finishAnswer(isCorrect: Boolean) {
    val finalCorrect = correct + if (isCorrect) 1 else 0
    val score = AttentionRecoveryRules.readingScore(finalCorrect, passage.questions.size)
    onComplete(
      attentionSession(
        exercise = AttentionExercise.Reading,
        level = safeLevel,
        score = score,
        accuracy = score,
        durationSeconds = elapsedSeconds(startedAt),
      )
    )
  }

  ExerciseFrame(
    title = stringResource(R.string.attention_reading_title),
    subtitle = stringResource(R.string.attention_reading_level, safeLevel),
    onExit = onExit,
  ) {
    if (stage == 0) {
      ReadingPassageStage(passage = passage, onRead = { stage = 1 })
    } else {
      val questionIndex = stage - 1
      val question = passage.questions[questionIndex]
      val last = questionIndex == passage.questions.lastIndex
      ReadingQuestionStage(
        question = question,
        stage = stage,
        total = passage.questions.size,
        picked = picked,
        last = last,
        onPick = { picked = it },
        onContinue = {
          if (last) {
            finishAnswer(picked == question.answer)
          } else {
            if (picked == question.answer) correct++
            stage++
            picked = -1
          }
        },
      )
    }
  }
}

/** مرحلة قراءة النص قبل الأسئلة. */
@Composable
private fun ReadingPassageStage(passage: AttentionPassage, onRead: () -> Unit) {
  Text(
    text = stringResource(R.string.attention_reading_hint),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      Modifier.padding(PauselySpacing.Md),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      Text(
        text = stringResource(passage.titleRes),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(passage.bodyRes),
        style = MaterialTheme.typography.bodyLarge,
      )
    }
  }
  Button(
    onClick = onRead,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(stringResource(R.string.attention_reading_read_done))
  }
}

/** سؤال واحد ومخياراته والتغذية الراجعة بعد الاختيار. */
@Composable
private fun ReadingQuestionStage(
  question: AttentionQuiz,
  stage: Int,
  total: Int,
  picked: Int,
  last: Boolean,
  onPick: (Int) -> Unit,
  onContinue: () -> Unit,
) {
  Text(
    text = stringResource(R.string.attention_reading_question, stage, total),
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
  )
  Text(
    text = stringResource(question.questionRes),
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.SemiBold,
  )
  question.options.forEachIndexed { optionIndex, optionRes ->
    AnswerOption(
      optionRes = optionRes,
      optionIndex = optionIndex,
      answer = question.answer,
      picked = picked,
      onPick = onPick,
    )
  }
  if (picked < 0) return
  val isCorrect = picked == question.answer
  Text(
    text =
      if (isCorrect) stringResource(R.string.attention_reading_correct)
      else
        stringResource(
          R.string.attention_reading_wrong,
          stringResource(question.options[question.answer]),
        ),
    style = MaterialTheme.typography.bodyMedium,
    color = if (isCorrect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
  )
  Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
    Text(stringResource(if (last) R.string.attention_finish else R.string.attention_next))
  }
}

/** خيار واحد: لونه بيتحدد بعد الاختيار (صح/غلط/مالوش). */
@Composable
private fun AnswerOption(
  optionRes: Int,
  optionIndex: Int,
  answer: Int,
  picked: Int,
  onPick: (Int) -> Unit,
) {
  val container =
    when {
      picked < 0 -> MaterialTheme.colorScheme.surfaceVariant
      optionIndex == answer -> MaterialTheme.colorScheme.primaryContainer
      optionIndex == picked -> MaterialTheme.colorScheme.errorContainer
      else -> MaterialTheme.colorScheme.surfaceVariant
    }
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.cardColors(containerColor = container),
    modifier = Modifier.fillMaxWidth().clickable(enabled = picked < 0) { onPick(optionIndex) },
  ) {
    Text(
      text = stringResource(optionRes),
      style = MaterialTheme.typography.bodyLarge,
      modifier = Modifier.padding(horizontal = PauselySpacing.Md, vertical = 14.dp),
    )
  }
}

private fun attentionPassages(): List<AttentionPassage> =
  listOf(firstReadingPassage(), secondReadingPassage(), thirdReadingPassage())

private fun firstReadingPassage(): AttentionPassage =
  AttentionPassage(
    R.string.attention_reading_1_title,
    R.string.attention_reading_1_text,
    listOf(
      AttentionQuiz(
        R.string.attention_reading_1_q1,
        listOf(
          R.string.attention_reading_1_q1_a,
          R.string.attention_reading_1_q1_b,
          R.string.attention_reading_1_q1_c,
        ),
        0,
      ),
      AttentionQuiz(
        R.string.attention_reading_1_q2,
        listOf(
          R.string.attention_reading_1_q2_a,
          R.string.attention_reading_1_q2_b,
          R.string.attention_reading_1_q2_c,
        ),
        0,
      ),
    ),
  )

private fun secondReadingPassage(): AttentionPassage =
  AttentionPassage(
    R.string.attention_reading_2_title,
    R.string.attention_reading_2_text,
    listOf(
      AttentionQuiz(
        R.string.attention_reading_2_q1,
        listOf(
          R.string.attention_reading_2_q1_a,
          R.string.attention_reading_2_q1_b,
          R.string.attention_reading_2_q1_c,
        ),
        0,
      ),
      AttentionQuiz(
        R.string.attention_reading_2_q2,
        listOf(
          R.string.attention_reading_2_q2_a,
          R.string.attention_reading_2_q2_b,
          R.string.attention_reading_2_q2_c,
        ),
        1,
      ),
    ),
  )

private fun thirdReadingPassage(): AttentionPassage =
  AttentionPassage(
    R.string.attention_reading_3_title,
    R.string.attention_reading_3_text,
    listOf(
      AttentionQuiz(
        R.string.attention_reading_3_q1,
        listOf(
          R.string.attention_reading_3_q1_a,
          R.string.attention_reading_3_q1_b,
          R.string.attention_reading_3_q1_c,
        ),
        1,
      ),
      AttentionQuiz(
        R.string.attention_reading_3_q2,
        listOf(
          R.string.attention_reading_3_q2_a,
          R.string.attention_reading_3_q2_b,
          R.string.attention_reading_3_q2_c,
        ),
        2,
      ),
    ),
  )

// ------------------------------------------------------------ مقاومة المشتتات

@Composable
internal fun DistractionExercise(onComplete: (AttentionSession) -> Unit, onExit: () -> Unit) {
  val trials = remember { (List(12) { true } + List(8) { false }).shuffled() }
  val startedAt = remember { SystemClock.elapsedRealtime() }
  var index by remember { mutableStateOf(0) }
  var answered by remember { mutableStateOf(false) }
  var hits by remember { mutableStateOf(0) }
  var correctRejects by remember { mutableStateOf(0) }
  var finished by remember { mutableStateOf(false) }
  val isTarget = trials.getOrElse(index) { false }
  val noise = stringResource(DISTRACTION_NOISE[index % DISTRACTION_NOISE.size])

  fun finish() {
    if (finished) return
    finished = true
    val accuracy = AttentionRecoveryRules.distractionScore(hits + correctRejects, trials.size)
    onComplete(
      attentionSession(
        exercise = AttentionExercise.Distraction,
        level = 1,
        score = accuracy,
        accuracy = accuracy,
        durationSeconds = elapsedSeconds(startedAt),
      )
    )
  }

  fun advance() {
    if (index >= trials.lastIndex) finish()
    else {
      index++
      answered = false
    }
  }

  fun tap() {
    if (finished || answered) return
    answered = true
    if (isTarget) hits++
    advance()
  }

  LaunchedEffect(index, finished) {
    if (finished) return@LaunchedEffect
    delay(1_100)
    if (!answered) {
      if (!isTarget) correctRejects++
      advance()
    }
  }

  ExerciseFrame(
    title = stringResource(R.string.attention_distraction_title),
    subtitle = stringResource(R.string.attention_distraction_progress, index + 1, trials.size),
    onExit = onExit,
  ) {
    LinearProgressIndicator(
      progress = { index.toFloat() / trials.size },
      modifier = Modifier.fillMaxWidth(),
    )
    DistractionNotice(noise = noise)
    Text(
      text = stringResource(R.string.attention_distraction_hint),
      style = MaterialTheme.typography.bodyLarge,
    )
    DistractionTarget(isTarget = isTarget)
    Button(onClick = { tap() }, enabled = !finished, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.attention_distraction_tap))
    }
    Text(
      text = stringResource(R.string.attention_behavior_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** المشتّت اللي بيظهر فوق الشاشة في كل محاولة. */
@Composable
private fun DistractionNotice(noise: String) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = stringResource(R.string.attention_distraction_notice, noise),
      style = MaterialTheme.typography.labelMedium,
      modifier = Modifier.padding(PauselySpacing.Sm),
      color = MaterialTheme.colorScheme.onTertiaryContainer,
    )
  }
}

/** المربع الكبير: هدف (●) أو مشتّت (✕). */
@Composable
private fun DistractionTarget(isTarget: Boolean) {
  Box(
    modifier =
      Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(PauselyRadius.Hero))
        .background(
          if (isTarget) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceVariant
        ),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = if (isTarget) "●" else "✕",
      fontSize = (68 * LocalFontScale.current).sp,
      color =
        if (isTarget) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    )
  }
}

// ------------------------------------------------------------ التركيز العميق

@Composable
internal fun DeepFocusExercise(
  minutes: Int,
  stage: Int,
  onComplete: (AttentionSession) -> Unit,
  onExit: () -> Unit,
) {
  val totalSeconds = minutes * 60
  val nextMinutes =
    AttentionRecoveryRules.FOCUS_STAGES.getOrNull(stage) ?: AttentionRecoveryRules.FOCUS_STAGES.last()
  var started by remember { mutableStateOf(false) }
  var remaining by remember { mutableStateOf(totalSeconds) }
  var finished by remember { mutableStateOf(false) }

  LaunchedEffect(started) {
    if (!started) return@LaunchedEffect
    while (remaining > 0) {
      delay(1_000)
      remaining = (remaining - 1).coerceAtLeast(0)
    }
    if (!finished) {
      finished = true
      onComplete(
        attentionSession(
          exercise = AttentionExercise.DeepFocus,
          level = stage,
          score = 100,
          accuracy = null,
          durationSeconds = totalSeconds,
        )
      )
    }
  }

  ExerciseFrame(
    title = stringResource(R.string.attention_focus_title),
    subtitle = stringResource(R.string.attention_focus_stage, stage, minutes),
    onExit = onExit,
  ) {
    if (!started) {
      FocusIntro(minutes = minutes, nextMinutes = nextMinutes, onStart = { started = true })
    } else {
      FocusRunning(remaining = remaining, totalSeconds = totalSeconds, onExit = onExit)
    }
  }
}

/** شرح الجلسة قبل ما تبدأ + الزرار. */
@Composable
private fun FocusIntro(minutes: Int, nextMinutes: Int, onStart: () -> Unit) {
  Text(
    text = stringResource(R.string.attention_focus_desc),
    style = MaterialTheme.typography.bodyLarge,
  )
  Text(
    text = stringResource(R.string.attention_focus_ready),
    style = MaterialTheme.typography.bodyMedium,
  )
  Text(
    text = stringResource(R.string.attention_focus_next_hint, nextMinutes),
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
  )
  Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
    Text(stringResource(R.string.attention_focus_start, minutes))
  }
}

/** العدّاد والشريط وأنت جوه الجلسة. */
@Composable
private fun FocusRunning(remaining: Int, totalSeconds: Int, onExit: () -> Unit) {
  Text(
    text = formatTimer(remaining),
    style = MaterialTheme.typography.displayLarge,
    fontWeight = FontWeight.SemiBold,
    textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth(),
  )
  LinearProgressIndicator(
    progress = { 1f - remaining.toFloat() / totalSeconds },
    modifier = Modifier.fillMaxWidth().height(8.dp),
  )
  Text(
    text = stringResource(R.string.attention_focus_running),
    style = MaterialTheme.typography.bodyMedium,
    textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth(),
  )
  Text(
    text = stringResource(R.string.attention_focus_done_note),
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  OutlinedButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
    Text(stringResource(R.string.attention_focus_stop))
  }
}

// ------------------------------------------------------------ التصفح الواعي

@Composable
internal fun MindfulScrollExercise(
  onComplete: (AttentionSession) -> Unit,
  onExit: () -> Unit,
) {
  val startedAt = remember { SystemClock.elapsedRealtime() }
  var index by remember { mutableStateOf(0) }
  var canPause by remember { mutableStateOf(false) }
  var waitSeconds by remember { mutableStateOf(4) }
  var pauses by remember { mutableStateOf(0) }

  LaunchedEffect(index) {
    canPause = false
    waitSeconds = 4
    repeat(4) {
      delay(1_000)
      waitSeconds = (waitSeconds - 1).coerceAtLeast(0)
    }
    canPause = true
  }

  fun pause() {
    if (!canPause) return
    val nextPauses = pauses + 1
    if (index == MINDFUL_CARDS.lastIndex) {
      onComplete(
        attentionSession(
          exercise = AttentionExercise.MindfulScroll,
          level = 1,
          score = AttentionRecoveryRules.mindfulScore(nextPauses, MINDFUL_CARDS.size),
          accuracy = null,
          durationSeconds = elapsedSeconds(startedAt),
        )
      )
    } else {
      pauses = nextPauses
      index++
    }
  }

  ExerciseFrame(
    title = stringResource(R.string.attention_mindful_title),
    subtitle = stringResource(R.string.attention_mindful_progress, index + 1, MINDFUL_CARDS.size),
    onExit = onExit,
  ) {
    Text(
      text = stringResource(R.string.attention_mindful_hint),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Card(
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(PauselySpacing.Sm)) {
        Text(
          text = stringResource(R.string.attention_mindful_card, index + 1, MINDFUL_CARDS.size),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = stringResource(MINDFUL_CARDS[index]),
          style = MaterialTheme.typography.headlineSmall,
        )
      }
    }
    Button(
      onClick = { pause() },
      enabled = canPause,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        if (canPause) stringResource(R.string.attention_mindful_pause)
        else stringResource(R.string.attention_mindful_wait, waitSeconds.coerceAtLeast(1))
      )
    }
    Text(
      text = stringResource(R.string.attention_behavior_note),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
