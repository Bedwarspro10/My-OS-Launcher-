package home.oplus

import android.content.Context
import android.graphics.*
import android.view.View

/** OEM values: 6dp dots, 6dp gap, #FFFFFFFF selected, #4DFFFFFF unselected. */
class Dots(c: Context) : View(c) {
    var count = 1
        set(v) { field = v; invalidate() }
    var position = 0f
        set(v) { field = v; invalidate() }
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val size = 6 * d
        val step = 12 * d
        val start = (width - (count - 1) * step) / 2
        for (i in 0 until count) {
            paint.color = 0x4DFFFFFF
            canvas.drawCircle(start + i * step, height / 2f, size / 2, paint)
        }
        paint.color = Color.WHITE
        canvas.drawCircle(start + position * step, height / 2f, size / 2, paint)
    }
}
