package com.android.launcher3.folder

import android.content.Context
import android.graphics.Color
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.anim.SpringAnimationBuilder
import com.android.launcher3.model.LauncherAppItem
import com.android.launcher3.util.ViewSpringAnimationHelper
import com.android.launcher3.glass.OemLauncherGlassSurfaceView
import android.util.FloatProperty

/**
 * Kotlin port of `com.android.launcher3.folder.FlexibleFolderIcon`.
 *
 * Exact physics values extracted from decompiled ColorOS 17 source:
 * - `FolderExtImplV2.java:538-539`: stiffness = `299.6188f`, dampingRatio = `0.8636f`
 * - `OplusFolderAnimationManager.java`: move spring `mp.l(0.0f, 0.4f)`, alpha spring `mp.l(0.0f, 0.3f)`
 * - Small-folder OEM glass profile is routed through OemLauncherGlassSurfaceView.
 */
class FlexibleFolderIcon @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val springHelper = ViewSpringAnimationHelper()
    private val pressSpring = ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.2f)

    var folderTitle: String = "Folder"
        set(value) {
            field = value
            labelView.text = value
        }

    val items: MutableList<LauncherAppItem> = mutableListOf()
    var onFolderClick: ((FlexibleFolderIcon) -> Unit)? = null

    private val previewContainer = FrameLayout(context).apply {
        val size = (56f * density).toInt()
        // OEM small-folder scene: effect type 2 / scene "small_folder". The view uses the
        // source's folder blend colours and its individual stroke/inner-shadow profile.
        addView(
            OemLauncherGlassSurfaceView(context, profile = OemLauncherGlassSurfaceView.Profile.FOLDER_SMALL),
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        layoutParams = LayoutParams(size, size)
    }

    private val previewGrid = GridLayout(context).apply {
        columnCount = 2
        rowCount = 2
        val pad = (6f * density).toInt()
        setPadding(pad, pad, pad, pad)
    }

    private val labelView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setShadowLayer(4f, 0f, 1.5f, Color.parseColor("#66000000"))
        text = folderTitle
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        previewContainer.addView(
            previewGrid,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        addView(previewContainer)
        addView(
            labelView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (4f * density).toInt()
            }
        )
        setOnClickListener {
            animateExpandPulse()
            onFolderClick?.invoke(this)
        }
    }

    fun setFolderItems(newItems: List<LauncherAppItem>) {
        items.clear()
        items.addAll(newItems)
        previewGrid.removeAllViews()
        val cellSize = (18f * density).toInt()
        val margin = (2f * density).toInt()
        items.take(4).forEach { app ->
            val iv = ImageView(context).apply {
                setImageDrawable(app.icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            val lp = GridLayout.LayoutParams().apply {
                width = cellSize
                height = cellSize
                setMargins(margin, margin, margin, margin)
            }
            previewGrid.addView(iv, lp)
        }
    }

    private fun animateExpandPulse() {
        // Exact `FolderExtImplV2.java:538-539` spring parameters
        val prop = object : FloatProperty<FrameLayout>("folderScale") {
            override fun setValue(view: FrameLayout, value: Float) {
                view.scaleX = value
                view.scaleY = value
            }

            override fun get(view: FrameLayout): Float = view.scaleX
        }
        SpringAnimationBuilder(context)
            .setStartValue(0.92f)
            .setEndValue(1.0f)
            .setStiffness(FOLDER_EXPAND_STIFFNESS)
            .setDampingRatio(FOLDER_EXPAND_DAMPING_RATIO)
            .build(previewContainer, prop)
            .start()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> springHelper.animateScale(previewContainer, 0.9f, pressSpring)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> springHelper.animateScale(previewContainer, 1.0f, pressSpring)
        }
        return super.onTouchEvent(event)
    }

    companion object {
        const val FOLDER_EXPAND_STIFFNESS = 299.6188f
        const val FOLDER_EXPAND_DAMPING_RATIO = 0.8636f
        val FOLDER_MOVE_SPRING = ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.4f)
        val FOLDER_ALPHA_SPRING = ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.3f)
    }
}
