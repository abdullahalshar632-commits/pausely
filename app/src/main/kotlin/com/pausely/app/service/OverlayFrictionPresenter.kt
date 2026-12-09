package com.pausely.app.service

import com.pausely.app.data.AppLocale
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import android.widget.Toast

/**
 * العرض الأساسي (FR-07): نافذة `TYPE_APPLICATION_OVERLAY` تُضاف من الخدمة.
 *
 * هذا ليس Activity عن قصد: أندرويد 10+ يمنع بدء Activity من الخلفية،
 * بينما إضافة نافذة Overlay من Foreground Service مسموحة.
 *
 * كل عمليات `WindowManager` تُنفَّذ على الخيط الرئيسي عبر Handler، لأن حلقة
 * المراقبة تعمل على خيط خلفي و`addView` من خيط بلا Looper يرمي استثناءً.
 */
class OverlayFrictionPresenter(
  private val context: Context,
  /** القفل: اسم التطبيق + سبب الرغبة إن اتحدد (بيتسجل للإحصاء). */
  private val onLock: (String, String?) -> Unit,
  /** التمديد بعد القرار الواعي: اسم التطبيق + سبب الرغبة إن اتحدد. */
  private val onContinue: (String, String?) -> Unit,
  private val onAlternative: (String) -> Unit,
) : FrictionPresenter {

  private val windowManager =
    context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
  private val mainHandler = Handler(Looper.getMainLooper())

  private var view: FrictionOverlayView? = null
  private var packageName: String? = null
  private var addPending = false

  /**
   * رقم لكل إضافة. `hide()` بيزوّد الرقم، فأي إضافة لسه في الطابور بتلغي نفسها
   * بدل ما تضيف نافذة ملهاش مرجع (كانت تفضل على الشاشة للأبد).
   */
  private var addToken = 0

  override val isShowing: Boolean
    get() = addPending || view != null

  override fun show(request: FrictionRequest) {
    if (isShowing) return // نافذة واحدة فقط في أي لحظة
    addPending = true
    val token = ++addToken
    mainHandler.post {
      if (token != addToken) return@post
      try {
        val overlayView =
          FrictionOverlayView(
            context = AppLocale.localized(context),
            request = request,
            onLock = { reason -> deliverLock(reason) },
            onContinue = { reason -> deliverContinue(reason) },
            onAlternative = { name -> deliverAlternative(name) },
          )
        packageName = request.packageName
        view = overlayView
        windowManager.addView(overlayView, layoutParams())
        overlayView.startCountdown()
      } catch (error: Exception) {
        view = null
        packageName = null
        Log.e(TAG, "تعذّر إضافة نافذة الاحتكاك", error)
        Toast.makeText(context, "تعذّر عرض شاشة الاحتكاك", Toast.LENGTH_SHORT).show()
      } finally {
        addPending = false
      }
    }
  }

  override fun hide() {
    addToken++
    addPending = false
    packageName = null
    val current = view ?: return
    view = null
    packageName = null
    current.stopCountdown()
    runCatching { windowManager.removeView(current) }
      .onFailure { Log.e(TAG, "تعذّر إزالة نافذة الاحتكاك", it) }
  }

  private fun deliverLock(reason: String?) {
    val name = packageName ?: return
    hide()
    onLock(name, reason)
  }

  private fun deliverContinue(reason: String?) {
    val name = packageName ?: return
    hide()
    onContinue(name, reason)
  }

  /** اختيار بديل مفيد: نقفل النافذة ونسجّل الاختيار (مالوش علاقة بالباكدج). */
  private fun deliverAlternative(activity: String) {
    hide()
    onAlternative(activity)
  }

  private fun layoutParams(): WindowManager.LayoutParams =
    WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
          @Suppress("DEPRECATION")
          WindowManager.LayoutParams.TYPE_PHONE
        },
        // لا FLAG_NOT_TOUCHABLE: النافذة تلتقط كل اللمس حتى يقرر المستخدم.
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      )

  private companion object {
    const val TAG = "ScrollFriction"
  }
}
