package com.android.launcher3.allapps

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.android.launcher3.PhoneDeviceProfile

/**
 * Kotlin port of `OplusCOUITouchSearchView` / `OplusFastScrollLayout`
 * matching `res/layout/all_apps_fast_scroller_drawer.xml` and smartphone `fastScrollerWidth = 25dp`.
 * ColorOS order: `A..Z` top to bottom, `#` at the bottom.
 */
class OplusFastScrollBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val letters: List<String> = ('A'..'Z').map { it.toString() } + listOf("#")
    private var selectedIndex: Int = -1

    var onSectionSelected: ((letter: String) -> Unit)? = null
    var onSelectionEnded: (() -> Unit)? = null

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B3FFFFFF")
        textSize = 10f * density
        textAlign = Paint.Align.CENTER
    }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 11f * density
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredW = (PhoneDeviceProfile.FAST_SCROLLER_WIDTH_DP * density).toInt()
        setMeasuredDimension(
            resolveSize(desiredW, widthMeasureSpec),
            resolveSize((440f * density).toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = letters.size
        if (count == 0) return
        val step = height.toFloat() / count.toFloat()
        val cx = width / 2f
        letters.forEachIndexed { idx, letter ->
            val paint = if (idx == selectedIndex) selectedPaint else textPaint
            val cy = step * idx + step / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(letter, cx, cy, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val idx = ((event.y / height.toFloat()) * letters.size).toInt()
                    .coerceIn(0, letters.lastIndex)
                if (idx != selectedIndex) {
                    selectedIndex = idx
                    invalidate()
                    onSectionSelected?.invoke(letters[idx])
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                selectedIndex = -1
                invalidate()
                onSelectionEnded?.invoke()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
