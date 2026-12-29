package com.android.launcher3

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.model.LauncherAppItem
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Kotlin port of `com.android.launcher3.OplusBubbleTextView`.
 * Preserves ColorOS 17 icon sizing, squircle-friendly layout, label shadow, and spring press feedback.
 */
class OplusBubbleTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val springHelper = ViewSpringAnimationHelper()
    private val pressSpring = ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.2f)

    val iconView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    val labelView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setShadowLayer(4f, 0f, 1.5f, Color.parseColor("#66000000"))
    }

    var item: LauncherAppItem? = null
        private set

    var showLabel: Boolean = true
        set(value) {
            field = value
            labelView.visibility = if (value) VISIBLE else GONE
        }

    var iconSizePx: Int = (56f * density).toInt()
        set(value) {
            field = value
            val lp = iconView.layoutParams as LayoutParams
            lp.width = value
            lp.height = value
            iconView.layoutParams = lp
        }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        clipChildren = false
        clipToPadding = false
        val padH = (4f * density).toInt()
        val padV = (4f * density).toInt()
        setPadding(padH, padV, padH, padV)

        addView(iconView, LayoutParams(iconSizePx, iconSizePx))
        addView(
            labelView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (4f * density).toInt()
            }
        )
    }

    fun bind(appItem: LauncherAppItem) {
        item = appItem
        iconView.setImageDrawable(appItem.icon)
        labelView.text = appItem.label
    }

    fun bindRaw(label: CharSequence, icon: Drawable?) {
        labelView.text = label
        iconView.setImageDrawable(icon)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> springHelper.animateScale(this, 0.9f, pressSpring)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> springHelper.animateScale(this, 1.0f, pressSpring)
        }
        return super.onTouchEvent(event)
    }
}
