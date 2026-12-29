package com.android.launcher3.anim

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.util.FloatProperty
import android.view.Display
import android.view.WindowManager
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Direct Kotlin translation of `com.android.launcher3.anim.SpringAnimationBuilder`.
 * Defaults preserved identically:
 * - `mStiffness = 1500.0f`
 * - `mDampingRatio = 0.5f`
 * - `mMinVisibleChange = 1.0f`
 * - `mValueThreshold = mMinVisibleChange * 0.65f`
 */
class SpringAnimationBuilder(private val context: Context) {

    private var a = 0.0
    private var b = 0.0
    private var beta = 0.0
    private var gamma = 0.0
    private var va = 0.0
    private var vb = 0.0
    private var valueThreshold = 0.0
    private var velocityThreshold = 0.0

    private var startValue = 0.0f
    private var endValue = 0.0f
    private var velocity = 0.0f
    private var stiffness = 1500.0f
    private var dampingRatio = 0.5f
    private var minVisibleChange = 1.0f
    private var durationSeconds = 0.0f

    fun setStartValue(value: Float) = apply { startValue = value }
    fun setEndValue(value: Float) = apply { endValue = value }
    fun setStartVelocity(value: Float) = apply { velocity = value }

    fun setStiffness(value: Float) = apply {
        require(value > 0.0f) { "Spring stiffness constant must be positive." }
        stiffness = value
    }

    fun setDampingRatio(value: Float) = apply {
        require(value > 0.0f && value < 1.0f) { "Damping ratio must be between 0 and 1" }
        dampingRatio = value
    }

    fun setMinimumVisibleChange(value: Float) = apply {
        require(value > 0.0f) { "Minimum visible change must be positive." }
        minVisibleChange = value
    }

    fun setValues(vararg values: Float) = apply {
        if (values.size <= 1) {
            endValue = values[0]
        } else {
            startValue = values[0]
            endValue = values[values.lastIndex]
        }
    }

    private fun singleFrameMs(): Int {
        val rate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { context.display?.refreshRate }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.refreshRate
        } ?: Display.DEFAULT_DISPLAY.let { 60f }
        return if (rate > 0f) (1000f / rate).toInt().coerceAtLeast(1) else 16
    }

    fun computeParams(): SpringAnimationBuilder = apply {
        val frameMs = singleFrameMs()
        val wn = sqrt(stiffness.toDouble())
        val damped = sqrt(1.0f - dampingRatio * dampingRatio) * wn
        val bVal = dampingRatio * 2.0f * wn

        beta = bVal
        gamma = damped
        val startOffset = (startValue - endValue).toDouble()
        a = startOffset
        val bDot = bVal * startOffset
        val bCoeff = (velocity.toDouble() / damped) + (bDot / (damped * 2.0))
        b = bCoeff
        va = (bDot / 2.0) - (bCoeff * damped)
        vb = ((bVal * bCoeff) / 2.0) + (damped * startOffset)

        val vThresh = minVisibleChange * 0.65
        valueThreshold = vThresh
        val frameD = frameMs.toDouble()
        velocityThreshold = (vThresh * 1000.0) / frameD

        var t = atan2(-startOffset, bCoeff) / gamma
        val halfPeriod = PI / gamma
        while (true) {
            if (t >= 0.0) {
                val env = E.pow((-beta * t) / 2.0)
                val angle = gamma * t
                if (abs((sin(angle) * vb + cos(angle) * va) * env) < velocityThreshold) {
                    break
                }
            }
            t += halfPeriod
        }

        var low = max(0.0, t - halfPeriod / 2.0)
        val eps = frameD / 2000.0
        while (t - low >= eps) {
            val mid = (low + t) / 2.0
            val env = E.pow((-beta * mid) / 2.0)
            val angle = gamma * mid
            val posOk = abs((sin(angle) * b + cos(angle) * a) * env) < valueThreshold
            val velOk = abs((sin(angle) * vb + cos(angle) * va) * env) < velocityThreshold
            if (posOk && velOk) {
                t = mid
            } else {
                low = mid
            }
        }
        durationSeconds = t.toFloat()
    }

    fun getDurationMs(): Long = (durationSeconds.toDouble() * 1000.0).toLong()

    fun getInterpolatedValue(fraction: Float): Float {
        val t = durationSeconds * fraction
        val env = E.pow((-beta * t) / 2.0)
        val angle = t * gamma
        return ((sin(angle) * b + cos(angle) * a) * env).toFloat() + endValue
    }

    fun <T> build(target: T, property: FloatProperty<T>): ValueAnimator {
        computeParams()
        val animator = ValueAnimator.ofFloat(0.0f, 1.0f)
        animator.duration = getDurationMs()
        animator.interpolator = ColorOSInterpolators.LINEAR
        animator.addUpdateListener { va ->
            property.set(target, getInterpolatedValue(va.animatedValue as Float))
        }
        var cancelled = false
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (!cancelled) {
                    property.set(target, endValue)
                }
            }
        })
        return animator
    }
}
