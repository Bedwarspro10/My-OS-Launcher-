package com.oplus.quickstep.views

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher.views.PressFeedbackButton

/**
 * Direct Kotlin translation of `com.oplus.quickstep.views.OplusClearAllPanelView`
 * matching `res/layout/oplus_clear_all_panel.xml`.
 *
 * Uses non-blur `PressFeedbackButton` preserving exact shape, spring (`mp.c(0.2f, 0.0f)`), and layout.
 */
class OplusClearAllPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    var onClearAllClick: (() -> Unit)? = null

    val btnClear = PressFeedbackButton(context).apply {
        text = "Clear all"
        setTextColor(Color.WHITE)
        textSize = 16f
        drawableColor = Color.parseColor("#3DFFFFFF")
        disableColor = Color.parseColor("#1AFFFFFF")
        drawableRadius = 24f * density
        val padH = (32f * density).toInt()
        val padV = (12f * density).toInt()
        setPadding(padH, padV, padH, padV)
        setOnClickListener { onClearAllClick?.invoke() }
    }

    val memInfoView = TextView(context).apply {
        setTextColor(Color.parseColor("#CCFFFFFF"))
        textSize = 12f
        gravity = Gravity.CENTER
        visibility = GONE
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(btnClear, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(
            memInfoView,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (8f * density).toInt()
            }
        )
    }

    fun setMemoryInfo(text: String?) {
        if (text.isNullOrBlank()) {
            memInfoView.visibility = GONE
        } else {
            memInfoView.text = text
            memInfoView.visibility = VISIBLE
        }
    }
}
