package com.android.launcher3

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import com.android.launcher3.model.LauncherAppItem

/**
 * Kotlin port of `com.android.launcher3.OplusHotseat` (Dock bar).
 * Uses non-blur pill surface preserving ColorOS 17 placement, icon sizing, and spring feedback.
 */
class OplusHotseat @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    var onAppClick: ((LauncherAppItem) -> Unit)? = null
    var onAppLongClick: ((LauncherAppItem, OplusBubbleTextView) -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        clipChildren = false
        clipToPadding = false
        val padH = (12f * density).toInt()
        val padV = (8f * density).toInt()
        setPadding(padH, padV, padH, padV)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28f * density
            setColor(Color.parseColor("#33FFFFFF")) // Normal translucent surface, no system blur
        }
    }

    fun bindItems(items: List<LauncherAppItem>) {
        removeAllViews()
        items.take(MAX_DOCK_ICONS).forEach { app ->
            val iconView = OplusBubbleTextView(context).apply {
                showLabel = false
                iconSizePx = (52f * density).toInt()
                bind(app)
                setOnClickListener { onAppClick?.invoke(app) }
                setOnLongClickListener {
                    onAppLongClick?.invoke(app, this)
                    true
                }
            }
            addView(
                iconView,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            )
        }
    }

    companion object {
        const val MAX_DOCK_ICONS = 5
    }
}
