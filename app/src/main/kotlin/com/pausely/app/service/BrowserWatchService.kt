package com.pausely.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import com.pausely.app.data.AppLocale
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.pausely.app.R
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.AdvancedProtectionRules
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.SiteUsageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * خدمة الوصول: تقرأ عنوان الصفحة من شريط عنوان المتصفح.
 *
 * لماذا خدمة وصول؟ لأن أندرويد لا يعطي أي تطبيق سجل تصفّح ولا URL —
 * `UsageStatsManager` يعرف الحزمة فقط. قراءة نص شريط العنوان هي الطريقة المدعومة
 * الوحيدة لمعرفة الموقع، وثمنها إذن حساس يمنحه المستخدم بنفسه.
 *
 * الحجب هنا **على مستوى العرض**: نغطي الصفحة ونرجع المستخدم للخلف.
 * الحجب على مستوى الشبكة يحتاج VPN أو DNS عائلي، وهو خارج نطاق هذا الإصدار.
 *
 * التفاصيل في وحدات مستقلة: القراءة في [PageReader]، منع الفيديو القصير في
 * [ShortFormShield]، ونافذة الحجب في [BlockOverlay] — والخدمة هنا تنسّق بس.
 */
class BrowserWatchService : AccessibilityService() {

  /** سياق بلغة الواجهة الحالية — الخدمة بتفضل شغالة بعد تغيير اللغة. */
  private val ui: Context get() = AppLocale.localized(this)
  /** الإشعارات والنوافذ العائمة بتتكتب بلغة التطبيق المختارة، مش بلغة الجهاز. */
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.localized(newBase))
  }


  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mainHandler = Handler(Looper.getMainLooper())

  private var repository: SiteUsageRepository? = null
  private val settings by lazy { SettingsRepository(this) }
  private val pending = HashMap<String, Long>()
  private var currentDomain: String? = null
  private var currentBrowserPackage: String? = null
  private var lastTick = 0L

  /** مفتاح «حجب المواقع المخلة» من الإعدادات (إيقافه يحتاج رقمًا سريًا في الواجهة). */
  @Volatile private var blockingEnabled = true

  /** وضع الديتوكس يفرض حجب المواقع المخلة حتى لو المفتاح متوقف. */
  @Volatile private var detoxActive = false

  /** مواقع اختارها المستخدم بنفسه من قسم المواقع. */
  @Volatile private var userBlocked: Set<String> = emptySet()

  /** فئات مواقع محجوبة (سوشيال/فيديو/أخبار/تسوق/ألعاب). */
  @Volatile private var blockedCategories: Set<String> = emptySet()

  /** تجاوز طارئ مؤقت: الحجب بيتوقف لحد ما الوقت يخلص. */
  @Volatile private var emergencyUntil: Long = 0L

  /** قراءة الشجرة (omnibox/عنوان نافذة/الشريط العلوي). */
  private val pageReader by lazy { PageReader(this) }

  /** «منع الشورتس والريلز»: كشف واجهة الفيديو القصير والرجوع منها. */
  private val shortForm by lazy { ShortFormShield(this, mainHandler, scope, settings) }

  /** شاشة الحجب نفسها؛ بتصفّر عدّاد الموقع أول ما تغطي الصفحة. */
  private val block by lazy {
    BlockOverlay(this, mainHandler, scope, settings) { currentDomain = null }
  }

  private var powerManager: PowerManager? = null

  /**
   * نبضة دورية: صفحة ساكنة لا تولّد أحداث وصول، فلو حسبنا الوقت على الأحداث فقط
   * يضيع معظم زمن القراءة. النبضة تضيف الوقت طالما المتصفح هو آخر تطبيق معروف.
   */
  private val ticker =
    object : Runnable {
      override fun run() {
        if (powerManager?.isInteractive != false) {
          val now = SystemClock.elapsedRealtime()
          accumulate(now)
          // فحص دوري: مشغّل الفيديو القصير ممكن يفضل ثابت وما يبعتش أحداث وصول،
          // فالاعتماد على الأحداث وحدها كان بيخلّي المنع "مش مظم" (يفوت شورتس).
          if (shortForm.enabled) shortForm.scanForeground(now)
        }
        mainHandler.postDelayed(this, TICK_INTERVAL_MILLIS)
      }
    }

  override fun onServiceConnected() {
    super.onServiceConnected()
    repository = SiteUsageRepository(this)
    powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
    lastTick = SystemClock.elapsedRealtime()
    mainHandler.postDelayed(ticker, TICK_INTERVAL_MILLIS)
    scope.launch {
      while (isActive) {
        delay(FLUSH_INTERVAL_MILLIS)
        flush()
      }
    }
    // نستمع للمفتاح بدل قراءته مرة واحدة، حتى يعمل تغييره فورًا بلا إعادة تشغيل الخدمة.
    scope.launch {
      SettingsRepository(applicationContext).blockSitesEnabled.collect { enabled ->
        blockingEnabled = enabled
        if (!enabled) block.hide("الحجب متوقف من الإعدادات")
      }
    }
    // مواقع المستخدم المضافة يدويًا: تُحدَّث فورًا وتُحجب زي القائمة الجاهزة.
    scope.launch {
      SettingsRepository(applicationContext).userBlockedSites.collect { sites ->
        userBlocked = sites
      }
    }
    scope.launch {
      SettingsRepository(applicationContext).blockedSiteCategories.collect { categories ->
        blockedCategories = categories
      }
    }
    scope.launch {
      SettingsRepository(applicationContext).detoxActive.collect { active ->
        detoxActive = active
        if (!active && !blockingEnabled) block.hide("انتهى الديتوكس والحجب متوقف")
      }
    }
    scope.launch {
      AdvancedProtectionRepository(applicationContext).emergencyUntil.collect { until ->
        emergencyUntil = until
        if (AdvancedProtectionRules.emergencyActive(until)) block.hide("تجاوز طارئ")
      }
    }
    scope.launch {
      SettingsRepository(applicationContext).shortFormShieldEnabled.collect { enabled ->
        shortForm.enabled = enabled
      }
    }
    Log.d(TAG, "خدمة مراقبة المتصفح جاهزة")
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    val current = event ?: return
    val packageName = current.packageName?.toString().orEmpty()
    val className = current.className?.toString().orEmpty()

    // التجاوز الطارئ بيوقف الحجب كله مؤقتًا بدون ما يوقف جمع الوقت.
    if (AdvancedProtectionRules.emergencyActive(emergencyUntil)) {
      block.hide("تجاوز طارئ")
      return
    }

    val now = SystemClock.elapsedRealtime()

    // منع الفيديو القصير: قبل أي منطق متصفح، لأن YouTube/Instagram/etc مش متصفحات.
    if (shouldBlockShortForm(current, packageName, now)) return

    // نوافذ التطبيق نفسه (شاشة الحجب): توقّف عدّاد الموقع — وإلا فضل المتصفح
    // "آخر تطبيق" والتايمر يزيد وقته وإحنا في تطبيق تاني.
    if (packageName == this.packageName) {
      closeSession(now)
      return
    }

    // متصفح مثبّت، أو متصفح داخلي جوه تطبيق (Chrome Custom Tabs / WebView):
    // الاتنين بيعرضوا شريط عنوان فوق الصفحة، فبنقرأ منه النطاق بنفس الطريقة.
    val isRealBrowser = packageName in BROWSER_PACKAGES
    val isInAppBrowser = !isRealBrowser && pageReader.isInAppBrowserWindow(className)

    if (!isRealBrowser && !isInAppBrowser) {
      leaveBrowserIfSwitched(now, current, packageName, className)
      return
    }

    val signals = trackPage(current, packageName, now, isRealBrowser)

    if (!blockingEnabled && !detoxActive) {
      if (block.domain != null) block.hide("الحجب متوقف")
      return
    }

    // القرار نفسه في `SiteGuard` — منطق نقي متستّر. هنا التنفيذ فقط (نافذة/رفع).
    applyGuardDecision(
      domain = signals.domain,
      pageTitle = signals.pageTitle,
      adultTitle = signals.adultTitle,
      adultPage = signals.adultPage,
    )
  }

  /**
   * منع الفيديو القصير: قبل أي منطق متصفح، لأن YouTube/Instagram/etc مش متصفحات.
   */
  private fun shouldBlockShortForm(
    event: AccessibilityEvent,
    packageName: String,
    now: Long,
  ): Boolean =
    shortForm.enabled &&
      packageName != this.packageName &&
      shortForm.maybeBlock(event, packageName, now)

  /** إشارات الصفحة اللي بنحتاجها عشان نقرر حجب أو مسح (الموقع + العناوين). */
  private class PageSignals(
    val domain: String?,
    val pageTitle: String?,
    val adultTitle: String?,
    val adultPage: String?,
  )

  /** تتبّع النطاق الحالي وقراءة عناوين الصفحة/النافذة للمتصفح. */
  private fun trackPage(
    event: AccessibilityEvent,
    packageName: String,
    now: Long,
    isRealBrowser: Boolean,
  ): PageSignals {
    // متصفح آخر: لا ننسب وقته للـ نطاق اللي كان في المتصفح السابق.
    if (packageName != currentBrowserPackage) {
      accumulate(now)
      currentBrowserPackage = packageName
      currentDomain = null
    }

    val domain =
      pageReader.resolveDomain(event, now, currentDomain, allowEventText = isRealBrowser)
    accumulate(now)
    if (domain != null && currentDomain != domain) {
      currentDomain = domain
      Log.d(TAG, "موقع: $domain")
    }

    // بعد اكتمال التحميل يعرض Chrome عنوان الصفحة بدل النطاق، فقد لا يبقى للعنوان
    // أثر — هنا نفحص عنوان النافذة نفسه، وإلا مرت المواقع المخلة من غير حجب.
    // فحص عنوان الصفحة مقصور على المتصفحات الحقيقية: جوه تطبيق فيه WebView
    // أول نص في الشجرة ممكن يكون بوست عادي، فنحجب التطبيق كله بالغلط.
    val adultTitle =
      if (isRealBrowser) pageReader.browserWindowTitles().firstOrNull { BlockList.isAdultText(it) } else null
    // Firefox لا يضع العنوان في عنوان النافذة (بيكتب "Firefox" فقط)، بل في نص
    // عنصر الـ WebView — وده عنوان الصفحة، فأي مواقع تخلة بتفضل ظاهرة هناك.
    val pageTitle = if (isRealBrowser) pageReader.pageTitleInTree() else null
    return PageSignals(
      domain = domain,
      pageTitle = pageTitle,
      adultTitle = adultTitle,
      adultPage = pageTitle?.takeIf { BlockList.isAdultText(it) },
    )
  }

  /**
   * خروج فعلي من المتصفح: لوحة المفاتيح ونظام الإشعارات يفتحان "نوافذ" فوق
   * المتصفح؛ لو اعتبرناهما خروجًا لاختفى الحجب لحظة كتابة العنوان.
   */
  private fun leaveBrowserIfSwitched(
    now: Long,
    event: AccessibilityEvent,
    packageName: String,
    className: String,
  ) {
    val isKeyboard = className.contains("SoftInputWindow", ignoreCase = true)
    val isSystemUi = packageName == "com.android.systemui"
    val isAppSwitch = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
    if (!isAppSwitch || isKeyboard || isSystemUi) return
    Log.d(TAG, "خروج من المتصفح: $packageName / $className")
    closeSession(now)
    block.hide("برنامج آخر: $packageName")
  }

  /** تنفيذ قرار `SiteGuard` (رفع شاشة حجب أو إزالتها). */
  private fun applyGuardDecision(
    domain: String?,
    pageTitle: String?,
    adultTitle: String?,
    adultPage: String?,
  ) {
    val decision =
      SiteGuard.decide(
        SiteGuard.Signals(
          domain = domain,
          pageTitle = pageTitle,
          adultTitle = adultTitle,
          adultPage = adultPage,
          blockedByUser = block.byUser,
          userSites = userBlocked,
          categories = blockedCategories,
          showingBlock = block.domain,
        )
      )
    when (decision) {
      is SiteGuard.Decision.Block ->
        block.show(
          decision.domain ?: ui.getString(R.string.block_unknown_site),
          byUser = decision.byUser,
        )
      SiteGuard.Decision.Clear -> {
        Log.d(TAG, "لا حجب: domain=$domain title=$pageTitle")
        block.hide("انتقال إلى ${domain ?: "صفحة آمنة"}")
      }
      SiteGuard.Decision.None -> Unit
    }
  }

  override fun onInterrupt() = Unit

  override fun onDestroy() {
    mainHandler.removeCallbacks(ticker)
    flush()
    block.hide("إغلاق الخدمة")
    shortForm.hideNotice()
    scope.cancel()
    super.onDestroy()
  }

  // ---- جمع الوقت ----

  private fun accumulate(now: Long) {
    val domain = currentDomain ?: return
    if (lastTick == 0L) {
      lastTick = now
      return
    }
    // الحساب (سقف الشاشة المطفية + عدم احتساب وقت شاشة الحجب) في SessionClock.
    val delta = SessionClock.delta(now, lastTick, domain, block.domain)
    lastTick = now
    if (delta > 0) {
      synchronized(pending) { pending[domain] = (pending[domain] ?: 0L) + delta }
    }
  }

  private fun closeSession(now: Long) {
    accumulate(now)
    currentDomain = null
  }

  private fun flush() {
    val repo = repository ?: return
    accumulate(SystemClock.elapsedRealtime())
    val snapshot = synchronized(pending) { HashMap(pending).also { pending.clear() } }
    if (snapshot.isEmpty()) return
    Log.d(TAG, "حفظ المواقع: $snapshot")
    scope.launch { runCatching { repo.add(snapshot) } }
  }

  companion object {
    private const val TAG = "ScrollFriction"
    private const val FLUSH_INTERVAL_MILLIS = 10_000L
    private const val TICK_INTERVAL_MILLIS = 2_000L

    /** حزمة المتصفحات المدعومة — تُستخدم كمان لتقدير نت المواقع. */
    val BROWSER_PACKAGES =
      setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.sec.android.app.sbrowser",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.brave.browser",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.duckduckgo.mobile.android",
        "com.UCMobile.intl",
        "com.yandex.browser",
        "com.vivaldi.browser",
      )

    /** قراءة النطاق من النص في `SiteUrls` — منطق نقي متستّر. */
    fun domainOf(text: String): String? = SiteUrls.domainOf(text)

    fun domainInText(text: String): String? = SiteUrls.domainInText(text)
  }
}
