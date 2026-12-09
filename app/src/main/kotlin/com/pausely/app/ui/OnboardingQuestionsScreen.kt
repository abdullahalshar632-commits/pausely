package com.pausely.app.ui

import com.pausely.app.ui.theme.PauselySpacing
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pausely.app.ui.theme.MinTouchTarget
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.R
import com.pausely.app.data.HobbyCatalog
import com.pausely.app.data.InstalledApp
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.ReductionGoal
import com.pausely.app.data.ScrollWindow
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.WatchedApp
import com.pausely.app.util.arabicDigits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** سؤالان إلزاميان وثلاثة اختيارية — كل سؤال زائد يقلّل من يكمل الإعداد. */
private const val TOTAL_STEPS = 6
private const val OPTIONAL_FROM_STEP = 4

/** هوايات شائعة تُعين المستخدم بدل ما يكتب من الصفر. */
internal val HOBBY_PRESETS = HobbyCatalog.presets

/**
 * أسئلة الإعداد (بعد الصلاحيات، لا قبلها): تطبيقات المراقبة، الحد اليومي،
 * نوع التدخل، ثم سؤالان اختياريان (وقت التمرير والهدف) يغذّيان شاشة الاحتكاك.
 */
@Composable
fun OnboardingQuestionsRoute(onFinish: () -> Unit) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val appsRepository = remember { InstalledAppsRepository(context) }
  val scope = rememberCoroutineScope()

  val installed by
    produceState<List<InstalledApp>?>(null) {
      value = withContext(Dispatchers.IO) { appsRepository.loadLaunchableApps() }
    }

  var step by remember { mutableStateOf(0) }
  var selected by remember { mutableStateOf(emptySet<String>()) }
  var preselectApplied by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }
  var limitMinutes by remember { mutableStateOf(60) }
  var customLimit by remember { mutableStateOf("") }
  var frictionScreen by remember { mutableStateOf(true) }
  var scrollWindow by remember { mutableStateOf<ScrollWindow?>(null) }
  var goal by remember { mutableStateOf<ReductionGoal?>(null) }
  var hobbies by remember { mutableStateOf<Set<String>>(emptySet()) }

  // هوايات محفوظة من قبل (لو رجع لأسئلة الإعداد تاني).
  LoadSavedHobbies(settings = settings, onLoaded = { hobbies = it })

  // التحديد المسبق للتطبيقات المستهدفة الموجودة فعلًا على الجهاز (FR-03).
  PreselectTargetedApps(
    installed = installed,
    applied = preselectApplied,
    onApply = { selected = it },
    onApplied = { preselectApplied = true },
  )

  val effectiveLimit = effectiveLimitOf(limitMinutes, customLimit)
  val canContinue = canContinueAt(step, selected, effectiveLimit)

  fun finish() {
    scope.launch {
      saveAnswers(settings, hobbies, selected, effectiveLimit, frictionScreen, scrollWindow, goal)
      onFinish()
    }
  }

  fun advance() {
    if (step < TOTAL_STEPS - 1) step++ else finish()
  }

  BackHandler(enabled = step > 0) { step-- }

  OnboardingQuestionsScreen(
    step = step,
    draft = OnboardingDraft(
      hobbies = hobbies,
      apps = installed,
      selectedApps = selected,
      query = query,
      limitMinutes = limitMinutes,
      customLimit = customLimit,
      frictionScreen = frictionScreen,
      scrollWindow = scrollWindow,
      goal = goal,
    ),
    canContinue = canContinue,
    onHobbiesChange = { hobbies = it },
    onQueryChange = { query = it },
    onToggleApp = { packageName, checked ->
      selected = if (checked) selected + packageName else selected - packageName
    },
    onLimitChoice = { limitMinutes = it },
    onCustomLimitChange = { customLimit = it.filter(Char::isDigit).take(3) },
    onInterventionChange = { frictionScreen = it },
    onWindowChange = { scrollWindow = if (scrollWindow == it) null else it },
    onGoalChange = { goal = if (goal == it) null else it },
    onNext = { advance() },
    onSkip = { advance() },
    onBack = { if (step > 0) step-- },
  )
}

/** إجابات الإعداد المجمّعة لحد الخطوة الحالية. */
internal data class OnboardingDraft(
  val hobbies: Set<String> = emptySet(),
  val apps: List<InstalledApp>? = null,
  val selectedApps: Set<String> = emptySet(),
  val query: String = "",
  val limitMinutes: Int = 60,
  val customLimit: String = "",
  val frictionScreen: Boolean = true,
  val scrollWindow: ScrollWindow? = null,
  val goal: ReductionGoal? = null,
)

/** الحد اليومي الفعلي: أزرار الحد أو الرقم المخصص. */
private fun effectiveLimitOf(limitMinutes: Int, customLimit: String): Int =
  if (limitMinutes > 0) limitMinutes else customLimit.toIntOrNull() ?: 0

/** هل ينفع نكمل من الخطوة دي؟ */
private fun canContinueAt(step: Int, selectedApps: Set<String>, effectiveLimit: Int): Boolean =
  when (step) {
    1 -> selectedApps.isNotEmpty()
    2 -> effectiveLimit in 1..720
    else -> true
  }

/** حفظ الإجابات قبل الخروج من الأسئلة. */
private suspend fun saveAnswers(
  settings: SettingsRepository,
  hobbies: Set<String>,
  selectedApps: Set<String>,
  effectiveLimit: Int,
  frictionScreen: Boolean,
  scrollWindow: ScrollWindow?,
  goal: ReductionGoal?,
) {
  settings.setHobbies(hobbies)
  settings.setWatchedApps(selectedApps.map { WatchedApp(it, effectiveLimit) })
  settings.setUseOverlay(frictionScreen)
  settings.setScrollWindow(scrollWindow)
  settings.setGoal(goal)
}

/** هوايات محفوظة من قبل (لو رجع لأسئلة الإعداد تاني). */
@Composable
private fun LoadSavedHobbies(settings: SettingsRepository, onLoaded: (Set<String>) -> Unit) {
  LaunchedEffect(Unit) {
    onLoaded(withContext(Dispatchers.IO) { settings.hobbies.first() }.toSet())
  }
}

/** التحديد المسبق للتطبيقات المستهدفة الموجودة فعلًا على الجهاز (FR-03). */
@Composable
private fun PreselectTargetedApps(
  installed: List<InstalledApp>?,
  applied: Boolean,
  onApply: (Set<String>) -> Unit,
  onApplied: () -> Unit,
) {
  LaunchedEffect(installed) {
    if (applied) return@LaunchedEffect
    val apps = installed ?: return@LaunchedEffect
    onApplied()
    onApply(apps.filter { it.isTargeted }.map { it.packageName }.toSet())
  }
}

@Composable
internal fun OnboardingQuestionsScreen(
  step: Int,
  draft: OnboardingDraft,
  canContinue: Boolean,
  onHobbiesChange: (Set<String>) -> Unit,
  onQueryChange: (String) -> Unit,
  onToggleApp: (String, Boolean) -> Unit,
  onLimitChoice: (Int) -> Unit,
  onCustomLimitChange: (String) -> Unit,
  onInterventionChange: (Boolean) -> Unit,
  onWindowChange: (ScrollWindow) -> Unit,
  onGoalChange: (ReductionGoal) -> Unit,
  onNext: () -> Unit,
  onSkip: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scheme = MaterialTheme.colorScheme

  AppBackground(modifier = modifier) {
  Column(
    modifier =
      Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = PauselySpacing.Lg, vertical = 14.dp),
  ) {
    OnboardingTopBar(step = step, onBack = onBack)

    Spacer(Modifier.height(PauselySpacing.Md))
    StepTicks(step = step, total = TOTAL_STEPS)

    Box(modifier = Modifier.weight(1f).padding(top = PauselySpacing.Md)) {
      AnimatedContent(
        targetState = step,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
        label = "question",
      ) { current ->
        QuestionStep(
          step = current,
          draft = draft,
          onHobbiesChange = onHobbiesChange,
          onQueryChange = onQueryChange,
          onToggleApp = onToggleApp,
          onLimitChoice = onLimitChoice,
          onCustomLimitChange = onCustomLimitChange,
          onInterventionChange = onInterventionChange,
          onWindowChange = onWindowChange,
          onGoalChange = onGoalChange,
        )
      }
    }

    // زر «التالي» معطّل على خطوة التطبيقات لأن الاختيار إلزامي — نوضّح السبب بدل زر صامت.
    if (step == 1 && !canContinue) {
      Text(
        text = stringResource(R.string.q_apps_required_hint),
        style = MaterialTheme.typography.labelSmall,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.padding(top = PauselySpacing.Xs),
      )
    }
    Spacer(Modifier.height(PauselySpacing.Sm))
    Hairline(color = scheme.outlineVariant.copy(alpha = 0.6f))
    OnboardingNavBar(step = step, canContinue = canContinue, onNext = onNext, onSkip = onSkip)
  }
  }
}

/** الشريط العلوي: رجوع أو العلامة، ورقم الخطوة. */
@Composable
private fun OnboardingTopBar(step: Int, onBack: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Row(verticalAlignment = Alignment.CenterVertically) {
    if (step > 0) {
      FilledIconButton(
        onClick = onBack,
        shape = CircleShape,
        colors =
          IconButtonDefaults.filledIconButtonColors(
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurface,
          ),
        modifier = Modifier.size(MinTouchTarget),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = stringResource(R.string.onboarding_back),
          modifier = Modifier.size(18.dp),
        )
      }
    } else {
      BrandMark(size = 38.dp)
    }
    Spacer(Modifier.width(PauselySpacing.Sm))
    Text(
      text = stringResource(R.string.onboarding_setup_title),
      style = MaterialTheme.typography.labelSmall,
      color = scheme.primary,
      letterSpacing = 1.5.sp,
      modifier = Modifier.weight(1f),
    )
    StepReadout(step = step, total = TOTAL_STEPS)
  }
}

/** تذييل الأسئلة: «تخطى» (لما ينفع) و«التالي/إنهاء». */
@Composable
private fun OnboardingNavBar(
  step: Int,
  canContinue: Boolean,
  onNext: () -> Unit,
  onSkip: () -> Unit,
) {
  val optional = step == 0 || step >= OPTIONAL_FROM_STEP
  Row(
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth().padding(top = PauselySpacing.Sm),
  ) {
    if (optional) {
      TextButton(onClick = onSkip, modifier = Modifier.weight(1f)) {
        Text(stringResource(R.string.onboarding_skip))
      }
    }
    Button(
      onClick = onNext,
      enabled = canContinue,
      shape = RoundedCornerShape(PauselyRadius.Button),
      modifier = Modifier.weight(if (optional) 1f else 2f).heightIn(min = 50.dp),
    ) {
      Text(
        stringResource(
          if (step == TOTAL_STEPS - 1) R.string.onboarding_finish else R.string.onboarding_next
        ),
        style = MaterialTheme.typography.titleSmall,
      )
      Spacer(Modifier.width(6.dp))
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

/** جسم الخطوة الحالية (سؤال واحد بس في كل مرة). */
@Composable
private fun QuestionStep(
  step: Int,
  draft: OnboardingDraft,
  onHobbiesChange: (Set<String>) -> Unit,
  onQueryChange: (String) -> Unit,
  onToggleApp: (String, Boolean) -> Unit,
  onLimitChoice: (Int) -> Unit,
  onCustomLimitChange: (String) -> Unit,
  onInterventionChange: (Boolean) -> Unit,
  onWindowChange: (ScrollWindow) -> Unit,
  onGoalChange: (ReductionGoal) -> Unit,
) {
  when (step) {
    0 -> HobbiesStep(selected = draft.hobbies, onChange = onHobbiesChange)
    1 ->
      AppsStep(
        apps = draft.apps,
        selected = draft.selectedApps,
        query = draft.query,
        onQueryChange = onQueryChange,
        onToggle = onToggleApp,
      )
    2 ->
      LimitStep(
        limitMinutes = draft.limitMinutes,
        customLimit = draft.customLimit,
        onChoice = onLimitChoice,
        onCustomLimitChange = onCustomLimitChange,
      )
    3 -> InterventionStep(frictionScreen = draft.frictionScreen, onChange = onInterventionChange)
    4 -> WindowStep(selected = draft.scrollWindow, onChange = onWindowChange)
    else -> GoalStep(selected = draft.goal, onChange = onGoalChange)
  }
}

/** رقم الخطوة الكبير: قراءة أداة، لا زخرفة. */
@Composable
private fun StepReadout(step: Int, total: Int) {
  val scheme = MaterialTheme.colorScheme
  Row(verticalAlignment = Alignment.Bottom) {
    Text(
      text = (step + 1).toString().padStart(2, '0').arabicDigits(),
      style = MaterialTheme.typography.headlineMedium,
      fontWeight = FontWeight.Bold,
      color = scheme.primary,
    )
    Text(
      text = " / " + total.arabicDigits(),
      style = MaterialTheme.typography.labelSmall,
      color = scheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 5.dp),
    )
  }
}

/** تقدّم بشرائح منفصلة — كل سؤال مُعلَّم على حدة. */
@Composable
private fun StepTicks(step: Int, total: Int) {
  val scheme = MaterialTheme.colorScheme
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    repeat(total) { index ->
      Box(
        Modifier.weight(1f).height(3.dp)
          .background(if (index <= step) scheme.primary else scheme.surfaceContainerHighest)
      )
    }
  }
}

/** أول سؤال: الهوايات — هي اللي هتتحول لبدائل لما يوصل للحد. */
@Composable
private fun HobbiesStep(selected: Set<String>, onChange: (Set<String>) -> Unit) {
  var custom by remember { mutableStateOf("") }
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    QuestionHeader(R.string.q_hobbies_title, R.string.q_hobbies_desc)

    HobbyPresetGrid(selected, onChange)

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      OutlinedTextField(
        value = custom,
        onValueChange = { custom = it.take(40) },
        label = { Text(stringResource(R.string.hobbies_add_label)) },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      Button(
        onClick = {
          val added = custom.trim()
          if (added.isNotEmpty()) onChange(selected + added)
          custom = ""
        },
        enabled = custom.isNotBlank(),
      ) { Text(stringResource(R.string.hobbies_add_action)) }
    }

    // هوايات مضافة بالنص (مش من القائمة) — تظهر كاختيار قابل للإزالة.
    val customSelected = selected.filter { name -> !HobbyCatalog.isPreset(name) }
    if (customSelected.isNotEmpty()) {
      Text(
        text = stringResource(R.string.hobbies_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      customSelected.forEach { name ->
        OptionCard(
          title = name,
          selected = true,
          onClick = { onChange(selected - name) },
        )
      }
    }
  }
}

/** شبكة الهوايات الجاهزة (عمودين): الاختيار بمفتاح ثابت مش بالنص المعروض. */
@Composable
private fun HobbyPresetGrid(selected: Set<String>, onChange: (Set<String>) -> Unit) {
  val context = LocalContext.current
  HOBBY_PRESETS.chunked(2).forEach { row ->
    Row(
      horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
      modifier = Modifier.fillMaxWidth(),
    ) {
      row.forEach { res ->
        val key = HobbyCatalog.key(context, res)
        HobbyChip(
          label = stringResource(res),
          selected = key in selected,
          onClick = { onChange(if (key in selected) selected - key else selected + key) },
          modifier = Modifier.weight(1f),
        )
      }
      if (row.size == 1) Spacer(Modifier.weight(1f))
    }
  }
}

@Composable
private fun AppsStep(
  apps: List<InstalledApp>?,
  selected: Set<String>,
  query: String,
  onQueryChange: (String) -> Unit,
  onToggle: (String, Boolean) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    QuestionHeader(R.string.q_apps_title, R.string.q_apps_desc)
    AppsSearchField(query = query, onQueryChange = onQueryChange)
    Spacer(Modifier.height(10.dp))

    if (apps == null) {
      Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    } else {
      val filtered =
        apps.filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
      LazyColumn(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 84.dp),
      ) {
        items(filtered, key = { it.packageName }) { app ->
          AppPickRow(
            app = app,
            selected = app.packageName in selected,
            onToggle = { onToggle(app.packageName, it) },
          )
        }
      }
    }
  }
}

/** حقل البحث عن تطبيق في خطوة التطبيقات. */
@Composable
private fun AppsSearchField(query: String, onQueryChange: (String) -> Unit) {
  OutlinedTextField(
    value = query,
    onValueChange = onQueryChange,
    leadingIcon = {
      Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
    },
    placeholder = { Text(stringResource(R.string.onboarding_search)) },
    singleLine = true,
    shape = RoundedCornerShape(PauselyRadius.Button),
    modifier = Modifier.fillMaxWidth(),
  )
}

/** صف تطبيق في القائمة: أيقونته واسمه ودائرة الاختيار. */
@Composable
private fun AppPickRow(app: InstalledApp, selected: Boolean, onToggle: (Boolean) -> Unit) {
  val context = LocalContext.current
  val scheme = MaterialTheme.colorScheme
  val icon = remember(app.packageName) { AppIcons.icon(context, app.packageName) }
  Surface(
    shape = RoundedCornerShape(PauselyRadius.Button),
    color = if (selected) scheme.primaryContainer.copy(alpha = 0.45f) else scheme.surfaceContainerLow,
    border =
      androidx.compose.foundation.BorderStroke(
        1.dp,
        if (selected) scheme.primary.copy(alpha = 0.45f)
        else scheme.outlineVariant.copy(alpha = 0.4f),
      ),
    modifier = Modifier.fillMaxWidth().clickable { onToggle(!selected) },
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = PauselySpacing.Sm, vertical = 9.dp),
    ) {
      AppThumbnail(icon = icon, fallback = app.label, size = 36)
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = app.label, style = MaterialTheme.typography.bodyLarge)
        if (app.isTargeted) {
          Text(
            text = stringResource(R.string.picker_targeted),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.primary,
          )
        }
      }
      SelectionDot(selected = selected)
    }
  }
}

/** دائرة اختيار موحّدة بدل Checkbox الافتراضي. */
@Composable
internal fun SelectionDot(selected: Boolean, size: androidx.compose.ui.unit.Dp = 22.dp) {
  val scheme = MaterialTheme.colorScheme
  Box(
    modifier =
      Modifier.size(size)
        .clip(CircleShape)
        .background(if (selected) scheme.primary else Color.Transparent)
        .then(
          if (selected) Modifier
          else Modifier.border(1.5.dp, scheme.outline, CircleShape)
        ),
    contentAlignment = Alignment.Center,
  ) {
    if (selected) {
      Icon(
        imageVector = Icons.Rounded.Check,
        contentDescription = null,
        tint = scheme.onPrimary,
        modifier = Modifier.size(size * 0.62f),
      )
    }
  }
}

@Composable
private fun LimitStep(
  limitMinutes: Int,
  customLimit: String,
  onChoice: (Int) -> Unit,
  onCustomLimitChange: (String) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    QuestionHeader(R.string.q_limit_title, R.string.q_limit_desc)
    OptionCard(
      title = stringResource(R.string.limit_30),
      selected = limitMinutes == 30,
      onClick = { onChoice(30) },
    )
    OptionCard(
      title = stringResource(R.string.limit_60),
      selected = limitMinutes == 60,
      onClick = { onChoice(60) },
    )
    OptionCard(
      title = stringResource(R.string.limit_120),
      selected = limitMinutes == 120,
      onClick = { onChoice(120) },
    )
    OptionCard(
      title = stringResource(R.string.limit_custom),
      selected = limitMinutes == 0,
      onClick = { onChoice(0) },
    )
    if (limitMinutes == 0) {
      OutlinedTextField(
        value = customLimit,
        onValueChange = onCustomLimitChange,
        label = { Text(stringResource(R.string.limit_custom_label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun InterventionStep(frictionScreen: Boolean, onChange: (Boolean) -> Unit) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    QuestionHeader(R.string.q_intervention_title, R.string.q_intervention_desc)
    OptionCard(
      title = stringResource(R.string.intervention_friction_title),
      description = stringResource(R.string.intervention_friction_desc),
      selected = frictionScreen,
      onClick = { onChange(true) },
    )
    OptionCard(
      title = stringResource(R.string.intervention_notification_title),
      description = stringResource(R.string.intervention_notification_desc),
      selected = !frictionScreen,
      onClick = { onChange(false) },
    )
  }
}

@Composable
private fun WindowStep(selected: ScrollWindow?, onChange: (ScrollWindow) -> Unit) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    QuestionHeader(R.string.q_window_title, R.string.q_window_desc)
    ScrollWindow.values().forEach { window ->
      OptionCard(
        title = stringResource(window.labelRes),
        selected = selected == window,
        onClick = { onChange(window) },
      )
    }
  }
}

@Composable
private fun GoalStep(selected: ReductionGoal?, onChange: (ReductionGoal) -> Unit) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    QuestionHeader(R.string.q_goal_title, R.string.q_goal_desc)
    ReductionGoal.values().forEach { goal ->
      OptionCard(
        title = stringResource(goal.labelRes),
        selected = selected == goal,
        onClick = { onChange(goal) },
      )
    }
  }
}

@Composable
private fun QuestionHeader(@StringRes titleRes: Int, @StringRes descriptionRes: Int) {
  val scheme = MaterialTheme.colorScheme
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = stringResource(titleRes),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(PauselySpacing.Xs))
    Text(
      text = stringResource(descriptionRes),
      style = MaterialTheme.typography.bodyMedium,
      color = scheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(PauselySpacing.Sm))
    Hairline(color = scheme.outlineVariant.copy(alpha = 0.6f))
    Spacer(Modifier.height(PauselySpacing.Xxs))
  }
}

/** هواية كشريحة مستديرة — الاختيار السريع مالوش لازمة صفوف طويلة. */
@Composable
private fun HobbyChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scheme = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(PauselyRadius.Chip),
    color = if (selected) scheme.primaryContainer else Color.Transparent,
    border = BorderStroke(
      1.dp,
      if (selected) scheme.primary.copy(alpha = 0.55f) else scheme.outlineVariant.copy(alpha = 0.55f),
    ),
    modifier = modifier.heightIn(min = MinTouchTarget).clickable { onClick() },
  ) {
    Box(
      modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
        modifier = Modifier.padding(horizontal = PauselySpacing.Xs, vertical = PauselySpacing.Xs),
      )
    }
  }
}

/** خيار واحد في سؤال: البطاقة كلها قابلة للنقر، والمؤشّر يوضّح الاختيار. */
@Composable
private fun OptionCard(
  title: String,
  selected: Boolean,
  onClick: () -> Unit,
  description: String? = null,
  modifier: Modifier = Modifier,
) {
  val scheme = MaterialTheme.colorScheme
  Column(
    modifier =
      modifier.fillMaxWidth()
        .background(if (selected) scheme.primary.copy(alpha = 0.07f) else Color.Transparent)
        .clickable { onClick() },
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Sm),
      modifier =
        Modifier.fillMaxWidth().heightIn(min = MinTouchTarget)
          .padding(horizontal = PauselySpacing.Xxs, vertical = PauselySpacing.Sm),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (description != null) {
          Spacer(Modifier.height(2.dp))
          Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
          )
        }
      }
      SelectionDot(selected = selected, size = 20.dp)
    }
    Hairline(color = scheme.outlineVariant.copy(alpha = 0.45f))
  }
}
