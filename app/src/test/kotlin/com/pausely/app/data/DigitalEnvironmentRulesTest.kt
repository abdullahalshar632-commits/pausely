package com.pausely.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DigitalEnvironmentRulesTest {

  @Test
  fun shortFormSurface_detectsPlayerViewIdsOnly() {
    // Player/shelf عناصر مخصوصة — مش أي نص فيه كلمة reels.
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.google.android.youtube",
        listOf("com.google.android.youtube:id/reel_recycler"),
      )
    )
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.instagram.android",
        listOf("com.instagram.android:id/clips_viewer_container"),
      )
    )
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.facebook.katana",
        listOf("com.facebook.katana:id/reels_viewer"),
      )
    )
    // الصفحة الرئيسية العادية ما بتتطابقش.
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.google.android.youtube",
        listOf("com.google.android.youtube:id/feed", "com.google.android.youtube:id/menu"),
      )
    )
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.instagram.android",
        listOf("com.instagram.android:id/feed_tab"),
      )
    )
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm("com.android.chrome", listOf("reel_recycler"))
    )
  }

  @Test
  fun shortFormSurface_detectsMetaReelsFromTopBarTitle() {
    // إنستجرام/فيسبوك مبيدّوش view-ids، فالعنوان اللي فوق الشاشة هو الدليل.
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.instagram.android",
        listOf("android.widget.TextView", "topband:Reels", "Like", "Comment", "Share"),
      )
    )
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.facebook.katana",
        listOf("topband:\u0631\u064a\u0644\u0632", "Like", "Comment"),
      )
    )
    assertTrue(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.snapchat.android",
        listOf("topband:Spotlight"),
      )
    )
  }

  @Test
  fun shortFormSurface_headerMustBeExactTitle() {
    // "إنشاء مقطع ريلز" و"حاوية لوحة ريلز" موجودين في الفيد العادي أيضًا.
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.instagram.android",
        listOf("topband:إنشاء مقطع ريلز", "topband:حاوية لوحة ريلز", "topband:موجز الصفحة الرئيسية"),
      )
    )
  }

  @Test
  fun shortFormSurface_bottomNavAndFeedStaySafe() {
    // "Reels" في شريط التنقل السفلي مش علامة، والفيد العادي مش ريلز.
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.instagram.android",
        listOf("Reels", "Home", "Search", "Like", "Comment", "Save"),
      )
    )
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.facebook.katana",
        listOf("Reels", "Home", "Like", "Comment", "Share"),
      )
    )
    // صفحة يوتيوب الرئيسية فيها رف Shorts بعنوان، بس مش في شريط العنوان.
    assertFalse(
      DigitalEnvironmentRules.looksLikeShortForm(
        "com.google.android.youtube",
        listOf("Shorts", "com.google.android.youtube:id/feed"),
      )
    )
  }

  @Test
  fun shortFormSurface_tikTokIsAlwaysShortForm() {
    assertTrue(DigitalEnvironmentRules.looksLikeShortForm("com.zhiliaoapp.musically", emptyList()))
    assertTrue(DigitalEnvironmentRules.isShortFormApp("com.zhiliaoapp.musically"))
    assertTrue(DigitalEnvironmentRules.isShortFormApp("com.google.android.youtube"))
    assertFalse(DigitalEnvironmentRules.isShortFormApp("com.android.chrome"))
  }

  @Test
  fun scrollInterruption_isSeparateFromShortForm() {
    assertFalse(DigitalEnvironmentRules.scrollLimitReached(true, 8, 7 * 60_000L))
    assertTrue(DigitalEnvironmentRules.scrollLimitReached(true, 8, 8 * 60_000L))
    assertFalse(DigitalEnvironmentRules.scrollLimitReached(false, 8, 8 * 60_000L))
  }

  @Test
  fun shortFormDetection_coversReelsShortsAndTikTok() {
    assertTrue(DigitalEnvironmentRules.isShortForm("com.instagram.android"))
    assertTrue(DigitalEnvironmentRules.isShortForm("com.google.android.youtube"))
    assertTrue(DigitalEnvironmentRules.isShortForm("com.zhiliaoapp.musically"))
    assertFalse(DigitalEnvironmentRules.isShortForm("com.android.chrome"))
  }

  @Test
  fun contexts_blockOnlyWhatTheyPromise() {
    assertFalse(DigitalEnvironmentRules.isContextBlocked(ContextMode.Home, "com.instagram.android"))
    assertFalse(DigitalEnvironmentRules.isContextBlocked(ContextMode.Off, "com.instagram.android"))
    assertTrue(DigitalEnvironmentRules.isContextBlocked(ContextMode.Work, "com.instagram.android"))
    assertTrue(DigitalEnvironmentRules.isContextBlocked(ContextMode.Work, "com.zhiliaoapp.musically"))
    assertFalse(DigitalEnvironmentRules.isContextBlocked(ContextMode.Work, "com.google.android.youtube"))
    assertTrue(DigitalEnvironmentRules.isContextBlocked(ContextMode.Commute, "com.google.android.youtube"))
    assertTrue(DigitalEnvironmentRules.isContextBlocked(ContextMode.Evening, "com.android.chrome"))
  }

  @Test
  fun digestDue_onlyOncePerHourAndOnlyAtSelectedHours() {
    assertTrue(DigitalEnvironmentRules.digestDue(true, setOf(12, 18), 12, null, "2026-11-22"))
    assertFalse(
      DigitalEnvironmentRules.digestDue(true, setOf(12, 18), 12, "2026-11-22-12", "2026-11-22")
    )
    assertFalse(DigitalEnvironmentRules.digestDue(true, setOf(12, 18), 13, null, "2026-11-22"))
    assertFalse(DigitalEnvironmentRules.digestDue(false, setOf(12), 12, null, "2026-11-22"))
    assertTrue(DigitalEnvironmentRules.digestDue(true, setOf(12), 12, "2026-11-21-12", "2026-11-22"))
  }

  @Test
  fun digestKey_isStableAndDateScoped() {
    assertTrue(DigitalEnvironmentRules.digestKey("2026-11-22", 18) == "2026-11-22-18")
    assertFalse(DigitalEnvironmentRules.digestKey("2026-11-22", 18) == "2026-11-22-12")
  }

  @Test
  fun contextMode_unknownFallsBackToOff() {
    assertTrue(ContextMode.fromId("work") == ContextMode.Work)
    assertTrue(ContextMode.fromId("not-a-mode") == ContextMode.Off)
    assertTrue(ContextMode.fromId(null) == ContextMode.Off)
  }
}
