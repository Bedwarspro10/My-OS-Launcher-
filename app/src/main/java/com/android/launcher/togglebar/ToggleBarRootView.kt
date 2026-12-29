package com.android.launcher.togglebar

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.coloros.lockscreen.R
import com.android.launcher.views.PressFeedbackButton
import com.android.launcher3.effects.WorkspaceTransitionEffect
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Exact ColorOS 17 smartphone `ToggleBarRootView` matching:
 * - `res/xml/togglebar_bar_main.xml`: EXACTLY 4 items:
 *   `Widgets`, `Wallpapers & style`, `Layout`, `Home screen settings`
 * - Exact dimens from `res/values/dimens.xml`:
 *   `togglebar_main_ui_list_item_width = 64dp`
 *   `launcher_toggle_bar_main_ui_item_width = 48dp`
 *   `togglebar_main_ui_list_item_title_margin_top = 4dp`
 *   `togglebar_main_ui_list_item_padding_horizontal = 20dp`
 * - Selection action bar mode: `Create folder` (`ic_togglebar_folder`) & `Remove` (`ic_togglebar_remove`)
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
    var onCreateFolderClick: (() -> Unit)? = null
    var onRemoveSelectedClick: (() -> Unit)? = null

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
        val ph = (20f * density).toInt()
        val pv = (8f * density).toInt()
        setPadding(ph, pv, ph, pv)
    }

    private val selectionRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        visibility = GONE
        val pv = (8f * density).toInt()
        setPadding(0, pv, 0, pv)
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
        addView(selectionRow, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        // Exact 4 smartphone items from `res/xml/togglebar_bar_main.xml`
        addCircleItem(mainRow, "Widgets", R.drawable.ic_togglebar_widget_item, 1f) { onWidgetsClick?.invoke() }
        addCircleItem(mainRow, "Wallpapers\n& style", R.drawable.ic_togglebar_wallpaper_item, 1f) { onWallpaperClick?.invoke() }
        addCircleItem(mainRow, "Layout", R.drawable.ic_togglebar_layout_item, 1f) { toggleLayoutPanel() }
        addCircleItem(mainRow, "Home screen\nsettings", R.drawable.ic_togglebar_settings_item, 1f) { onSettingsClick?.invoke() }

        // Multi-select action row (shown when >= 1 icon selected in Edit Mode)
        addCircleItem(selectionRow, "Create folder", R.drawable.ic_togglebar_folder, 0f, marginHorDp = 20f) {
            onCreateFolderClick?.invoke()
        }
        addCircleItem(selectionRow, "Remove", R.drawable.ic_togglebar_remove, 0f, marginHorDp = 20f) {
            onRemoveSelectedClick?.invoke()
        }
    }

    private fun addCircleItem(
        parent: LinearLayout,
        title: String,
        iconRes: Int,
        weight: Float,
        marginHorDp: Float = 0f,
        onClick: () -> Unit
    ) {
        val item = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            isClickable = true
            isFocusable = true
            setOnClickListener {
                springHelper.animateScale(this, 0.9f, ViewSpringAnimationHelper.SpringType(0f, 0.2f)) {
                    springHelper.animateScale(this, 1f, ViewSpringAnimationHelper.SpringType(0f, 0.2f))
                }
                onClick()
            }
        }
        val circleSize = (48f * density).toInt()
        val iconCircle = ImageView(context).apply {
            layoutParams = LayoutParams(circleSize, circleSize)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val pad = (10f * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#593A433C"))
            }
            setImageResource(iconRes)
        }
        val label = TextView(context).apply {
            text = title
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_HORIZONTAL
            maxLines = 2
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (4f * density).toInt()
            }
        }
        item.addView(iconCircle)
        item.addView(label)

        val lp = if (weight > 0f) {
            LayoutParams(0, LayoutParams.WRAP_CONTENT, weight)
        } else {
            LayoutParams((76f * density).toInt(), LayoutParams.WRAP_CONTENT).apply {
                leftMargin = (marginHorDp * density).toInt()
                rightMargin = (marginHorDp * density).toInt()
            }
        }
        parent.addView(item, lp)
    }

    fun setSelectionMode(active: Boolean) {
        if (active) {
            subPanel.visibility = GONE
            activeSubPanel = null
            mainRow.visibility = GONE
            selectionRow.visibility = VISIBLE
        } else {
            selectionRow.visibility = GONE
            mainRow.visibility = VISIBLE
        }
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
                textSize = 13f
                setTextColor(Color.WHITE)
                drawableRadius = 18f * density
                drawableColor = Color.parseColor("#2BFFFFFF")
                val ph = (12f * density).toInt()
                val pv = (8f * density).toInt()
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
        val effectsBtn = PressFeedbackButton(context).apply {
            text = "Effects"
            textSize = 13f
            setTextColor(Color.WHITE)
            drawableRadius = 18f * density
            drawableColor = Color.parseColor("#4D0A84FF")
            val ph = (12f * density).toInt()
            val pv = (8f * density).toInt()
            setPadding(ph, pv, ph, pv)
            setOnClickListener { toggleEffectsPanel() }
        }
        subPanel.addView(effectsBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        subPanel.visibility = VISIBLE
    }

    private fun toggleEffectsPanel() {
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
        setSelectionMode(false)
        animate().alpha(0f).translationY(120f * density).setDuration(180L).withEndAction {
            visibility = GONE
        }.start()
    }
}
