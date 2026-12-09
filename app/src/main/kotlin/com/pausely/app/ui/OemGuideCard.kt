package com.pausely.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pausely.app.R
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.util.activityOf

/**
 * «الحماية بتقف لوحدها؟»: الخطوات اللي بتخلي الخدمة تعيش على الأجهزة اللي
 * بتقفل التطبيقات في الخلفية.
 *
 * الصلاحيات مش كفاية لوحدها على أجهزة زي Xiaomi/Oppo/Vivo: النظام بيمنع
 * التشغيل التلقائي أو بيقتل الخدمة بعد شوية. البطاقة دي بتقول الخطوات الثلاثة
 * اللي بتحل أغلب الحالات، وبتسمّي الشركة اللي الجهاز منها عشان يبقى الكلام
 * موجّه مش عام.
 */
@Composable
internal fun OemGuideCard() {
  val context = LocalContext.current
  val brand = remember { deviceBrandName(context) }
  val scheme = MaterialTheme.colorScheme

  Card(
    border = BorderStroke(1.dp, scheme.outlineVariant),
    shape = androidx.compose.foundation.shape.RoundedCornerShape(PauselyRadius.Card),
    colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
    ) {
      Text(
        text = stringResource(R.string.oem_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(R.string.oem_body, brand),
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
      )
      Text(
        text = stringResource(R.string.oem_steps),
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurface,
      )
      TextButton(onClick = { openAppSettings(context) }) {
        Text(text = stringResource(R.string.oem_action), fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

/** اسم الشركة بلغة مقروءة، ومن غير تكرار كلمة Android. */
private fun deviceBrandName(context: Context): String {
  val raw = Build.MANUFACTURER.orEmpty().trim().ifBlank { Build.BRAND.orEmpty().trim() }
  val name = raw.ifBlank { context.getString(R.string.landing_title) }
  return name.replaceFirstChar { it.titlecase() }
}

private fun openAppSettings(context: Context) {
  val intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
      .setData(Uri.fromParts("package", context.packageName, null))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  runCatching {
    val activity = activityOf(context)
    if (activity != null) activity.startActivity(intent) else context.startActivity(intent)
  }
}
