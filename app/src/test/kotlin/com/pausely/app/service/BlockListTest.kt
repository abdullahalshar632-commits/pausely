package com.pausely.app.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * حدود الحجب: النطاق المعروف، النطاق الفرعي، الكلمة جوه أي مقطع، والاستثناءات
 * اللي بتمنع حجب موقع بريء. دي الحاجز اللي بيكشف أي توسيع في القوائم بيكسر
 * مواقع عادية، قبل ما المستخدم يلاقي موقع شغله اتقفل.
 */
class BlockListTest {

  @Test
  fun `known domain and its subdomains are blocked`() {
    assertTrue(BlockList.isBlocked("pornhub.com"))
    assertTrue(BlockList.isBlocked("www.pornhub.com"))
    assertTrue(BlockList.isBlocked("de.m.xvideos.com"))
    assertTrue(BlockList.isBlocked("sex.com"))
  }

  @Test
  fun `keyword inside any label blocks the host`() {
    assertTrue("الكلمة جوه اسم النطاق لازم تحجب", BlockList.isBlocked("freeonlyfans.net"))
    assertTrue(BlockList.isBlocked("xnxx-mirror.site"))
    assertTrue(BlockList.isBlocked("my-porn-list.click"))
  }

  @Test
  fun `host is normalized before matching`() {
    assertTrue(BlockList.isBlocked("  WWW.XVIDEOS.COM "))
    assertTrue(BlockList.isBlocked("WWW.PornHub.com."))
  }

  @Test
  fun `benign hosts are not blocked`() {
    val benign =
      listOf(
        "youtube.com",
        "github.com",
        "google.com",
        "wikipedia.org",
        "stackoverflow.com",
        "netflix.com",
        "whatsapp.com",
        "bbc.co.uk",
      )
    benign.forEach { assertFalse("$it اتحجب بالغلط", BlockList.isBlocked(it)) }
  }

  @Test
  fun `labels that only contain a blocked sequence are spared`() {
    // «anal» جوه analytics/canal مش دليل على محتوى مخل، ولازم ما يحجبش شغل الناس.
    val spared =
      listOf(
        "analytics.google.com",
        "canalplus.com",
        "analog.com",
        "essex.gov.uk",
        "sussex.ac.uk",
        "middlesex.ac.uk",
        "unisex.shop",
        "sexeducation.gov",
      )
    spared.forEach { assertFalse("$it اتحجب بالغلط", BlockList.isBlocked(it)) }
  }

  @Test
  fun `code and business hosts that merely contain jav or anal stay open`() {
    val spared =
      listOf(
        "javascript.info",
        "javadoc.io",
        "developer.mozilla.org",
        "analogue.com",
        "canal-plus.com",
        "news-analytics.site",
        "docs.javafx.example",
      )
    spared.forEach { assertFalse("$it اتحجب بالغلط", BlockList.isBlocked(it)) }
  }

  @Test
  fun `the same words next to a blocked one still block`() {
    // الجزء البريء مايشفعش للجزء المخلي في نفس النطاق.
    assertTrue(BlockList.isBlocked("porn-analytics.com"))
    assertTrue(BlockList.isBlocked("anal-sex.com"))
    assertTrue(BlockList.isBlocked("javhd.com"))
  }

  @Test
  fun `empty or bare host is not blocked`() {
    assertFalse(BlockList.isBlocked(""))
    assertFalse(BlockList.isBlocked("   "))
    assertFalse(BlockList.isBlocked("localhost"))
  }

  @Test
  fun `page titles with strong words are flagged`() {
    assertTrue(BlockList.isAdultText("Free Porn Videos & Sex Movies | Pornhub"))
    assertTrue(BlockList.isAdultText("XNXX.COM - best free"))
    assertTrue(BlockList.isAdultText("Nude beach gallery"))
    assertTrue(BlockList.isAdultText("OnlyFans creator"))
  }

  @Test
  fun `benign titles are not flagged`() {
    val benign =
      listOf(
        "Sex education for teenagers - Wikipedia",
        "Analytics dashboard",
        "Learn JavaScript in 30 days",
        "Canals of Venice",
        "تعليم البرمجة من الصفر",
        "",
      )
    benign.forEach { assertFalse("العنوان «$it» اتعلّم غلط", BlockList.isAdultText(it)) }
  }
}
