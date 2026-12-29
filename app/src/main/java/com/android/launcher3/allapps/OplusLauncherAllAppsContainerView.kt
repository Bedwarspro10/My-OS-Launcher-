package com.android.launcher3.allapps

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.launcher.views.PressFeedbackButton
import com.android.launcher3.OplusBubbleTextView
import com.android.launcher3.anim.ColorOSInterpolators
import com.android.launcher3.model.AppCategory
import com.android.launcher3.model.LauncherAppItem
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Kotlin port of `com.android.launcher3.allapps.OplusLauncherAllAppsContainerView`
 * mirroring the structure of `res/layout/all_apps.xml`:
 * - solid non-blur background (`all_apps_bg_layer`)
 * - category tab header (`all_apps_category_tab_header`)
 * - 4-column RecyclerView grid (`all_apps_rv_layout`)
 * - bottom search bar (`search_container_all_apps`)
 * - exact ColorOS drawer exit curves (`DRAWER_CONTENT_EXIT_ALPHA`, `DRAWER_CONTENT_EXIT_TRANSITION_Y`).
 */
class OplusLauncherAllAppsContainerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val springHelper = ViewSpringAnimationHelper()
    private val drawerSpring = ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.35f)

    private var allApps: List<LauncherAppItem> = emptyList()
    private var filteredApps: List<LauncherAppItem> = emptyList()
    private var selectedCategory: AppCategory = AppCategory.ALL
    private var searchQuery: String = ""

    var onAppClick: ((LauncherAppItem) -> Unit)? = null
    var onAppLongClick: ((LauncherAppItem, OplusBubbleTextView) -> Unit)? = null
    var onCloseRequested: (() -> Unit)? = null

    private val categoryButtons = mutableMapOf<AppCategory, PressFeedbackButton>()
    private val adapter = AppGridAdapter()

    private val recyclerView = RecyclerView(context).apply {
        layoutManager = GridLayoutManager(context, 4)
        adapter = this@OplusLauncherAllAppsContainerView.adapter
        clipToPadding = false
        setPadding(
            (12f * density).toInt(),
            (12f * density).toInt(),
            (12f * density).toInt(),
            (84f * density).toInt()
        )
    }

    private val searchInput = EditText(context).apply {
        hint = "Search apps"
        setHintTextColor(Color.parseColor("#99FFFFFF"))
        setTextColor(Color.WHITE)
        textSize = 15f
        isSingleLine = true
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 24f * density
            setColor(Color.parseColor("#2BFFFFFF")) // Solid translucent non-blur search bar
        }
        val padH = (20f * density).toInt()
        val padV = (12f * density).toInt()
        setPadding(padH, padV, padH, padV)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString().orEmpty()
                applyFilter()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    init {
        setBackgroundColor(Color.parseColor("#E614161A")) // Non-blur ColorOS dark drawer surface
        isClickable = true
        isFocusable = true

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        // Top bar with close button + category tabs
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                (16f * density).toInt(),
                (44f * density).toInt(),
                (16f * density).toInt(),
                (8f * density).toInt()
            )
        }
        val tabScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val tabRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        AppCategory.entries.forEach { cat ->
            val btn = PressFeedbackButton(context).apply {
                text = cat.title
                textSize = 13f
                setTextColor(Color.WHITE)
                drawableRadius = 18f * density
                val ph = (14f * density).toInt()
                val pv = (6f * density).toInt()
                setPadding(ph, pv, ph, pv)
                setOnClickListener {
                    selectedCategory = cat
                    updateTabStyles()
                    applyFilter()
                }
            }
            categoryButtons[cat] = btn
            tabRow.addView(
                btn,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = (8f * density).toInt() }
            )
        }
        tabScroll.addView(tabRow)
        header.addView(tabScroll, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val closeBtn = PressFeedbackButton(context).apply {
            text = "Close"
            textSize = 13f
            setTextColor(Color.WHITE)
            drawableRadius = 18f * density
            drawableColor = Color.parseColor("#29FFFFFF")
            val ph = (12f * density).toInt()
            val pv = (6f * density).toInt()
            setPadding(ph, pv, ph, pv)
            setOnClickListener { hideDrawer() }
        }
        header.addView(closeBtn)

        content.addView(header)
        content.addView(
            recyclerView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        addView(content)

        // Bottom search container (matches `search_container_all_apps` placement)
        val searchLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            leftMargin = (20f * density).toInt()
            rightMargin = (20f * density).toInt()
            bottomMargin = (24f * density).toInt()
        }
        addView(searchInput, searchLp)

        // Smartphone A-Z Fast Scroller + Popup Bubble (matches `all_apps_fast_scroller_drawer.xml`)
        val popupBubble = android.widget.TextView(context).apply {
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            visibility = GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E60A84FF"))
            }
            val size = (56f * density).toInt()
            layoutParams = LayoutParams(size, size, Gravity.END or Gravity.CENTER_VERTICAL).apply {
                rightMargin = (44f * density).toInt()
            }
        }
        addView(popupBubble)

        val fastScrollBar = OplusFastScrollBar(context).apply {
            onSectionSelected = { letter ->
                popupBubble.text = letter
                popupBubble.visibility = VISIBLE
                val targetIdx = if (letter == "#") 0 else {
                    filteredApps.indexOfFirst { it.label.startsWith(letter, ignoreCase = true) }
                }
                if (targetIdx >= 0) {
                    (recyclerView.layoutManager as? GridLayoutManager)?.scrollToPositionWithOffset(targetIdx, 0)
                }
            }
            onSelectionEnded = {
                popupBubble.visibility = GONE
            }
        }
        addView(
            fastScrollBar,
            LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.CENTER_VERTICAL
            ).apply {
                rightMargin = (4f * density).toInt()
                bottomMargin = (40f * density).toInt()
            }
        )

        updateTabStyles()
    }

    fun setApps(apps: List<LauncherAppItem>) {
        allApps = apps
        applyFilter()
    }

    fun showDrawer() {
        visibility = VISIBLE
        translationY = height.toFloat().coerceAtLeast(1000f) * 0.25f
        alpha = 0f
        animate()
            .alpha(1f)
            .setDuration(240L)
            .setInterpolator(ColorOSInterpolators.COUI_OUT_EASE)
            .start()
        springHelper.animateTranslationY(this, 0f, drawerSpring)
    }

    fun hideDrawer() {
        animate()
            .alpha(0f)
            .setDuration(180L)
            .setInterpolator(ColorOSInterpolators.DRAWER_CONTENT_EXIT_ALPHA)
            .start()
        animate()
            .translationY(height.toFloat().coerceAtLeast(800f) * 0.2f)
            .setDuration(220L)
            .setInterpolator(ColorOSInterpolators.DRAWER_CONTENT_EXIT_TRANSITION_Y)
            .withEndAction {
                visibility = GONE
                searchInput.setText("")
                onCloseRequested?.invoke()
            }
            .start()
    }

    private fun updateTabStyles() {
        categoryButtons.forEach { (cat, btn) ->
            btn.drawableColor = if (cat == selectedCategory) {
                Color.parseColor("#66FFFFFF")
            } else {
                Color.parseColor("#1FFFFFFF")
            }
        }
    }

    private fun applyFilter() {
        val q = searchQuery.trim().lowercase()
        filteredApps = allApps.filter { app ->
            val catOk = selectedCategory == AppCategory.ALL || app.category == selectedCategory
            val qOk = q.isEmpty() || app.label.lowercase().contains(q)
            catOk && qOk
        }
        adapter.notifyDataSetChanged()
    }

    private inner class AppGridAdapter : RecyclerView.Adapter<AppGridAdapter.VH>() {
        inner class VH(val view: OplusBubbleTextView) : RecyclerView.ViewHolder(view)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = OplusBubbleTextView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    (96f * density).toInt()
                )
            }
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = filteredApps[position]
            holder.view.bind(app)
            holder.view.setOnClickListener { onAppClick?.invoke(app) }
            holder.view.setOnLongClickListener {
                onAppLongClick?.invoke(app, holder.view)
                true
            }
        }

        override fun getItemCount(): Int = filteredApps.size
    }
}
