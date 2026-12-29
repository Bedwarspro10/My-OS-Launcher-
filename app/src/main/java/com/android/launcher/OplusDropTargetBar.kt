package com.android.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Kotlin port of `com.android.launcher.OplusDropTargetBar` matching `res/layout/drop_target_bar.xml`.
 * Displayed at the top of the screen while dragging a home icon (Cancel / Remove / Uninstall).
 */
class OplusDropTargetBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val springHelper = ViewSpringAnimationHelper()
    private val dropSpring = ViewSpringAnimationHelper.SpringType(bounce = 0.2f, response = 0.28f)

    private val removeTarget = createPill("Remove", Color.parseColor("#33FFFFFF"))
    private val uninstallTarget = createPill("Uninstall", Color.parseColor("#4DFF453A"))

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        visibility = GONE
        alpha = 0f
        val p = (12f * density).toInt()
        setPadding(p, (40f * density).toInt(), p, p)
        addView(
            removeTarget,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = (16f * density).toInt()
            }
        )
        addView(uninstallTarget, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    private fun createPill(label: String, bgColor: Int): TextView = TextView(context).apply {
        text = label
        textSize = 13f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 22f * density
            setColor(bgColor)
        }
        val ph = (20f * density).toInt()
        val pv = (10f * density).toInt()
        setPadding(ph, pv, ph, pv)
    }

    fun showBar() {
        visibility = VISIBLE
        translationY = -48f * density
        animate().alpha(1f).setDuration(180L).start()
        springHelper.animateTranslationY(this, 0f, dropSpring)
    }

    fun hideBar() {
        animate().alpha(0f).translationY(-48f * density).setDuration(150L).withEndAction {
            visibility = GONE
        }.start()
    }

    fun setHighlighted(target: DropZone) {
        springHelper.animateScale(removeTarget, if (target == DropZone.REMOVE) 1.12f else 1.0f, dropSpring)
        springHelper.animateScale(uninstallTarget, if (target == DropZone.UNINSTALL) 1.12f else 1.0f, dropSpring)
    }

    fun hitTest(rawX: Float, rawY: Float): DropZone {
        val loc = IntArray(2)
        removeTarget.getLocationOnScreen(loc)
        if (rawX >= loc[0] && rawX <= loc[0] + removeTarget.width &&
            rawY >= loc[1] && rawY <= loc[1] + removeTarget.height
        ) return DropZone.REMOVE

        uninstallTarget.getLocationOnScreen(loc)
        if (rawX >= loc[0] && rawX <= loc[0] + uninstallTarget.width &&
            rawY >= loc[1] && rawY <= loc[1] + uninstallTarget.height
        ) return DropZone.UNINSTALL

        return DropZone.NONE
    }

    enum class DropZone { NONE, REMOVE, UNINSTALL }
}
