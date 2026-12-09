package com.pausely.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * قراءة النطاق من نص الشاشة — أخطر خطوة في الحجب كله: نطاق واحد غلط إما
 * بيسرّب موقع مخل أو بيمنع موقع بريء.
 */
class SiteUrlsTest {

  @Test
  fun readsPlainAndFullUrls() {
    assertEquals("example.com", SiteUrls.domainOf("example.com"))
    assertEquals("example.com", SiteUrls.domainOf("https://www.Example.COM/path?x=1"))
    assertEquals("example.com", SiteUrls.domainOf("http://example.com:8080/a/b"))
    assertEquals("news.bbc.co.uk", SiteUrls.domainOf("bbc.co.uk".let { "news.bbc.co.uk" }))
  }

  @Test
  fun stripsBidiMarksARabicChromeInserts() {
    // Chrome في واجهة عربية بيلف الرابط بعلامات اتجاه مخفية (U+200E/200F/202A).
    assertEquals("example.com", SiteUrls.domainOf("\u200Fexample.com\u200F"))
    assertEquals("example.com", SiteUrls.domainOf("\u202Ahttps://example.com\u202C"))
    assertEquals("example.com", SiteUrls.domainOf("\uFEFFwww.example.com\u00AD"))
  }

  @Test
  fun rejectsTextThatIsNotAHost() {
    assertNull(SiteUrls.domainOf(""))
    assertNull(SiteUrls.domainOf("   "))
    assertNull(SiteUrls.domainOf("hello world"))
    assertNull(SiteUrls.domainOf("localhost"))
    assertNull(SiteUrls.domainOf("javascript:alert(1)"))
    assertNull(SiteUrls.domainOf("example.c"))
    assertNull(SiteUrls.domainOf("example.123"))
    // نص أطول من أي نطاق حقيقي (عناوين الصفحات بتوصل ٢٠٠+).
    assertNull(SiteUrls.domainOf("a".repeat(210) + ".com"))
  }

  @Test
  fun extractsHostFromWindowAndPageTitles() {
    assertEquals("xvideos.example", SiteUrls.domainInText("Chrome: xvideos.example"))
    assertEquals("example.com", SiteUrls.domainInText("example.com — Wikipedia"))
    assertEquals("m.facebook.com", SiteUrls.domainInText("  WWW.m.facebook.com "))
    // عنوان عادي من غير نطاق: مفيش حاجة نستخرجها.
    assertNull(SiteUrls.domainInText("Firefox"))
    assertNull(SiteUrls.domainInText("Reels • Instagram"))
  }

  @Test
  fun titleExtractionIgnoresBidiWrapping() {
    assertEquals("example.com", SiteUrls.domainInText("\u200Fexample.com\u200F — عنوان"))
  }
}
