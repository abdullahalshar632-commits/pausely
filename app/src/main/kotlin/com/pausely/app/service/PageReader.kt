package com.pausely.app.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * قراءة عنوان الصفحة من شجرة خدمة الوصول: صندوق العنوان (omnibox)، عنوان
 * النافذة، الشريط العلوي، ونص عنصر الـWebView.
 *
 * كل الدوال هنا **قراءة فقط** — القرار في `SiteGuard` والتنفيذ في الخدمة.
 * المصادر مرتبة بالأولوية نفسها اللي اتظبطت تجريبيًا: الشريط العلوي ضيق عن قصد
 * لأن البحث في نصف الشاشة كان يلتقط نصوصًا من داخل الصفحة فيُخفى الحجب خطأً.
 */
internal class PageReader(private val service: AccessibilityService) {

  private var lastExtract = 0L

  /**
   * نطاق الصفحة الحالية. `currentDomain` بترجع زي ما هي لو لسه فاضل وقت
   * الفحص الدوري — القراءة أغلى من إنها تتكرر مع كل حدث وصول.
   */
  fun resolveDomain(
    event: AccessibilityEvent,
    now: Long,
    currentDomain: String?,
    /** نص الحدث نفسه مصدر ضعيف: نتجاهله في المتصفحات الداخلية لتقليل الأخطاء. */
    allowEventText: Boolean = true,
  ): String? {
    if (now - lastExtract < EXTRACT_INTERVAL_MILLIS) return currentDomain
    lastExtract = now

    // شريط عنوان Chrome ليس داخل `rootInActiveWindow` (اللي بيرجع محتوى الصفحة بس)،
    // فلازم نمر على نوافذ التطبيق كلها.
    val roots = activeRoots()

    // ١) صندوق العنوان (Editable) هو المصدر الموثوق.
    for (root in roots) {
      omniboxOf(root)?.let { return it }
    }

    // ٢) عنوان أي نافذة من نوافذ المتصفح. هذا أوثق مصدر عمليًا لأن Chrome يسمّي
    // النافذة "Chrome: example.com" حتى في التصفح المتخفي.
    runCatching {
      service.windows?.forEach { window ->
        window.title?.toString()?.let(::domainInText)?.let { return it }
      }
    }

    // ٣) نص في شريط المتصفح العلوي (أعلى ١٥٪ من الشاشة).
    for (root in roots) {
      topBarTextOf(root)?.let { return it }
    }

    // ٤) شبكة أمان: نص الحدث نفسه.
    if (!allowEventText) return null
    return event.text.mapNotNull { domainInText(it.toString()) }.firstOrNull()
  }

  /**
   * هل ده متصفح داخلي جوه تطبيق (Chrome Custom Tabs أو WebView)؟
   * إشارتان: كلاس الحدث نفسه، أو عنوان النافذة النشطة فيه نطاق.
   */
  fun isInAppBrowserWindow(className: String): Boolean {
    val lower = className.lowercase()
    if (IN_APP_BROWSER_HINTS.any { lower.contains(it) }) return true
    return runCatching {
        service.windows.orEmpty().any { window ->
          window.isActive && window.title?.toString()?.let { domainInText(it) } != null
        }
      }
      .getOrDefault(false)
  }

  /** عنوان الصفحة كما يظهر في نص عنصر المحتوى (WebView/GeckoView). */
  fun pageTitleInTree(): String? {
    for (root in activeRoots()) {
      webViewTitleOf(root)?.let { return it }
    }
    return null
  }

  /**
   * عناوين نوافذ المتصفح **النشطة فقط**. قراءة كل النوافذ كانت تلتقط عنوان
   * تبويب قديم مخلا وتطبّقه على الصفحة الحالية (حجب example.com خطأً).
   */
  fun browserWindowTitles(): List<String> =
    runCatching {
        val all = service.windows.orEmpty()
        val browserWindows =
          all.filter { window ->
            runCatching { window.root?.packageName?.toString() }.getOrNull() in
              BrowserWatchService.BROWSER_PACKAGES
          }
        val active = browserWindows.filter { it.isActive }
        (if (active.isNotEmpty()) active else browserWindows)
          .mapNotNull { it.title?.toString()?.takeIf { title -> title.isNotBlank() } }
      }
      .getOrDefault(emptyList())

  /** أول نص غير فاضي في عنصر WebView/GeckoView تحت الجذر ده. */
  private fun webViewTitleOf(root: AccessibilityNodeInfo): String? {
    val queue = ArrayDeque<AccessibilityNodeInfo>()
    queue.add(root)
    var visited = 0
    while (queue.isNotEmpty() && visited < MAX_NODES) {
      val node = queue.removeFirst()
      visited++
      val className = node.className?.toString().orEmpty()
      if (className.contains("WebView") || className.contains("GeckoView")) {
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
      }
      for (index in 0 until node.childCount) {
        node.getChild(index)?.let { queue.add(it) }
      }
    }
    return null
  }

  /** جذور نوافذ التطبيق (شريط العنوان في نافذة، والمحتوى في أخرى). */
  private fun activeRoots(): List<AccessibilityNodeInfo> {
    val roots = mutableListOf<AccessibilityNodeInfo>()
    runCatching {
      service.windows?.forEach { window ->
        if (
          window.type == AccessibilityWindowInfo.TYPE_APPLICATION ||
            window.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
        ) {
          window.root?.let { roots.add(it) }
        }
      }
    }
    runCatching { service.rootInActiveWindow?.let { roots.add(it) } }
    return roots
  }

  /** صندوق عنوان المتصفح: العنصر القابل للتحرير الذي يحتوي رابطًا. */
  private fun omniboxOf(root: AccessibilityNodeInfo): String? {
    val queue = ArrayDeque<AccessibilityNodeInfo>()
    queue.add(root)
    var visited = 0
    while (queue.isNotEmpty() && visited < MAX_NODES) {
      val node = queue.removeFirst()
      visited++
      if (node.isEditable) {
        node.text?.toString()?.let { domainOf(it) }?.let { return it }
      }
      for (index in 0 until node.childCount) {
        node.getChild(index)?.let { queue.add(it) }
      }
    }
    return null
  }

  /**
   * نص في شريط المتصفح العلوي فقط. الحد ضيق عن قصد: البحث في نصف الشاشة الأعلى
   * كان يلتقط نصوصًا من داخل الصفحة (روابط/عناوين)، فيبدو وكأن المستخدم انتقل
   * لموقع آخر فيُخفى الحجب خطأً.
   */
  private fun topBarTextOf(root: AccessibilityNodeInfo): String? {
    val queue = ArrayDeque<AccessibilityNodeInfo>()
    queue.add(root)
    val topLimit = (service.resources.displayMetrics.heightPixels * 0.15f).toInt()
    var visited = 0

    while (queue.isNotEmpty() && visited < MAX_NODES) {
      val node = queue.removeFirst()
      visited++
      topBarDomainOf(node, topLimit)?.let { return it }
      for (index in 0 until node.childCount) {
        node.getChild(index)?.let { queue.add(it) }
      }
    }
    return null
  }

  /** نطاق من نص عنصر بشرط إنه جوّه الشريط العلوي. */
  private fun topBarDomainOf(node: AccessibilityNodeInfo, topLimit: Int): String? {
    val text = node.text?.toString()
    if (text.isNullOrBlank()) return null
    val bounds = Rect()
    node.getBoundsInScreen(bounds)
    if (bounds.top >= topLimit) return null
    return domainOf(text)
  }

  private fun domainOf(text: String): String? = SiteUrls.domainOf(text)

  private fun domainInText(text: String): String? = SiteUrls.domainInText(text)

  private companion object {
    const val MAX_NODES = 60
    const val EXTRACT_INTERVAL_MILLIS = 700L

    /** أجزاء من اسم كلاس تدل على صفحة ويب جوه تطبيق عادي. */
    val IN_APP_BROWSER_HINTS =
      setOf(
        "webview",
        "customtab",
        "chromium",
        "inappbrowser",
        "geckoview",
        // متصفح فيسبوك/إنستجرام الداخلي: com.facebook.browser.litev2...BrowserLiteDIActivity
        "browserlite",
        "browser.lite",
      )
  }
}
