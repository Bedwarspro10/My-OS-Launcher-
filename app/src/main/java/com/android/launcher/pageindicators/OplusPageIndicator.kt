package com.android.launcher.pageindicators

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs

/**
 * Kotlin port of `com.android.launcher.pageindicators.OplusPageIndicator`.
 * Renders the ColorOS 17 bottom pill/dot page indicator with smooth scroll interpolation.
 */
class OplusPageIndicator @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var numPages: Int = 1
        set(value) {
            field = value.coerceAtLeast(1)
            requestLayout()
            invalidate()
        }

    var currentPage: Int = 0
        set(value) {
            field = value.coerceIn(0, (numPages - 1).coerceAtLeast(0))
            scrollProgress = field.toFloat()
            invalidate()
        }

    var scrollProgress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, (numPages - 1).coerceAtLeast(0).toFloat())
            invalidate()
        }

    var selectIndicatorColor: Int = Color.WHITE
    var unSelectIndicatorColor: Int = Color.parseColor("#66FFFFFF")

    var showPillBackground: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val dotRadius = 3.0f * density
    private val selectedWidth = 14.0f * density
    private val dotSpacing = 6.0f * density
    private val pillRect = RectF()
    private val bgRect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#593A433C")
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalDots = numPages.coerceAtLeast(1)
        val widthPx = (
            selectedWidth +
                (totalDots - 1) * (dotRadius * 2f) +
                (totalDots - 1) * dotSpacing +
                paddingLeft + paddingRight
            ).toInt()
        val heightPx = ((dotRadius * 2f) + paddingTop + paddingBottom).toInt().coerceAtLeast((24f * density).toInt())
        setMeasuredDimension(
            resolveSize(widthPx, widthMeasureSpec),
            resolveSize(heightPx, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (showPillBackground) {
            bgRect.set(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawRoundRect(bgRect, height / 2f, height / 2f, bgPaint)
        }
        val count = numPages.coerceAtLeast(1)
        val totalW = selectedWidth + (count - 1) * (dotRadius * 2f) + (count - 1) * dotSpacing
        var x = (width - totalW) / 2f
        val cy = height / 2f

        for (i in 0 until count) {
            val dist = abs(scrollProgress - i).coerceIn(0f, 1f)
            val fraction = 1f - dist
            val itemWidth = dotRadius * 2f + (selectedWidth - dotRadius * 2f) * fraction
            paint.color = blendColor(unSelectIndicatorColor, selectIndicatorColor, fraction)
            pillRect.set(x, cy - dotRadius, x + itemWidth, cy + dotRadius)
            canvas.drawRoundRect(pillRect, dotRadius, dotRadius, paint)
            x += itemWidth + dotSpacing
        }
    }

    private fun blendColor(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val a = (Color.alpha(c1) * inv + Color.alpha(c2) * ratio).toInt()
        val r = (Color.red(c1) * inv + Color.red(c2) * ratio).toInt()
        val g = (Color.green(c1) * inv + Color.green(c2) * ratio).toInt()
        val b = (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt()
        return Color.argb(a, r, g, b)
    }
}
