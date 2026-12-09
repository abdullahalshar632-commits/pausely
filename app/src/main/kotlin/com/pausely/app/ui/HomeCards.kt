package com.pausely.app.ui
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.contentDescription
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.data.ProtectionState
import com.pausely.app.data.ProtectionStatusRules
import com.pausely.app.data.RecoveryScore
import com.pausely.app.data.SettingsRepository
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** حالة تحميل قصيرة بدل رسالة "مفيش بيانات" الكاذبة. */
@Composable
internal fun LoadingHint() {
  Box(
    modifier = Modifier.fillMaxWidth().height(180.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = stringResource(R.string.home_loading),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
internal fun ScoreCard(score: RecoveryScore.Score?) {
  var expanded by remember { mutableStateOf(false) }
  val progress = if (score == null || score.max == 0) 0f else score.total.toFloat() / score.max
  val scheme = MaterialTheme.colorScheme
  // لوحة بطل زجاجية: حافة بتدرّج + لمعة داخلية + هالة ورا الرقم — البطاقة
  // اللي بتستقبل أهم رقم في التطبيق لازم تكون اللحظة الأفخم في الشاشة.
  HeroPanel(
    modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
    contentPadding = 0.dp,
  ) {
    Box {
      // هالة الإشارة ورا الرقم الكبير بس — البطاقة كلها مش متوهجة.
      SignalHalo(
        modifier = Modifier.size(190.dp).align(Alignment.TopEnd).offset(x = 26.dp, y = (-34).dp),
        intensity = 0.20f,
      )
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = PauselySpacing.Md, vertical = 14.dp)
      ) {
      ScoreCardHeader(expanded = expanded)
      Spacer(Modifier.height(PauselySpacing.Sm))
      ScoreNumberRow(score = score, progress = progress, scheme = scheme)
      Spacer(Modifier.height(PauselySpacing.Xxs))
      Text(
        text =
          if (score == null) stringResource(R.string.home_loading)
          else stringResource(RecoveryScore.verdictRes(score.total)),
        style = MaterialTheme.typography.titleMedium,
        color = scheme.onSurface,
      )
      Spacer(Modifier.height(PauselySpacing.Md))
      MetricScale(progress = progress)
      PauselyExpandable(expanded = expanded) { ScorePartsList(score = score, scheme = scheme) }
      }
    }
  }
}

/** عنوان المقياس + سهم الفتح/الطوي. */
@Composable
private fun ScoreCardHeader(expanded: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Row(verticalAlignment = Alignment.CenterVertically) {
    BreathingDot(dotSize = 5.dp)
    Spacer(Modifier.width(PauselySpacing.Xs))
    Text(
      text = stringResource(R.string.score_title),
      style = MaterialTheme.typography.labelMedium,
      color = scheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    // سهم واحد بيلف مع الحالة — مش أيقونتين بيتبدلوا.
    PauselyChevron(
      expanded = expanded,
      tint = scheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
  }
}

/** الرقم الكبير + «من ١٠٠» + النسبة المئوية في نفس السطر. */
@Composable
private fun ScoreNumberRow(
  score: RecoveryScore.Score?,
  progress: Float,
  scheme: ColorScheme,
) {
  // الرقم بيقود السطر (بداية القراءة في RTL)، والحكم تحته، والنسبة بعيدة.
  Row(verticalAlignment = Alignment.Bottom) {
    // الرقم عدّاد: أسطوانة لكل خانة بتلف للرقم الجديد بدل ما النص ينط.
    if (score == null) {
      Text(
        text = "—",
        style = MaterialTheme.typography.displaySmall,
        color = scheme.onSurface,
      )
    } else {
      OdometerNumber(
        value = score.total,
        style = MaterialTheme.typography.displaySmall,
        color = scheme.onSurface,
      )
    }
    Spacer(Modifier.width(PauselySpacing.Xs))
    Text(
      text = if (score == null) " " else stringResource(R.string.score_out_of, score.max),
      style = MaterialTheme.typography.labelSmall,
      color = scheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 8.dp),
    )
    Spacer(Modifier.weight(1f))
    // وقت التحميل: سطر واحد بس، بدل ما نفس العبارة تتكرر مرتين.
    if (score != null) {
      Text(
        text = stringResource(R.string.score_progress, (progress * 100).toInt()).arabicDigits(),
        style = MaterialTheme.typography.labelSmall,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp),
      )
    }
  }
}

/** تفصيل بنود التقييم — بيظهر عند الطلب بس. */
@Composable
private fun ScorePartsList(score: RecoveryScore.Score?, scheme: ColorScheme) {
  Column(
    verticalArrangement = Arrangement.spacedBy(7.dp),
    modifier = Modifier.padding(top = 10.dp),
  ) {
    score?.parts?.forEach { part ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = stringResource(part.labelRes),
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = stringResource(R.string.score_points, part.points, part.max),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
    Text(
      text = stringResource(R.string.score_hint),
      style = MaterialTheme.typography.labelSmall,
      color = scheme.onSurfaceVariant,
    )
  }
}

/**
 * تقييم تعافي الدماغ: رقم واحد من ١٠٠ + تفصيل البنود عند الطلب.
 * مطوي افتراضيًا عشان الشاشة الرئيسية تفضل عن الأرقام اليومية.
 */
/**
 * حالة الحماية: شغالة ولا واقفة، وآخر فحص تلقائي إمتى.
 *
 * الأرقام من غير الحماية بتبقى ناقصة، فالشاشة بتقول ده صريح بدل ما تسيبه
 * للمستخدم يكتشفه بعد يومين. «زار الإصلاح» بيشغّل الخدمة من هنا على طول.
 */
@Composable
internal fun ProtectionStatusCard(running: Boolean, onStart: () -> Unit) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val lastCheck by settings.lastProtectionCheck.collectAsStateWithLifecycle(initialValue = 0L)
  val restartBlocked by
    settings.protectionRestartBlocked.collectAsStateWithLifecycle(initialValue = false)
  // وقت استيقاظ: النوم العميق بيوقف النبضة، فالقياس بساعة حيطة كان بيحمّر
  // البطاقة غلط كل صبح.
  val now = android.os.SystemClock.uptimeMillis()
  val minutes = ProtectionStatusRules.ageMinutes(lastCheck, now)
  // الحالة من قاعدة نقية متستّرة: شغالة/ميتة نبضتها/النظام رفض يرجعها.
  val state =
    ProtectionStatusRules.state(
      running = running,
      lastCheck = lastCheck,
      restartBlocked = restartBlocked,
      now = now,
    )
  val healthy = state == ProtectionState.Healthy
  val scheme = MaterialTheme.colorScheme
  val detail = protectionDetail(state, lastCheck, minutes)

  Card(
    border = BorderStroke(1.dp, if (healthy) scheme.outlineVariant else scheme.error.copy(alpha = 0.35f)),
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (healthy) scheme.surfaceContainerLow else scheme.errorContainer.copy(alpha = 0.45f)
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier.padding(horizontal = PauselySpacing.Sm + 2.dp, vertical = PauselySpacing.Sm),
    ) {
      // برعم الحماية: مفتوح على إشارة سليمة، ومنضم على حمرا لما الحماية تقع —
      // الحالة بتبان من الشكل نفسه قبل ما النص يتقري.
      BloomPetals(
        open = healthy,
        color = if (healthy) scheme.primary else scheme.error,
        modifier = Modifier.size(30.dp),
      )
      Spacer(Modifier.width(PauselySpacing.Xs))
      ProtectionStatusLabel(healthy = healthy, detail = detail)
      if (!healthy) {
        Spacer(Modifier.width(PauselySpacing.Xs))
        TextButton(onClick = onStart) {
          Text(
            text = stringResource(R.string.protection_status_fix),
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

/** عنوان البطاقة وسطر الحالة — في RowScope عشان ياخد باقي العرض بعد البرعم. */
@Composable
internal fun RowScope.ProtectionStatusLabel(healthy: Boolean, detail: String) {
  Column(modifier = Modifier.weight(1f)) {
    Text(
      text =
        stringResource(
          if (healthy) R.string.protection_status_ok else R.string.protection_status_down
        ),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      text = detail,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/**
 * سطر الحالة: لسه مفيش فحص، أو النبضة اتفطست، أو النظام منع الإرجاع، وإلا
 * الوقت اللي فات على آخر فحص حقيقي.
 */
@Composable
internal fun protectionDetail(
  state: ProtectionState,
  lastCheck: Long,
  minutes: Int,
): String =
  when (state) {
    ProtectionState.Starting -> stringResource(R.string.protection_status_pending)
    ProtectionState.Stale -> stringResource(R.string.protection_status_stale)
    ProtectionState.RestartBlocked -> stringResource(R.string.protection_status_restart_blocked)
    ProtectionState.Healthy,
    ProtectionState.Stopped ->
      if (ProtectionStatusRules.neverChecked(lastCheck))
        stringResource(R.string.protection_status_pending)
      else stringResource(R.string.protection_status_checked, minutes.coerceAtLeast(1))
  }

@Composable
internal fun RecoveryHomeCard(onOpenRecovery: () -> Unit) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    onClick = onOpenRecovery,
    shape = RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = PauselySpacing.Sm),
    ) {
      Box(
        modifier =
          Modifier.size(38.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Refresh,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.recovery_home_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = stringResource(R.string.recovery_home_body),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
          text = stringResource(R.string.recovery_open),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

/** دخول متدرّج: كل صف يظهر بعد الذي قبله بفارق بسيط، بإيقاع واحد. */
@Composable
internal fun EnterAnimation(index: Int, content: @Composable () -> Unit) {
  var shown by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    delay((index * PauselyMotion.Stagger).coerceAtMost(320L))
    shown = true
  }
  AnimatedVisibility(
    visible = shown,
    enter =
      fadeIn(tween(PauselyMotion.Base, easing = PauselyMotion.Emphasized)) +
        slideInVertically(tween(PauselyMotion.Base, easing = PauselyMotion.Emphasized)) { it / 10 },
  ) {
    content()
  }
}
