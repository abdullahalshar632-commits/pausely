package com.pausely.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** يغطي ترميز قائمة التطبيقات المراقَبة في DataStore. */
class WatchedAppCodecTest {

  @Test
  fun `round trip keeps packages and limits`() {
    val apps = listOf(WatchedApp("com.tiktok", 30), WatchedApp("com.instagram.android", 90))

    assertEquals(apps, WatchedAppCodec.decode(WatchedAppCodec.encode(apps)))
  }

  @Test
  fun `null and blank decode to an empty list`() {
    assertTrue(WatchedAppCodec.decode(null).isEmpty())
    assertTrue(WatchedAppCodec.decode("").isEmpty())
    assertTrue(WatchedAppCodec.decode("   \n  ").isEmpty())
  }

  @Test
  fun `malformed lines are skipped without dropping valid ones`() {
    val raw =
      """
      com.tiktok=30
      no-separator
      =20
      com.instagram=abc
      com.facebook=60

      """
        .trimIndent()

    assertEquals(
      listOf(WatchedApp("com.tiktok", 30), WatchedApp("com.facebook", 60)),
      WatchedAppCodec.decode(raw),
    )
  }

  @Test
  fun `zero and negative limits are dropped`() {
    val raw = "com.tiktok=0\ncom.instagram=-5\ncom.facebook=15"

    assertEquals(listOf(WatchedApp("com.facebook", 15)), WatchedAppCodec.decode(raw))
  }
}
