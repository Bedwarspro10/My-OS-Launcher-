package com.android.launcher.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.appcompat.widget.AppCompatButton
import com.android.launcher3.anim.ColorOSInterpolators
import com.android.launcher3.anim.ColorOSSpringForce
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Direct Kotlin translation of `com.android.launcher.views.PressFeedbackButton`.
 *
 * Preserves exact shape, spring, and animation values from the decompiled source:
 * - Touch press spring: `response = 0.2f`, `bounce = 0.0f` (`mp.c(0.2f, 0.0f)`)
 * - Text crossfade spring: `response = 0.15f`, `bounce = 0.0f`
 * - Enable/disable alpha transition: `150L` ms with `k8b.j` (`PathInterpolator(0.33f, 0f, 0.67f, 1f)`)
 * - Glass/Blur (`IBlurBaseController` / `LayerBlurDrawable`) intentionally skipped per user rule.
 */
open class PressFeedbackButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatButton(context, attrs, defStyleAttr) {

    var drawableRadius: Float = -1f
    var drawableColor: Int = Color.parseColor("#1FFFFFFF")
        set(value) {
            field = value
            enabledAlpha = Color.alpha(value)
            currentAlpha = if (isEnabled) enabledAlpha else disabledAlpha
            bgPaint.color = value
            invalidate()
        }
    var disableColor: Int = Color.parseColor("#14FFFFFF")
        set(value) {
            field = value
            disabledAlpha = Color.alpha(value)
            invalidate()
        }
    var srcDrawable: Drawable? = null
        set(value) {
            field = value
            invalidate()
        }

    private var enabledAlpha: Int = Color.alpha(drawableColor)
    private var disabledAlpha: Int = Color.alpha(disableColor)
    private var currentAlpha: Int = enabledAlpha
    private var enableAnimator: ValueAnimator? = null

    private val bgRect = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = drawableColor
    }

    private val springHelper = ViewSpringAnimationHelper()
    private val pressSpringType = ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.2f)
    private val textCrossfadeSpring = ColorOSSpringForce.Presets.pressFeedbackTextFade()

    init {
        background = null
        includeFontPadding = false
        isAllCaps = false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isEnabled) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    springHelper.animateScale(this, PRESSED_SCALE, pressSpringType)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    springHelper.animateScale(this, 1.0f, pressSpringType)
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun setEnabled(enabled: Boolean) {
        if (isEnabled == enabled) return
        super.setEnabled(enabled)
        enableAnimator?.cancel()
        val start = if (enabled) disabledAlpha else enabledAlpha
        val end = if (enabled) enabledAlpha else disabledAlpha
        currentAlpha = start
        enableAnimator = ValueAnimator.ofInt(start, end).apply {
            duration = ENABLE_ANIM_DURATION_MS
            interpolator = ColorOSInterpolators.COUI_BUTTON_ENABLE_FADE
            addUpdateListener { va ->
                currentAlpha = va.animatedValue as Int
                invalidate()
            }
            start()
        }
    }

    fun crossFadeTextChange(newText: CharSequence) {
        if (TextUtils.equals(newText, text)) return
        // Mirrors `PressFeedbackButton.b(String)` using response=0.15f, bounce=0.0f
        val spring = textCrossfadeSpring
        val durationMs = (spring.undampedPeriod * 500f).toLong().coerceAtLeast(120L)
        animate()
            .alpha(0f)
            .setDuration(durationMs / 2)
            .setInterpolator(ColorOSInterpolators.COUI_OUT_EASE)
            .withEndAction {
                text = newText
                animate()
                    .alpha(1f)
                    .setDuration(durationMs / 2)
                    .setInterpolator(ColorOSInterpolators.COUI_OUT_EASE)
                    .start()
            }
            .start()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = if (drawableRadius >= 0f) drawableRadius else h / 2f
        bgRect.set(0f, 0f, w, h)
        bgPaint.color = if (isEnabled) drawableColor else disableColor
        bgPaint.alpha = currentAlpha
        canvas.drawRoundRect(bgRect, radius, radius, bgPaint)
        srcDrawable?.let { d ->
            val left = ((w - d.intrinsicWidth) / 2f).toInt().coerceAtLeast(0)
            val top = ((h - d.intrinsicHeight) / 2f).toInt().coerceAtLeast(0)
            d.setBounds(left, top, left + d.intrinsicWidth, top + d.intrinsicHeight)
            d.draw(canvas)
        }
        super.onDraw(canvas)
    }

    companion object {
        const val ENABLE_ANIM_DURATION_MS = 150L
        const val PRESSED_SCALE = 0.92f
    }
}
