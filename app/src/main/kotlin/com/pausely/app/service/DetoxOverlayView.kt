package com.pausely.app.service

import androidx.annotation.StringRes
import android.content.Context
import android.os.CountDownTimer
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.pausely.app.R

/**
 * الشاشة التحفيزية لوضع الديتوكس ووقفة التمرير اللانهائي: تحل مكان التطبيق
 * المشتت بالكامل، وتعرض الوقت المتبقي وسبب الاستمرار بدل ما تسيب المستخدم يدخل.
 *
 * مبنيّة بـ Views لا Compose لنفس سبب شاشة الاحتكاك: نافذة من خدمة بلا Activity.
 */
internal class DetoxOverlayView(
  context: Context,
  appLabel: String,
  private val endsAt: Long,
  onGoHome: () -> Unit,
  /** نفس الشاشة تستخدم لقفل النوم والقفل الذكي ووقفة التمرير بنصوص مختلفة. */
  @StringRes titleRes: Int = R.string.detox_overlay_title,
  @StringRes bodyRes: Int = R.string.detox_overlay_body,
  private val lines: IntArray = DEFAULT_LINES,
) : LinearLayout(context) {

  private val remainingText: TextView
  private val lineText: TextView
  private var timer: CountDownTimer? = null
  private val startedAt = System.currentTimeMillis()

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
      OverlayStyle.type(context, context.getString(titleRes), 24f, p.text)
        .apply { setPadding(0, OverlayStyle.dp(context, 26f), 0, 0) },
      fullWidth(),
    )

    addView(
      OverlayStyle.label(context, context.getString(bodyRes, appLabel), 15f, p.muted)
        .apply { setPadding(0, OverlayStyle.dp(context, 8f), 0, 0) },
      fullWidth(),
    )

    remainingText =
      OverlayStyle.type(
        context,
        context.getString(R.string.detox_overlay_remaining, formatRemaining(endsAt)),
        34f,
        // الرقم الكبير في التطبيق بلون الإشارة — النافذة بنفس اللغة.
        p.signal,
      ).apply { setPadding(0, OverlayStyle.dp(context, 22f), 0, 0) }
    addView(remainingText, fullWidth())

    addView(
      OverlayStyle.rule(context, p),
      OverlayStyle.ruleParams(context).apply { topMargin = OverlayStyle.dp(context, 22f) },
    )

    lineText =
      OverlayStyle.label(context, context.getString(lines.first()), 14f, p.muted)
        .apply { setPadding(0, OverlayStyle.dp(context, 18f), 0, 0) }
    addView(lineText, fullWidth())

    addView(
      android.view.View(context),
      LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f),
    )

    addView(
      OverlayStyle.primaryButton(context, p, context.getString(R.string.detox_overlay_home), onGoHome),
      LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, OverlayStyle.dp(context, 52f)).apply {
        topMargin = OverlayStyle.dp(context, 24f)
      },
    )

    OverlayStyle.enter(this)
  }

  fun startTicker() {
    timer?.cancel()
    timer =
      object : CountDownTimer((endsAt - System.currentTimeMillis()).coerceAtLeast(0L), 1000L) {
          override fun onTick(millisUntilFinished: Long) {
            remainingText.text =
              context.getString(
                R.string.detox_overlay_remaining,
                formatRemaining(System.currentTimeMillis() + millisUntilFinished),
              )
            // جملة تحفيزية جديدة كل دقيقة — مش نفس الكلام طول الوقت.
            val minutes = ((System.currentTimeMillis() - startedAt) / 60_000L).toInt()
            lineText.text = context.getString(lines[minutes % lines.size])
          }

          override fun onFinish() {
            remainingText.text = context.getString(R.string.friction_ready)
          }
        }
        .start()
  }

  fun stopTicker() {
    timer?.cancel()
    timer = null
  }

  private fun formatRemaining(end: Long): String {
    val millis = (end - System.currentTimeMillis()).coerceAtLeast(0L)
    // الوقفات القصيرة بالثواني: «فاضل ٠ دقيقة» كانت تبان كأن العدّاد بايظ.
    if (millis < 2 * 60_000L) {
      return context.getString(R.string.friction_seconds_left, ((millis + 999) / 1000).toInt())
    }
    val minutes = (millis / 60_000L).toInt()
    return if (minutes >= 60) context.getString(R.string.duration_hours_minutes, minutes / 60, minutes % 60)
    else context.getString(R.string.duration_minutes, minutes)
  }

  private fun fullWidth(): LayoutParams =
    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
      topMargin = OverlayStyle.dp(context, 0f)
    }

  private companion object {
    val DEFAULT_LINES =
      intArrayOf(
        R.string.detox_line_1,
        R.string.detox_line_2,
        R.string.detox_line_3,
        R.string.detox_line_4,
      )
  }
}
