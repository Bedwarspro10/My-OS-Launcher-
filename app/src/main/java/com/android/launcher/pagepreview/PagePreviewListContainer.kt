package com.android.launcher.pagepreview

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Upgraded smartphone Kotlin port of `com.android.launcher.pagepreview.PagePreviewListContainer`
 * matching `res/layout/page_preview_layout.xml`:
 * Renders miniature wireframe page cards with rounded grid dots (blue dots for selected icons!).
 */
class PagePreviewListContainer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : HorizontalScrollView(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val springHelper = ViewSpringAnimationHelper()
    private val itemSpring = ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.25f)

    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val p = (12f * density).toInt()
        setPadding(p, (8f * density).toInt(), p, (8f * density).toInt())
    }

    var onPageSelected: ((pageIndex: Int) -> Unit)? = null

    init {
        isHorizontalScrollBarEnabled = false
        addView(row)
    }

    fun bindPages(pageCount: Int, currentPage: Int, selectedCount: Int = 0) {
        row.removeAllViews()
        val w = (54f * density).toInt()
        val h = (82f * density).toInt()
        val margin = (8f * density).toInt()
        for (i in 0 until pageCount.coerceAtLeast(1)) {
            val isSelected = i == currentPage
            val card = PreviewCardView(context, isSelected, if (isSelected) selectedCount else 0).apply {
                setOnClickListener {
                    springHelper.animateScale(this, 0.92f, itemSpring) {
                        springHelper.animateScale(this, 1f, itemSpring)
                    }
                    onPageSelected?.invoke(i)
                }
            }
            row.addView(
                card,
                LinearLayout.LayoutParams(w, h).apply {
                    marginEnd = margin
                }
            )
        }
    }

    private class PreviewCardView(
        context: Context,
        private val active: Boolean,
        private val selectedDots: Int
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private val rect = RectF()
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(if (active) "#403A433C" else "#26FFFFFF")
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val pad = density
            rect.set(pad, pad, width - pad, height - pad)
            val r = 10f * density
            canvas.drawRoundRect(rect, r, r, bgPaint)
            if (active) {
                canvas.drawRoundRect(rect, r, r, strokePaint)
            }

            // Draw miniature 4x5 grid dots
            val cols = 4
            val rows = 5
            val cellW = (width - 14f * density) / cols
            val cellH = (height - 16f * density) / rows
            val startX = 7f * density + cellW / 2f
            val startY = 8f * density + cellH / 2f
            val dotR = 2.6f * density

            var idx = 0
            for (rowIdx in 0 until rows) {
                for (colIdx in 0 until cols) {
                    val isBlue = active && selectedDots > 0 && idx < selectedDots
                    dotPaint.color = when {
                        isBlue -> Color.parseColor("#FF0A84FF")
                        active -> Color.parseColor("#E6FFFFFF")
                        else -> Color.parseColor("#59FFFFFF")
                    }
                    canvas.drawCircle(
                        startX + colIdx * cellW,
                        startY + rowIdx * cellH,
                        dotR,
                        dotPaint
                    )
                    idx++
                }
            }
        }
    }
}
