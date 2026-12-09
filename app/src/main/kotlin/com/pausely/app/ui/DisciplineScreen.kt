package com.pausely.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.BorderStroke
import com.pausely.app.ui.theme.PauselySpacing
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyRadius
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pausely.app.R
import com.pausely.app.data.ChallengeRepository
import com.pausely.app.data.DisciplineRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * شاشة الالتزام: سلسلة الأيام المتتالية (مع محطات ٣/٧/١٤/٣٠)، الإنجازات،
 * والتحديات الشخصية. كل الأرقام بتُحسب من أحداث الاستخدام الفعلية.
 */
@Composable
fun DisciplineRoute(onBack: () -> Unit, onOpenRecovery: () -> Unit) {
  val context = LocalContext.current
  val repository = remember { DisciplineRepository(context) }
  val challenges = remember { ChallengeRepository(context) }
  val active by challenges.active.collectAsStateWithLifecycle(initialValue = emptyMap())
  val scope = rememberCoroutineScope()
  var report by remember { mutableStateOf<DisciplineRepository.Report?>(null) }
  var loading by remember { mutableStateOf(true) }
  var refreshKey by remember { mutableStateOf(0) }

  // الرجوع للتطبيق بعد استخدام تطبيق تاني لازم يعيد الحساب، وإلا الشاشة تفضل
  // على أرقام قديمة والتحدي ما يبانش إنه اتكسر (كان بيشتغل بس عند تغيير التحديات).
  LifecycleResumeEffect(Unit) {
    refreshKey++
    onPauseOrDispose {}
  }

  // إعادة الحساب عند بدء/إلغاء تحدّي وعند كل عودة للشاشة: الحالة محسوبة من البيانات.
  LaunchedEffect(active, refreshKey) {
    loading = true
    report = withContext(Dispatchers.IO) { repository.load() }
    loading = false
  }

  DisciplineScreen(
    report = report,
    loading = loading,
    onBack = onBack,
    onOpenRecovery = onOpenRecovery,
    onStartChallenge = { id -> scope.launch { challenges.start(id) } },
    onStopChallenge = { id -> scope.launch { challenges.stop(id) } },
  )
}

@Composable
internal fun DisciplineScreen(
  report: DisciplineRepository.Report?,
  loading: Boolean,
  onBack: () -> Unit,
  onOpenRecovery: () -> Unit,
  onStartChallenge: (String) -> Unit,
  onStopChallenge: (String) -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.discipline_title),
      subtitle = stringResource(R.string.discipline_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    Spacer(Modifier.height(PauselySpacing.Sm))
    when {
      loading && report == null -> LoadingHint()
      report == null -> LoadingHint()
      else ->
        DisciplineList(
          report = report,
          onOpenRecovery = onOpenRecovery,
          onStartChallenge = onStartChallenge,
          onStopChallenge = onStopChallenge,
        )
    }
  }
}

/** جسم الشاشة: التعافي، السلسلة، الإنجازات، والتحديات — بالترتيب ده. */
@Composable
private fun DisciplineList(
  report: DisciplineRepository.Report,
  onOpenRecovery: () -> Unit,
  onStartChallenge: (String) -> Unit,
  onStopChallenge: (String) -> Unit,
) {
  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item(key = "recovery") { RecoveryShortcutCard(onOpenRecovery) }
    item(key = "streak") { StreakCard(report = report) }
    item(key = "achievements_header") {
      Column(modifier = Modifier.padding(top = 6.dp)) {
        SectionHeader(titleRes = R.string.achievements_title)
        // أقل من ٣ أيام فيها بيانات: مفيش أساس نحكم على إنجاز.
        if (report.dataDaysCount < 3) {
          Spacer(Modifier.height(6.dp))
          CollectingDataCard()
        }
      }
    }
    items(report.achievements, key = { it.titleRes }) { achievement ->
      AchievementRow(achievement = achievement)
    }
    item(key = "challenges_header") {
      SectionHeader(
        titleRes = R.string.challenges_title,
        hintRes = R.string.challenges_hint,
        modifier = Modifier.padding(top = 6.dp),
      )
    }
    items(report.challenges, key = { it.spec.id }) { challenge ->
      ChallengeCard(
        state = challenge,
        onStart = { onStartChallenge(challenge.spec.id) },
        onStop = { onStopChallenge(challenge.spec.id) },
      )
    }
  }
}

/** عنوان قسم، وتحته تلميحة اختيارية. */
@Composable
private fun SectionHeader(
  @StringRes titleRes: Int,
  @StringRes hintRes: Int? = null,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier) {
    Text(
      text = stringResource(titleRes),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    if (hintRes != null) {
      Text(
        text = stringResource(hintRes),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** «لسه بنجمع بيانات»: بدل ما نصفّر ونقفل بهدوء، بنقول ليه. */
@Composable
private fun CollectingDataCard() {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Button),
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = stringResource(R.string.ach_collecting_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(R.string.ach_collecting_body),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun RecoveryShortcutCard(onOpenRecovery: () -> Unit) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    onClick = onOpenRecovery,
    shape = RoundedCornerShape(PauselyRadius.Button),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
    ) {
      Icon(
        imageVector = Icons.Rounded.Spa,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(24.dp),
      )
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.recovery_discipline_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(R.string.recovery_discipline_body),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Composable
private fun StreakCard(report: DisciplineRepository.Report) {
  // سلسلة الأيام هي بطل الشاشة: لوحة زجاجية، والرقم كبير بخط العرض.
  HeroPanel(
    modifier = Modifier.fillMaxWidth(),
    contentPadding = 0.dp,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = PauselySpacing.Md, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = stringResource(R.string.streak_title),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      StreakNumber(streak = report.currentStreak)
      Text(
        text = stringResource(R.string.streak_best, report.bestStreak),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(PauselySpacing.Xxs))
      MilestonesRow(milestones = report.milestones)
      Text(
        text = stringResource(R.string.streak_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (report.watchedCount == 0) {
        Text(
          text = stringResource(R.string.streak_empty),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

/** الرقم الكبير: عدد أيام السلسلة الحالية. */
@Composable
private fun StreakNumber(streak: Int) {
  Row(verticalAlignment = Alignment.Bottom) {
    Icon(
      imageVector = Icons.Rounded.LocalFireDepartment,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(24.dp),
    )
    Spacer(Modifier.width(6.dp))
    Text(
      text = stringResource(R.string.streak_days, streak),
      style = MaterialTheme.typography.displaySmall,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.primary,
    )
  }
}

/** محطات ٣/٧/١٤/٣٠ يوم: الموصول منها بلون الإشارة. */
@Composable
private fun MilestonesRow(milestones: List<DisciplineRepository.Milestone>) {
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
    milestones.forEach { milestone ->
      Box(
        modifier =
          Modifier.weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(
              if (milestone.achieved) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.surface
            )
            .padding(vertical = PauselySpacing.Xs),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Rounded.LocalFireDepartment,
            contentDescription = null,
            tint =
              if (milestone.achieved) MaterialTheme.colorScheme.onPrimary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = stringResource(R.string.streak_milestone, milestone.days),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color =
              if (milestone.achieved) MaterialTheme.colorScheme.onPrimary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun AchievementRow(achievement: DisciplineRepository.Achievement) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Button),
    colors = CardDefaults.cardColors(
      containerColor =
        if (achievement.unlocked) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(achievement.titleRes),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(achievement.descRes),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = achievement.progress,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(Modifier.width(PauselySpacing.Xs))
      Text(
        text =
          stringResource(
            if (achievement.unlocked) R.string.ach_done else R.string.ach_locked
          ),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color =
          if (achievement.unlocked) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ChallengeCard(
  state: DisciplineRepository.ChallengeState,
  onStart: () -> Unit,
  onStop: () -> Unit,
) {
  val spec = state.spec
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Button),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
    ) {
      Text(
        text = stringResource(spec.titleRes),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(spec.descRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      ChallengeProgress(state = state)
      ChallengeActions(state = state, onStart = onStart, onStop = onStop)
    }
  }
}

/** تقدّم التحدي: شريط وعدد الأيام، وتعليق لو خلص أو اتكسر النهارده. */
@Composable
private fun ChallengeProgress(state: DisciplineRepository.ChallengeState) {
  if (!state.started) {
    Text(
      text = stringResource(R.string.challenge_not_started),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }
  Spacer(Modifier.height(2.dp))
  LinearProgressIndicator(
    progress = { state.passedDays.toFloat() / state.totalDays },
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
  )
  Text(
    text = stringResource(R.string.challenge_progress, state.passedDays, state.totalDays),
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  when {
    state.completed ->
      Text(
        text = stringResource(R.string.challenge_completed),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
      )
    state.violatedToday ->
      Text(
        text = stringResource(R.string.challenge_violated),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error,
      )
  }
}

/** زرار واحد: بدء التحدي أو إلغاؤه. */
@Composable
private fun ChallengeActions(
  state: DisciplineRepository.ChallengeState,
  onStart: () -> Unit,
  onStop: () -> Unit,
) {
  Row(horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs)) {
    if (state.started) {
      OutlinedButton(onClick = onStop) {
        Text(stringResource(R.string.challenge_stop))
      }
    } else {
      Button(onClick = onStart) {
        Text(stringResource(R.string.challenge_start))
      }
    }
  }
}
