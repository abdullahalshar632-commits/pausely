package com.pausely.app.ui

import com.pausely.app.ui.theme.PauselySpacing
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.ui.theme.PauselyRadius
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.pausely.app.R
import com.pausely.app.util.Permissions

/**
 * ربط الشاشة بالنظام: الحالة بتتقرأ من النظام على طول عبر [rememberLivePermissionState]،
 * مش مرة واحدة عند الدخول.
 */
@Composable
fun WelcomeRoute(onStart: () -> Unit) {
  val context = LocalContext.current
  val state = rememberLivePermissionState()

  WelcomeScreen(
    state = state,
    onRequestUsageAccess = { Permissions.openUsageAccessSettings(context) },
    onRequestOverlay = { Permissions.openOverlaySettings(context) },
    onRequestNotifications = {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Permissions.requestRuntimePermission(context, Manifest.permission.POST_NOTIFICATIONS)
      } else {
        Permissions.openNotificationSettings(context)
      }
    },
    onRequestBatteryExemption = { Permissions.openBatteryExemptionSettings(context) },
    onRequestBrowserService = { Permissions.openAccessibilitySettings(context) },
    onStart = { if (PermissionState.read(context).canStart) onStart() },
  )
}

/**
 * حالة الصلاحيات الحيّة: بتتقرأ كل ثانية وهي الشاشة في المقدمة، مش بس عند العودة
 * للتطبيق. النظام ساعات بيرجّع التطبيق لنفس الـresume بعد ما الصلاحية تتغيّر من برّه
 * (نافذة نظام فوقنا، أو منح من إعدادات سريعة)، فالعدّاد كان بيفضل قديم لحد ما
 * المستخدم يخرج ويرجع. القراءة بتقف أول ما الشاشة تخرج من المقدمة.
 */
@Composable
internal fun rememberLivePermissionState(): PermissionState {
  val context = LocalContext.current
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  var state by remember { mutableStateOf(PermissionState.read(context)) }

  LaunchedEffect(Unit) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      while (isActive) {
        // تعيين قيمة مساوية لا يعيد التركيب، فمفيش تكلفة بصرية للقراءة المتكررة.
        state = PermissionState.read(context)
        delay(PERMISSION_POLL_MS)
      }
    }
  }
  return state
}

/** كل قد إيه نعيد قراءة الصلاحيات وإحنا في المقدمة. */
private const val PERMISSION_POLL_MS = 1_000L

/** محتوى الشاشة: يعتمد على حالة جاهزة فقط، وقابل للمعاينة والاختبار بدون سياق النظام. */
@Composable
internal fun WelcomeScreen(
  state: PermissionState,
  onRequestUsageAccess: () -> Unit,
  onRequestOverlay: () -> Unit,
  onRequestNotifications: () -> Unit,
  onRequestBatteryExemption: () -> Unit,
  onRequestBrowserService: () -> Unit,
  onStart: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val total = 5
  val progress = state.grantedCount.toFloat() / total

  AppBackground(modifier = modifier) {
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
      Column(
        modifier =
          Modifier.weight(1f).verticalScroll(rememberScrollState())
            .padding(horizontal = PauselySpacing.Lg, vertical = PauselySpacing.Md),
        verticalArrangement = Arrangement.spacedBy(PauselySpacing.Sm),
      ) {
        WelcomeHeader(grantedCount = state.grantedCount, total = total, progress = progress)
        WelcomeIntro()
        WelcomePrivacyCard(grantedCount = state.grantedCount, total = total, progress = progress)

        Spacer(Modifier.height(2.dp))

        PermissionRows(
          state = state,
          onRequestUsageAccess = onRequestUsageAccess,
          onRequestOverlay = onRequestOverlay,
          onRequestNotifications = onRequestNotifications,
          onRequestBrowserService = onRequestBrowserService,
          onRequestBatteryExemption = onRequestBatteryExemption,
        )
      }

      WelcomeFooter(canStart = state.canStart, onStart = onStart)
    }
  }
}

/** عنوان الشاشة وعدّاد الصلاحيات وشريط التقدم. */
@Composable
private fun WelcomeHeader(grantedCount: Int, total: Int, progress: Float) {
  val scheme = MaterialTheme.colorScheme
  Reveal(index = 0) {
    Column {
      Row(verticalAlignment = Alignment.CenterVertically) {
        KineticMark(size = 38.dp)
        Spacer(Modifier.width(PauselySpacing.Xs))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.permissions_heading),
            style = MaterialTheme.typography.titleLarge,
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            BreathingDot(dotSize = 5.dp)
            Spacer(Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.setup_step, 2, 3),
              style = MaterialTheme.typography.labelSmall,
              color = scheme.onSurfaceVariant,
            )
          }
        }
        Surface(shape = CircleShape, color = scheme.primaryContainer) {
          Text(
            text = stringResource(R.string.permissions_ready, grantedCount, total),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
      Spacer(Modifier.height(PauselySpacing.Sm))
      StepProgress(progress = progress)
    }
  }
}

/** العنوان والنص التمهيدي. */
@Composable
private fun WelcomeIntro() {
  val scheme = MaterialTheme.colorScheme
  Reveal(index = 1) {
    Column {
      Spacer(Modifier.height(PauselySpacing.Xxs))
      Text(
        text = stringResource(R.string.welcome_title),
        style = MaterialTheme.typography.headlineMedium,
      )
      Spacer(Modifier.height(PauselySpacing.Xxs))
      Text(
        text = stringResource(R.string.welcome_body),
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
      )
    }
  }
}

/** كارت خصوصية قصير مع دايرة النسبة. */
@Composable
private fun WelcomePrivacyCard(grantedCount: Int, total: Int, progress: Float) {
  val scheme = MaterialTheme.colorScheme
  Reveal(index = 2) {
    Surface(
      shape = RoundedCornerShape(PauselyRadius.Card),
      color = scheme.surfaceContainerLow,
      border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
      modifier = Modifier.fillMaxWidth().padding(top = PauselySpacing.Xxs),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.permissions_summary),
            style = MaterialTheme.typography.titleSmall,
          )
          Spacer(Modifier.height(2.dp))
          Text(
            text = stringResource(R.string.welcome_privacy),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.width(10.dp))
        Box(contentAlignment = Alignment.Center) {
          SignalHalo(modifier = Modifier.size(74.dp), intensity = 0.20f)
          ProgressRing(
            progress = progress,
            modifier = Modifier.size(56.dp),
            color = scheme.primary,
            trackColor = scheme.surfaceContainerHighest,
            strokeWidth = 5f,
          ) {
            Text(
              text = "$grantedCount/$total",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = scheme.primary,
            )
          }
        }
      }
    }
  }
}

/** الصلاحيات الخمسة بترتيبها وأيقوناتها. */
@Composable
private fun PermissionRows(
  state: PermissionState,
  onRequestUsageAccess: () -> Unit,
  onRequestOverlay: () -> Unit,
  onRequestNotifications: () -> Unit,
  onRequestBrowserService: () -> Unit,
  onRequestBatteryExemption: () -> Unit,
) {
  val scheme = MaterialTheme.colorScheme
  PermissionCard(
    index = 3,
    granted = state.usageAccess,
    title = stringResource(R.string.permission_usage_title),
    description = stringResource(R.string.permission_usage_desc),
    required = true,
    icon = Icons.Rounded.QueryStats,
    tint = scheme.primary,
    onGrant = onRequestUsageAccess,
  )
  PermissionCard(
    index = 4,
    granted = state.overlay,
    title = stringResource(R.string.permission_overlay_title),
    description = stringResource(R.string.permission_overlay_desc),
    required = true,
    icon = Icons.Rounded.Layers,
    tint = scheme.secondary,
    onGrant = onRequestOverlay,
  )
  PermissionCard(
    index = 5,
    granted = state.notifications,
    title = stringResource(R.string.permission_notifications_title),
    description = stringResource(R.string.permission_notifications_desc),
    required = false,
    icon = Icons.Rounded.Notifications,
    tint = scheme.tertiary,
    onGrant = onRequestNotifications,
  )
  PermissionCard(
    index = 6,
    granted = state.browserService,
    title = stringResource(R.string.permission_accessibility_title),
    description = stringResource(R.string.permission_accessibility_desc),
    required = false,
    icon = Icons.Rounded.AccessibilityNew,
    tint = scheme.secondary,
    onGrant = onRequestBrowserService,
  )
  PermissionCard(
    index = 7,
    granted = state.batteryExempt,
    title = stringResource(R.string.permission_battery_title),
    description = stringResource(R.string.permission_battery_desc),
    required = false,
    icon = Icons.Rounded.BatteryChargingFull,
    tint = scheme.tertiary,
    onGrant = onRequestBatteryExemption,
  )
}

/** زر البدء وتلميحه لو لسه فيه صلاحية أساسية ناقصة. */
@Composable
private fun WelcomeFooter(canStart: Boolean, onStart: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Surface(color = scheme.background, modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(horizontal = PauselySpacing.Lg, vertical = PauselySpacing.Sm)) {
      PrimaryAction(
        label = stringResource(R.string.welcome_start),
        onClick = onStart,
        enabled = canStart,
        icon = Icons.AutoMirrored.Rounded.ArrowForward,
        modifier = Modifier.fillMaxWidth(),
      )
      if (!canStart) {
        Spacer(Modifier.height(6.dp))
        Text(
          text = stringResource(R.string.welcome_start_hint),
          style = MaterialTheme.typography.labelSmall,
          color = scheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

@Composable
private fun PermissionCard(
  granted: Boolean,
  title: String,
  description: String,
  required: Boolean,
  icon: ImageVector,
  tint: Color,
  onGrant: () -> Unit,
  index: Int = 0,
) {
  val scheme = MaterialTheme.colorScheme
  val border by
    animateColorAsState(
      targetValue =
        if (granted) scheme.primary.copy(alpha = 0.5f)
        else scheme.outlineVariant.copy(alpha = 0.5f),
      animationSpec = PauselyMotion.tween(PauselyMotion.Base),
      label = "permissionBorder",
    )
  Reveal(index = index) {
    Surface(
      shape = RoundedCornerShape(PauselyRadius.Card),
      color = scheme.surfaceContainerLow,
      border = BorderStroke(1.dp, border),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PermissionTextBlock(title = title, description = description, icon = icon, tint = tint)
        PermissionStatusRow(granted = granted, required = required, onGrant = onGrant)
      }
    }
  }
}

/** أيقونة الصلاحية وشرحها. */
@Composable
private fun PermissionTextBlock(
  title: String,
  description: String,
  icon: ImageVector,
  tint: Color,
) {
  Row(verticalAlignment = Alignment.Top) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, style = MaterialTheme.typography.titleSmall)
      Spacer(Modifier.height(3.dp))
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** علامة «إلزامي/اختياري»، ومعاها حالة الصلاحية أو زر الطلب. */
@Composable
private fun PermissionStatusRow(granted: Boolean, required: Boolean, onGrant: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Row(verticalAlignment = Alignment.CenterVertically) {
    Surface(
      shape = CircleShape,
      color = if (required) scheme.secondaryContainer else scheme.surfaceContainerHigh,
    ) {
      Text(
        text = stringResource(
          if (required) R.string.permission_required else R.string.permission_optional
        ),
        style = MaterialTheme.typography.labelSmall,
        color = if (required) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = PauselySpacing.Xs, vertical = 3.dp),
      )
    }
    Spacer(Modifier.weight(1f))
    if (granted) {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = null,
        tint = scheme.primary,
        modifier = Modifier.size(16.dp),
      )
      Spacer(Modifier.width(5.dp))
      Text(
        text = stringResource(R.string.permission_granted),
        style = MaterialTheme.typography.labelMedium,
        color = scheme.primary,
      )
    } else {
      TextButton(
        onClick = onGrant,
        contentPadding =
          androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.RadioButtonUnchecked,
          contentDescription = null,
          tint = scheme.onSurfaceVariant,
          modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(stringResource(R.string.permission_grant))
      }
    }
  }
}
