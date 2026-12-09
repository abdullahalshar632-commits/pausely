@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.pausely.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pausely.app.R

/**
 * IBM Plex Sans Arabic — عائلة واحدة للعربي واللاتيني بأوزان حقيقية (مش bold
 * مصطنع)، وترخيصها OFL في `licenses/IBM-Plex-Sans-Arabic-OFL.txt`.
 * اختيرت لأن حروفها المتصلة واضحة في المقاسات الصغيرة والأرقام فيها مقروءة.
 */
private val Base =
  FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
    Font(R.font.plex_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.plex_arabic_bold, FontWeight.Bold),
  )

/**
 * Alexandria (OFL) — خط عرض للعناوين الكبيرة بس: هندسي، أوسع فراغات، وبيوقف
 * بمزاج هادي على المقاسات الكبيرة. الجسم كله فاضل IBM Plex Sans Arabic
 * لأن حروفه المتصلة أوضح في ١٢–١٥sp.
 *
 * الخط متغيّر (variable) في الملف الواحد، فبنحدد وزن كل مدخل بـvariationSettings
 * بدل ما نحمّل أربع ملفات.
 */
private val Display =
  FontFamily(
    Font(
      resId = R.font.alexandria_variable,
      weight = FontWeight.Normal,
      variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
      resId = R.font.alexandria_variable,
      weight = FontWeight.Medium,
      variationSettings = FontVariation.Settings(FontVariation.weight(550)),
    ),
    Font(
      resId = R.font.alexandria_variable,
      weight = FontWeight.SemiBold,
      variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
      resId = R.font.alexandria_variable,
      weight = FontWeight.Bold,
      variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
  )

/**
 * هرم طباعي تحريري: فرق واضح بين العنوان والجسم (٤ مستويات لا أكثر)، والتمييز
 * بالمقاس مش بالوزن — ٤٠٠ للنص و٦٠٠ للعناوين بس، على سلم مقاسات صحيح (مفيش
 * ١٣٫٥ ولا ١٥٫٥). تباعد الحروف صفر لأن العربية حروفها متصلة.
 */
val Typography =
  Typography(
    displaySmall =
      TextStyle(
        fontFamily = Display,
        fontWeight = FontWeight.SemiBold,
        fontSize = 40.sp,
        lineHeight = 50.sp,
      ),
    headlineLarge =
      TextStyle(
        fontFamily = Display,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 40.sp,
      ),
    headlineMedium =
      TextStyle(
        fontFamily = Display,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 34.sp,
      ),
    headlineSmall =
      TextStyle(
        fontFamily = Base,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
      ),
    titleLarge =
      TextStyle(
        fontFamily = Base,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp,
      ),
    titleMedium =
      TextStyle(
        fontFamily = Base,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 23.sp,
      ),
    titleSmall =
      TextStyle(
        fontFamily = Base,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
      ),
    bodyLarge =
      TextStyle(
        fontFamily = Base,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 24.sp,
      ),
    bodyMedium =
      TextStyle(
        fontFamily = Base,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
      ),
    bodySmall =
      TextStyle(
        fontFamily = Base,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
      ),
    labelLarge =
      TextStyle(
        fontFamily = Base,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
      ),
    labelMedium =
      TextStyle(
        fontFamily = Base,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
      ),
    labelSmall =
      TextStyle(
        fontFamily = Base,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
      ),
  )

/**
 * نفس الهرم بمقياس مختلف (صغير/متوسط/كبير/ضخم).
 *
 * بنضرب `fontSize` و`lineHeight` بنفس النسبة عشان التناسب والمسافة بين السطور
 * تفضل زي ما هي — تكبير الخط لوحده كان بيزوّد التداخل في العربية.
 */
fun scaledTypography(scale: Float): Typography {
  if (scale == 1f) return Typography
  fun TextStyle.at(ratio: Float) =
    copy(fontSize = fontSize * ratio, lineHeight = lineHeight * ratio)
  return Typography.copy(
    displaySmall = Typography.displaySmall.at(scale),
    headlineLarge = Typography.headlineLarge.at(scale),
    headlineMedium = Typography.headlineMedium.at(scale),
    headlineSmall = Typography.headlineSmall.at(scale),
    titleLarge = Typography.titleLarge.at(scale),
    titleMedium = Typography.titleMedium.at(scale),
    titleSmall = Typography.titleSmall.at(scale),
    bodyLarge = Typography.bodyLarge.at(scale),
    bodyMedium = Typography.bodyMedium.at(scale),
    bodySmall = Typography.bodySmall.at(scale),
    labelLarge = Typography.labelLarge.at(scale),
    labelMedium = Typography.labelMedium.at(scale),
    labelSmall = Typography.labelSmall.at(scale),
  )
}
