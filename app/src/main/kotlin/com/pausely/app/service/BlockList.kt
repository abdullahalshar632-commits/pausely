package com.pausely.app.service

/**
 * قائمة حجب المواقع المخلة.
 *
 * مستويان: نطاقات معروفة بالاسم، وكلمات مفتاحية تُطبَّق على كل مقطع من النطاق
 * (pornhub.com → "pornhub" و"com"). الكلمات تُقارن بـ `contains` مع قائمة استثناءات
 * لكلمات إنجليزية بريئة تحتوي نفس الحروف (essex تحتوي sex).
 */
object BlockList {

  /** نطاقات معروفة؛ أي نطاق فرعي منها محجوب أيضًا. */
  private val domains =
    setOf(
      "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com", "redtube.com",
      "youporn.com", "porn.com", "spankbang.com", "eporner.com", "beeg.com",
      "hqporner.com", "thumbzilla.com", "txxx.com", "tubegalore.com", "porn300.com",
      "porntrex.com", "motherless.com", "pornpics.com", "sex.com", "pornhd.com",
      "brazzers.com", "bangbros.com", "realitykings.com", "naughtyamerica.com",
      "onlyfans.com", "fansly.com", "chaturbate.com", "livejasmin.com", "stripchat.com",
      "cam4.com", "bongacams.com", "myfreecams.com", "flirt4free.com", "camsoda.com",
      "javhd.com", "javbus.com", "javgg.net", "missav.com", "supjav.com",
      "hanime.tv", "hentaihaven.xxx", "nhentai.net", "e-hentai.org", "rule34.xxx",
      "gelbooru.com", "danbooru.donmai.us", "sankakucomplex.com", "literotica.com",
      "xgroovy.com", "xfreehd.com", "hdzog.com", "hclips.com", "tnaflix.com",
      "4tube.com", "drtuber.com", "empflix.com", "gotporn.com", "nuvid.com",
      "pornone.com", "porndig.com", "sexvid.xxx", "ixxx.com", "alphaporno.com",
      "anysex.com", "faphouse.com", "justporn.com", "dirtyroulette.com", "omegle.com",
      "ome.tv", "chatroulette.com", "adultfriendfinder.com", "ashleymadison.com",
      "escortdirectory.com", "hornyaffair.com", "sexting.com", "fapello.com",
      "thothub.tv", "thotsbay.com", "erome.com", "pornoxo.com", "pornhat.com",
      "pornzog.com", "yespornplease.com", "vjav.com", "javdoe.com", "netfapx.com",
      "pornxs.com", "pornid.xxx", "pornvideos.com", "sexu.com", "sexvid.com",
      "tubewolf.com", "wankoz.com", "wetpussy.com", "xopenload.com", "youfreeporn.com",
      "adultdeepfakes.com", "mrdeepfakes.com", "pornpen.ai", "civitai.com",
      "unstable.diffusion", "8kun.top", "motherless.org", "porn.com",
      "xvideo.com", "xnnx.com", "xnnx.work", "perfectgirls.net", "noodlemagazine.com",
      "javlibrary.com", "pornolab.net", "sukebei.nyaa.si", "manyvids.com", "clips4sale.com",
      "yesporn.com", "pornwatch.xxx", "sexarabvideo.com", "arabsex.xxx", "arabxnxx.com",
      "xnxx-arab.com", "sexaraby.com", "hentai2read.com", "hentai20.io", "asmhentai.com",
      "imhentai.xxx", "3hentai.net", "tsumino.com", "fakku.net", "javmix.tv", "jav.guru",
    )

  /** كلمات تُحجب إن ظهرت في أي جزء من النطاق. */
  private val keywords =
    setOf(
      "porn", "xxx", "hentai", "nude", "naked", "milf", "camsex", "sexcam", "sexvideo",
      "sexvid", "porno", "xhamster", "xvideos", "xnxx", "spankbang", "redtube", "youporn",
      "onlyfans", "chaturbate", "brazzers", "bangbros", "anal", "blowjob", "cumshot",
      "creampie", "bdsm", "fetish", "threesome", "hardcore", "softcore", "bondage",
      "escort", "stripper", "webcamsex", "livesex", "sexchat", "fuck", "pussy", "boobs",
      "titties", "orgasm", "masturbat", "xvideo", "xnnx", "bokep", "sukebei", "erotic",
      "erotik", "camgirl", "onlyfan", "fanvue", "manyvids", "rule34", "lolicon",
      "javlibrary", "javmix", "hentai2", "noodlemag", "perfectgirl", "sexaraby", "sexarab",
      "arabsex", "arabxnxx", "xnxxarab", "amateurporn", "homemadexxx", "nsfw",
    )

  /**
   * بادئات مقاطع بريئة: «anal» جوه analytics أو canal أو analog مش دليل على
   * محتوى مخل، وحجبها بيقفل مواقع شغل وتعليم على المستخدم. «jav» جوه javascript
   * وjavadoc كان بيحجب مواقع برمجة.
   */
  private val benignLabelPrefixes =
    listOf("analy", "canal", "analog", "javascr", "javadoc", "javaf")

  /** كلمات إنجليزية بريئة تحتوي تسلسل حروف محجوبًا. */
  private val exceptions =
    setOf(
      "essex", "sussex", "middlesex", "sexeducation", "sextant", "sexism", "sexist",
      "sextet", "sexton", "unisex", "sussex", "fuckup", "motherless",
      "eroticauthor", "nsfwfilter", "javscript",
    )

  /**
   * كلمات قوية تظهر في عنوان الصفحة نفسها (لا في النطاق).
   * Chrome يعرض عنوان الصفحة بدل النطاق بعد اكتمال التحميل، وعندها هذا هو
   * المصدر الوحيد المتاح لمعرفة أن الصفحة مخلة.
   */
  private val strongWords =
    setOf(
      "porn", "porno", "xxx", "hentai", "nude", "naked", "milf", "jav",
      "xnxx", "xvideos", "xhamster", "brazzers", "chaturbate", "onlyfans",
      "camgirl", "escort", "erotic", "incest",
    )

  /** كلمات عادية (sex) مع عبارات بريئة تُستثنى قبل الفحص. */
  private val neutralWords = setOf("sex")

  private val safePhrases =
    setOf(
      "sex education", "sexeducation", "essex", "sussex", "middlesex", "unisex", "sexism", "sexist",
      // «jav» في strongWords كانت بتحجب JavaScript وجافا قبل كده.
      "javascript", "javadoc", "javafx",
    )

  /** هل عنوان الصفحة/النافذة نفسه يوحي بمحتوى مخل؟ */
  fun isAdultText(text: String): Boolean {
    var lowered = text.lowercase()
    safePhrases.forEach { lowered = lowered.replace(it, " ") }
    return strongWords.any { lowered.contains(it) } || neutralWords.any { lowered.contains(it) }
  }

  /** هل هذا النطاق (أو نطاق فرعي منه) محجوب؟ */
  fun isBlocked(host: String): Boolean {
    val clean = host.lowercase().trim().removePrefix("www.")
    if (clean.isEmpty()) return false
    if (clean in exceptions) return false
    if (domains.any { clean == it || clean.endsWith(".$it") }) return true

    // النطاق بيتقسّم لمقاطع بالـ«.»، وكل مقطع بيتقسّم لكلمات بالشرطة/الشرطة
    // السفلية: «news-analytics.site» كلمة فيه بريئة والتانية مش دليل، بدل ما
    // المقطع كله يبقى محجوب عشان حرفين في نصه.
    val labels = clean.split('.').filter { it.isNotBlank() }
    return labels.any { label -> labelTokens(label).any { token -> tokenIsAdult(token) } }
  }

  private fun labelTokens(label: String): List<String> =
    label.split('-', '_').filter { it.isNotBlank() }.ifEmpty { listOf(label) }

  private fun tokenIsAdult(token: String): Boolean =
    token !in exceptions &&
      benignLabelPrefixes.none { token.startsWith(it) } &&
      keywords.any { token.contains(it) }
}
