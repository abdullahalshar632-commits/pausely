package com.pausely.app.service

import com.pausely.app.data.AccentTone
import com.pausely.app.data.AppearanceSettings
import com.pausely.app.data.CornerStyle
import com.pausely.app.data.FontScale
import com.pausely.app.data.OverlayTheme
import com.pausely.app.data.ThemeMode
import com.pausely.app.data.ThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OverlayPaletteTest {
  private val context = RuntimeEnvironment.getApplication()

  private fun paletteFor(appearance: AppearanceSettings, dark: Boolean = true) =
    run {
      OverlayTheme.sync(context, if (dark) ThemeMode.Dark else ThemeMode.Light, FontScale.Medium, appearance)
      OverlayStyle.palette(context)
    }

  @Test
  fun `preset and accent reach the overlay palette`() {
    val pausely = paletteFor(AppearanceSettings())
    val rose = paletteFor(AppearanceSettings(preset = ThemePreset.Rose))
    assertNotEquals("القالب مش واصل للوحة", pausely.signal, rose.signal)
    assertNotEquals("خلفية القالب مش واصلة", pausely.bg, rose.bg)

    val ocean = paletteFor(AppearanceSettings(accent = AccentTone.Ocean))
    assertNotEquals("لون الإشارة مش واصل", rose.signal, ocean.signal)
  }

  @Test
  fun `light mode inverts the background`() {
    val dark = paletteFor(AppearanceSettings(), dark = true)
    val light = paletteFor(AppearanceSettings(), dark = false)
    assertNotEquals(dark.bg, light.bg)
  }

  @Test
  fun `corner style scales the overlay radius`() {
    paletteFor(AppearanceSettings(corners = CornerStyle.Pill))
    assertEquals(12 * 2.4f, OverlayStyle.radiusDp(context, 12), 0.01f)
    paletteFor(AppearanceSettings(corners = CornerStyle.Sharp))
    assertEquals(12 * 0.22f, OverlayStyle.radiusDp(context, 12), 0.01f)
  }
}
