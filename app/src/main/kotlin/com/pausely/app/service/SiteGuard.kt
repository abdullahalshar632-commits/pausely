package com.pausely.app.service

/**
 * قرار الحجب في خدمة المتصفح — منطق نقي بيتحسب من إشارات الشاشة، والخدمة
 * بتنفّذه بس (تعرض/ترفع النافذة).
 *
 * السبب إن القرار هنا: ده الحتة اللي بتختلف بين متصفح وآخر وبين جهاز وOEM،
 * وكانت مكتوبة كسلسلة شروط جوه `onAccessibilityEvent` بدون أي تست. أي تعديل
 * فيها كان بيعني إعادة تجربة يدوية على محاكي وجهاز، والأخطاء (حجب صفحة بريئة
 * أو تسريب موقع مخلا) بتظهر عند المستخدم مش عندنا.
 */
object SiteGuard {

  /** اللي الخدمة لازم تعمله بعد ما تقرأ الشاشة. */
  sealed interface Decision {
    /** نعرض شاشة الحجب. [domain] null لو النص مافيهوش نطاق مقروء. */
    data class Block(val domain: String?, val byUser: Boolean) : Decision

    /** دليل إيجابي إن الصفحة آمنة: نرفع الحجب الحالي. */
    data object Clear : Decision

    /** مفيش جديد — الحالة تفضل زي ما هي. */
    data object None : Decision
  }

  /** الإشارات اللي اتقرت من الشاشة في اللحظة دي. */
  data class Signals(
    /** النطاق المقروء من شريط العنوان، أو null لو مش واضح. */
    val domain: String? = null,
    /** عنوان الصفحة من نص الـ WebView (فايرفوكس وغيره). */
    val pageTitle: String? = null,
    /** عنوان نافذة المتصفح لو كان مخلًا، وإلا null. */
    val adultTitle: String? = null,
    /** عنوان الصفحة لو كان مخلًا، وإلا null. */
    val adultPage: String? = null,
    /** الحجب المعروض دلوقتي جه من قائمة المستخدم؟ */
    val blockedByUser: Boolean = false,
    /** مواقع أضافها المستخدم بنفسه. */
    val userSites: Set<String> = emptySet(),
    /** فئات مواقع المستخدم حجبها بالكامل. */
    val categories: Set<String> = emptySet(),
    /** النطاق المعروض عليه شاشة الحجب حاليًا (null = مفيش حجب). */
    val showingBlock: String? = null,
  )

  /**
   * القرار النهائي للحظة: أولوية الحجب على الأدلة الموثوقة، ورفع الحجب
   * بدليل إيجابي بس (نطاق/عنوان مؤكد سليم) — مش بمجرد غياب الدليل.
   */
  fun decide(signals: Signals): Decision {
    val domain = signals.domain
    if (domain != null && isBlocked(domain, signals.userSites, signals.categories)) {
      val byUser = isUserBlocked(domain, signals.userSites) ||
        isCategoryBlocked(domain, signals.categories)
      return Decision.Block(domain, byUser = byUser)
    }
    // الحجب من عنوان النافذة/الصفحة: نعرض النطاق اللي جوه العنوان نفسه، لأن
    // النطاق المقروء من الشريط ممكن يكون قديمًا أو خاصًا بالمتصفح.
    signals.adultTitle?.let { return Decision.Block(SiteUrls.domainInText(it), byUser = false) }
    signals.adultPage?.let { return Decision.Block(SiteUrls.domainInText(it), byUser = false) }
    if (signals.showingBlock != null && safeEvidence(signals)) return Decision.Clear
    return Decision.None
  }

  /** محجوب بأي سبب: القائمة الجاهزة، أو المستخدم، أو الفئة. */
  fun isBlocked(host: String, userSites: Set<String>, categories: Set<String>): Boolean =
    BlockList.isBlocked(host) || isUserBlocked(host, userSites) || isCategoryBlocked(host, categories)

  /** المستخدم أضاف النطاق بنفسه (أو نطاقًا فرعيًا منه)؟ */
  fun isUserBlocked(host: String, sites: Set<String>): Boolean {
    val clean = host.lowercase().removePrefix("www.")
    return sites.any { site -> clean == site || clean.endsWith(".$site") }
  }

  /** فئة النطاق محجوبة من إعدادات المستخدم؟ */
  fun isCategoryBlocked(host: String, categories: Set<String>): Boolean =
    SiteCategorizer.of(host).id in categories

  /**
   * دليل إيجابي إن الصفحة آمنة. لو الحجب جه من قائمة المستخدم، عنوان صفحة
   * «بريء» مش دليل كافي: الصفحة ممكن تكون محجوبة بالاسم مهما كان عنوانها.
   */
  fun safeEvidence(signals: Signals): Boolean {
    val domain = signals.domain
    val safeDomain = domain != null && !isBlocked(domain, signals.userSites, signals.categories)
    val title = signals.pageTitle
    val safeTitle = !signals.blockedByUser && title != null && !BlockList.isAdultText(title)
    return safeDomain || safeTitle
  }
}
