package com.pausely.app.service

import androidx.annotation.StringRes
import com.pausely.app.R

/** فئات المواقع اللي يقدر المستخدم يحجبها كلها بضغطة. */
enum class SiteCategory(val id: String, @StringRes val labelRes: Int) {
  Adult("adult", R.string.site_cat_adult),
  Social("social", R.string.site_cat_social),
  Video("video", R.string.site_cat_video),
  News("news", R.string.site_cat_news),
  Shopping("shopping", R.string.site_cat_shopping),
  Gaming("gaming", R.string.site_cat_gaming),
  Other("other", R.string.site_cat_other),
}

/**
 * تصنيف نطاق حسب كلمات مفتاحية معروفة.
 *
 * التصنيف تقديري بطبيعته (نفس النطاق ممكن يقدّم أكتر من نوع)، لكنه كافي إن
 * المستخدم يحجب «فئة» كاملة بدل ما يكتب كل موقع لوحده.
 */
object SiteCategorizer {

  private val social =
    setOf(
      // عالمي
      "facebook", "fb.com", "instagram", "twitter", "x.com", "tiktok", "snapchat",
      "reddit", "pinterest", "linkedin", "tumblr", "threads", "discord", "telegram",
      "whatsapp", "messenger", "quora", "mastodon", "vk.com", "weibo", "clubhouse",
      "bluesky", "bsky", "bereal", "viber", "line.me", "kik", "mewe", "gab.com",
      "parler", "truthsocial", "gettr", "douyin", "xiaohongshu",
      // منصات عربية
      "ask.fm", "saraha", "tellonym", "curiouscat",
    )

  private val video =
    setOf(
      "youtube", "youtu.be", "netflix", "shahid", "twitch", "vimeo", "dailymotion",
      "primevideo", "disneyplus", "hulu", "hbo", "hbomax", "max.com", "appletv",
      "tv.apple", "paramountplus", "peacocktv", "crunchyroll", "osn.com", "tod.tv",
      "starzplay", "rumble", "kick.com", "9gag", "ifunny", "vevo",
      "spotify", "anghami", "soundcloud", "deezer", "tidal.com", "music.apple",
      "tiktok", "likee", "kwai", "vidio", "viu",
    )

  private val news =
    setOf(
      // وكالات وقنوات عالمية
      "news", "cnn", "bbc", "aljazeera", "skynews", "reuters", "nytimes", "theguardian",
      "apnews", "foxnews", "nbcnews", "cbsnews", "abcnews", "bloomberg", "cnbc",
      "dw.com", "france24", "rt.com",
      // عربي
      "alarabiya", "alhadath", "thenationalnews", "gulfnews", "khaleejtimes", "arabnews",
      // مصري
      "youm7", "masrawy", "almasryalyoum", "elwatannews", "dostor", "shorouknews",
      "madamasr", "ahram", "elbalad", "cairo24", "extranews", "vetogate", "nabd",
      // رياضة وكورة (عالمي ومحلي)
      "espn", "goal.com", "filgoal", "yallakora", "kooora", "koora", "365scores",
      "flashscore", "sofascore", "transfermarkt", "fifa.com", "uefa.com", "cafonline",
      "beinsports", "skysports", "zamalek", "akhbar",
    )

  private val shopping =
    setOf(
      // عالمي
      "amazon", "ebay", "aliexpress", "alibaba", "shein", "temu", "etsy", "shopify",
      "walmart", "target.com", "bestbuy", "costco", "homedepot", "lowes.com", "macys",
      "nordstrom", "asos", "zara", "hm.com", "farfetch", "net-a-porter", "myntra",
      "flipkart", "lazada", "shopee", "mercadolibre", "rakuten", "zalando",
      "argos.co.uk", "currys", "debenhams", "marksandspencer",
      // خليجي ومصري
      "noon", "jumia", "souq", "namshi", "ounass", "6thstreet", "styli", "olx",
      "dubizzle", "btech.com", "2b.com", "rayashop", "elarabygroup", "ikea",
      "shop", "store",
    )

  private val gaming =
    setOf(
      // منصات وألعاب
      "steam", "steampowered", "steamcommunity", "epicgames", "roblox", "minecraft",
      "ea.com", "ubisoft", "playstation", "xbox", "nintendo", "riotgames", "battle.net",
      "blizzard", "activision",
      "callofduty", "rockstargames", "gta", "supercell", "clashofclans", "brawlstars",
      "hoyoverse", "genshin", "garena", "freefire", "pubg", "fortnite",
      "leagueoflegends", "valorant", "dota2", "counter-strike", "csgo", "overwatch",
      "pokemon", "mobilelegends", "8ballpool", "chess.com",
      // مواقع ألعاب أونلاين في المتصفح
      "miniclip", "poki", "crazygames", "y8.com", "friv", "coolmathgames",
      "armorgames", "kongregate", "newgrounds", "4399", "addictinggames", "gamepedia",
      "twitch", "ign", "gamespot",
    )

  fun of(host: String): SiteCategory {
    val clean = host.lowercase().trim().removePrefix("www.")
    // القائمة المخلة أقوى إشارة: حتى لو النطاق فيه كلمة social.
    if (BlockList.isBlocked(clean)) return SiteCategory.Adult

    // المطابقة على حدود النطاق (labels) مش على أي حرف جوّاه: من غير كده
    // «netflix.com» كان بيتحسب «x.com»، و«walmart.com» كان بيتحسب «rt.com».
    fun matches(words: Set<String>) =
      words.any { word ->
        clean == word ||
          clean.startsWith("$word.") ||
          clean.endsWith(".$word") ||
          clean.contains(".$word.")
      }

    return when {
      matches(social) -> SiteCategory.Social
      matches(video) -> SiteCategory.Video
      matches(news) -> SiteCategory.News
      // الألعاب قبل التسوق: متجر ستيم (store.steampowered.com) فيه كلمة store
      // لكنه لعبة، مش تسوق.
      matches(gaming) -> SiteCategory.Gaming
      matches(shopping) -> SiteCategory.Shopping
      else -> SiteCategory.Other
    }
  }

  /** الفئات اللي المستخدم يقدر يحجبها (المخلة بتتحجب من مفتاحها المحمي). */
  val blockable: List<SiteCategory> =
    listOf(
      SiteCategory.Social,
      SiteCategory.Video,
      SiteCategory.News,
      SiteCategory.Shopping,
      SiteCategory.Gaming,
    )
}
