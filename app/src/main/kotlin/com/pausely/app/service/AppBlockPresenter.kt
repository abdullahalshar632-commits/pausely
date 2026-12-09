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
import com.pausely.app.R

/** يعرض شاشة قفل التطبيق المحظور ويحتفظ بها فوق التطبيق. */
internal class AppBlockPresenter(
  private val context: Context,
  private val onUnlock: (String) -> Unit,
  private val onGoHome: () -> Unit,
) {

  private val windowManager =
    context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
  private val mainHandler = Handler(Looper.getMainLooper())

  private var view: AppBlockOverlayView? = null
  private var addPending = false
  private var packageName: String? = null

  val isShowing: Boolean
    get() = addPending || view != null

  fun isShowingFor(packageName: String): Boolean =
    this.packageName == packageName && isShowing

  fun show(appLabel: String, packageName: String) {
    if (isShowingFor(packageName)) return
    hide()
    this.packageName = packageName
    addPending = true
    mainHandler.post {
      try {
        val overlay =
          AppBlockOverlayView(
            context = AppLocale.localized(context),
            appLabel = appLabel,
            onUnlock = { onUnlock(packageName) },
            onGoHome = { onGoHome() },
          )
        view = overlay
        windowManager.addView(overlay, layoutParams())
      } catch (error: Exception) {
        view = null
        this.packageName = null
        Log.e(TAG, "تعذّر إضافة نافذة حظر التطبيق", error)
        Toast.makeText(
            context,
            context.getString(R.string.blocked_app_overlay_error),
            Toast.LENGTH_SHORT,
          )
          .show()
      } finally {
        addPending = false
      }
    }
  }

  fun hide() {
    addPending = false
    packageName = null
    val current = view ?: return
    view = null
    runCatching { windowManager.removeView(current) }
      .onFailure { Log.e(TAG, "تعذّر إزالة نافذة حظر التطبيق", it) }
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
