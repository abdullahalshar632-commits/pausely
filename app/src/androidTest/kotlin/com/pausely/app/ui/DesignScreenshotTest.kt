package com.pausely.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pausely.app.ui.theme.PauselySpacing
import com.pausely.app.ui.theme.ScrollFrictionTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * اختبار لقطات حقيقي على الجهاز: بيرسم المكوّنات في الوضعين، بيتأكد إن السطح
 * فعلًا اتلوّن بالسِّمة (مش شاشة بيضاء ولا فاضية)، وبيسجّل الـPNG للمراجعة.
 *
 * كل test بيستخدم setContent مرة واحدة بس (Compose بيمنع غير كده)،
 * وبيبدّل اللي معروض عن طريق state فيعمل recomposition.
 *
 * التشغيل:
 *   ./gradlew :app:connectedDebugAndroidTest \
 *     -Pandroid.testInstrumentationRunnerArguments.class=com.pausely.app.ui.DesignScreenshotTest
 * ثم:
 *   adb pull /sdcard/Android/data/com.pausely.app/files/screenshots
 */
@RunWith(AndroidJUnit4::class)
class DesignScreenshotTest {

  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  /** إطار واحد: سِمة + محتوى. الـtest بيبدّله والـCompose بيعيد الرسم. */
  private class Frame(val dark: Boolean, val content: @Composable () -> Unit)

  private val frame = mutableStateOf<Frame?>(null)

  @Test
  fun boardDarkAndLightRender() {
    mount()
    capture("board-dark", Frame(dark = true) { Board() })
    capture("board-light", Frame(dark = false) { Board() })
  }

  @Test
  fun appLockDarkAndLightRender() {
    mount()
    capture("lock-dark", Frame(dark = true) { Lock() })
    capture("lock-light", Frame(dark = false) { Lock() })
  }

  private fun mount() {
    // الحركات في التطبيق لا نهائية (هالة/تنفّس)، فبنقفل الساعة اليدوية
    // بدل ما waitForIdle يستنى حركة مش بتخلص.
    compose.mainClock.autoAdvance = false
    compose.setContent {
      val current = frame.value
      if (current != null) {
        ScrollFrictionTheme(darkTheme = current.dark) {
          // Surface مهمة: هي اللي بتوصّل لون المحتوى من السِّمة. من غيرها
          // LocalContentColor بيرجع أسود افتراضي والعنوان يختفي في الداكن.
          Surface(color = MaterialTheme.colorScheme.background) {
            AppBackground {
              Box(
                modifier = Modifier.fillMaxSize().padding(PauselySpacing.Md),
                contentAlignment = Alignment.Center,
              ) {
                current.content()
              }
            }
          }
        }
      }
    }
  }

  private fun capture(name: String, next: Frame) {
    compose.runOnUiThread { frame.value = next }
    compose.mainClock.advanceTimeBy(600)

    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    assertTrue("$name: الصورة فاضية", bitmap.width > 0 && bitmap.height > 0)

    // السِّمة الداكنة خلفية عميقة جدًا، والفاتحة ورق دافئ فاتح. لو الطبقات
    // مرستش، الكورنر هيبقى أبيض/أسود خالص أو شفاف — الفحص ده بيكشف ده.
    val corner = bitmap.getPixel(2, 2)
    val luminance =
      0.299f * ((corner shr 16) and 0xFF) +
        0.587f * ((corner shr 8) and 0xFF) +
        0.114f * (corner and 0xFF)
    if (next.dark) {
      assertTrue("$name: الخلفية مش داكنة (luminance=$luminance)", luminance < 70f)
    } else {
      assertTrue("$name: الخلفية مش فاتحة (luminance=$luminance)", luminance > 180f)
    }

    // ملاحظة: AGP بيعمل uninstall بعد الـrun فيمسح المجلد ده، فبنشغّل
    // Gradle بـ -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
    // عشان نلحق نسحب اللقطات بعد كده.
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val dir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
    File(dir, "$name.png").outputStream().use { out ->
      bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
    }
  }

  @Composable private fun Board() {
    Column(
      verticalArrangement = Arrangement.spacedBy(PauselySpacing.Sm),
      modifier = Modifier.fillMaxWidth(),
    ) {
      BrandMark(size = 64.dp)
      MetricScale(progress = 0.62f)
      PrimaryAction(
        label = "يلا نبدأ",
        onClick = {},
        icon = Icons.AutoMirrored.Rounded.ArrowForward,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }

  @Composable private fun Lock() {
    AppLockScreen(onSubmit = {}, onBiometric = null, errorText = null)
  }
}
