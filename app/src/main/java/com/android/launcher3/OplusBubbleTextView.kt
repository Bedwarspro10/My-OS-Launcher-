package com.android.launcher3

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.icons.ColorOSIconShape
import com.android.launcher3.model.LauncherAppItem
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Upgraded Kotlin port of `com.android.launcher3.OplusBubbleTextView`.
 * - Exact ColorOS 17 hyperelliptical squircle icon masking (`ColorOSIconShape`)
 * - Exact phone metrics (`PhoneDeviceProfile`: 56dp icon, 12sp label, 4dp drawable padding)
 * - Edit-mode circular selection badge (top-right corner: grey circle / blue checkmark)
 * - Spring press feedback (`mp.c(0.2f, 0.0f)`)
 */
class OplusBubbleTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val springHelper = ViewSpringAnimationHelper()
    private val pressSpring = ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.2f)

    private val iconContainer = FrameLayout(context).apply {
        clipChildren = false
        clipToPadding = false
    }

    val iconView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    private val checkBadge = CheckBadgeView(context).apply {
        visibility = GONE
    }

    val labelView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, PhoneDeviceProfile.ICON_TEXT_SIZE_SP)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        setShadowLayer(4f, 0f, 1.5f, Color.parseColor("#80000000"))
    }

    var item: LauncherAppItem? = null
        private set

    var showLabel: Boolean = true
        set(value) {
            field = value
            labelView.visibility = if (value) VISIBLE else GONE
        }

    var iconSizePx: Int = (PhoneDeviceProfile.ICON_IMAGE_SIZE_DP * density).toInt()
        set(value) {
            field = value
            val lp = iconContainer.layoutParams as LayoutParams
            lp.width = value
            lp.height = value
            iconContainer.layoutParams = lp
        }

    var isEditMode: Boolean = false
        set(value) {
            field = value
            checkBadge.visibility = if (value) VISIBLE else GONE
        }

    var isItemSelected: Boolean = false
        set(value) {
            field = value
            checkBadge.checked = value
            checkBadge.invalidate()
        }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        clipChildren = false
        clipToPadding = false
        val padH = (PhoneDeviceProfile.GRID_CELL_PADDING_DP * density).toInt()
        setPadding(padH, (4f * density).toInt(), padH, (2f * density).toInt())

        iconContainer.addView(
            iconView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        val badgeSize = (20f * density).toInt()
        iconContainer.addView(
            checkBadge,
            FrameLayout.LayoutParams(badgeSize, badgeSize, Gravity.TOP or Gravity.END).apply {
                topMargin = (-4f * density).toInt()
                rightMargin = (-4f * density).toInt()
            }
        )

        addView(iconContainer, LayoutParams(iconSizePx, iconSizePx))
        addView(
            labelView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (PhoneDeviceProfile.ICON_DRAWABLE_PADDING_DP * density).toInt()
            }
        )
    }

    fun bind(appItem: LauncherAppItem) {
        item = appItem
        val masked = ColorOSIconShape.maskToSquircle(context, appItem.icon, iconSizePx)
        iconView.setImageDrawable(masked)
        labelView.text = appItem.label
    }

    fun bindRaw(label: CharSequence, icon: Drawable?) {
        labelView.text = label
        iconView.setImageDrawable(ColorOSIconShape.maskToSquircle(context, icon, iconSizePx))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> springHelper.animateScale(this, 0.9f, pressSpring)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> springHelper.animateScale(this, 1.0f, pressSpring)
        }
        return super.onTouchEvent(event)
    }

    private class CheckBadgeView(context: Context) : View(context) {
        var checked: Boolean = false
        private val density = resources.displayMetrics.density
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = (width / 2f) - density
            fillPaint.color = if (checked) {
                Color.parseColor("#FF0A84FF")
            } else {
                Color.parseColor("#8C8E9399")
            }
            canvas.drawCircle(cx, cy, r, fillPaint)
            if (checked) {
                val p = android.graphics.Path().apply {
                    moveTo(cx - r * 0.42f, cy + r * 0.02f)
                    lineTo(cx - r * 0.1f, cy + r * 0.34f)
                    lineTo(cx + r * 0.42f, cy - r * 0.28f)
                }
                canvas.drawPath(p, checkPaint)
            }
        }
    }
}
