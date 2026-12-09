package com.pausely.app.data

/** سياق الاستخدام يُختار يدويًا — مفيش تتبع موقع أو شبكة. */
enum class ContextMode(val id: String) {
  Home("home"),
  Work("work"),
  Commute("commute"),
  Evening("evening"),
  Off("off");

  companion object {
    fun fromId(id: String?): ContextMode = entries.firstOrNull { it.id == id } ?: Off
  }
}

/**
 * قواعد البيئة الرقمية النقية — كلها من إعدادات محلية وساعة الجهاز.
 * لا GPS ولا SSID ولا أي إرسال خارجي.
 */
object DigitalEnvironmentRules {

  /**
   * مدة مشاهدة في تطبيق فيديو قصير من غير أي منع = مؤشر إن الكشف فاته
   * (التطبيق غيّر أسماء عناصره). مش دليل قاطع، بس إشارة بدري قبل المستخدم.
   */
  const val SHORT_FORM_UNCOVERED_MILLIS = 3 * 60_000L

  /**
   * هل المدة دي من غير منع كافية لتسجيل «مشاهدة من غير منع»؟
   * آخر منع لازم يكون برضه قديم، وإلا كنا لسه بنمنع فعلًا.
   */
  fun uncoveredWorthReporting(seenSince: Long, now: Long, lastBlockAt: Long): Boolean =
    seenSince > 0L &&
      now - seenSince >= SHORT_FORM_UNCOVERED_MILLIS &&
      (lastBlockAt <= 0L || now - lastBlockAt >= SHORT_FORM_UNCOVERED_MILLIS)

  val SHORT_FORM_PACKAGES =
    setOf(
      "com.zhiliaoapp.musically",
      "com.ss.android.ugc.trill",
      "com.instagram.android",
      "com.instagram.lite",
      "com.google.android.youtube",
      "com.facebook.katana",
      "com.facebook.lite",
      "com.snapchat.android",
    )

  val SOCIAL_PACKAGES =
    setOf(
      "com.instagram.android",
      "com.instagram.lite",
      "com.facebook.katana",
      "com.facebook.lite",
      "com.twitter.android",
      "com.snapchat.android",
      "com.zhiliaoapp.musically",
      "com.ss.android.ugc.trill",
    )

  /** تطبيقات التمرير اللانهائي + المتصفحات. */
  val DISTRACTING_PACKAGES =
    SHORT_FORM_PACKAGES +
      SOCIAL_PACKAGES +
      setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.sec.android.app.sbrowser",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.brave.browser",
      )

  /**
   * تطبيقات كل محتواها فيديو قصير بطبيعتها: أول ما تتفتح، فهي ممنوعة بالكامل.
   * تيك توك مش زي يوتيوب — مفيش فيه "فيديو طويل" تاني نقدر نسيب المستخدم يتفرج عليه.
   */
  val ALWAYS_SHORT_FORM_PACKAGES =
    setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")

  /**
   * علامات واجهة الفيديو القصير داخل التطبيق (أسماء عناصر الشاشة من خدمة الوصول).
   * بنعتمد على **أسماء view-id المحددة** مش على أي نص عام، عشان صفحة "Reels"
   * في التنقل السفلي أو تعليق مكتوب فيه shorts ما يتحسبوش فيديو قصير.
   */
  val SHORT_FORM_SURFACE_MARKERS =
    mapOf(
      // Shorts player/shelf — الأسماء دي مش موجودة في الصفحة الرئيسية العادية.
      // "Remix" موجود في مشغّل الشورتس بس (حتى في الواجهة العربية اسمه Remix)،
      // بينما صفحة الفيديو الطويل والشيت الرئيسي ما بيعرضوهوش.
      "com.google.android.youtube" to
        setOf(
          "reel_recycler",
          "reel_watch",
          "reel_player",
          "shorts_player",
          "shorts_shelf",
          "remix",
        ),
      // Reels viewer في إنستجرام (clips هی الاسم الداخلي عند ميتا).
      "com.instagram.android" to
        setOf(
          "clips_viewer",
          "clips_media",
          "clips_chain",
          "clips_remix",
          "reel_viewer",
          "reels_viewer",
          "reels_swipe",
          "clipsviewer",
        ),
      // إنستجرام لايت نفس الواجهة تقريبًا.
      "com.instagram.lite" to setOf("clips_viewer", "reels_viewer", "clipsviewer"),
      // Reels في فيسبوك. الصفحة الرئيسية بتستخدم feed_* فمش هتتطابق.
      "com.facebook.katana" to
        setOf(
          "reels_viewer",
          "reels_recycler",
          "reels_player",
          "reels_container",
          "fb_reels",
          "reel_viewer",
          "clips_viewer",
          "reelsviewer",
        ),
      "com.facebook.lite" to setOf("reels_viewer", "reels_recycler", "reelsviewer"),
      // Spotlight في سناب شات.
      "com.snapchat.android" to
        setOf("spotlight_view", "spotlight_recycler", "spotlight_container"),
    )

  /**
   * عنوان الشاشة في الشريط العلوي. إنستجرام وفيسبوك وسناب مبيدّوش view-ids
   * (واجهات Litho/React Native)، فالمصدر الوحيد عندهم هو عنوان "Reels" اللي
   * بيظهر فوق الشاشة. وجود "Reels" في التنقل السفلي مش علامة، عشان كده بنشترط
   * إن الإشارة جاية من الشريط العلوي.
   */
  val SHORT_FORM_HEADER_MARKERS =
    mapOf(
      "com.instagram.android" to setOf("reels", "ريلز", "clips", "clips\u200f"),
      "com.instagram.lite" to setOf("reels", "ريلز"),
      // فيسبوك بيكتب "مقطع ريلز" جوّه مشغّل الريلز (ImmersiveActivity).
      "com.facebook.katana" to setOf("reels", "ريلز", "مقطع ريلز", "ريل", "reel"),
      "com.facebook.lite" to setOf("reels", "ريلز", "مقطع ريلز", "ريل", "reel"),
      "com.snapchat.android" to setOf("spotlight", "سبوتلايت"),
    )

  /** بادئة بتضيفها الخدمة على أي نص/وصف جاي من أعلى الشاشة. */
  const val TOP_BAND_PREFIX = "topband:"

  val SCROLL_LIMITS = listOf(5, 10, 15)

  fun isShortForm(packageName: String?): Boolean = packageName in SHORT_FORM_PACKAGES

  fun isDistracting(packageName: String?): Boolean = packageName in DISTRACTING_PACKAGES

  /** تطبيق بندعم فيه منع الشورتس/الريلز؟ */
  fun isShortFormApp(packageName: String?): Boolean =
    packageName in ALWAYS_SHORT_FORM_PACKAGES ||
      packageName in SHORT_FORM_SURFACE_MARKERS ||
      packageName in SHORT_FORM_HEADER_MARKERS

  /** كله فيديو قصير → يمنع فورًا من غير فحص واجهة. */
  fun isAlwaysShortForm(packageName: String?): Boolean = packageName in ALWAYS_SHORT_FORM_PACKAGES

  /**
   * هل الإشارات الظاهرة دي هي واجهة فيديو قصير؟ [signals] أسماء عناصر الشاشة
   * (view-id / كلاس / وصف)، وأي إشارة جاية من أعلى الشاشة بتبقى مبدوءة بـ
   * [TOP_BAND_PREFIX].
   */
  fun looksLikeShortForm(packageName: String?, signals: Iterable<String>): Boolean {
    if (isAlwaysShortForm(packageName)) return true
    val markers = SHORT_FORM_SURFACE_MARKERS[packageName]
    val headers = SHORT_FORM_HEADER_MARKERS[packageName]
    if (markers == null && headers == null) return false
    // العنصر ممكن يكون view-id (reel_recycler) أو اسم كلاس (ReelRecycler) أو وصف،
    // فنوحّدهم بإزالة الفواصل قبل المقارنة.
    val normalizedMarkers = markers.orEmpty().map(::normalizeSignal)
    val normalizedHeaders = headers.orEmpty().map(::normalizeSignal)
    return signals.any { signal ->
      val fromTop = signal.startsWith(TOP_BAND_PREFIX)
      val text = if (fromTop) signal.removePrefix(TOP_BAND_PREFIX) else signal
      val normalized = normalizeSignal(text)
      if (normalized.isEmpty()) return@any false
      normalizedMarkers.any { normalized.contains(it) } ||
        // عنوان الشاشة لازم يطابق العلامة بالكامل: "إنشاء مقطع ريلز" أو
        // "حاوية لوحة ريلز" مش عنوان مشغّل الريلز.
        (fromTop && normalizedHeaders.any { normalized == it })
    }
  }

  private fun normalizeSignal(value: String): String =
    value.lowercase().filter { it.isLetterOrDigit() }

  fun scrollLimitReached(
    enabled: Boolean,
    limitMinutes: Int,
    elapsedMillis: Long,
  ): Boolean =
    enabled && limitMinutes > 0 && elapsedMillis >= limitMinutes * 60_000L

  /** الحجب حسب السياق: الشغل يمنع السوشيال، المواصلات تمنع الفيديو القصير. */
  fun isContextBlocked(mode: ContextMode, packageName: String?): Boolean =
    when (mode) {
      ContextMode.Off,
      ContextMode.Home -> false
      ContextMode.Work -> packageName in SOCIAL_PACKAGES
      ContextMode.Commute -> packageName in SHORT_FORM_PACKAGES
      ContextMode.Evening -> packageName in DISTRACTING_PACKAGES
    }

  /** هل حان وقت ملخص الإشعارات؟ مفتاح واحد لكل ساعة في اليوم. */
  fun digestDue(
    enabled: Boolean,
    digestHours: Set<Int>,
    hour: Int,
    lastDigestKey: String?,
    dateKey: String,
  ): Boolean =
    enabled &&
      hour in digestHours &&
      lastDigestKey != "$dateKey-$hour"

  fun digestKey(dateKey: String, hour: Int): String = "$dateKey-$hour"
}
