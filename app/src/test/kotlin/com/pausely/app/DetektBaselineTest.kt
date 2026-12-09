package com.pausely.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الـbaseline بتاع detekt ممنوع يكبر: هو سجل ديون، مش إذن دائم.
 *
 * detekt بيوقف البناء على أي مشكلة جديدة، لكن إعادة توليد الـbaseline بتنضّف
 * الأخطاء الجديدة عن طريق سطر XML واحد، فالنمو كان بيمرّ من غير ما حد ياخد
 * باله. السقف تحت بيتنزّل مع كل تصليح، فالسجل بيصغر بس.
 *
 * لو الملف مش موجود، الاختبار بيفشل بصراحة بدل ما يعدّي من غير فحص.
 */
class DetektBaselineTest {

  /**
   * سقف ٦ ديسمبر ٢٠٢٦: ١٢٦ ⇦ ١١٣ ⇦ ١١٠.
   *
   * ١٢٦ ⇦ ١١٣: منطق الحجب وقراءة النطاق اتنقلوا من خدمة المتصفح لدوال نقية
   * (`SiteGuard`/`SiteUrls`/`SessionClock`)، ومعاهم ١٣ مشكلة صغيرة.
   *
   * ١١٣ ⇦ ١١٠: `HomeScreen.kt` (١٤٢٦ سطر) اتفكك لـ`HomeScreen`/`HomeCards`/
   * `HomeActivities`/`HomeModels`، و`ScoreCard` و`ActivitiesCard` و`AllAppsTab`
   * اتقسّموا لبطاقات صغيرة، وتحميل الأرقام خرج من `HomeRoute` لـ`HomeLoader`.
   *
   * الباقي ٧٨ `LongMethod` + ٢٥ `CyclomaticComplexMethod` في composables —
   * تفكيكهم بيغيّر شكل الشاشات، فبيتعمل واحد-واحد مع مراجعة بصرية.
   */
  private val maxIssues = 0

  @Test
  fun `the detekt baseline never grows`() {
    val baseline =
      listOf("detekt-baseline.xml", "app/detekt-baseline.xml")
        .map(::File)
        .firstOrNull(File::exists)
        ?: error("مش لاقي detekt-baseline.xml من ${File("").absolutePath}")

    val issues = baseline.readText().split("<ID>").size - 1

    assertTrue(
      "الـbaseline كبر لـ$issues مشكلة (السقف $maxIssues). صلّح المشكلة بدل ما تضيفها، " +
        "ولو اتصلحت واحدة نزّل السقف هنا.",
      issues <= maxIssues,
    )
  }
}
