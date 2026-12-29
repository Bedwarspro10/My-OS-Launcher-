package home.oplus

import android.content.Context
import android.view.*
import android.widget.OverScroller
import kotlin.math.abs
import kotlin.math.roundToInt

/** Horizontal paging. Snap physics are approximated, not the OEM's. */
class Pager(c: Context) : ViewGroup(c) {
    var onScroll: (Float) -> Unit = {}
    var onLongPressEmpty: () -> Unit = {}
    private val scroller = OverScroller(c)
    private val slop = ViewConfiguration.get(c).scaledTouchSlop
    private var downX = 0f
    private var lastX = 0f
    var startPage = 0
        private set
    var effect = 0
    var columns = 4

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        if (effect != Effects.ROLL || !Effects.drawRoll(this, canvas, columns)) super.dispatchDraw(canvas)
    }
    private var velocity: VelocityTracker? = null
    private val detector = GestureDetector(c, object : GestureDetector.SimpleOnGestureListener() {
        override fun onLongPress(e: MotionEvent) = onLongPressEmpty()
    })

    override fun onMeasure(w: Int, h: Int) {
        super.onMeasure(w, h)
        for (i in 0 until childCount) getChildAt(i).measure(
            MeasureSpec.makeMeasureSpec(measuredWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) getChildAt(i).layout(i * width, 0, (i + 1) * width, height)
    }

    private fun track(e: MotionEvent) {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            scroller.abortAnimation()
            downX = e.x; lastX = e.x
            startPage = if (width > 0) (scrollX.toFloat() / width).roundToInt() else 0
            velocity?.recycle(); velocity = VelocityTracker.obtain()
        }
        velocity?.addMovement(e)
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        track(e)
        return e.actionMasked == MotionEvent.ACTION_MOVE && abs(e.x - downX) > slop
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        track(e)
        detector.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val max = (childCount - 1).coerceAtLeast(0) * width
                scrollTo((scrollX + lastX - e.x).toInt().coerceIn(0, max), 0)
                lastX = e.x
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                velocity?.computeCurrentVelocity(1000)
                val v = velocity?.xVelocity ?: 0f
                var page = (scrollX.toFloat() / width.coerceAtLeast(1)).roundToInt()
                if (abs(v) > 800) page = startPage + if (v < 0) 1 else -1
                snapTo(page)
            }
        }
        return true
    }

    fun snapTo(page: Int) {
        val target = page.coerceIn(0, (childCount - 1).coerceAtLeast(0)) * width
        scroller.startScroll(scrollX, 0, target - scrollX, 0, 350)
        postInvalidateOnAnimation()
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) { scrollTo(scroller.currX, 0); postInvalidateOnAnimation() }
    }

    override fun onScrollChanged(l: Int, t: Int, ol: Int, ot: Int) {
        if (width > 0) onScroll(l.toFloat() / width)
    }
}
