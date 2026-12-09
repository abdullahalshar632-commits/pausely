package com.pausely.app.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.pausely.app.R
import com.pausely.app.data.OverlayTheme
import com.pausely.app.ui.theme.appearanceScheme

/**
 * لوحة النوافذ العائمة.
 *
 * النوافذ دي Views مش Compose (بتتضاف من خدمة بلا Activity)، فمش بتقرأ من
 * `MaterialTheme`. عشان كده اللوحة بتتبني من **نفس مصنع ألوان التطبيق**
 * (`appearanceScheme`) بالشكل اللي المستخدم اختاره: القالب، لون الإشارة، مزاج
 * السطح، والوضع الليلي. أي قالب جديد أو لون إشارة جديد بيوصل للنوافذ تلقائيًا،
 * مفيش لوحة تانية بتتحدّث لوحدها.
 */
internal data class OverlayPalette(
  val bg: Int,
  val surface: Int,
  val surfaceHigh: Int,
  val signal: Int,
  val onSignal: Int,
  val text: Int,
  val muted: Int,
  val hairline: Int,
  val outline: Int,
  val amber: Int,
  val error: Int,
) {
  /** نفس لون الإشارة بشفافية — للخلفيات الخفيفة بس، مش للتدرّجات. */
  fun signalAlpha(alpha: Int): Int =
    Color.argb(alpha, Color.red(signal), Color.green(signal), Color.blue(signal))
}

internal object OverlayStyle {
  const val RADIUS_CARD = 12
  const val RADIUS_CONTROL = 12

  /**
   * اللوحة من اختيار المستخدم الفعلي. الوضع الليلي بيغيّر الدرجات بس؛ اللون
   * والقالب والسطح جايين من `AppearanceSettings`.
   */
  fun palette(context: Context): OverlayPalette {
    val scheme =
      appearanceScheme(OverlayTheme.appearance(context), OverlayTheme.isDark(context))
    return OverlayPalette(
      bg = scheme.background.toArgb(),
      surface = scheme.surfaceContainerLowest.toArgb(),
      surfaceHigh = scheme.surfaceContainerHigh.toArgb(),
      signal = scheme.primary.toArgb(),
      onSignal = scheme.onPrimary.toArgb(),
      text = scheme.onSurface.toArgb(),
      muted = scheme.onSurfaceVariant.toArgb(),
      hairline = scheme.outlineVariant.toArgb(),
      outline = scheme.outline.toArgb(),
      amber = scheme.tertiary.toArgb(),
      error = scheme.error.toArgb(),
    )
  }

  fun dp(context: Context, value: Float): Int = (value * context.resources.displayMetrics.density).toInt()

  /** نصف قطر الزاوية بعد عامل الشكل المختار (حاد/ناعم/مدوّر/حبة). */
  fun radiusDp(context: Context, base: Int): Float =
    base * OverlayTheme.appearance(context).corners.factor

  fun rounded(
    context: Context,
    fill: Int,
    radiusDp: Int = RADIUS_CARD,
    stroke: Int? = null,
    strokeDp: Float = 1f,
  ): GradientDrawable =
    GradientDrawable().apply {
      shape = GradientDrawable.RECTANGLE
      setColor(fill)
      cornerRadius = dp(context, radiusDp(context, radiusDp)).toFloat()
      if (stroke != null) setStroke(dp(context, strokeDp).coerceAtLeast(1), stroke)
    }

  fun label(context: Context, text: String, sizeSp: Float, color: Int): TextView =
    TextView(context).apply {
      this.text = text
      // نفس مقياس خط الإعدادات، وإلا النافذة تفضل صغيرة مع «ضخم».
      textSize = sizeSp * OverlayTheme.fontMultiplier(context)
      setTextColor(color)
      includeFontPadding = false
      letterSpacing = 0f
      typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

  /** نفس النص بس بوزن متوسط — العناوين والأرقام بس، مش كل حاجة. */
  fun type(context: Context, text: String, sizeSp: Float, color: Int): TextView =
    label(context, text, sizeSp, color).apply {
      typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

  /** خط شعري ١dp — الفاصل الوحيد المسموح. */
  fun rule(context: Context, palette: OverlayPalette): View =
    View(context).apply {
      setBackgroundColor(palette.hairline)
      isClickable = false
    }

  fun ruleParams(context: Context): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 1f))

  /**
   * دخول النافذة: المحتوى بيطلع شعرة لفوق مع زوم 0.975 وتلاشي — نفس إيقاع
   * انتقالات التطبيق، فالنافذة بتحس إنها «دخلت» مش ظهرت فجأة.
   */
  fun enter(view: View, delayMillis: Long = 0L) {
    val motion = OverlayTheme.appearance(view.context).motion
    // «بدون حركة» معناه النافذة تظهر جاهزة، مش تظهر بمدة صفر (اللي بتخلي
    // الخصائص تقف في نصها على بعض الأجهزة).
    if (!motion.enabled) {
      view.alpha = 1f
      view.translationY = 0f
      view.scaleX = 1f
      view.scaleY = 1f
      return
    }
    view.alpha = 0f
    view.translationY = dp(view.context, 16f).toFloat()
    view.scaleX = 0.975f
    view.scaleY = 0.975f
    view.animate()
      .alpha(1f)
      .translationY(0f)
      .scaleX(1f)
      .scaleY(1f)
      .setStartDelay(delayMillis)
      .setDuration((360f * motion.speed).toLong())
      .setInterpolator(DecelerateInterpolator())
      .start()
  }

  fun brandRow(context: Context, palette: OverlayPalette): LinearLayout =
    LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      layoutDirection = View.LAYOUT_DIRECTION_RTL
      addView(
        OverlayMarkView(context, palette),
        LinearLayout.LayoutParams(dp(context, 22f), dp(context, 22f)),
      )
      addView(
        label(context, context.getString(R.string.landing_title), 12f, palette.muted),
        LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.WRAP_CONTENT,
          LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { marginStart = dp(context, 8f) },
      )
    }

  fun primaryButton(
    context: Context,
    palette: OverlayPalette,
    text: String,
    onClick: () -> Unit,
  ) =
    android.widget.Button(context).apply {
      this.text = text
      textSize = 15f * OverlayTheme.fontMultiplier(context)
      isAllCaps = false
      typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
      setTextColor(palette.onSignal)
      letterSpacing = 0f
      background = rounded(context, palette.signal)
      stateListAnimator = null
      minHeight = 0
      minimumHeight = 0
      setPadding(dp(context, 8f), 0, dp(context, 8f), 0)
      setOnClickListener { onClick() }
    }

  fun secondaryButton(
    context: Context,
    palette: OverlayPalette,
    text: String,
    onClick: () -> Unit,
  ) =
    android.widget.Button(context).apply {
      this.text = text
      textSize = 15f * OverlayTheme.fontMultiplier(context)
      isAllCaps = false
      typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
      setTextColor(palette.text)
      letterSpacing = 0f
      background = rounded(context, palette.surface, stroke = palette.hairline)
      stateListAnimator = null
      minHeight = 0
      minimumHeight = 0
      setPadding(dp(context, 8f), 0, dp(context, 8f), 0)
      setOnClickListener { onClick() }
    }
}

/**
 * خلفية النوافذ العائمة: سطح واحد بتدرّج خفيف، وفوقه هالة إشارة بتتنفّس أعلى
 * الشاشة. Drawable مش View، فما بتغيّرش تخطيط المحتوى اللي جوّاها.
 *
 * الأنيميشن بيبدأ مع الربط بالـwindow وبيقف لما الـcallback يتمسح، فمفيش
 * أنيميشن شغّال على نافذة اتشالت.
 */
internal class OverlayBed(context: Context, private val palette: OverlayPalette) : Drawable() {
  private val appearance = OverlayTheme.appearance(context)
  private val bed =
    GradientDrawable(
      GradientDrawable.Orientation.TOP_BOTTOM,
      intArrayOf(palette.bg, palette.surface, palette.bg),
    )
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private var shader: RadialGradient? = null
  private var breathe: ValueAnimator? = null

  private fun startBreathing() {
    // مفتاح «هالة الخلفية» بيوقف الحركة ومش بيشيل الهالة (نفس قاعدة التطبيق)،
    // و«بدون حركة» بيثبتها على أعلى شدة من غير أنيميشن شغّا ل على الفاضي.
    if (!appearance.glow) {
      paint.alpha = (255 * 0.78f).toInt()
      return
    }
    if (!appearance.motion.enabled) {
      paint.alpha = 255
      return
    }
    if (breathe != null) return
    breathe =
      ValueAnimator.ofFloat(0.55f, 1f).apply {
        duration = 4_600L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        addUpdateListener {
          // النافذة اتشالت: الأنيميشن بيقف نفسه بدل ما يفضل شغّال على الفاضي.
          if (callback == null) {
            breathe?.cancel()
            breathe = null
            paint.alpha = 255
            return@addUpdateListener
          }
          paint.alpha = (255 * (it.animatedValue as Float)).toInt().coerceIn(0, 255)
          invalidateSelf()
        }
        start()
      }
  }

  override fun onBoundsChange(bounds: Rect) {
    bed.bounds = bounds
    val w = bounds.width()
    val h = bounds.height()
    shader =
      if (w > 0 && h > 0) {
        RadialGradient(
          w * 0.5f,
          0f,
          h.coerceAtLeast(1).toFloat(),
          intArrayOf(palette.signalAlpha(46), palette.signalAlpha(12), Color.TRANSPARENT),
          floatArrayOf(0f, 0.45f, 1f),
          Shader.TileMode.CLAMP,
        )
      } else {
        null
      }
  }

  override fun draw(canvas: Canvas) {
    bed.draw(canvas)
    startBreathing()
    val glow = shader ?: return
    paint.shader = glow
    canvas.drawRect(bounds, paint)
  }

  override fun setAlpha(alpha: Int) {
    paint.alpha = alpha
  }

  override fun setColorFilter(colorFilter: ColorFilter?) {
    // الخلفية بلون الهوية بس — مفيش فلتر.
  }

  override fun getOpacity(): Int = PixelFormat.OPAQUE
}

/** علامة Pausely: مربّع بلون الإشارة مسطّح فيه شريطا إيقاف بلون الخلفية. */
internal class OverlayMarkView(context: Context, private val palette: OverlayPalette) : View(context) {
  private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.signal }
  private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.bg }
  private val rect = RectF()
  private val barRect = RectF()

  override fun onDraw(canvas: Canvas) {
    val w = width.toFloat()
    val h = height.toFloat()
    rect.set(0f, 0f, w, h)
    canvas.drawRoundRect(rect, w * 0.28f, w * 0.28f, fill)

    val barWidth = w * 0.115f
    val barHeight = h * 0.36f
    val gap = w * 0.09f
    val top = (h - barHeight) / 2f
    val start = (w - barWidth * 2 - gap) / 2f
    barRect.set(start, top, start + barWidth, top + barHeight)
    canvas.drawRoundRect(barRect, barWidth * 0.3f, barWidth * 0.3f, bar)
    barRect.offset(barWidth + gap, 0f)
    canvas.drawRoundRect(barRect, barWidth * 0.3f, barWidth * 0.3f, bar)
  }
}
