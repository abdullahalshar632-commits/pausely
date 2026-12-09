package com.pausely.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import com.pausely.app.R
import com.pausely.app.data.AppLocale
import com.pausely.app.data.DigitalEnvironmentRules
import com.pausely.app.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * «منع الشورتس والريلز»: كشف واجهة الفيديو القصير جوه التطبيقات المدعومة
 * والرجوع منها.
 *
 * الكشف بيعتمد على إشارات الشجرة (view-id + كلاس + وصف + نص الشريط العلوي) لأن
 * إنستجرام/فيسبوك مالهمش view-ids ثابتة. بيشتغل من حدث الوصول ومن نبضة دورية:
 * مشغّل الفيديو ممكن يفضل ثابت وما يبعتش أحداث، والاعتماد على الأحداث وحدها كان
 * بيخلّي المنع يفوت شورتس.
 */
internal class ShortFormShield(
  private val service: AccessibilityService,
  private val handler: Handler,
  private val scope: CoroutineScope,
  private val settings: SettingsRepository,
) {

  /** المفتاح من الإعدادات. إيقافه بيشيل التنبيه الظاهر فورًا. */
  var enabled: Boolean = false
    set(value) {
      field = value
      if (!value) hideNotice()
    }

  private var lastScan = 0L
  private var lastBlock = 0L
  private var notice: View? = null

  /**
   * بداية أطول فترة مشاهدة في تطبيق فيديو قصير من غير أي منع — أساس عدّاد
   * «مشاهد مش مكشوفة». لو الكشف شغّال صح الرقم ده يفضل ثابت.
   */
  private var seenSince = 0L

  private val ui: Context get() = AppLocale.localized(service)

  private val windowManager: WindowManager?
    get() = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

  /** يرجع true لو العناصر الظاهرة دي واجهة فيديو قصير (وهيتم الرجوع منها). */
  fun maybeBlock(event: AccessibilityEvent, packageName: String, now: Long): Boolean {
    if (!DigitalEnvironmentRules.isShortFormApp(packageName)) return false
    // فحص محدود المعدّل: الشاشات بتولّد محتوى متغيّر باستمرار.
    if (now - lastScan < SHORT_FORM_SCAN_INTERVAL_MILLIS) return false
    lastScan = now
    return blockIfShown(packageName, now, collectSignals(event.source))
  }

  /**
   * فحص دوري للنافذة النشطة — بيكمّل الأحداث لما التطبيق مايبعتش حاجة
   * (فيديو شغّال، شاشة ثابتة).
   */
  fun scanForeground(now: Long) {
    if (now - lastScan < SHORT_FORM_SCAN_INTERVAL_MILLIS) return
    val packageName = foregroundPackage() ?: return
    if (packageName == service.packageName) return
    if (!DigitalEnvironmentRules.isShortFormApp(packageName)) {
      // خرج من تطبيق الفيديو القصير: نبدأ العد من أول وجديد.
      seenSince = 0L
      return
    }
    lastScan = now
    // الشجرة بتتجمع مرة واحدة للفحص ولعدّاد الصحة: التمرير على ٩٠٠ عنصر مرتين
    // كل ٣٥٠ مللي كان شغل مكرر على خيط الواجهة.
    val signals = collectSignals(null)
    trackHealth(now, signals)
    blockIfShown(packageName, now, signals)
  }

  /**
   * عدّاد صحة الكشف: مشاهدة متراكمة من غير منع معناها إن التطبيق غيّر واجهته
   * والكشف بقى فايت. إحنا مش بنقدر نصلّح أسماء عناصر تطبيق من هنا، بس نقدر
   * نسجّل إشارة بدري بدل ما المستخدم يكتشفها لوحده بعد أسابيع.
   */
  private fun trackHealth(now: Long, signals: List<String>) {
    if (seenSince == 0L) seenSince = now
    if (!DigitalEnvironmentRules.uncoveredWorthReporting(seenSince, now, lastBlock)) {
      return
    }
    seenSince = now
    Log.d(TAG, "مشاهدة فيديو قصير من غير منع — الكشف ممكن يكون فات. إشارات: ${signalsSummary(signals)}")
    scope.launch { runCatching { settings.recordShortFormUncovered() } }
  }

  /**
   * ملخص الإشارات اللي الكشف شافها فعلاً. السطر ده هو اللي بيحوّل «الكشف فات»
   * من تخمين لبيانات: من تليفون حقيقي نقرا الـview-ids الحقيقية اللي التطبيق
   * بيعرضها ونضيفها للعلامات، بدل ما نستنى المستخدم يلاحظ إن المنع مش شغال.
   */
  private fun signalsSummary(signals: List<String>): String {
    val ids = signals.filter { it.contains(":id/") }.distinct().take(12)
    val headers = signals.count { it.startsWith(DigitalEnvironmentRules.TOP_BAND_PREFIX) }
    return "ids=$ids عناوين_علوية=$headers"
  }

  /** الحزمة اللي على الشاشة دلوقتي من غير الاعتماد على أحداث وصول. */
  private fun foregroundPackage(): String? =
    runCatching {
        service.windows.orEmpty().firstOrNull { it.isActive }?.root?.packageName?.toString()
      }
      .getOrNull()
      ?: runCatching { service.rootInActiveWindow?.packageName?.toString() }.getOrNull()

  /**
   * بيقرر لو إشارات الشاشة دي واجهة فيديو قصير، ويارجّع المستخدم لو كانت كذلك.
   */
  private fun blockIfShown(packageName: String, now: Long, signals: List<String>): Boolean {
    if (!DigitalEnvironmentRules.looksLikeShortForm(packageName, signals)) return false

    // فيه تطبيقات بتعيد فتح الشورتس لوحدها؛ الرجوع المتكرر بسرعة بيعمل حلقة.
    if (now - lastBlock >= SHORT_FORM_COOLDOWN_MILLIS) {
      lastBlock = now
      seenSince = now
      scope.launch { runCatching { settings.recordShortFormBlock() } }
      Log.d(TAG, "منع فيديو قصير: $packageName")
      showNotice()
      // الرجوع بعد ما النافذة تظهر، عشان المستخدم يفهم إيه اللي حصل.
      handler.postDelayed({ service.performGlobalAction(GLOBAL_ACTION_BACK) }, 160)
    }
    return true
  }

  /**
   * بيجمع إشارات الشاشة (view-id + كلاس + وصف + نص الشريط العلوي) من كل النوافذ.
   * الشجرة ممكن تكون في نافذة غير النافذة النشطة (فيديو ملء الشاشة)، والحدث
   * نفسه بيبقى مصدرًا بديلًا لما النوافذ متبقاش مقروءة.
   */
  private fun collectSignals(source: AccessibilityNodeInfo?): List<String> {
    val signals = ArrayList<String>(128)
    activeRoots().forEach { root -> signals.addAll(viewIdsOf(root)) }
    if (signals.isEmpty()) source?.let { signals.addAll(viewIdsOf(it)) }
    return signals
  }

  private fun activeRoots(): List<AccessibilityNodeInfo> {
    val roots = mutableListOf<AccessibilityNodeInfo>()
    runCatching {
      service.windows?.forEach { window -> window.root?.let { roots.add(it) } }
    }
    runCatching { service.rootInActiveWindow?.let { roots.add(it) } }
    return roots
  }

  /**
   * إشارات واجهة الشاشة: view-id + اسم الكلاس + الوصف. يوتيوب تحديدًا بيستخدم
   * مكوّنات من غير view-id في كتير من الشاشات، فالاعتماد على الـid لوحده كان
   * بيرجع صفر إشارات.
   */
  private fun viewIdsOf(root: AccessibilityNodeInfo?): List<String> {
    val rootNode = root ?: return emptyList()
    val signals = ArrayList<String>(128)
    val queue = ArrayDeque<AccessibilityNodeInfo>()
    queue.add(rootNode)
    val bounds = Rect()
    // عنوان الشاشة ("Reels" / "Spotlight") بيلزم يكون فوق، عشان "Reels" في
    // شريط التنقل السفلي مايتحسبش. ده الدليل الأساسي في إنستجرام/فيسبوك لأن
    // أغلب شاشاتهم مالهاش view-ids.
    val topLimit =
      (service.resources.displayMetrics.heightPixels * TOP_BAND_HEIGHT_RATIO).toInt()
    var visited = 0
    while (queue.isNotEmpty() && visited < MAX_SHORT_FORM_NODES) {
      val node = queue.removeFirst()
      visited++
      signals.addAll(nodeSignals(node, bounds, topLimit))
      for (index in 0 until node.childCount) {
        runCatching { node.getChild(index) }.getOrNull()?.let { queue.add(it) }
      }
    }
    return signals
  }

  /**
   * إشارات عنصر واحد: الـview-id والكلاس والوصف، ومعاها إشارات "فوق" لو
   * العنصر في الشريط العلوي. العناصر المخفية مش بتشارك خالص — إنستجرام/فيسبوك
   * بيحتفظوا بشاشة الريلز مبنية (مخفية) ورا الفيد العادي.
   */
  private fun nodeSignals(
    node: AccessibilityNodeInfo,
    bounds: Rect,
    topLimit: Int,
  ): List<String> {
    val out = ArrayList<String>(5)
    if (!runCatching { node.isVisibleToUser }.getOrDefault(true)) return out
    runCatching { node.viewIdResourceName }
      .getOrNull()
      ?.takeIf { it.isNotBlank() }
      ?.let { out.add(it) }
    runCatching { node.className?.toString() }
      .getOrNull()
      ?.takeIf { it.isNotBlank() }
      ?.let { out.add(it) }
    val description =
      runCatching { node.contentDescription?.toString() }
        .getOrNull()
        ?.takeIf { it.isNotBlank() && it.length < 60 }
    description?.let { out.add(it) }
    val label =
      runCatching { node.text?.toString() }.getOrNull()?.takeIf { it.isNotBlank() && it.length < 40 }
    if (description == null && label == null) return out
    runCatching { node.getBoundsInScreen(bounds) }
    if (bounds.top >= topLimit) return out
    description?.let { out.add(DigitalEnvironmentRules.TOP_BAND_PREFIX + it) }
    label?.let { out.add(DigitalEnvironmentRules.TOP_BAND_PREFIX + it) }
    return out
  }

  /** كارت صغير بيوضّح إن الفيديو القصير اتمنع، بيختفي لوحده. */
  private fun showNotice() {
    handler.post {
      if (notice != null) return@post
      val manager = windowManager ?: return@post
      val density = service.resources.displayMetrics.density
      fun dp(value: Int) = (value * density).toInt()

      // التنبيه نافذة عائمة، فلازم يلبس نفس شكل التطبيق المختار (قالب/لون/
      // زوايا/خط) — الألوان الثابتة القديمة كانت بتفضل غامقة في أي وضع.
      val p = OverlayStyle.palette(service)
      val container =
        LinearLayout(service).apply {
          orientation = LinearLayout.VERTICAL
          gravity = Gravity.CENTER
          layoutDirection = LinearLayout.LAYOUT_DIRECTION_RTL
          setPadding(dp(22), dp(16), dp(22), dp(18))
          background = OverlayStyle.rounded(service, p.surfaceHigh, stroke = p.hairline)
        }

      container.addView(
        OverlayStyle.type(service, ui.getString(R.string.short_form_block_notice_title), 16f, p.text)
          .apply { gravity = Gravity.CENTER }
      )
      container.addView(
        OverlayStyle.label(service, ui.getString(R.string.short_form_block_notice_body), 13f, p.muted)
          .apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
          }
      )

      val params =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
              WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
          )
          .apply { gravity = Gravity.CENTER }

      runCatching { manager.addView(container, params) }
        .onSuccess {
          notice = container
          handler.postDelayed({ hideNotice() }, SHORT_FORM_NOTICE_MILLIS)
        }
        .onFailure { Log.e(TAG, "تعذّر عرض تنبيه الفيديو القصير", it) }
    }
  }

  fun hideNotice() {
    handler.post {
      val view = notice ?: return@post
      notice = null
      windowManager?.let { manager -> runCatching { manager.removeView(view) } }
    }
  }

  private companion object {
    const val TAG = "ScrollFriction"
    const val MAX_SHORT_FORM_NODES = 900

    /** أعلى نسبة من الشاشة بتتحسب "شريط عنوان". */
    const val TOP_BAND_HEIGHT_RATIO = 0.18f
    const val SHORT_FORM_SCAN_INTERVAL_MILLIS = 350L
    const val SHORT_FORM_COOLDOWN_MILLIS = 3_500L
    const val SHORT_FORM_NOTICE_MILLIS = 2_400L
  }
}
