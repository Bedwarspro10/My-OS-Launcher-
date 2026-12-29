package com.android.launcher.pagepreview

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Smartphone-only Kotlin port of `com.android.launcher.pagepreview.PagePreviewListContainer`
 * matching `res/layout/page_preview_layout.xml`.
 * Shown above the ToggleBar in edit mode so the user can jump between home screen pages.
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
        setPadding(p, p, p, p)
    }

    var onPageSelected: ((pageIndex: Int) -> Unit)? = null

    init {
        isHorizontalScrollBarEnabled = false
        addView(row)
    }

    fun bindPages(pageCount: Int, currentPage: Int) {
        row.removeAllViews()
        val w = (64f * density).toInt()
        val h = (110f * density).toInt()
        val margin = (8f * density).toInt()
        for (i in 0 until pageCount.coerceAtLeast(1)) {
            val isSelected = i == currentPage
            val card = TextView(context).apply {
                text = "${i + 1}"
                textSize = 14f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 12f * density
                    setColor(Color.parseColor(if (isSelected) "#4D0A84FF" else "#33FFFFFF"))
                    if (isSelected) {
                        setStroke((2f * density).toInt(), Color.parseColor("#FF0A84FF"))
                    }
                }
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
}
