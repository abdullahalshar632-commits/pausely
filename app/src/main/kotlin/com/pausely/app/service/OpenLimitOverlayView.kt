package com.pausely.app.service

import android.content.Context
import android.os.CountDownTimer
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.pausely.app.R

/**
 * شاشة انتظار ما بعد الحد اليومي: تغطي التطبيق، تعرض كم فتحة استُهلكت،
 * وتعدّ تنازليًا قبل ما تسمح بالدخول. مبنيّة بـ Views لأن النافذة تُضاف من خدمة
 * بلا Activity (نفس سبب شاشة الاحتكاك والديتوكس).
 */
internal class OpenLimitOverlayView(
  context: Context,
  appLabel: String,
  private val waitSeconds: Int,
  usedCount: Int,
  limit: Int,
  private val onAllowed: () -> Unit,
  onGoHome: () -> Unit,
) : LinearLayout(context) {

  private val countdownText: TextView
  private var timer: CountDownTimer? = null

  init {
    orientation = VERTICAL
    layoutDirection = LAYOUT_DIRECTION_RTL
    val p = OverlayStyle.palette(context)
    background = OverlayBed(context, p)
    val pad = OverlayStyle.dp(context, 24f)
    setPadding(pad, pad, pad, pad)

    addView(OverlayStyle.brandRow(context, p), fullWidth())
    addView(android.view.View(context), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

    addView(
      OverlayStyle.type(context, context.getString(R.string.open_limit_overlay_title), 24f, p.text)
        .apply { setPadding(0, OverlayStyle.dp(context, 26f), 0, 0) },
      fullWidth(),
    )
    addView(
      OverlayStyle.label(
          context,
          context.getString(R.string.open_limit_overlay_body, appLabel),
          15f,
          p.muted,
        )
        .apply { setPadding(0, OverlayStyle.dp(context, 8f), 0, 0) },
      fullWidth(),
    )
    addView(
      OverlayStyle.label(
          context,
          context.getString(R.string.open_limit_overlay_count, usedCount, limit),
          13f,
          p.amber,
        )
        .apply { setPadding(0, OverlayStyle.dp(context, 6f), 0, 0) },
      fullWidth(),
    )

    countdownText =
      OverlayStyle.type(
        context,
        context.getString(R.string.open_limit_overlay_wait, waitLabel(waitSeconds)),
        34f,
        p.signal,
      ).apply { setPadding(0, OverlayStyle.dp(context, 22f), 0, 0) }
    addView(countdownText, fullWidth())

    addView(
      OverlayStyle.rule(context, p),
      OverlayStyle.ruleParams(context).apply { topMargin = OverlayStyle.dp(context, 22f) },
    )
    addView(
      OverlayStyle.label(context, context.getString(R.string.open_limit_overlay_note), 13f, p.muted)
        .apply { setPadding(0, OverlayStyle.dp(context, 16f), 0, 0) },
      fullWidth(),
    )

    addView(android.view.View(context), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    addView(
      OverlayStyle.secondaryButton(
        context,
        p,
        context.getString(R.string.open_limit_overlay_home),
        onGoHome,
      ),
      LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, OverlayStyle.dp(context, 52f)).apply {
        topMargin = OverlayStyle.dp(context, 24f)
      },
    )

    OverlayStyle.enter(this)
  }

  fun startTicker() {
    timer?.cancel()
    timer =
      object : CountDownTimer(waitSeconds * 1000L, 1000L) {
          override fun onTick(millisUntilFinished: Long) {
            val seconds = ((millisUntilFinished + 999) / 1000L).toInt().coerceAtLeast(1)
            countdownText.text =
              context.getString(R.string.open_limit_overlay_wait, waitLabel(seconds))
          }

          override fun onFinish() {
            // خلص الانتظار: النافذة تتقفل والتطبيق بيظهر تحتها زي ما كان.
            onAllowed()
          }
        }
        .start()
  }

  fun stopTicker() {
    timer?.cancel()
    timer = null
  }

  private fun waitLabel(seconds: Int): String =
    if (seconds < 60) context.getString(R.string.open_limit_seconds, seconds)
    else context.getString(R.string.open_limit_minutes, (seconds + 59) / 60)

  private fun fullWidth(): LayoutParams =
    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
      topMargin = OverlayStyle.dp(context, 0f)
      gravity = Gravity.START
    }
}
