package com.pausely.app.ui

import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.pausely.app.R
import com.pausely.app.data.UsageRepository
import com.pausely.app.ui.theme.PauselyRadius
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.util.arabicDigits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

private const val MILLIS_PER_DAY = 24 * 60 * 60 * 1000L
private const val MILLIS_PER_HOUR = 60 * 60 * 1000L
private const val MILLIS_PER_MINUTE = 60 * 1000L
private const val DAYS_PER_YEAR = 365.0

/**
 * لحظة الحقيقة: بعد الصلاحيات وقبل الأسئلة، التطبيق بيحسب متوسط وقته الحقيقي
 * على الموبايل من استخدام الجهاز نفسه، ويترجمه لأيام في السنة.
 *
 * الرقم مش تقدير ولا تحفيز جاهز — مقروء من `UsageStatsManager`، ولو مفيش
 * بيانات (جهاز جديد أو صلاحية اتسحبت) بنقولها بصراحة بدل ما نخترع رقم.
 * الشاشة دي بتخلي السؤال «إنت فاضي ليه؟» يبقى قرار المستخدم مش قرارنا.
 */
@Composable
fun RealityCheckRoute(onContinue: () -> Unit) {
  val context = LocalContext.current
  val average by
    produceState(initialValue = 0L) {
      value = withContext(Dispatchers.IO) { UsageRepository(context).averageDailyScreenTimeMillis() }
    }
  RealityCheckScreen(averageMillis = average, onContinue = onContinue)
}

@Composable
internal fun RealityCheckScreen(
  averageMillis: Long,
  onContinue: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val hours = (averageMillis / MILLIS_PER_HOUR).toInt()
  val minutes = ((averageMillis % MILLIS_PER_HOUR) / MILLIS_PER_MINUTE).toInt()
  val daysPerYear = (averageMillis * DAYS_PER_YEAR / MILLIS_PER_DAY).roundToLong().toInt()

  AppBackground(modifier = modifier) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .safeDrawingPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = PauselySpacing.Xl),
    ) {
      RealityHeader()
      Spacer(Modifier.height(PauselySpacing.Xl))
      Reveal(index = 0) {
        Text(
          text = stringResource(R.string.reality_title),
          style = MaterialTheme.typography.headlineMedium,
        )
      }
      Spacer(Modifier.height(PauselySpacing.Lg))
      if (averageMillis > 0) {
        Reveal(index = 1) { RealityDailyPanel(hours = hours, minutes = minutes) }
        Spacer(Modifier.height(PauselySpacing.Md))
        Reveal(index = 2) { RealityYearlyPanel(days = daysPerYear) }
        Spacer(Modifier.height(PauselySpacing.Md))
        Reveal(index = 3) {
          Text(
            text = stringResource(R.string.reality_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        Reveal(index = 1) {
          Text(
            text = stringResource(R.string.reality_no_data),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Spacer(Modifier.height(PauselySpacing.Xl))
      PrimaryAction(
        label = stringResource(R.string.reality_cta),
        onClick = onContinue,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(Modifier.height(PauselySpacing.Lg))
    }
  }
}

/** ترويسة الغلاف: اسم التطبيق وخط شعري، نفس لغة شاشات الدخول. */
@Composable
private fun RealityHeader() {
  val scheme = MaterialTheme.colorScheme
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth().padding(top = PauselySpacing.Lg),
  ) {
    Text(
      text = stringResource(R.string.landing_title),
      style = MaterialTheme.typography.labelSmall,
      color = scheme.primary,
      letterSpacing = 2.sp,
    )
    Spacer(Modifier.width(PauselySpacing.Sm))
    Hairline(modifier = Modifier.weight(1f), color = scheme.outlineVariant.copy(alpha = 0.7f))
  }
}

/** الرقم اليومي: ساعات كبيرة بتلف من صفر لقيمتها، وتحتها الدقائق. */
@Composable
private fun RealityDailyPanel(hours: Int, minutes: Int) {
  val scheme = MaterialTheme.colorScheme
  HeroPanel(contentPadding = PauselySpacing.Lg) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = stringResource(R.string.reality_daily_label),
        style = MaterialTheme.typography.labelMedium,
        color = scheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(PauselySpacing.Sm))
      // رقم واحد كبير بدل ساعات مكررة: «٩» فوق «٩ ساعة و٤٥ دقيقة» كان بيقرا
      // كأنه غلط. السطر الكبير هو القيمة كلها، واللي فوقه هو التسمية بس.
      Text(
        text =
          stringResource(R.string.reality_daily_value, hours.arabicDigits(), minutes.arabicDigits()),
        style = MaterialTheme.typography.headlineMedium,
        color = scheme.onSurface,
        textAlign = TextAlign.Center,
      )
    }
  }
}

/** الترجمة للسنة: الرقم اللي بيفضل في دماغ المستخدم بعد الشاشة. */
@Composable
private fun RealityYearlyPanel(days: Int) {
  val scheme = MaterialTheme.colorScheme
  AuraSurface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(PauselyRadius.Card),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxWidth().padding(PauselySpacing.Md),
    ) {
      Text(
        text = stringResource(R.string.reality_yearly_label),
        style = MaterialTheme.typography.labelMedium,
        color = scheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(PauselySpacing.Xs))
      Text(
        text = stringResource(R.string.reality_yearly_value, days.arabicDigits()),
        style = MaterialTheme.typography.headlineSmall,
        color = scheme.primary,
        textAlign = TextAlign.Center,
      )
    }
  }
}
