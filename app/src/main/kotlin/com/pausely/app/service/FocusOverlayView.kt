package com.pausely.app.service

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.pausely.app.R

/**
 * نافذة «إنت في جلسة تركيز»: تظهر فوق التطبيق المشتت أثناء الجلسة.
 *
 * Views لا Compose لأن النافذة تُضاف من خدمة بلا `ViewTreeLifecycleOwner`
 * (نفس سبب شاشة الاحتكاك).
 */
internal class FocusOverlayView(
  context: Context,
  appLabel: String,
  goal: String,
  onReturn: () -> Unit,
) : LinearLayout(context) {

  private val remainingText: TextView

  init {
    orientation = VERTICAL
    layoutDirection = LAYOUT_DIRECTION_RTL
    val p = OverlayStyle.palette(context)
    background = OverlayBed(context, p)
    val pad = OverlayStyle.dp(context, 24f)
    setPadding(pad, pad, pad, pad)

    addView(OverlayStyle.brandRow(context, p), fullWidth())

    // المحتوى بيتوسّط بصريًا بين العلامة والزر — الشاشة الفاضية كانت بتبان مقطوعة.
    addView(android.view.View(context), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

    addView(
      OverlayStyle.type(context, context.getString(R.string.focus_overlay_title), 24f, p.text)
        .apply { setPadding(0, OverlayStyle.dp(context, 26f), 0, 0) },
      fullWidth(),
    )

    addView(
      OverlayStyle.label(context, context.getString(R.string.focus_overlay_body, appLabel), 15f, p.muted)
        .apply { setPadding(0, OverlayStyle.dp(context, 8f), 0, 0) },
      fullWidth(),
    )

    if (goal.isNotBlank()) {
      addView(
        OverlayStyle.label(context, context.getString(R.string.focus_overlay_goal, goal), 14f, p.text)
          .apply {
            gravity = Gravity.CENTER
            background = OverlayStyle.rounded(context, p.surface, stroke = p.hairline)
            setPadding(
              OverlayStyle.dp(context, 16f),
              OverlayStyle.dp(context, 14f),
              OverlayStyle.dp(context, 16f),
              OverlayStyle.dp(context, 14f),
            )
          },
        fullWidth().apply { topMargin = OverlayStyle.dp(context, 20f) },
      )
    }

    addView(
      OverlayStyle.rule(context, p),
      OverlayStyle.ruleParams(context).apply { topMargin = OverlayStyle.dp(context, 22f) },
    )

    remainingText =
      OverlayStyle.type(
        context,
        context.getString(R.string.focus_overlay_remaining, 0),
        28f,
        p.signal,
      ).apply { setPadding(0, OverlayStyle.dp(context, 18f), 0, 0) }
    addView(remainingText, fullWidth())

    addView(android.view.View(context), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

    addView(
      OverlayStyle.primaryButton(context, p, context.getString(R.string.focus_overlay_back), onReturn),
      LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, OverlayStyle.dp(context, 52f)).apply {
        topMargin = OverlayStyle.dp(context, 24f)
      },
    )

    OverlayStyle.enter(this)
  }

  fun setRemainingMinutes(minutes: Int) {
    remainingText.text = context.getString(R.string.focus_overlay_remaining, minutes)
  }

  private fun fullWidth(): LayoutParams =
    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
      topMargin = OverlayStyle.dp(context, 0f)
    }
}
