package com.pausely.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.pausely.app.R
import com.pausely.app.data.AppLocale
import com.pausely.app.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * شاشة الحجب: نافذة `TYPE_ACCESSIBILITY_OVERLAY` معتمة تغطي الصفحة وزر رجوع.
 *
 * الحجب **على مستوى العرض** لأن أندرويد ما بيدي تطبيق عادي أي وصول للـURL.
 * النافذة مش `NOT_FOCUSABLE` بدون سبب: بدون `FLAG_NOT_FOCUSABLE` كانت تخطف
 * التركيز، فضغطة Enter (اللي المستخدم داسها عشان يفتح الموقع) بتنشّط زر «رجوع»
 * وتقفل الحجب في نفس اللحظة.
 */
internal class BlockOverlay(
  private val service: AccessibilityService,
  private val handler: Handler,
  private val scope: CoroutineScope,
  private val settings: SettingsRepository,
  /** المستخدم مش قاعد يقرأ حاجة دلوقتي، فالخدمة بتصفّر عدّاد الموقع. */
  private val onShown: () -> Unit,
) {

  /** النطاق المعروض حاليًا، أو null لو مفيش نافذة. */
  var domain: String? = null
    private set

  /**
   * الحجب المعروض جه من قائمة المستخدم لا من القائمة الجاهزة؟
   * الفرق مهم: عنوان صفحة بريء ("Facebook") مش دليل كافي إن الموقع مش محجوب.
   */
  var byUser: Boolean = false
    private set

  private var overlay: View? = null

  private val ui: Context get() = AppLocale.localized(service)

  private val windowManager: WindowManager?
    get() = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

  fun show(domain: String, byUser: Boolean = false) {
    if (overlay != null) {
      // نافذة ظاهرة بالفعل: لا نعيد بناءها مع كل حدث. نغيّر العنوان فقط لو
      // وصل نطاق حقيقي مختلف (نص عنوان الصفحة يبقى كما هو حتى يتغيّر الموقع).
      if (this.domain == domain || !domain.contains('.')) return
      hide("موقع محجوب آخر")
    }
    this.domain = domain
    this.byUser = byUser
    // القرار بيتقرأ من البارامتر زي الأصل، مش من الحقل اللي ممكن يتغيّر قبل التنفيذ.
    val recordAttempt = !byUser
    handler.post {
      if (overlay != null) return@post
      val manager = windowManager ?: return@post
      val view = buildView(domain)
      val params =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
              WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
          )
          .apply { gravity = Gravity.FILL }
      runCatching { manager.addView(view, params) }
        .onSuccess {
          overlay = view
          Log.d(TAG, "حجب: $domain")
          // محاولة فتح موقع مخل = خصم في تقييم اليوم (المواقع اللي حجبها المستخدم بنفسه لا تُحسب).
          if (recordAttempt) scope.launch { settings.recordBlockedAttempt() }
          onShown()
        }
        .onFailure { Log.e(TAG, "تعذّر عرض شاشة الحجب", it) }
    }
  }

  fun hide(reason: String = "") {
    if (domain == null && overlay == null) return
    Log.d(TAG, "إخفاء الحجب ($reason)")
    domain = null
    byUser = false
    handler.post {
      val view = overlay ?: return@post
      overlay = null
      windowManager?.let { manager -> runCatching { manager.removeView(view) } }
    }
  }

  private fun buildView(domain: String): View {
    val density = service.resources.displayMetrics.density
    fun dp(value: Int) = (value * density).toInt()

    val container =
      LinearLayout(service).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        layoutDirection = LinearLayout.LAYOUT_DIRECTION_RTL
        // معتم تمامًا: الغرض منع رؤية المحتوى لا تغبيشه.
        setBackgroundColor(Color.parseColor("#FF091114"))
        setPadding(dp(28), dp(28), dp(28), dp(28))
      }

    container.addView(
      TextView(service).apply {
        text = ui.getString(R.string.block_title)
        textSize = 24f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
      }
    )
    container.addView(
      TextView(service).apply {
        text =
          if (domain == ui.getString(R.string.block_unknown_site))
            ui.getString(R.string.block_body_unknown)
          else ui.getString(R.string.block_body, domain)
        textSize = 16f
        setTextColor(Color.parseColor("#BFC8CF"))
        gravity = Gravity.CENTER
        setPadding(0, dp(14), 0, dp(26))
      }
    )
    container.addView(
      Button(service).apply {
        text = ui.getString(R.string.block_back)
        // قابل للنقر باللمس فقط، لا للتركيز/مفاتيح الكيبورد.
        isFocusable = false
        isFocusableInTouchMode = false
        setOnClickListener {
          // نزيل نافذتنا أولًا ثم نرجع، وإلا رجع الحدث إلى نافذتنا نفسها.
          hide("زر الرجوع")
          handler.postDelayed(
            { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) },
            180,
          )
        }
      },
      LinearLayout.LayoutParams(dp(200), LinearLayout.LayoutParams.WRAP_CONTENT),
    )
    return container
  }

  private companion object {
    const val TAG = "ScrollFriction"
  }
}
