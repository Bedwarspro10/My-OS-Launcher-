package com.android.launcher3.allapps

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.animation.ValueAnimator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.coloros.lockscreen.R
import com.android.launcher3.OplusBubbleTextView
import com.android.launcher3.PhoneDeviceProfile
import com.android.launcher3.anim.ColorOSInterpolators
import com.android.launcher3.model.AppCategory
import com.android.launcher3.model.LauncherAppItem
import com.android.launcher3.glass.OemLauncherGlassSurfaceView
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Upgraded Kotlin port of `com.android.launcher3.allapps.OplusLauncherAllAppsContainerView`
 * matching the exact decompiled ColorOS 17 XMLs:
 * - `all_apps_category_tab_header.xml`: centered `All` | `Categories` pill (`all_apps_tab_selected_text = #000000`,
 *   `all_apps_tab_unselected_text = #FFFFFF`, height `52dp`, marginTop `40dp`) + 3-dot `coui_toolbar_menu_icon_more_normal`
 * - `all_apps_divider.xml`: 1dp `all_apps_divider_gradient` (`#1FFFFFFF`) separating recent/top 8 apps & full A-Z grid
 * - `all_apps_fast_scroller_drawer.xml`: `25dp` A-Z `#` rail
 * - `search_container_all_apps.xml`: `52dp` bottom search pill + circular `ic_main_btn_color_filter` button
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
    private var rows: List<DrawerRow> = emptyList()
    private var showCategoriesMode = false
    private var searchQuery: String = ""
    private lateinit var searchGlassSurface: OemLauncherGlassSurfaceView
    private lateinit var colorFilterGlassSurface: OemLauncherGlassSurfaceView

    var onAppClick: ((LauncherAppItem) -> Unit)? = null
    var onAppLongClick: ((LauncherAppItem, OplusBubbleTextView) -> Unit)? = null
    var onCloseRequested: (() -> Unit)? = null
    var onOpenSettings: (() -> Unit)? = null

    private val adapter = DrawerAdapter()
    private val gridManager = GridLayoutManager(context, PhoneDeviceProfile.NUM_ALL_APPS_COLUMNS).apply {
        spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int = when (rows.getOrNull(position)) {
                is DrawerRow.Divider, is DrawerRow.SectionHeader -> PhoneDeviceProfile.NUM_ALL_APPS_COLUMNS
                else -> 1
            }
        }
    }

    private val recyclerView = RecyclerView(context).apply {
        layoutManager = gridManager
        adapter = this@OplusLauncherAllAppsContainerView.adapter
        clipToPadding = false
        setPadding(
            (12f * density).toInt(),
            (8f * density).toInt(),
            (24f * density).toInt(),
            (92f * density).toInt()
        )
    }

    private val allTabBtn = TextView(context).apply {
        text = "All"
        textSize = 14f
        gravity = Gravity.CENTER
        val ph = (20f * density).toInt()
        val pv = (7f * density).toInt()
        setPadding(ph, pv, ph, pv)
        setOnClickListener {
            showCategoriesMode = false
            updateTabStyles()
            rebuildRows()
        }
    }

    private val categoriesTabBtn = TextView(context).apply {
        text = "Categories"
        textSize = 14f
        gravity = Gravity.CENTER
        val ph = (20f * density).toInt()
        val pv = (7f * density).toInt()
        setPadding(ph, pv, ph, pv)
        setOnClickListener {
            showCategoriesMode = true
            updateTabStyles()
            rebuildRows()
        }
    }

    private val searchInput = EditText(context).apply {
        hint = "Search for an app"
        setHintTextColor(Color.parseColor("#B3FFFFFF"))
        setTextColor(Color.WHITE)
        textSize = 15f
        isSingleLine = true
        background = null
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString().orEmpty()
                rebuildRows()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    init {
        setBackgroundColor(Color.parseColor("#E61C2229")) // Non-blur dark translucent drawer backdrop
        isClickable = true
        isFocusable = true

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top tab header (`all_apps_category_tab_header.xml`: height 52dp, marginTop 40dp)
        val header = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (52f * density).toInt()
            ).apply {
                topMargin = (40f * density).toInt()
            }
        }

        val segmentPill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = (3f * density).toInt()
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 22f * density
                setColor(Color.parseColor("#33FFFFFF"))
            }
            addView(allTabBtn)
            addView(categoriesTabBtn)
        }
        header.addView(
            segmentPill,
            LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )

        val menuBtn = ImageView(context).apply {
            setImageResource(R.drawable.coui_toolbar_menu_icon_more_normal)
            setColorFilter(Color.WHITE)
            val p = (10f * density).toInt()
            setPadding(p, p, p, p)
            setOnClickListener { v ->
                PopupMenu(context, v).apply {
                    menu.add("Home settings").setOnMenuItemClickListener {
                        onOpenSettings?.invoke()
                        true
                    }
                    menu.add("Close drawer").setOnMenuItemClickListener {
                        hideDrawer()
                        true
                    }
                    show()
                }
            }
        }
        header.addView(
            menuBtn,
            LayoutParams((44f * density).toInt(), (44f * density).toInt(), Gravity.END or Gravity.CENTER_VERTICAL).apply {
                rightMargin = (8f * density).toInt()
            }
        )

        content.addView(header)
        content.addView(
            recyclerView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        addView(content)

        // Bottom search row (`search_container_all_apps.xml`: 52dp height + color filter button)
        val searchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        // The OEM search glass is a HighlightStrokeSearchBgView. Its AllAppsBlurUtils profile
        // uses 150px * progress, MIRROR tile mode, then LUMINOSITY + COLOR_DODGE colour filters.
        // This app-owned view samples a downsampled wallpaper blur because the OEM background
        // RenderEffect bridge is a private Oplus API on the target firmware.
        val searchPill = FrameLayout(context).apply {
            background = null
            searchGlassSurface = OemLauncherGlassSurfaceView(context, profile = OemLauncherGlassSurfaceView.Profile.APP_SEARCH).apply {
                setBlurProgress(0f)
            }
            addView(
                searchGlassSurface,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            val searchContent = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val ph = (16f * density).toInt()
                setPadding(ph, 0, ph, 0)
                val searchIcon = ImageView(context).apply {
                    setImageResource(R.drawable.ic_search_black_24)
                    setColorFilter(Color.parseColor("#CCFFFFFF"))
                    layoutParams = LinearLayout.LayoutParams((20f * density).toInt(), (20f * density).toInt()).apply {
                        marginEnd = (10f * density).toInt()
                    }
                }
                addView(searchIcon)
                addView(
                    searchInput,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                )
            }
            addView(searchContent, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        // The collapsed OEM colour-filter main button uses its own 50px content blur path and
        // a 52dp container. The app-side surface retains the source circular geometry and the
        // search material colours while leaving the icon and click target crisp.
        val colorFilterBtn = FrameLayout(context).apply {
            // OEM outer hit area is 52dp; the actual glass disc is 40dp (20dp radius).
            colorFilterGlassSurface = OemLauncherGlassSurfaceView(context, profile = OemLauncherGlassSurfaceView.Profile.COLOR_FILTER_MAIN).apply {
                setCornerRadiusDp(20f)
                setBlurProgress(0f)
            }
            addView(
                colorFilterGlassSurface,
                FrameLayout.LayoutParams((40f * density).toInt(), (40f * density).toInt(), Gravity.CENTER)
            )
            val icon = ImageView(context).apply {
                setImageResource(R.drawable.ic_main_btn_color_filter)
                val p = (8f * density).toInt()
                setPadding(p, p, p, p)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            addView(
                icon,
                FrameLayout.LayoutParams((40f * density).toInt(), (40f * density).toInt(), Gravity.CENTER)
            )
            setOnClickListener {
                // Keep this project's existing All/Categories shortcut behaviour.
                showCategoriesMode = !showCategoriesMode
                updateTabStyles()
                rebuildRows()
            }
        }
        searchRow.addView(searchPill, LinearLayout.LayoutParams(0, (52f * density).toInt(), 1f))
        searchRow.addView(
            colorFilterBtn,
            LinearLayout.LayoutParams((52f * density).toInt(), (52f * density).toInt()).apply {
                leftMargin = (10f * density).toInt()
            }
        )
        addView(
            searchRow,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
                leftMargin = (16f * density).toInt()
                rightMargin = (16f * density).toInt()
                bottomMargin = (22f * density).toInt()
            }
        )

        // Floating letter bubble & right-edge A-Z # fast scroller (`all_apps_fast_scroller_drawer.xml`)
        val popupBubble = TextView(context).apply {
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
                val targetIdx = rows.indexOfFirst { row ->
                    row is DrawerRow.App && (
                        (letter == "#" && !row.item.label.first().isLetter()) ||
                            row.item.label.startsWith(letter, ignoreCase = true)
                        )
                }
                if (targetIdx >= 0) {
                    gridManager.scrollToPositionWithOffset(targetIdx, 0)
                }
            }
            onSelectionEnded = { popupBubble.visibility = GONE }
        }
        addView(
            fastScrollBar,
            LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.CENTER_VERTICAL
            ).apply {
                rightMargin = (2f * density).toInt()
                bottomMargin = (36f * density).toInt()
            }
        )

        updateTabStyles()
    }

    fun setApps(apps: List<LauncherAppItem>) {
        allApps = apps
        rebuildRows()
    }

    fun showDrawer() {
        // Capture the current home/workspace frame while this drawer is still GONE. The OEM
        // background blur samples the live launcher surface behind the search controls.
        val backdropHost = parent as? View
        if (backdropHost != null) {
            searchGlassSurface.refreshBackdropFrom(backdropHost, colorFilterGlassSurface)
        } else {
            searchGlassSurface.refreshBackdrop()
            colorFilterGlassSurface.refreshBackdrop()
        }
        visibility = VISIBLE
        animateGlassProgress(1f)
        translationY = height.toFloat().coerceAtLeast(1000f) * 0.2f
        alpha = 0f
        animate()
            .alpha(1f)
            .setDuration(220L)
            .setInterpolator(ColorOSInterpolators.COUI_OUT_EASE)
            .start()
        springHelper.animateTranslationY(this, 0f, drawerSpring)
    }

    fun hideDrawer() {
        animateGlassProgress(0f)
        animate()
            .alpha(0f)
            .setDuration(180L)
            .setInterpolator(ColorOSInterpolators.DRAWER_CONTENT_EXIT_ALPHA)
            .start()
        animate()
            .translationY(height.toFloat().coerceAtLeast(800f) * 0.18f)
            .setDuration(210L)
            .setInterpolator(ColorOSInterpolators.DRAWER_CONTENT_EXIT_TRANSITION_Y)
            .withEndAction {
                visibility = GONE
                searchInput.setText("")
                onCloseRequested?.invoke()
            }
            .start()
    }

    private fun animateGlassProgress(target: Float) {
        val start = if (target > 0f) 0f else 1f
        ValueAnimator.ofFloat(start, target).apply {
            duration = 220L
            addUpdateListener { animator ->
                val value = animator.animatedValue as Float
                searchGlassSurface.setBlurProgress(value)
                colorFilterGlassSurface.setBlurProgress(value)
            }
            start()
        }
    }

    private fun updateTabStyles() {
        val selectedBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18f * density
            setColor(Color.WHITE)
        }
        if (!showCategoriesMode) {
            allTabBtn.background = selectedBg
            allTabBtn.setTextColor(Color.BLACK)
            categoriesTabBtn.background = null
            categoriesTabBtn.setTextColor(Color.WHITE)
        } else {
            allTabBtn.background = null
            allTabBtn.setTextColor(Color.WHITE)
            categoriesTabBtn.background = selectedBg
            categoriesTabBtn.setTextColor(Color.BLACK)
        }
    }

    private fun rebuildRows() {
        val q = searchQuery.trim().lowercase()
        val filtered = allApps.filter { q.isEmpty() || it.label.lowercase().contains(q) }
        val result = mutableListOf<DrawerRow>()

        if (showCategoriesMode) {
            AppCategory.entries.filter { it != AppCategory.ALL }.forEach { cat ->
                val catApps = filtered.filter { it.category == cat }
                if (catApps.isNotEmpty()) {
                    result.add(DrawerRow.SectionHeader(cat.title))
                    catApps.forEach { result.add(DrawerRow.App(it)) }
                }
            }
            val uncategorized = filtered.filter { it.category == AppCategory.ALL }
            if (uncategorized.isNotEmpty()) {
                result.add(DrawerRow.SectionHeader("Other"))
                uncategorized.forEach { result.add(DrawerRow.App(it)) }
            }
        } else {
            if (q.isEmpty() && filtered.size > 8) {
                // Top 8 suggested/recent apps + exact `all_apps_divider_gradient` line
                filtered.take(8).forEach { result.add(DrawerRow.App(it)) }
                result.add(DrawerRow.Divider)
            }
            filtered.forEach { result.add(DrawerRow.App(it)) }
        }
        rows = result
        adapter.notifyDataSetChanged()
    }

    private sealed class DrawerRow {
        data class App(val item: LauncherAppItem) : DrawerRow()
        data object Divider : DrawerRow()
        data class SectionHeader(val title: String) : DrawerRow()
    }

    private inner class DrawerAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemViewType(position: Int): Int = when (rows[position]) {
            is DrawerRow.App -> 0
            is DrawerRow.Divider -> 1
            is DrawerRow.SectionHeader -> 2
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
            when (viewType) {
                1 -> {
                    val wrap = FrameLayout(parent.context).apply {
                        layoutParams = RecyclerView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            (24f * density).toInt()
                        )
                        val padH = (24f * density).toInt()
                        setPadding(padH, 0, padH, 0)
                        val line = View(parent.context).apply {
                            setBackgroundResource(R.drawable.all_apps_divider_gradient)
                        }
                        addView(line, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (1f * density).toInt(), Gravity.CENTER))
                    }
                    object : RecyclerView.ViewHolder(wrap) {}
                }
                2 -> {
                    val tv = TextView(parent.context).apply {
                        textSize = 13f
                        setTextColor(Color.parseColor("#CCFFFFFF"))
                        layoutParams = RecyclerView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                        setPadding(
                            (12f * density).toInt(),
                            (14f * density).toInt(),
                            (12f * density).toInt(),
                            (6f * density).toInt()
                        )
                    }
                    object : RecyclerView.ViewHolder(tv) {}
                }
                else -> {
                    val v = OplusBubbleTextView(parent.context).apply {
                        layoutParams = RecyclerView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            (PhoneDeviceProfile.ALL_APPS_CELL_HEIGHT_DP * density).toInt()
                        )
                    }
                    object : RecyclerView.ViewHolder(v) {}
                }
            }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = rows[position]) {
                is DrawerRow.App -> {
                    val v = holder.itemView as OplusBubbleTextView
                    v.bind(row.item)
                    v.setOnClickListener { onAppClick?.invoke(row.item) }
                    v.setOnLongClickListener {
                        onAppLongClick?.invoke(row.item, v)
                        true
                    }
                }
                is DrawerRow.SectionHeader -> {
                    (holder.itemView as TextView).text = row.title
                }
                is DrawerRow.Divider -> Unit
            }
        }

        override fun getItemCount(): Int = rows.size
    }
}
