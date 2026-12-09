package com.pausely.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pausely.app.R
import com.pausely.app.data.AlternativesRepository
import com.pausely.app.data.HobbyCatalog
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.UsefulActivities
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import kotlinx.coroutines.launch

/**
 * البدائل المفيدة + القراءة + استعادة الانتباه في شاشة واحدة: المدخل فيه
 * ثلاث صفوف، وكل صف بيفتح شاشته الكاملة، والرجوع بيرجّع للمدخل.
 */
@Composable
fun AttentionHubRoute(onBack: () -> Unit) {
  var tab by rememberSaveable { mutableStateOf(0) }

  Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
    ScreenTopBar(
      title = stringResource(R.string.boost_title),
      subtitle = stringResource(R.string.boost_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    SectionTabs(labels = ATTENTION_TABS, selected = tab, onSelect = { tab = it })
    androidx.compose.runtime.CompositionLocalProvider(LocalHideScreenTopBar provides true) {
      SectionPage(index = tab, modifier = Modifier.weight(1f)) { current ->
        when (current) {
          0 -> AlternativesRoute(onBack = onBack)
          1 -> ReadingHubRoute(onBack = onBack)
          else -> AttentionRecoveryRoute(onBack = onBack)
        }
      }
    }
  }
}

private val ATTENTION_TABS =
  listOf(R.string.alternatives_shortcut, R.string.reading_shortcut, R.string.attention_shortcut)

/** بدائل اليوم كصفحة كاملة: نفس كارت البدائل اللي كان حوارًا في الرئيسية. */
@Composable
private fun AlternativesRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val settings = remember { SettingsRepository(context) }
  val repository = remember { AlternativesRepository(context) }
  val scope = rememberCoroutineScope()
  val activities by repository.today.collectAsStateWithLifecycle(initialValue = emptyList())
  val hobbies by settings.hobbies.collectAsStateWithLifecycle(initialValue = emptyList())
  var showLogActivity by rememberSaveable { mutableStateOf(false) }
  var showHobbies by rememberSaveable { mutableStateOf(false) }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.alternatives_shortcut),
      subtitle = stringResource(R.string.boost_alt_desc),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )
    Spacer(Modifier.height(10.dp))
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
      ActivitiesCard(
        activities = activities,
        onMarkDone = { name -> scope.launch { repository.markDone(name) } },
        onLogActivity = { showLogActivity = true },
        onEditHobbies = { showHobbies = true },
      )
    }
  }

  if (showLogActivity) {
    ActivityPickerDialog(
      options =
        (UsefulActivities.defaults(context) + hobbies.map { HobbyCatalog.label(context, it) })
          .distinct(),
      onPick = { name ->
        scope.launch { repository.markDone(name) }
        showLogActivity = false
      },
      onDismiss = { showLogActivity = false },
    )
  }

  if (showHobbies) {
    HobbiesDialog(
      current = hobbies,
      onSave = { updated ->
        scope.launch { settings.setHobbies(updated) }
        showHobbies = false
      },
      onDismiss = { showHobbies = false },
    )
  }
}

