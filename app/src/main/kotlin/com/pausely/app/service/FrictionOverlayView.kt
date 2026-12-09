package com.pausely.app.service

import android.animation.ValueAnimator
import android.view.animation.AccelerateDecelerateInterpolator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.CountDownTimer
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.pausely.app.R
import com.pausely.app.data.OverlayTheme
import com.pausely.app.data.UrgeReason
import com.pausely.app.util.arabicDigits
import kotlin.math.min

/**
 * واجهة شاشة الاحتكاك داخل النافذة العائمة.
 *
 * مبنية بـ Views تقليدية لا بـ Compose: النافذة تُضاف من خدمة بلا Activity ولا
 * `ViewTreeLifecycleOwner`، وCompose يحتاجهما.
 *
 * المسار (Urge Control): سؤال «متأكد؟» ← انتظار ١٥ ثانية ← تحديد سبب الرغبة ←
 * وبعدها بس يتفتح قرار «كمّل/قفل». الغرض تحويل الفتح من فعل تلقائي لقرار واعٍ،
 * ولذلك زرار «كمّل» لا يعمل قبل انتهاء العدّاد واختيار سبب.
 */
internal class FrictionOverlayView(
  context: Context,
  request: FrictionRequest,
  /** القفل مع سبب الرغبة لو المستخدم اختاره قبل القرار. */
  onLock: (String?) -> Unit,
  onContinue: (String?) -> Unit,
  onAlternative: (String) -> Unit,
) : FrameLayout(context) {

  // اللوحة بتتحدّد مرة واحدة عند بناء النافذة (فاتح/غامق حسب اختيار المستخدم).
  private val palette = OverlayStyle.palette(context)

  // الوقفة بتطول مع تكرار الزيارة، وبتقفل التمديد بعد حد معين (FrictionEscalation).
  private val visitIndex: Int = request.visitIndex
  private val totalSeconds: Int = FrictionEscalation.waitSeconds(visitIndex)
  private val countdownRing: CountdownRingView
  private val hintText: TextView
  private val continueButton: Button
  private var timer: CountDownTimer? = null
  private var countdownDone = false
  private var remainingSeconds = totalSeconds
  private var selectedReason: UrgeReason? = null
  private val reasonButtons = mutableListOf<TextView>()

  init {
    layoutDirection = LAYOUT_DIRECTION_RTL
    // سطح مش مسطّح تمامًا: شعرة أفتح في النص، والخلفية الأصلية عند الحواف.
    background =
      GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(palette.bg, palette.surface, palette.bg),
      )

    val content =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = LAYOUT_DIRECTION_RTL
        setPadding(dp(22), dp(18), dp(22), dp(14))
      }
    addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    // هالة إشارة واحدة أعلى الشاشة: بتنوّر الرأس بس، والباقي سطح هادي.
    addView(
      SignalWashView(context, palette),
      0,
      LayoutParams(LayoutParams.MATCH_PARENT, dp(380)),
    )

    // النافذة العائمة تغطي شريط الحالة؛ نزيل تداخله ونحترم شريط التنقّل السفلي.
    ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
      val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
      content.setPadding(dp(22), dp(18) + bars.top, dp(22), dp(14) + bars.bottom)
      insets
    }

    // ---- الهوية ----
    val brandRow =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutDirection = LAYOUT_DIRECTION_RTL
      }
    brandRow.addView(OverlayMarkView(context, palette), LayoutParams(dp(26), dp(26)))
    brandRow.addView(
      label(context.getString(R.string.landing_title), 13f, palette.signal).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        letterSpacing = 0f
      },
      LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
        marginStart = dp(8)
      },
    )
    brandRow.addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
    brandRow.addView(label(context.getString(R.string.friction_tagline), 11f, palette.muted))
    content.addView(brandRow, fullWidth())

    // ---- التطبيق والاستخدام ----
    val appRow =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutDirection = LAYOUT_DIRECTION_RTL
      }

    val iconHost =
      FrameLayout(context).apply {
        background = rounded(palette.surfaceHigh, 12, palette.hairline, 1f)
        clipToOutline = true
        // الأيقونة زينة: الشاشة بتقول اسم التطبيق بالنص، فقارئ الشاشة ما يقفش عليها.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
      }
    val appIcon = runCatching { context.packageManager.getApplicationIcon(request.packageName) }.getOrNull()
    if (appIcon != null) {
      iconHost.addView(
        ImageView(context).apply {
          setImageDrawable(appIcon)
          scaleType = ImageView.ScaleType.FIT_CENTER
          setPadding(dp(6), dp(6), dp(6), dp(6))
        },
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
      )
    } else {
      iconHost.addView(
        label(request.appLabel.take(1), 18f, palette.signal).apply {
          gravity = Gravity.CENTER
          typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        },
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
      )
    }
    appRow.addView(iconHost, LinearLayout.LayoutParams(dp(50), dp(50)))

    val titles =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = LAYOUT_DIRECTION_RTL
      }
    titles.addView(
      label(context.getString(R.string.friction_title, request.appLabel), 18f, palette.text).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
      },
    )
    titles.addView(
      label(
        context.getString(R.string.friction_body, request.usedMinutes, request.limitMinutes),
        13f,
        palette.muted,
      ).apply { setPadding(0, dp(3), 0, 0) },
    )
    appRow.addView(
      titles,
      LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) },
    )
    content.addView(
      appRow,
      fullWidth().apply { topMargin = dp(18) },
    )

    content.addView(
      label(context.getString(R.string.friction_question), 15f, palette.text).apply {
        gravity = Gravity.CENTER
        setPadding(0, dp(12), 0, 0)
      },
      fullWidth(),
    )

    // الشاشة نفسها ما تتكررش حرفيًا: من تاني مرة بتقول «دي المرة رقم كام النهارده».
    // ومع التصعيد السطر ده بيحتوي العدد أصلًا، فمش بنكرره.
    if (visitIndex > 1 && !FrictionEscalation.isEscalated(visitIndex)) {
      content.addView(
        label(
            context.getString(R.string.friction_visit_count, visitIndex).arabicDigits(),
            12f,
            palette.muted,
          )
          .apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
          },
        fullWidth(),
      )
    }

    // الوقفة الطويلة ما تبقاش مفاجأة: الشاشة بتقول ليه بقيت أطول.
    if (FrictionEscalation.isEscalated(visitIndex)) {
      content.addView(
        label(
            context.getString(
                R.string.friction_escalated_note,
                visitIndex,
                totalSeconds,
              )
              .arabicDigits(),
            11.5f,
            palette.muted,
          )
          .apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, 0)
          },
        fullWidth(),
      )
    }

    request.goalLine?.let { line ->
      content.addView(
        label(line, 13f, palette.text).apply {
          gravity = Gravity.CENTER
          background = rounded(palette.signalAlpha(26), 12, palette.hairline, 1f)
          setPadding(dp(12), dp(9), dp(12), dp(9))
        },
        fullWidth().apply { topMargin = dp(10) },
      )
    }

    // ---- الانتظار ----
    countdownRing = CountdownRingView(context, palette).apply {
      // قبل ما العدّاد يبدأ، بيعرض المدة الكلية بدل رقم ثابت ١٥.
      setSeconds(totalSeconds, totalSeconds)
    }
    content.addView(
      countdownRing,
      LinearLayout.LayoutParams(dp(124), dp(124)).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        topMargin = dp(16)
      },
    )

    hintText =
      label("", 12f, palette.muted).apply {
        gravity = Gravity.CENTER
        setPadding(0, dp(2), 0, 0)
      }
    // السطر بيتغير كل ثانية (شهيق/احبس/زفير)، فلازم قارئ الشاشة يعلنه بدل ما يسيبه.
    ViewCompat.setAccessibilityLiveRegion(hintText, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE)
    content.addView(hintText, fullWidth())

    // ---- سبب الرغبة ----
    content.addView(
      label(context.getString(R.string.urge_reason_title), 14f, palette.text).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(0, dp(12), 0, 0)
      },
      fullWidth(),
    )

    // كل اختيار بيحمل معرّف السبب، وفي نفس الوقت بيتعرض بلغة الواجهة الحالية.
    val reasons =
      listOf(
        UrgeReason.Boredom to R.string.urge_reason_bored,
        UrgeReason.Habit to R.string.urge_reason_habit,
        UrgeReason.Escape to R.string.urge_reason_escape,
        UrgeReason.Other to R.string.urge_reason_other,
      )

    reasons.chunked(2).forEach { rowReasons ->
      val row =
        LinearLayout(context).apply {
          orientation = LinearLayout.HORIZONTAL
          layoutDirection = LAYOUT_DIRECTION_RTL
        }
      rowReasons.forEachIndexed { index, (reason, labelRes) ->
        val chip = reasonChip(reason, context.getString(labelRes))
        reasonButtons += chip
        row.addView(
          chip,
          // ٤٨dp أقل حجم لمس مريح (Material) — كان ٤٠.
          LinearLayout.LayoutParams(0, dp(48), 1f).apply {
            marginStart = if (index == 0) 0 else dp(8)
          },
        )
      }
      if (rowReasons.size == 1) {
        row.addView(View(context), LinearLayout.LayoutParams(0, dp(48), 1f))
      }
      content.addView(row, fullWidth().apply { topMargin = dp(6) })
    }

    // ---- بدائل مفيدة ----
    if (request.alternatives.isNotEmpty()) {
      content.addView(
        label(context.getString(R.string.friction_alternatives_title), 13f, palette.muted).apply {
          setPadding(0, dp(12), 0, 0)
        },
        fullWidth(),
      )

      val list =
        LinearLayout(context).apply {
          orientation = LinearLayout.VERTICAL
          layoutDirection = LAYOUT_DIRECTION_RTL
        }
      request.alternatives.chunked(2).forEach { rowNames ->
        val row =
          LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
          }
        rowNames.forEachIndexed { index, name ->
          val option =
            label(name, 12.5f, palette.text).apply {
              gravity = Gravity.CENTER
              background = rounded(palette.surface, 12, palette.hairline, 1f)
              isClickable = true
              isFocusable = true
              setOnClickListener { finishWith { onAlternative(name) } }
            }
          row.addView(
            option,
            LinearLayout.LayoutParams(0, dp(48), 1f).apply {
              marginStart = if (index == 0) 0 else dp(8)
            },
          )
        }
        if (rowNames.size == 1) {
          row.addView(View(context), LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        list.addView(row, fullWidth().apply { topMargin = dp(7) })
      }

      content.addView(
        ScrollView(context).apply {
          isFillViewport = false
          addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        },
        LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(2) },
      )
    } else {
      content.addView(View(context), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    // ---- القرار ----
    val actions =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_RTL
      }

    continueButton =
      Button(context).apply {
        text = context.getString(R.string.friction_continue)
        textSize = 15f * OverlayTheme.fontMultiplier(context)
        isAllCaps = false
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(palette.onSignal)
        background = rounded(palette.signal, 12)
        stateListAnimator = null
        minHeight = 0
        minimumHeight = 0
        setPadding(dp(8), 0, dp(8), 0)
        isEnabled = false
        setOnClickListener { finishWith { onContinue(selectedReason?.id) } }
        // بعد حد التكرار، التمديد بيتشال خالص — اللي فاضل قفل أو بديل.
        if (!FrictionEscalation.allowsContinue(visitIndex)) visibility = View.GONE
      }
    val lockButton =
      Button(context).apply {
        text = context.getString(R.string.friction_lock)
        textSize = 15f * OverlayTheme.fontMultiplier(context)
        isAllCaps = false
        setTextColor(palette.text)
        background = rounded(palette.surfaceHigh, 12, palette.outline, 1f)
        stateListAnimator = null
        minHeight = 0
        minimumHeight = 0
        setPadding(dp(8), 0, dp(8), 0)
        setOnClickListener { finishWith { onLock(selectedReason?.id) } }
      }
    actions.addView(continueButton, LinearLayout.LayoutParams(0, dp(52), 1f))
    actions.addView(
      lockButton,
      LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginStart = dp(10) },
    )
    content.addView(actions, fullWidth().apply { topMargin = dp(10) })

    updateContinueState()
    updateHint()

    // دخول النافذة: المحتوى بيطلع شعرة لفوق مع تلاشي، والعدّاد بيكبر بنابض
    // خفيف — النافذة بتحس إنها «دخلت» مش ظهرت فجأة.
    content.alpha = 0f
    content.translationY = dp(16f)
    content.scaleX = 0.975f
    content.scaleY = 0.975f
    content
      .animate()
      .alpha(1f)
      .translationY(0f)
      .scaleX(1f)
      .scaleY(1f)
      .setDuration(360L)
      .setInterpolator(android.view.animation.DecelerateInterpolator())
      .start()
    countdownRing.scaleX = 0.86f
    countdownRing.scaleY = 0.86f
    countdownRing.alpha = 0f
    countdownRing
      .animate()
      .scaleX(1f)
      .scaleY(1f)
      .alpha(1f)
      .setStartDelay(140L)
      .setDuration(420L)
      .setInterpolator(android.view.animation.OvershootInterpolator(0.9f))
      .start()
  }

  fun startCountdown() {
    timer?.cancel()
    countdownDone = false
    remainingSeconds = totalSeconds
    countdownRing.setSeconds(totalSeconds, totalSeconds)
    updateContinueState()
    updateHint()
    timer =
      object : CountDownTimer(totalSeconds * 1000L, 1000L) {
          override fun onTick(millisUntilFinished: Long) {
            remainingSeconds = ((millisUntilFinished + 999) / 1000L).toInt().coerceAtLeast(0)
            countdownRing.setSeconds(remainingSeconds, totalSeconds)
            updateHint()
          }

          override fun onFinish() {
            countdownDone = true
            remainingSeconds = 0
            countdownRing.setReady()
            updateContinueState()
            updateHint()
          }
        }
        .start()
  }

  fun stopCountdown() {
    timer?.cancel()
    timer = null
  }

  /** «كمّل» لا يعمل إلا بعد الانتظار واختيار سبب — ده جوهر Urge Control. */
  private fun updateContinueState() {
    val enabled =
      countdownDone &&
        selectedReason != null &&
        FrictionEscalation.allowsContinue(visitIndex)
    continueButton.isEnabled = enabled
    // المعطّل مايبقاش «أخضر باهت»: إطار شعري ونص هادي، ولما يبقى جاهز ياخد لون الإشارة.
    continueButton.alpha = 1f
    continueButton.background =
      if (enabled) OverlayStyle.rounded(context, palette.signal)
      else OverlayStyle.rounded(context, palette.surface, stroke = palette.hairline)
    continueButton.setTextColor(if (enabled) palette.onSignal else palette.muted)
  }

  private fun updateHint() {
    val message =
      when {
        // وقت الانتظار بقى تمرين تنفّس موجّه بدل عدّاد صامت.
        !countdownDone ->
          context.getString(breathPhaseRes(totalSeconds - remainingSeconds), remainingSeconds)
        !FrictionEscalation.allowsContinue(visitIndex) ->
          context.getString(R.string.friction_no_more_today)
        selectedReason == null -> context.getString(R.string.friction_hint_reason)
        else -> context.getString(R.string.friction_hint_ready)
      }
    hintText.text = message.arabicDigits()
    hintText.setTextColor(if (countdownDone) palette.signal else palette.muted)
    hintText.visibility = View.VISIBLE
  }

  private fun selectReason(reason: UrgeReason) {
    selectedReason = reason
    reasonButtons.forEach { button ->
      val active = button.tag == reason
      // التشريحة المختارة بتعمل «نبضة» صغيرة — الاختيار بيتحس مش بيتشاف بس.
      if (active) {
        button.scaleX = 0.94f
        button.scaleY = 0.94f
        button.animate().scaleX(1f).scaleY(1f).setDuration(220L)
          .setInterpolator(android.view.animation.OvershootInterpolator(0.8f))
          .start()
      }
      button.background =
        if (active) {
          rounded(palette.signalAlpha(38), 12, palette.signal, 1.5f)
        } else {
          rounded(palette.surface, 12, palette.hairline, 1f)
        }
      button.setTextColor(if (active) palette.signal else palette.muted)
      // حالة «مختار» بتوصل لقارئ الشاشة، مش لون بس.
      button.isSelected = active
    }
    updateContinueState()
    updateHint()
  }

  private fun reasonChip(reason: UrgeReason, name: String): TextView =
    label(name, 13.5f, palette.muted).apply {
      tag = reason
      gravity = Gravity.CENTER
      background = rounded(palette.surface, 12, palette.hairline, 1f)
      isClickable = true
      isFocusable = true
      setOnClickListener { selectReason(reason) }
    }

  private fun finishWith(action: () -> Unit) {
    stopCountdown()
    action()
  }

  private fun rounded(color: Int, radiusDp: Int, strokeColor: Int? = null, strokeDp: Float = 1f) =
    GradientDrawable().apply {
      setColor(color)
      // نفس عامل الزوايا المختار في التطبيق (حاد/ناعم/مدوّر/حبة).
      cornerRadius = dp(OverlayStyle.radiusDp(context, radiusDp)).toFloat()
      if (strokeColor != null) setStroke(dp(strokeDp).coerceAtLeast(1f).toInt(), strokeColor)
    }

  private fun label(text: String, sizeSp: Float, color: Int): TextView =
    TextView(context).apply {
      this.text = text
      textSize = sizeSp
      setTextColor(color)
      includeFontPadding = false
      maxLines = 2
    }

  private fun fullWidth(): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

  private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
  private fun dp(value: Float): Float = value * resources.displayMetrics.density

  /**
   * تنفّس ٤-٢-٢: شهيق ٤ ثواني، حبس ٢، زفير ٢، وبيتكرر طول الـ١٥ ثانية.
   * ده اللي بيمنع الانتظار يبقى «عقوبة» ويتحوّل لحاجة بتعيد ضبط الجسم.
   */
  private fun breathPhaseRes(elapsed: Int): Int =
    when (frictionBreathAt(elapsed)) {
      FrictionBreath.In -> R.string.friction_breath_in
      FrictionBreath.Hold -> R.string.friction_breath_hold
      FrictionBreath.Out -> R.string.friction_breath_out
    }

}

/**
 * هالة إشارة أعلى النافذة: تدرّج شعاعي واحد بلون الإشارة على شفافية منخفضة،
 * بيختفي عند النص عشان العنوان يفضل مقروء.
 */
private class SignalWashView(context: Context, private val palette: OverlayPalette) : View(context) {
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private var shader: android.graphics.RadialGradient? = null

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    shader =
      android.graphics.RadialGradient(
        w * 0.5f,
        0f,
        h.coerceAtLeast(1).toFloat(),
        intArrayOf(palette.signalAlpha(38), palette.signalAlpha(10), Color.TRANSPARENT),
        floatArrayOf(0f, 0.45f, 1f),
        android.graphics.Shader.TileMode.CLAMP,
      )
  }

  private var breathe: ValueAnimator? = null

  init {
    // الهالة بتتنفّس ببطء (٣ عشرة ألف) — النافذة بتحس «حيّة» من غير حركة في المحتوى.
    breathe =
      ValueAnimator.ofFloat(0.62f, 1f).apply {
        duration = 4_600L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        addUpdateListener { alpha = it.animatedValue as Float }
        start()
      }
  }

  override fun onDetachedFromWindow() {
    breathe?.cancel()
    breathe = null
    super.onDetachedFromWindow()
  }

  override fun onDraw(canvas: Canvas) {
    val s = shader ?: return
    paint.shader = s
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
  }
}

/** عدّاد دائري: قوس نعناعي ينقص مع الثواني، وحوالينه هالة، وعلامة صح عند الجاهزية. */
private class CountdownRingView(context: Context, private val palette: OverlayPalette) : View(context) {
  private val trackPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = dp(6f)
      color = palette.hairline
    }
  private val arcPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = dp(6f)
      color = palette.signal
      strokeCap = Paint.Cap.ROUND
    }
  private val textPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = palette.text
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
      textSize = sp(38f * OverlayTheme.fontMultiplier(context))
    }
  private val checkPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = dp(6f)
      color = palette.signal
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }
  private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
  private var haloShader: android.graphics.RadialGradient? = null
  // برعم التنفّس جوّا القوس: قلب باهت ودايرتين رفيعتين — نفس فكرة
  // «Breath Orb» في ui-moments (MIT)، بس بلون الإشارة وشفافية أقل عشان
  // الرقم يفضل مقروء فوقهم.
  private val orbStroke =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = dp(1.6f)
    }
  private val orbFill = Paint(Paint.ANTI_ALIAS_FLAG)
  private var orbPhase = 0f
  private var orbAnimator: ValueAnimator? = null
  private var haloReady = false
  private val oval = RectF()
  private val check = Path()
  private var ratio = 1f
  private var target = 1f
  private var seconds = 15
  private var ready = false
  private var animator: ValueAnimator? = null

  fun setSeconds(value: Int, total: Int = 15) {
    seconds = value
    target = (value / total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    ready = false
    contentDescription = context.getString(R.string.friction_seconds_left, value)
    animateTo(target)
    invalidate()
  }

  fun setReady() {
    ready = true
    target = 1f
    contentDescription = context.getString(R.string.friction_ready)
    animateTo(1f)
    invalidate()
  }

  private fun animateTo(value: Float) {
    animator?.cancel()
    animator =
      ValueAnimator.ofFloat(ratio, value).apply {
        duration = 480L
        addUpdateListener {
          ratio = it.animatedValue as Float
          invalidate()
        }
        start()
      }
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    // دورة النفس ٨ ثواني (٤ شهيق + ٤ زفير) ونفس منحنى الشهيق/الزفير
    // المتساوي، فالإيقاع هادي ومش بيشد العين.
    if (orbAnimator != null) return
    orbAnimator =
      ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 4_000L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener {
          orbPhase = it.animatedValue as Float
          invalidate()
        }
        start()
      }
  }

  override fun onDetachedFromWindow() {
    animator?.cancel()
    orbAnimator?.cancel()
    orbAnimator = null
    super.onDetachedFromWindow()
  }

  override fun onDraw(canvas: Canvas) {
    val size = min(width, height).toFloat()
    val stroke = dp(6f)
    val radius = size / 2f - stroke
    val cx = width / 2f
    val cy = height / 2f
    oval.set(cx - radius, cy - radius, cx + radius, cy + radius)

    // هالة خفيفة حوالين القوس: نصف قطرها = نصف العرض بالظبط، عشان ما تبانش
    // مربّع باهت حوالين الدايرة (الشيدر الممتد بيتقصّر عند النص).
    if ((haloShader == null || haloReady != ready) && radius > 0f) {
      haloReady = ready
      haloShader =
        android.graphics.RadialGradient(
          cx,
          cy,
          size * 0.5f,
          intArrayOf(palette.signalAlpha(if (ready) 64 else 38), Color.TRANSPARENT),
          floatArrayOf(0.62f, 1f),
          android.graphics.Shader.TileMode.CLAMP,
        )
    }
    haloShader?.let { shader ->
      haloPaint.shader = shader
      canvas.drawCircle(cx, cy, size * 0.5f, haloPaint)
    }

    // البرعم بيكبر ويصغر ويبقى تحت القوس والرقم — عمره ما بيغطّي معلومة.
    val breath = 0.62f + 0.38f * orbPhase
    orbFill.color = palette.signalAlpha((16f + 10f * orbPhase).toInt())
    canvas.drawCircle(cx, cy, radius * 0.40f * breath, orbFill)
    drawOrbRing(canvas, cx, cy, radius * 0.60f * breath, (44f * breath).toInt())
    drawOrbRing(canvas, cx, cy, radius * 0.78f * breath, (26f * breath).toInt())

    canvas.drawCircle(cx, cy, radius, trackPaint)
    if (ready) {
      canvas.drawArc(oval, -90f, 360f, false, arcPaint)
      check.reset()
      check.moveTo(cx - size * 0.16f, cy + size * 0.01f)
      check.lineTo(cx - size * 0.04f, cy + size * 0.13f)
      check.lineTo(cx + size * 0.18f, cy - size * 0.13f)
      canvas.drawPath(check, checkPaint)
    } else {
      val sweep = 360f * ratio
      if (sweep > 0.1f) {
        canvas.drawArc(oval, -90f, sweep, false, arcPaint)
      }
      val metrics = textPaint.fontMetrics
      val baseline = cy - (metrics.ascent + metrics.descent) / 2f
      canvas.drawText(seconds.toString().arabicDigits(), cx, baseline, textPaint)
    }
  }

  private fun drawOrbRing(canvas: Canvas, cx: Float, cy: Float, radius: Float, alpha: Int) {
    if (radius <= 0f) return
    orbStroke.color = palette.signalAlpha(alpha)
    canvas.drawCircle(cx, cy, radius, orbStroke)
  }

  private fun dp(value: Float): Float = value * resources.displayMetrics.density
  private fun sp(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)
}
