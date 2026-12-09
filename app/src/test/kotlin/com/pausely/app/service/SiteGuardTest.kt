package com.pausely.app.service

import com.pausely.app.service.SiteGuard.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قرار الحجب في خدمة المتصفح: أولوية الأدلة، ومتى نرفع الحجب، ومتى نرفض
 * «دليلًا» مش كفاية. ده اللي بيتغير بين متصفح وآخر وبين جهاز وآخر.
 */
class SiteGuardTest {

  @Test
  fun userSitesBlockSubdomainsButNotLookalikes() {
    val sites = setOf("example.com")
    assertTrue(SiteGuard.isUserBlocked("example.com", sites))
    assertTrue(SiteGuard.isUserBlocked("www.example.com", sites))
    assertTrue(SiteGuard.isUserBlocked("m.example.com", sites))
    assertTrue(SiteGuard.isUserBlocked("WWW.Example.COM", sites))
    assertFalse(SiteGuard.isUserBlocked("notexample.com", sites))
    assertFalse(SiteGuard.isUserBlocked("example.com.evil.net", sites))
  }

  @Test
  fun categoryBlockingUsesTheCategorizer() {
    assertTrue(SiteGuard.isCategoryBlocked("facebook.com", setOf("social")))
    assertTrue(SiteGuard.isCategoryBlocked("m.youtube.com", setOf("video")))
    assertFalse(SiteGuard.isCategoryBlocked("facebook.com", setOf("video")))
    assertFalse(SiteGuard.isCategoryBlocked("facebook.com", emptySet()))
  }

  @Test
  fun builtInListBlocksAdultHostsWithoutUserSetup() {
    assertTrue(BlockList.isBlocked("pornhub.com"))
    assertTrue(SiteGuard.isBlocked("pornhub.com", emptySet(), emptySet()))
    assertFalse(SiteGuard.isBlocked("wikipedia.org", emptySet(), emptySet()))
  }

  @Test
  fun blocksASiteTheUserAddedAndMarksItAsTheirOwn() {
    val decision =
      SiteGuard.decide(SiteGuard.Signals(domain = "news.example", userSites = setOf("news.example")))
    assertEquals(Decision.Block("news.example", byUser = true), decision)
    // محجوب بقائمة المستخدم: محسوب «قراره» مش محاولة فتح موقع مخل في التقييم.
    assertEquals(true, (decision as Decision.Block).byUser)
  }

  @Test
  fun blocksACategoryTheUserChose() {
    val decision =
      SiteGuard.decide(
        SiteGuard.Signals(domain = "www.instagram.com", categories = setOf("social"))
      )
    assertEquals(Decision.Block("www.instagram.com", byUser = true), decision)
  }

  @Test
  fun adultWindowTitleBlocksEvenWithoutDomainEvidence() {
    val decision =
      SiteGuard.decide(SiteGuard.Signals(adultTitle = "Chrome: xvideos.example"))
    assertEquals(Decision.Block("xvideos.example", byUser = false), decision)
  }

  @Test
  fun adultPageTitleBlocksAndKeepsTheDomainFromTheTitle() {
    val decision = SiteGuard.decide(SiteGuard.Signals(adultPage = "example.org — private"))
    assertEquals(Decision.Block("example.org", byUser = false), decision)
  }

  @Test
  fun unknownSiteWhenTitleHasNoHost() {
    // عنوان مخل من غير نطاق: نعرض شاشة الحجب باسم «موقع غير معروف» (null هنا).
    val decision = SiteGuard.decide(SiteGuard.Signals(adultPage = "private video"))
    assertEquals(Decision.Block(null, byUser = false), decision)
  }

  @Test
  fun clearsTheBlockOnlyWithPositiveEvidence() {
    val signals =
      SiteGuard.Signals(
        domain = "wikipedia.org",
        pageTitle = "Wikipedia",
        showingBlock = "pornhub.com",
      )
    assertEquals(Decision.Clear, SiteGuard.decide(signals))
  }

  @Test
  fun keepsTheBlockWhenTheTreeLosesItsEvidence() {
    // الشجرة بتفرغ والشاشة بتلف: غياب الدليل مش دليل أمان.
    val signals = SiteGuard.Signals(domain = null, pageTitle = null, showingBlock = "pornhub.com")
    assertEquals(Decision.None, SiteGuard.decide(signals))
  }

  @Test
  fun aTitleIsNotEvidenceWhenTheUserBlockedTheSite() {
    // عنوان بريء («Facebook») مش دليل إن الموقع مش محجوب لو المستخدم حجبه بنفسه.
    val signals =
      SiteGuard.Signals(
        domain = null,
        pageTitle = "Facebook",
        blockedByUser = true,
        showingBlock = "facebook.com",
      )
    assertEquals(Decision.None, SiteGuard.decide(signals))
    assertFalse(SiteGuard.safeEvidence(signals))
  }

  @Test
  fun aBlockingEvidenceWinsOverASafeTitleInTheSameMoment() {
    // نطاق محجوب + عنوان صفحة سليم في نفس اللحظة: الحجب أسبق دائمًا.
    val signals =
      SiteGuard.Signals(
        domain = "pornhub.com",
        pageTitle = "Welcome",
        userSites = emptySet(),
      )
    assertEquals(Decision.Block("pornhub.com", byUser = false), SiteGuard.decide(signals))
  }

  @Test
  fun nothingHappensWithoutABlockShown() {
    assertEquals(Decision.None, SiteGuard.decide(SiteGuard.Signals(domain = "wikipedia.org")))
  }
}
