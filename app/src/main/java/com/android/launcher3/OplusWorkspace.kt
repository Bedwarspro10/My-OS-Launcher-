package com.android.launcher3

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.android.launcher.pageindicators.OplusPageIndicator
import com.android.launcher3.effects.WorkspaceTransitionEffect
import com.android.launcher3.folder.FlexibleFolderIcon
import com.android.launcher3.model.LauncherAppItem
import com.android.launcher3.util.ViewSpringAnimationHelper
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Kotlin port of `com.android.launcher3.OplusWorkspace`.
 *
 * Preserves ColorOS 17 smartphone-only metrics (`PhoneDeviceProfile`),
 * 6 page transition effects (`workspace_effcet.xml`), stretch overscroll spring
 * (`OplusDragLayer.java:1279`: `mp.c(0.5f, 0.4f)`), and live `OplusPageIndicator` morphing.
 */
class OplusWorkspace @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : HorizontalScrollView(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val springHelper = ViewSpringAnimationHelper()
    private val stretchSpring = ViewSpringAnimationHelper.SpringType(bounce = 0.4f, response = 0.5f)

    private val pagesContainer = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        clipChildren = false
        clipToPadding = false
    }

    var pageIndicator: OplusPageIndicator? = null
    var columns: Int = PhoneDeviceProfile.NUM_COLUMNS
    var rows: Int = PhoneDeviceProfile.NUM_ROWS
    var transitionEffect: WorkspaceTransitionEffect = WorkspaceTransitionEffect.DEFAULT
        set(value) {
            field = value
            applyPageTransforms(scrollX)
        }
    var currentPage: Int = 0
        private set
    val totalPages: Int
        get() = pageCount

    var isEditMode: Boolean = false
        set(value) {
            field = value
            if (!value) selectedKeys.clear()
            refreshEditBadges()
            onSelectionChanged?.invoke(selectedKeys.size)
        }
    val selectedKeys: MutableSet<String> = mutableSetOf()
    var onSelectionChanged: ((count: Int) -> Unit)? = null

    var onAppClick: ((LauncherAppItem) -> Unit)? = null
    var onAppLongClick: ((LauncherAppItem, OplusBubbleTextView) -> Unit)? = null
    var onFolderClick: ((FlexibleFolderIcon) -> Unit)? = null
    var onSwipeUpDrawer: (() -> Unit)? = null
    var onSwipeDownNotify: (() -> Unit)? = null
    var onLongPressEmpty: (() -> Unit)? = null

    private var downX = 0f
    private var downY = 0f
    private var velocityTracker: VelocityTracker? = null
    private var pageCount = 1

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        clipChildren = false
        clipToPadding = false
        addView(pagesContainer, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }

    fun bindPages(
        apps: List<LauncherAppItem>,
        folders: List<Pair<String, List<LauncherAppItem>>> = emptyList()
    ) {
        pagesContainer.removeAllViews()
        val pageWidth = resources.displayMetrics.widthPixels
        val perPage = (columns * rows).coerceAtLeast(1)

        val entries: MutableList<Any> = mutableListOf()
        entries.addAll(folders)
        entries.addAll(apps)

        val pages = entries.chunked(perPage).ifEmpty { listOf(emptyList()) }
        pageCount = pages.size
        pageIndicator?.numPages = pageCount
        pageIndicator?.currentPage = currentPage.coerceIn(0, pageCount - 1)

        val padH = (16f * density).toInt()
        val padTop = (20f * density).toInt()
        val padBottom = (12f * density).toInt()

        pages.forEach { pageEntries ->
            val grid = GridLayout(context).apply {
                columnCount = columns
                rowCount = rows
                setPadding(padH, padTop, padH, padBottom)
                clipChildren = false
                clipToPadding = false
            }
            pageEntries.forEachIndexed { idx, entry ->
                val lp = GridLayout.LayoutParams(
                    GridLayout.spec(idx / columns, 1f),
                    GridLayout.spec(idx % columns, 1f)
                ).apply {
                    width = 0
                    height = 0
                    setGravity(Gravity.CENTER)
                }
                when (entry) {
                    is Pair<*, *> -> {
                        @Suppress("UNCHECKED_CAST")
                        val pair = entry as Pair<String, List<LauncherAppItem>>
                        val (title, fItems) = pair
                        val folderIcon = FlexibleFolderIcon(context).apply {
                            folderTitle = title
                            setFolderItems(fItems)
                            this.onFolderClick = { this@OplusWorkspace.onFolderClick?.invoke(it) }
                        }
                        grid.addView(folderIcon, lp)
                    }
                    is LauncherAppItem -> {
                        val icon = OplusBubbleTextView(context).apply {
                            bind(entry)
                            this.isEditMode = this@OplusWorkspace.isEditMode
                            this.isItemSelected = entry.uniqueKey in selectedKeys
                            setOnClickListener {
                                if (this@OplusWorkspace.isEditMode) {
                                    if (!selectedKeys.add(entry.uniqueKey)) {
                                        selectedKeys.remove(entry.uniqueKey)
                                    }
                                    this.isItemSelected = entry.uniqueKey in selectedKeys
                                    onSelectionChanged?.invoke(selectedKeys.size)
                                } else {
                                    onAppClick?.invoke(entry)
                                }
                            }
                            setOnLongClickListener {
                                onAppLongClick?.invoke(entry, this)
                                true
                            }
                        }
                        grid.addView(icon, lp)
                    }
                }
            }
            pagesContainer.addView(
                grid,
                LinearLayout.LayoutParams(pageWidth, LinearLayout.LayoutParams.MATCH_PARENT)
            )
        }
    }

    fun clearSelection() {
        selectedKeys.clear()
        refreshEditBadges()
        onSelectionChanged?.invoke(0)
    }

    private fun refreshEditBadges() {
        for (p in 0 until pagesContainer.childCount) {
            val grid = pagesContainer.getChildAt(p) as? GridLayout ?: continue
            for (c in 0 until grid.childCount) {
                val bubble = grid.getChildAt(c) as? OplusBubbleTextView ?: continue
                bubble.isEditMode = isEditMode
                bubble.isItemSelected = bubble.item?.uniqueKey in selectedKeys
            }
        }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        val w = width.coerceAtLeast(1)
        pageIndicator?.scrollProgress = l.toFloat() / w.toFloat()
        applyPageTransforms(l)
    }

    private fun applyPageTransforms(scrollPos: Int) {
        val w = width.toFloat().coerceAtLeast(1f)
        for (i in 0 until pagesContainer.childCount) {
            val child = pagesContainer.getChildAt(i)
            val position = (i * w - scrollPos) / w
            transitionEffect.applyTransform(child, position)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (abs(dy) > touchSlop && abs(dy) > abs(dx) * 1.4f) {
                    if (dy < -touchSlop) {
                        onSwipeUpDrawer?.invoke()
                        return true
                    } else if (dy > touchSlop) {
                        onSwipeDownNotify?.invoke()
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.recycle()
                velocityTracker = null
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            val w = width.coerceAtLeast(1)
            val targetPage = (scrollX.toFloat() / w.toFloat()).roundToInt().coerceIn(0, pageCount - 1)
            snapToPage(targetPage)
            // Restore edge stretch with exact OplusDragLayer spring (response=0.5f, bounce=0.4f)
            springHelper.animateProperty(
                this,
                "scaleX",
                androidx.dynamicanimation.animation.DynamicAnimation.SCALE_X,
                1.0f,
                stretchSpring
            )
            return true
        }
        return super.onTouchEvent(ev)
    }

    fun snapToPage(page: Int) {
        currentPage = page.coerceIn(0, pageCount - 1)
        val w = width.coerceAtLeast(1)
        smoothScrollTo(currentPage * w, 0)
        pageIndicator?.currentPage = currentPage
    }
}
