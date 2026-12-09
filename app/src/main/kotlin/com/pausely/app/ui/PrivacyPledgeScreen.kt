package com.pausely.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pausely.app.R
import com.pausely.app.ui.theme.MinTouchTarget
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing

/**
 * رسالة الخصوصية والصلاحيات: أول شاشة بيشوفها المستخدم (ومرة واحدة بس)،
 * وفيها الوعد + كل صلاحية بسببها في سطر، وزر موافقة واحد.
 */
@Composable
fun PrivacyPledgeRoute(onAccept: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  AppBackground {
    Column(
      modifier =
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
          .padding(horizontal = PauselySpacing.Xl, vertical = PauselySpacing.Lg),
    ) {
      PledgeHeader()

      Spacer(Modifier.height(PauselySpacing.Lg))
      PledgePromisesCard()

      Spacer(Modifier.height(PauselySpacing.Xl))
      SectionLabel(stringResource(R.string.privacy_pledge_permissions_title))
      Spacer(Modifier.height(PauselySpacing.Xs))
      Text(
        text = stringResource(R.string.privacy_pledge_permissions_note),
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(PauselySpacing.Sm))

      pledgePermissions().forEach { permission ->
        PermissionCard(permission)
        Spacer(Modifier.height(PauselySpacing.Xs))
      }

      Spacer(Modifier.height(PauselySpacing.Sm))
      Text(
        text = stringResource(R.string.privacy_pledge_revocable),
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(PauselySpacing.Lg))

      Button(
        onClick = onAccept,
        shape = RoundedCornerShape(PauselyRadius.Button),
        modifier = Modifier.fillMaxWidth().height(MinTouchTarget + 4.dp),
      ) {
        Text(
          text = stringResource(R.string.privacy_pledge_accept),
          style = MaterialTheme.typography.titleMedium,
        )
      }
      Spacer(Modifier.height(PauselySpacing.Lg))
    }
  }
}

/** علامة الشعار والعنوان والشرح وأول فاصل في الصفحة. */
@Composable
private fun PledgeHeader() {
  val scheme = MaterialTheme.colorScheme
  Reveal(index = 0) { KineticMark(size = 44.dp) }
  Spacer(Modifier.height(PauselySpacing.Xs))
  Reveal(index = 1) {
    Column {
      Text(
        text = stringResource(R.string.privacy_pledge_title),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
      )
      Spacer(Modifier.height(PauselySpacing.Xs))
      Text(
        text = stringResource(R.string.privacy_pledge_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
      )
    }
  }
  Spacer(Modifier.height(PauselySpacing.Md))
  SweepDivider()
}

/** كارت الوعود الثلاثة: مفيش حساب، مفيش سحابة، مفيش تتبع. */
@Composable
private fun PledgePromisesCard() {
  val scheme = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(PauselyRadius.Card),
    color = scheme.surfaceContainerLow,
    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(PauselySpacing.Md),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Sm),
    ) {
      PromiseLine(Icons.Rounded.Lock, stringResource(R.string.privacy_pledge_promise_1))
      PromiseLine(Icons.Rounded.CloudOff, stringResource(R.string.privacy_pledge_promise_2))
      PromiseLine(
        Icons.Rounded.VisibilityOff,
        stringResource(R.string.privacy_pledge_promise_3),
      )
    }
  }
}

/** صلاحيات التطبيق بنوعيها: إلزامية واختيارية. */
@Composable
private fun pledgePermissions(): List<PledgePermission> =
  listOf(
    PledgePermission(
      Icons.Rounded.QueryStats,
      stringResource(R.string.privacy_pledge_usage_title),
      stringResource(R.string.privacy_pledge_usage_body),
      required = true,
    ),
    PledgePermission(
      Icons.Rounded.Layers,
      stringResource(R.string.privacy_pledge_overlay_title),
      stringResource(R.string.privacy_pledge_overlay_body),
      required = true,
    ),
    PledgePermission(
      Icons.Rounded.Notifications,
      stringResource(R.string.privacy_pledge_notifications_title),
      stringResource(R.string.privacy_pledge_notifications_body),
      // اختيارية زي شاشة الصلاحيات: المراقبة شغالة من غيرها، بتنقص بس الإشعار الدائم.
      required = false,
    ),
    PledgePermission(
      Icons.Rounded.AccessibilityNew,
      stringResource(R.string.privacy_pledge_accessibility_title),
      stringResource(R.string.privacy_pledge_accessibility_body),
      required = false,
    ),
    PledgePermission(
      Icons.Rounded.NotificationsActive,
      stringResource(R.string.privacy_pledge_listener_title),
      stringResource(R.string.privacy_pledge_listener_body),
      required = false,
    ),
    PledgePermission(
      Icons.Rounded.Shield,
      stringResource(R.string.privacy_pledge_vpn_title),
      stringResource(R.string.privacy_pledge_vpn_body),
      required = false,
    ),
  )

@Composable
private fun PromiseLine(icon: ImageVector, text: String) {
  Row(verticalAlignment = Alignment.Top) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(18.dp),
    )
    Spacer(Modifier.width(PauselySpacing.Sm))
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun PermissionCard(permission: PledgePermission) {
  val scheme = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(PauselyRadius.Card),
    color = scheme.surfaceContainerLowest,
    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(modifier = Modifier.padding(PauselySpacing.Sm)) {
      Icon(
        imageVector = permission.icon,
        contentDescription = null,
        tint = if (permission.required) scheme.primary else scheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
      Spacer(Modifier.width(PauselySpacing.Sm))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = permission.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
          )
          RequiredTag(permission.required)
        }
        Spacer(Modifier.height(2.dp))
        Text(
          text = permission.body,
          style = MaterialTheme.typography.bodySmall,
          color = scheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun RequiredTag(required: Boolean) {
  Surface(
    shape = RoundedCornerShape(PauselyRadius.Chip),
    color =
      if (required) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
      else MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Text(
      text =
        stringResource(
          if (required) R.string.permission_required else R.string.permission_optional
        ),
      style = MaterialTheme.typography.labelSmall,
      color =
        if (required) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = PauselySpacing.Xs, vertical = 2.dp),
    )
  }
}

private data class PledgePermission(
  val icon: ImageVector,
  val title: String,
  val body: String,
  val required: Boolean,
)
