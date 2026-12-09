package com.pausely.app.service

import org.junit.Assert.assertEquals
import org.junit.Test

/** تصنيف المواقع لفئات الحجب: كل فئة لازم تلتقط مواقعها الحقيقية بلا لبس. */
class SiteCategorizerTest {

  private fun assertCategory(expected: SiteCategory, vararg hosts: String) {
    for (host in hosts) {
      assertEquals("خطأ في تصنيف $host", expected, SiteCategorizer.of(host))
    }
  }

  @Test
  fun socialCoversMajorAndArabicPlatforms() {
    assertCategory(
      SiteCategory.Social,
      "facebook.com",
      "www.facebook.com",
      "m.instagram.com",
      "x.com",
      "twitter.com",
      "tiktok.com",
      "snapchat.com",
      "reddit.com",
      "threads.net",
      "discord.com",
      "telegram.org",
      "web.whatsapp.com",
      "pinterest.com",
      "linkedin.com",
      "tumblr.com",
      "vk.com",
      "weibo.com",
      "bluesky.app",
      "bsky.app",
      "bereal.com",
      "viber.com",
      "line.me",
      "truthsocial.com",
      "saraha.com",
      "ask.fm",
    )
  }

  @Test
  fun videoCoversStreamingMusicAndShortForm() {
    assertCategory(
      SiteCategory.Video,
      "youtube.com",
      "m.youtube.com",
      "youtu.be",
      "netflix.com",
      "shahid.net",
      "twitch.tv",
      "vimeo.com",
      "dailymotion.com",
      "primevideo.com",
      "disneyplus.com",
      "hulu.com",
      "max.com",
      "hbomax.com",
      "tv.apple.com",
      "paramountplus.com",
      "peacocktv.com",
      "crunchyroll.com",
      "osn.com",
      "tod.tv",
      "starzplay.com",
      "rumble.com",
      "kick.com",
      "9gag.com",
      "spotify.com",
      "anghami.com",
      "soundcloud.com",
      "deezer.com",
      "likee.com",
      "kwai.com",
      "viu.com",
    )
  }

  @Test
  fun newsCoversGlobalLocalAndFootball() {
    assertCategory(
      SiteCategory.News,
      "cnn.com",
      "edition.cnn.com",
      "bbc.com",
      "bbc.co.uk",
      "aljazeera.net",
      "skynews.com",
      "reuters.com",
      "nytimes.com",
      "theguardian.com",
      "apnews.com",
      "foxnews.com",
      "bloomberg.com",
      "cnbc.com",
      "dw.com",
      "france24.com",
      "alarabiya.net",
      "gulfnews.com",
      "khaleejtimes.com",
      "arabnews.com",
      "youm7.com",
      "masrawy.com",
      "almasryalyoum.com",
      "elwatannews.com",
      "dostor.org",
      "shorouknews.com",
      "ahram.org.eg",
      "elbalad.news",
      "cairo24.com",
      "vetogate.com",
      // كورة عالمي
      "espn.com",
      "goal.com",
      "fifa.com",
      "uefa.com",
      "cafonline.com",
      "beinsports.com",
      "skysports.com",
      "365scores.com",
      "flashscore.com",
      "sofascore.com",
      "transfermarkt.com",
      // كورة محلي
      "filgoal.com",
      "yallakora.com",
      "kooora.com",
      "zamalek.com",
    )
  }

  @Test
  fun shoppingCoversGlobalGulfAndEgyptianStores() {
    assertCategory(
      SiteCategory.Shopping,
      "amazon.com",
      "amazon.eg",
      "ebay.com",
      "aliexpress.com",
      "alibaba.com",
      "noon.com",
      "jumia.com.eg",
      "shein.com",
      "temu.com",
      "etsy.com",
      "shopify.com",
      "walmart.com",
      "target.com",
      "bestbuy.com",
      "costco.com",
      "homedepot.com",
      "asos.com",
      "zara.com",
      "hm.com",
      "farfetch.com",
      "myntra.com",
      "flipkart.com",
      "lazada.com",
      "shopee.com",
      "rakuten.co.jp",
      "zalando.com",
      "argos.co.uk",
      "namshi.com",
      "ounass.ae",
      "6thstreet.com",
      "styli.com",
      "olx.com.eg",
      "dubizzle.com",
      "btech.com",
      "2b.com.eg",
      "rayashop.com",
      "elarabygroup.com",
      "ikea.com",
    )
  }

  @Test
  fun gamingCoversStoresAndBrowserGames() {
    assertCategory(
      SiteCategory.Gaming,
      "store.steampowered.com",
      "epicgames.com",
      "roblox.com",
      "minecraft.net",
      "ea.com",
      "ubisoft.com",
      "playstation.com",
      "xbox.com",
      "nintendo.com",
      "riotgames.com",
      "battle.net",
      "blizzard.com",
      "activision.com",
      "callofduty.com",
      "rockstargames.com",
      "supercell.com",
      "clashofclans.com",
      "hoyoverse.com",
      "genshin.hoyoverse.com",
      "garena.com",
      "freefire.com",
      "pubg.com",
      "fortnite.com",
      "leagueoflegends.com",
      "valorant.com",
      "dota2.com",
      "counter-strike.net",
      "overwatch.com",
      "pokemon.com",
      "mobilelegends.com",
      "chess.com",
      "miniclip.com",
      "poki.com",
      "crazygames.com",
      "y8.com",
      "friv.com",
      "coolmathgames.com",
      "armorgames.com",
      "kongregate.com",
      "newgrounds.com",
      "4399.com",
      "addictinggames.com",
      "ign.com",
      "gamespot.com",
    )
  }

  @Test
  fun unrelatedSitesStayOther() {
    assertCategory(
      SiteCategory.Other,
      "google.com",
      "wikipedia.org",
      "github.com",
      "stackoverflow.com",
      "openai.com",
      "gov.eg",
      "nbe.com.eg",
    )
  }

  @Test
  fun normalizationHandlesCaseAndWwwOnly() {
    assertEquals(SiteCategory.Social, SiteCategorizer.of("  WWW.Instagram.COM "))
    assertEquals(SiteCategory.News, SiteCategorizer.of("WWW.YOUm7.COM"))
    assertEquals(SiteCategory.Gaming, SiteCategorizer.of("Poki.com"))
  }

  @Test
  fun everyBlockableCategoryHasAKnownExample() {
    val examples =
      mapOf(
        SiteCategory.Social to "facebook.com",
        SiteCategory.Video to "youtube.com",
        SiteCategory.News to "youm7.com",
        SiteCategory.Shopping to "noon.com",
        SiteCategory.Gaming to "poki.com",
      )
    assertEquals(SiteCategorizer.blockable.toSet(), examples.keys)
    examples.forEach { (category, host) ->
      assertEquals(category, SiteCategorizer.of(host))
    }
  }
}
