package home.oplus

import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Matrix
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Ported from com.android.launcher.effect.agent.*EffectAgent. */
object Effects {
    val names = listOf("Default", "Roll", "Cube", "Flip", "Card", "Tilt")
    const val ROLL = 1
    private const val SLANT_MAX = 16.7f          // config_slantEffectMaxRotation / 10
    private const val STACK_SCALE = 0.74f
    private val camera = Camera()
    private val matrix = Matrix()
    private val accelerate = AccelerateInterpolator(0.9f)
    private val decelerate = DecelerateInterpolator()

    fun apply(pager: Pager, position: Float, effect: Int) {
        val density = pager.resources.displayMetrics.density
        for (i in 0 until pager.childCount) {
            val v = pager.getChildAt(i)
            reset(v, density)
            // Same sign as PagedView.getScrollProgress: positive = page is left of centre.
            val p = (position - i).coerceIn(-1f, 1f)
            if (p == 0f) continue
            val w = v.width.toFloat()
            when (effect) {
                2 -> { // Cube
                    v.cameraDistance = density * 4200f
                    v.pivotX = if (p > 0) w else 0f
                    v.rotationY = -90f * p
                }
                3 -> { // Flip (RotationEffectAgent)
                    v.cameraDistance = density * 3500f
                    v.alpha = if (abs(p) < 0.5f) 1f else 0f
                    val scale = abs(p) * 0.35f + (1f - abs(p))
                    v.scaleX = scale; v.scaleY = scale
                    v.rotationY = -180f * p
                    v.translationX = p * w
                }
                4 -> { // Card (StackEffectAgent)
                    val t = abs(p.coerceAtMost(0f))
                    val z = (1f - 0.5f / (t + 0.5f)) / (1f - 0.5f / 1.5f)
                    val scale = z * STACK_SCALE + (1f - z)
                    v.translationX = p.coerceAtMost(0f) * w
                    v.scaleX = scale; v.scaleY = scale
                    v.alpha = if (p < 0) accelerate.getInterpolation(1f - abs(p)) else 1f
                }
                5 -> { // Tilt (SlantEffectAgent)
                    val degrees = SLANT_MAX * p
                    v.translationX = offsetForRotation(v.width, degrees, v.height)
                    v.rotationY = degrees
                }
            }
        }
    }

    private fun offsetForRotation(width: Int, degrees: Float, height: Int): Float {
        matrix.reset()
        camera.setLocation(0f, 0f, -8f)   // default; Roll moves it
        camera.save(); camera.rotateY(abs(degrees)); camera.getMatrix(matrix); camera.restore()
        matrix.preTranslate(-width / 2f, -height / 2f)
        matrix.postTranslate(width / 2f, height / 2f)
        val point = floatArrayOf(width.toFloat(), height.toFloat())
        matrix.mapPoints(point)
        return (width - point[0]) * if (degrees > 0) 1f else -1f
    }

    /** CylinderEffectAgent: each page is drawn as vertical strips around a cylinder. */
    fun drawRoll(pager: Pager, canvas: Canvas, columns: Int): Boolean {
        if (pager.width == 0) return false
        val position = pager.scrollX.toFloat() / pager.width
        val left = floor(position).toInt()
        val t = position - left
        if (t < 0.001f || t > 0.999f || left < 0 || left + 1 >= pager.childCount) return false
        val current = if (pager.startPage <= left) left else left + 1
        val other = if (current == left) left + 1 else left
        val direction = if (current == left) -1 else 1
        val progress = abs(position - current).coerceAtMost(1f)
        val expand = when {
            progress < 0.05f -> decelerate.getInterpolation(progress / 0.05f)
            progress < 0.95f -> 1f
            else -> decelerate.getInterpolation((1f - progress) / 0.05f)
        }
        camera.setLocation(0f, 0f, -(pager.height * 2.498f) / 160f)
        val front = pager.getChildAt(current)
        val back = pager.getChildAt(other)
        val save = canvas.save()
        canvas.translate(pager.scrollX.toFloat(), 0f)
        if (1f - progress > 0.5f) {
            face(canvas, back, 1, true, expand, progress, direction, columns)
            face(canvas, front, 0, false, expand, progress, direction, columns)
        } else {
            face(canvas, front, 0, true, expand, progress, direction, columns)
            face(canvas, back, 1, false, expand, progress, direction, columns)
        }
        canvas.restoreToCount(save)
        return true
    }

    private fun face(canvas: Canvas, view: View, face: Int, soften: Boolean, expand: Float,
                     progress: Float, direction: Int, columns: Int) {
        val width = view.width.toFloat()
        val height = view.height.toFloat()
        val radius = width * 0.452f
        val strip = view.width / columns
        val delta = 360f / (columns * 2)
        val backAlpha = expand * if (progress <= 0.1f) 10f * progress else 1f
        val mix = if (soften) expand * 0.025f + 0.975f else expand
        for (n in 0 until columns) {
            val reversed = if (direction != -1) face != 1 else face == 1
            val index = if (reversed) columns - n - 1 else n
            var angle = progress * 180f * direction + ((columns * face + index) + 0.5f) * delta - 90f
            if (angle >= 270f) angle -= 360f else if (angle < -90f) angle += 360f
            val radians = angle * 0.017453292f
            val centre = (index + 0.5f) * strip
            val depth = (1f - cos(radians)) * radius
            val shift = mix * (sin(radians) * radius + width * 0.5f - centre) * mix
            val turn = angle % 360f
            val alpha = if (turn <= 90f || turn > 270f) 255 else (150f * backAlpha).toInt()

            matrix.reset()
            camera.save()
            camera.translate(0f, 0f, depth * mix)
            camera.rotateY(angle * mix)
            camera.getMatrix(matrix)
            camera.restore()
            matrix.preTranslate(-centre, -height * 0.5f)
            matrix.postTranslate(centre + shift, height * 0.5f)

            val layer = canvas.saveLayerAlpha(-width, -height, width * 2, height * 2, alpha)
            canvas.concat(matrix)
            canvas.clipRect((strip * index).toFloat(), 0f, (strip * (index + 1)).toFloat(), height)
            view.draw(canvas)
            canvas.restoreToCount(layer)
        }
    }

    private fun reset(v: View, density: Float) {
        v.cameraDistance = density * 1280f
        v.pivotX = v.width / 2f; v.pivotY = v.height / 2f
        v.rotationY = 0f; v.translationX = 0f
        v.scaleX = 1f; v.scaleY = 1f; v.alpha = 1f
    }
}
