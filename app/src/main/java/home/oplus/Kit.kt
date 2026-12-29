package home.oplus

import com.coloros.lockscreen.R

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.*
import android.view.animation.PathInterpolator
import android.widget.*
import com.airbnb.lottie.LottieAnimationView
import com.airbnb.lottie.LottieDrawable

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun Context.col(id: Int) = getColor(id)
fun Context.round(color: Int, radius: Int) =
    GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
val curve get() = PathInterpolator(0.2f, 0f, 0f, 1f)

/** COUI-style switch with an animated thumb. */
class Toggle(c: Context) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    var on = false
        private set

    fun set(value: Boolean, animate: Boolean) {
        on = value
        val end = if (value) 1f else 0f
        if (!animate) { t = end; invalidate(); return }
        ValueAnimator.ofFloat(t, end).apply {
            duration = 250; interpolator = curve
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(context.dp(44), context.dp(24))

    override fun onDraw(canvas: Canvas) {
        val r = height / 2f
        paint.color = context.col(R.color.track)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, paint)
        paint.color = context.col(R.color.primary); paint.alpha = (255 * t).toInt()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, paint)
        paint.color = -1
        canvas.drawCircle(r + (width - 2 * r) * t, r, r - context.dp(3), paint)
    }
}

fun Context.text(value: CharSequence, size: Float, color: Int = R.color.label): TextView = TextView(this).apply {
    text = value; textSize = size; setTextColor(col(color))
}

fun Context.lottie(raw: Int, loop: Boolean = true): LottieAnimationView = LottieAnimationView(this).apply {
    setFailureListener { android.util.Log.w("OplusSettings", "Lottie failed to load", it) }
    setAnimation(raw)
    scaleType = ImageView.ScaleType.FIT_CENTER
    repeatMode = LottieDrawable.RESTART
    repeatCount = if (loop) LottieDrawable.INFINITE else 0
    playAnimation()
}

/** A rounded preference card. Rows add their own dividers. */
class Card(c: Context) : LinearLayout(c) {
    init { orientation = VERTICAL; background = c.round(c.col(R.color.card), 16); clipToOutline = true }

    fun add(view: View) {
        if (childCount > 0) addView(View(context).apply { setBackgroundColor(context.col(R.color.divider)) },
            LayoutParams(-1, 1).apply { marginStart = context.dp(16); marginEnd = context.dp(16) })
        addView(view, LayoutParams(-1, -2))
    }
}

fun Context.row(title: String, summary: String? = null, end: View? = null, click: (() -> Unit)? = null): LinearLayout =
    LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(52)
        setPadding(dp(16), dp(12), dp(16), dp(12))
        val words = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        words.addView(text(title, 16f))
        if (summary != null) words.addView(text(summary, 12f, R.color.label2).apply { setPadding(0, dp(2), 0, 0) })
        addView(words, LinearLayout.LayoutParams(0, -2, 1f))
        if (end != null) addView(end, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(12) })
        if (click != null) {
            background = RippleDrawable(ColorStateList.valueOf(col(R.color.divider)), null, ColorDrawable(-1))
            setOnClickListener { click() }
        }
    }

/** Value on the right with an anchored popup, like COUIMenuPreference. */
fun Activity.menuRow(title: String, items: List<String>, selected: Int, onPick: (Int) -> Unit): View {
    var current = selected
    val value = text(items[current] + "  ⇅", 14f, R.color.label2)
    return row(title, end = value) {
        lateinit var popup: PopupWindow
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = round(col(R.color.surface_top), 16)
        }
        items.forEachIndexed { i, name ->
            list.addView(text((if (i == current) "✓  " else "     ") + name, 15f,
                if (i == current) R.color.primary else R.color.label).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), 0, dp(16), 0)
                setOnClickListener {
                    current = i; value.text = items[i] + "  ⇅"; popup.dismiss(); onPick(i)
                }
            }, LinearLayout.LayoutParams(-1, dp(48)))
        }
        popup = PopupWindow(list, dp(240), -2, true).apply {
            setBackgroundDrawable(ColorDrawable(0)); elevation = dp(8).toFloat()
            setExitTransition(android.transition.Fade().setDuration(200))
        }
        popup.showAsDropDown(value, value.width - dp(240), 0)
        list.alpha = 0f; list.scaleX = 0.8f; list.scaleY = 0.8f
        list.pivotX = dp(240).toFloat(); list.pivotY = 0f
        list.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(250).setInterpolator(curve).start()
    }
}

/** ColorOS bottom dialog. */
fun Activity.sheet(title: String, message: String?, body: View? = null,
                   positive: String = getString(android.R.string.ok), negative: String? = null,
                   onPositive: () -> Unit = {}): Dialog {
    val dialog = Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        background = round(col(R.color.surface_top), 28); setPadding(dp(24), dp(20), dp(24), dp(12))
    }
    box.addView(text(title, 18f).apply { gravity = Gravity.CENTER; paint.isFakeBoldText = true })
    if (body != null) box.addView(body, LinearLayout.LayoutParams(-1, dp(200)).apply { topMargin = dp(12) })
    if (message != null) box.addView(text(message, 14f, R.color.label2).apply { gravity = Gravity.CENTER },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    fun button(label: String, primary: Boolean, action: () -> Unit) {
        box.addView(text(label, 16f).apply {
            gravity = Gravity.CENTER
            if (primary) { background = round(col(R.color.primary), 22); setTextColor(-1) }
            setOnClickListener { dialog.dismiss(); action() }
        }, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(8) })
    }
    button(positive, true, onPositive)
    if (negative != null) button(negative, false) {}
    dialog.setContentView(ScrollView(this).apply { addView(box) })
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(0)); setGravity(Gravity.BOTTOM)
        setLayout(resources.displayMetrics.widthPixels - dp(24), -2)
        attributes = attributes.apply { y = dp(12); windowAnimations = android.R.style.Animation_InputMethod }
    }
    dialog.show()
    return dialog
}
