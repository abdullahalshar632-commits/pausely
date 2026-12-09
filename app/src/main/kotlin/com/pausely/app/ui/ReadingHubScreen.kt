package com.pausely.app.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pausely.app.R
import com.pausely.app.data.ReadingCatalog
import com.pausely.app.data.ReadingSource
import com.pausely.app.data.ReadingSourceStatus
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.util.arabicDigits

/**
 * Reading Hub: رف روابط لمصادر قراءة، مفيش بحث جوه التطبيق ومفيش استضافة محتوى.
 *
 * الشاشة بتعرض المصادر المرشّحة مجموعة حسب النوع، وكل صف بيفتح الموقع الأصلي
 * برّه. ده هو أسلوب التكامل الوحيد المسموح لحد ما حقوق مصدر تتأكد وترقّي
 * حالته لـ`RightsVerified`/`LinkOnlyApproved`.
 */
@Composable
fun ReadingHubRoute(onBack: () -> Unit) {
  val context = LocalContext.current

  fun openSource(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
      .onFailure { Toast.makeText(context, R.string.reading_no_app, Toast.LENGTH_SHORT).show() }
  }

  Column(
    modifier =
      Modifier.fillMaxSize().safeDrawingPadding()
        .padding(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
  ) {
    ScreenTopBar(
      title = stringResource(R.string.reading_title),
      subtitle = stringResource(R.string.reading_subtitle),
      backLabel = stringResource(R.string.history_back),
      onBack = onBack,
    )

    Spacer(Modifier.height(PauselySpacing.Sm))

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      // التنبيه الحقوقي قبل أي رابط: مفيش كتاب أو فصل مستضاف هنا.
      item(key = "rights-note") {
        Text(
          text = stringResource(R.string.reading_rights_note),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      item(key = "sources-title") {
        SectionHeading(
          stringResource(R.string.reading_sources_title),
          stringResource(
            R.string.reading_sources_count,
            ReadingCatalog.sourceGroups.sumOf { it.sources.size },
          ),
        )
      }

      ReadingCatalog.sourceGroups.forEach { group ->
        item(key = "group-${group.titleRes}") {
          SourceGroupCard(
            group.titleRes,
            group.noteRes,
            group.sharedStatus,
            group.sources,
            ::openSource,
          )
        }
      }
    }
  }
}

@Composable
private fun SectionHeading(title: String, caption: String?) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.weight(1f),
    )
    if (caption != null) {
      Text(
        text = caption.arabicDigits(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun SourceGroupCard(
  titleRes: Int,
  noteRes: Int,
  sharedStatus: ReadingSourceStatus?,
  sources: List<ReadingSource>,
  onOpen: (String) -> Unit,
) {
  Card(
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(PauselyRadius.Button),
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Xxs),
    ) {
      Text(
        text = stringResource(titleRes),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(noteRes),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      // حالة المراجعة بتظهر مرة واحدة للمجموعة، عشان ما تتكررش على كل صف.
      if (sharedStatus != null) {
        Text(
          text = stringResource(sharedStatus.labelRes),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.Medium,
        )
      }
      Spacer(Modifier.height(2.dp))
      sources.forEach { source ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.weight(1f)) {
            Text(text = source.name, style = MaterialTheme.typography.bodyMedium)
            // اسم النطاق بيفرّق بين مرايا نفس المصدر (Library Genesis، Z-Library).
            Text(
              text = source.host,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          TextButton(onClick = { onOpen(source.url) }) {
            Text(stringResource(R.string.reading_open))
          }
        }
      }
    }
  }
}
