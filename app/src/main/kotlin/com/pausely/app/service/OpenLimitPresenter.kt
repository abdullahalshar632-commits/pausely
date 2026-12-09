package com.pausely.app.service

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import com.pausely.app.data.AppLocale

/**
 * نافذة الانتظار التدريجي فوق التطبيق بعد استهلاك الحد اليومي.
 * منفصلة عن مقدّم شاشة الاحتكاك حتى لا تتداخلا: لكل واحدة نافذتها وحالتها.
 */
internal class OpenLimitPresenter(
  private val context: Context,
  private val onGoHome: () -> Unit,
  /** خلص الانتظار: الخدمة تحتسب الفتحة الجديدة وتقفل النافذة. */
  private val onAllowed: (String) -> Unit,
) {

  private val windowManager =
    context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
  private val mainHandler = Handler(Looper.getMainLooper())

  private var view: OpenLimitOverlayView? = null
  private var packageName: String? = null
  private var addPending = false

  /** نفس حماية شاشة الاحتكاك: إضافة في الطابور بتتلغى لو حصل `hide()` قبلها. */
  private var addToken = 0

  val isShowing: Boolean
    get() = addPending || view != null

  fun show(
    packageName: String,
    appLabel: String,
    waitSeconds: Int,
    usedCount: Int,
    limit: Int,
  ) {
    if (isShowing) return
    addPending = true
    val token = ++addToken
    this.packageName = packageName
    mainHandler.post {
      if (token != addToken) return@post
      try {
        val overlay =
          OpenLimitOverlayView(
            context = AppLocale.localized(context),
            appLabel = appLabel,
            waitSeconds = waitSeconds,
            usedCount = usedCount,
            limit = limit,
            onAllowed = { deliverAllowed() },
            onGoHome = {
              hide()
              onGoHome()
            },
          )
        view = overlay
        windowManager.addView(overlay, layoutParams())
        overlay.startTicker()
      } catch (error: Exception) {
        view = null
        this.packageName = null
        Log.e(TAG, "تعذّر إضافة نافذة حد الفتح", error)
        Toast.makeText(context, "تعذّر عرض شاشة الانتظار", Toast.LENGTH_SHORT).show()
      } finally {
        addPending = false
      }
    }
  }

  fun hide() {
    addToken++
    addPending = false
    packageName = null
    val current = view ?: return
    view = null
    packageName = null
    current.stopTicker()
    runCatching { windowManager.removeView(current) }
      .onFailure { Log.e(TAG, "تعذّر إزالة نافذة حد الفتح", it) }
  }

  private fun deliverAllowed() {
    val name = packageName ?: return
    hide()
    onAllowed(name)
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
