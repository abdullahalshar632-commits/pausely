package com.pausely.app.service

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import com.pausely.app.R

/**
 * شاشة قفل التطبيقات المحظورة بالكامل.
 *
 * مبنية بـ Views لا Compose لأنها نافذة عائمة من خدمة بلا Activity.
 * لا يوجد عدّاد: القفل مستمر، والفتح يحتاج الرقم السري من شاشة Pausely.
 */
internal class AppBlockOverlayView(
  context: Context,
  appLabel: String,
  onUnlock: () -> Unit,
  onGoHome: () -> Unit,
) : LinearLayout(context) {

  init {
    orientation = VERTICAL
    gravity = Gravity.CENTER
    layoutDirection = LAYOUT_DIRECTION_RTL
    val p = OverlayStyle.palette(context)
    background = OverlayBed(context, p)
    val pad = OverlayStyle.dp(context, 28f)
    setPadding(pad, pad, pad, pad)

    addView(
      OverlayMarkView(context, p),
      LayoutParams(OverlayStyle.dp(context, 34f), OverlayStyle.dp(context, 34f)).apply {
        gravity = Gravity.CENTER_HORIZONTAL
      },
    )

    addView(
      OverlayStyle.type(context, context.getString(R.string.blocked_app_title), 24f, p.text)
        .apply { gravity = Gravity.CENTER },
      fullWidth(topDp = 20f),
    )

    addView(
      OverlayStyle.label(
        context,
        context.getString(R.string.blocked_app_body, appLabel),
        15f,
        p.muted,
      ).apply { gravity = Gravity.CENTER },
      fullWidth(topDp = 10f),
    )

    addView(
      OverlayStyle.rule(context, p),
      OverlayStyle.ruleParams(context).apply { topMargin = OverlayStyle.dp(context, 24f) },
    )

    addView(
      OverlayStyle.label(context, context.getString(R.string.blocked_app_note), 13f, p.amber)
        .apply { gravity = Gravity.CENTER },
      fullWidth(topDp = 18f),
    )

    addView(
      OverlayStyle.primaryButton(context, p, context.getString(R.string.blocked_app_unlock), onUnlock),
      LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, OverlayStyle.dp(context, 52f)).apply {
        topMargin = OverlayStyle.dp(context, 28f)
      },
    )

    addView(
      OverlayStyle.secondaryButton(context, p, context.getString(R.string.blocked_app_home), onGoHome),
      LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, OverlayStyle.dp(context, 52f)).apply {
        topMargin = OverlayStyle.dp(context, 10f)
      },
    )

    OverlayStyle.enter(this)
  }

  private fun fullWidth(topDp: Float = 0f): LayoutParams =
    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
      topMargin = OverlayStyle.dp(context, topDp)
    }
}
