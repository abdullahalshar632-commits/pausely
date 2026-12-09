package com.pausely.app.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * لقطات مرجعية لشاشة الاحتكاك: بترسم الشاشة فعليًا على الـJVM (Robolectric) وتقارنها
 * بصور محفوظة، فأي تغيير غير مقصود في التخطيط أو الألوان أو النصوص بيبان في الـdiff.
 *
 * تلات حالات بتغطي اللي بيتكسر أكتر حاجة: عربي غامق، عربي فاتح، وإنجليزي (LTR).
 * الزيارة رقم ٤ عمدًا عشان سطر التصعيد يفضل تحت الحماية.
 *
 * التسجيل: `./gradlew :app:testDebugUnitTest -Pscreenshots -Proborazzi.test.record=true`
 * التحقق: `./gradlew :app:testDebugUnitTest -Pscreenshots`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FrictionOverlayScreenshotTest {

  @Test
  @Config(sdk = [34], qualifiers = "ar-rEG-w411dp-h891dp-night-xxhdpi")
  fun `friction overlay in arabic dark`() {
    capture("friction_overlay_ar_dark.png")
  }

  @Test
  @Config(sdk = [34], qualifiers = "ar-rEG-w411dp-h891dp-notnight-xxhdpi")
  fun `friction overlay in arabic light`() {
    capture("friction_overlay_ar_light.png")
  }

  @Test
  @Config(sdk = [34], qualifiers = "en-w411dp-h891dp-night-xxhdpi")
  fun `friction overlay in english dark`() {
    capture("friction_overlay_en_dark.png")
  }

  private fun capture(fileName: String) {
    val context = RuntimeEnvironment.getApplication()
    val view =
      FrictionOverlayView(
        context = context,
        request =
          FrictionRequest(
            packageName = "com.android.chrome",
            appLabel = "Chrome",
            usedMinutes = 4,
            limitMinutes = 1,
            // بيانات العينة من الموارد نفسها عشان اللقطة الإنجليزية تفضل إنجليزية.
            visitIndex = 4,
            alternatives =
              listOf(
                context.getString(com.pausely.app.R.string.useful_read),
                context.getString(com.pausely.app.R.string.useful_walk),
              ),
          ),
        onLock = {},
        onContinue = {},
        onAlternative = {},
      )

    val width = 1080
    val height = 2200
    view.measure(
      View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
    )
    view.layout(0, 0, width, height)

    // دخول النافذة (تلاشي + إزاحة) بيتشغّل بأنيميشن محتاج Window، ومفيش Window
    // في اختبار JVM — فبنحط الحالة النهائية بإيدينا قبل الرسم.
    settle(view)

    // النافذة بتترسم بإيدينا بدل ما نلتقط Activity: شاشة الاحتكاك نافذة عائمة
    // مش شاشة، فمفيش Activity تتعلّق بيها في الاختبار.
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))
    bitmap.captureRoboImage("src/test/screenshots/$fileName")
  }

  /** يثبّت الشجرة على الحالة النهائية للأنيميشن (ألفا كامل، بدون إزاحة/تصغير). */
  private fun settle(view: View) {
    view.alpha = 1f
    view.translationX = 0f
    view.translationY = 0f
    view.scaleX = 1f
    view.scaleY = 1f
    if (view is ViewGroup) {
      for (index in 0 until view.childCount) settle(view.getChildAt(index))
    }
  }
}
