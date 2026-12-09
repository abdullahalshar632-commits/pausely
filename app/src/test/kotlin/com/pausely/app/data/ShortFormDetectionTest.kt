package com.pausely.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * كاشف واجهة الفيديو القصير: بيتحسب من **الإشارات اللي الخدمة لقتها في الشجرة**
 * (view-id / كلاس / وصف / نص الشريط العلوي مبدوء بـ`topband:`).
 *
 * ليه التست ده موجود: ده المكان اللي بيتكسر لما إنستجرام/يوتيوب يغيّروا أسماء
 * عناصرهم، ومش بنقدر نجربه على جهاز حقيقي في كل جولة. الإشارات هنا هي الأسماء
 * الحقيقية اللي الخدمة بتجمعها، والسلبيات هي الشاشات العادية اللي **مش** المفروض
 * تتحسب فيديو قصير — الحجب الغلط فيها بيمنع المستخدم من التطبيق كله.
 */
class ShortFormDetectionTest {

  private val youtube = "com.google.android.youtube"
  private val instagram = "com.instagram.android"
  private val facebook = "com.facebook.katana"
  private val snapchat = "com.snapchat.android"
  private val tiktok = "com.zhiliaoapp.musically"

  private fun top(text: String) = DigitalEnvironmentRules.TOP_BAND_PREFIX + text

  // ---- يوتيوب ----

  @Test
  fun `youtube shorts player view id is a short form surface`() {
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        youtube,
        listOf("com.google.android.youtube:id/reel_recycler", "android.widget.FrameLayout"),
      )
    )
  }

  @Test
  fun `youtube home feed is not a short form surface`() {
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        youtube,
        listOf(
          "com.google.android.youtube:id/feed",
          "com.google.android.youtube:id/recycler_view",
          "androidx.recyclerview.widget.RecyclerView",
          // "Shorts" في رف التوصيات نص عادي، مش عنوان أعلى الشاشة.
          "Shorts",
        ),
      )
    )
  }

  @Test
  fun `youtube watch page is not a short form surface`() {
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        youtube,
        listOf(
          "com.google.android.youtube:id/player_view",
          "com.google.android.youtube:id/watch_while",
          "com.google.android.youtube:id/description",
        ),
      )
    )
  }

  @Test
  fun `a youtube surface with no readable signals is not blocked blindly`() {
    assertFalse(DigitalEnvironmentRules.looksLikeShortForm(youtube, emptyList()))
  }

  // ---- إنستجرام ----

  @Test
  fun `instagram reels viewer view id is a short form surface`() {
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        instagram,
        listOf("com.instagram.android:id/clips_viewer", "android.view.ViewGroup"),
      )
    )
  }

  @Test
  fun `instagram header title reels at the top is a short form surface`() {
    // إنستجرام واجهة Litho بدون view-ids، فالعنوان العلوي هو الدليل الوحيد.
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        instagram,
        listOf(top("Reels"), "android.view.ViewGroup"),
      )
    )
  }

  @Test
  fun `reels in the bottom navigation is not a short form surface`() {
    // "Reels" في شريط التنقل السفلي مش دليل — عشان كده بنشترط الشريط العلوي.
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        instagram,
        listOf("Reels", "com.instagram.android:id/tab_bar", "android.widget.FrameLayout"),
      )
    )
  }

  @Test
  fun `instagram feed is not a short form surface`() {
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        instagram,
        listOf(top("Instagram"), "com.instagram.android:id/row_feed_photo", "android.widget.ImageView"),
      )
    )
  }

  @Test
  fun `creating a reel is not watching reels`() {
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        instagram,
        listOf(top("Create new reel"), top("تسجيل مقطع ريلز")),
      )
    )
  }

  @Test
  fun `an arabic reels header is a short form surface`() {
    assertTrue(DigitalEnvironmentRules.looksLikeShortForm(instagram, listOf(top("ريلز"))))
  }

  // ---- فيسبوك ----

  @Test
  fun `facebook immersive reels header is a short form surface`() {
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        facebook,
        listOf(top("مقطع ريلز"), "android.widget.FrameLayout"),
      )
    )
  }

  @Test
  fun `facebook reels container view id is a short form surface`() {
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        facebook,
        listOf("com.facebook.katana:id/reels_recycler", "com.facebook.katana:id/reels_player"),
      )
    )
  }

  @Test
  fun `facebook news feed is not a short form surface`() {
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        facebook,
        listOf(
          "com.facebook.katana:id/feed_story_container",
          "com.facebook.katana:id/news_feed_recycler",
          top("Facebook"),
        ),
      )
    )
  }

  // ---- سناب شات وتيك توك ----

  @Test
  fun `snapchat spotlight is a short form surface`() {
    assertTrue(DigitalEnvironmentRules.looksLikeShortForm(snapchat, listOf(top("Spotlight"))))
  }

  @Test
  fun `snapchat camera is not a short form surface`() {
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        snapchat,
        listOf(top("Camera"), "android.widget.FrameLayout"),
      )
    )
  }

  @Test
  fun `tiktok is blocked without needing any surface signal`() {
    assertTrue(DigitalEnvironmentRules.looksLikeShortForm(tiktok, emptyList()))
  }

  // ---- تطبيق مش مدعوم ----

  @Test
  fun `an unsupported app is never a short form surface`() {
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.example.notes",
        listOf("com.example.notes:id/reel_recycler", top("Reels")),
      )
    )
  }

  @Test
  fun `a null package is never a short form surface`() {
    assertFalse(DigitalEnvironmentRules.looksLikeShortForm(null, listOf("reel_recycler")))
  }
}
