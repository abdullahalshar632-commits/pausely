package com.pausely.app.service

import com.pausely.app.data.AppLocale
import androidx.annotation.StringRes
import android.content.Context
import com.pausely.app.R
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import android.widget.Toast

/** عقد وضع الديتوكس: نافذة فوق التطبيق أو إشعار، حسب طريقة التدخل المختارة. */
internal interface DetoxUi {
  val isShowing: Boolean

  fun show(appLabel: String, endsAt: Long)

  fun hide()
}

/**
 * نافذة وضع الديتوكس: تغطي التطبيق المشتت بالكامل لحد ما الوقت يخلص.
 * مستقلة عن مقدّم شاشة الاحتكاك حتى لا يتشاركا الحالة (نافذة واحدة لكل واحد).
 */
internal class DetoxPresenter(
  private val context: Context,
  private val onGoHome: () -> Unit,
) : DetoxUi {

  private val windowManager =
    context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
  private val mainHandler = Handler(Looper.getMainLooper())

  private var view: DetoxOverlayView? = null
  private var addPending = false

  override val isShowing: Boolean
    get() = addPending || view != null

  override fun show(appLabel: String, endsAt: Long) = show(appLabel, endsAt, R.string.detox_overlay_title)

  /** نفس الشاشة بنص مختلف: حماية النوم والقفل الذكي. */
  fun show(appLabel: String, endsAt: Long, @StringRes titleRes: Int) {
    if (isShowing) return
    addPending = true
    mainHandler.post {
      try {
        val overlay =
          DetoxOverlayView(
            context = AppLocale.localized(context),
            appLabel = appLabel,
            endsAt = endsAt,
            onGoHome = { onGoHome() },
            titleRes = titleRes,
            bodyRes =
              when (titleRes) {
                R.string.detox_overlay_title -> R.string.detox_overlay_body
                R.string.sleep_overlay_title -> R.string.sleep_overlay_body
                R.string.adaptive_overlay_title -> R.string.adaptive_overlay_body
                R.string.context_overlay_title -> R.string.context_overlay_body
                R.string.short_form_overlay_title -> R.string.short_form_overlay_body
                R.string.scroll_pause_overlay_title -> R.string.scroll_pause_overlay_body
                else -> R.string.smart_overlay_body
              },
          )
        view = overlay
        windowManager.addView(overlay, layoutParams())
        overlay.startTicker()
      } catch (error: Exception) {
        view = null
        Log.e(TAG, "تعذّر إضافة نافذة الديتوكس", error)
        Toast.makeText(context, "تعذّر عرض شاشة الديتوكس", Toast.LENGTH_SHORT).show()
      } finally {
        addPending = false
      }
    }
  }

  override fun hide() {
    addPending = false
    val current = view ?: return
    view = null
    current.stopTicker()
    runCatching { windowManager.removeView(current) }
      .onFailure { Log.e(TAG, "تعذّر إزالة نافذة الديتوكس", it) }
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
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      )

  private companion object {
    const val TAG = "ScrollFriction"
  }
}
