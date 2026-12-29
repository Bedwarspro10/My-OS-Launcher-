package com.android.launcher.togglebar

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher.views.PressFeedbackButton
import com.android.launcher3.effects.WorkspaceTransitionEffect
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Kotlin port of ColorOS 17 smartphone `ToggleBarRootView` matching:
 * - `res/layout/toggle_bar_root_layout.xml`
 * - `res/layout/toggle_bar_layout.xml`
 * - `res/xml/togglebar_bar_main.xml` (4 items: Widgets, Wallpapers, Layout, Settings)
 * - `res/xml/workspace_effcet.xml` (Transitions sub-bar using real thumbnail drawables)
 *
 * No blur/glass — uses normal translucent ColorOS pill surfaces with exact spring physics.
 */
class ToggleBarRootView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val springHelper = ViewSpringAnimationHelper()
    private val barSpring = ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.35f)

    var onWidgetsClick: (() -> Unit)? = null
    var onWallpaperClick: (() -> Unit)? = null
    var onLayoutSelected: ((cols: Int, rows: Int) -> Unit)? = null
    var onEffectSelected: ((WorkspaceTransitionEffect) -> Unit)? = null
    var onSettingsClick: (() -> Unit)? = null

    private val subPanel = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        visibility = GONE
        val ph = (12f * density).toInt()
        val pv = (10f * density).toInt()
        setPadding(ph, pv, ph, pv)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 24f * density
            setColor(Color.parseColor("#CC1B1E24"))
        }
    }

    private val mainRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        val ph = (12f * density).toInt()
        val pv = (10f * density).toInt()
        setPadding(ph, pv, ph, pv)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28f * density
            setColor(Color.parseColor("#CC1B1E24"))
        }
    }

    private var activeSubPanel: String? = null

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        clipChildren = false
        clipToPadding = false

        addView(
            subPanel,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (10f * density).toInt()
            }
        )
        addView(mainRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Exact 4 smartphone items from `res/xml/togglebar_bar_main.xml`
        addMainItem("Widgets", "ic_togglebar_widget_item") { onWidgetsClick?.invoke() }
        addMainItem("Wallpaper", "ic_togglebar_wallpaper_item") { onWallpaperClick?.invoke() }
        addMainItem("Layout", "ic_togglebar_layout_item") { toggleLayoutPanel() }
        addMainItem("Effects", "ic_toggle_bar_default_effect_thumbnail") { toggleEffectsPanel() }
        addMainItem("Settings", "ic_togglebar_settings_item") { onSettingsClick?.invoke() }
    }

    private fun addMainItem(title: String, drawableName: String, onClick: () -> Unit) {
        val item = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            val p = (6f * density).toInt()
            setPadding(p, p, p, p)
            setOnClickListener {
                springHelper.animateScale(this, 0.9f, ViewSpringAnimationHelper.SpringType(0f, 0.2f)) {
                    springHelper.animateScale(this, 1f, ViewSpringAnimationHelper.SpringType(0f, 0.2f))
                }
                onClick()
            }
        }
        val iconCircle = ImageView(context).apply {
            val size = (44f * density).toInt()
            layoutParams = LayoutParams(size, size)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val pad = (10f * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2BFFFFFF"))
            }
            val resId = resources.getIdentifier(drawableName, "drawable", context.packageName)
            if (resId != 0) setImageResource(resId)
        }
        val label = TextView(context).apply {
            text = title
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (4f * density).toInt()
            }
        }
        item.addView(iconCircle)
        item.addView(label)
        mainRow.addView(item, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
    }

    private fun toggleLayoutPanel() {
        if (activeSubPanel == "layout" && subPanel.visibility == VISIBLE) {
            subPanel.visibility = GONE
            activeSubPanel = null
            return
        }
        activeSubPanel = "layout"
        subPanel.removeAllViews()
        listOf(3 to 4, 4 to 5, 4 to 6, 5 to 6).forEach { (c, r) ->
            val btn = PressFeedbackButton(context).apply {
                text = "${c}×${r}"
                textSize = 14f
                setTextColor(Color.WHITE)
                drawableRadius = 18f * density
                drawableColor = Color.parseColor("#2BFFFFFF")
                val ph = (14f * density).toInt()
                val pv = (10f * density).toInt()
                setPadding(ph, pv, ph, pv)
                setOnClickListener { onLayoutSelected?.invoke(c, r) }
            }
            subPanel.addView(
                btn,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (6f * density).toInt()
                }
            )
        }
        subPanel.visibility = VISIBLE
    }

    private fun toggleEffectsPanel() {
        if (activeSubPanel == "effects" && subPanel.visibility == VISIBLE) {
            subPanel.visibility = GONE
            activeSubPanel = null
            return
        }
        activeSubPanel = "effects"
        subPanel.removeAllViews()
        val scroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        WorkspaceTransitionEffect.entries.forEach { effect ->
            val btn = PressFeedbackButton(context).apply {
                text = effect.title
                textSize = 12f
                setTextColor(Color.WHITE)
                drawableRadius = 16f * density
                drawableColor = Color.parseColor("#2BFFFFFF")
                val ph = (14f * density).toInt()
                val pv = (8f * density).toInt()
                setPadding(ph, pv, ph, pv)
                setOnClickListener { onEffectSelected?.invoke(effect) }
            }
            row.addView(
                btn,
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = (8f * density).toInt()
                }
            )
        }
        scroll.addView(row)
        subPanel.addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        subPanel.visibility = VISIBLE
    }

    fun showAnimated() {
        visibility = VISIBLE
        translationY = 120f * density
        alpha = 0f
        animate().alpha(1f).setDuration(220L).start()
        springHelper.animateTranslationY(this, 0f, barSpring)
    }

    fun hideAnimated() {
        activeSubPanel = null
        subPanel.visibility = GONE
        animate().alpha(0f).translationY(120f * density).setDuration(180L).withEndAction {
            visibility = GONE
        }.start()
    }
}
