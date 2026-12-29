package com.android.launcher3.util

import android.util.ArrayMap
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.PI
import kotlin.math.pow

/**
 * Direct Kotlin translation of `com.android.launcher3.util.ViewSpringAnimationHelper`.
 * Preserves the exact `SpringType(bounce, response)` model and conversion formulas from `lp1.java`.
 */
class ViewSpringAnimationHelper {

    data class SpringType(
        val bounce: Float,
        val response: Float
    ) {
        fun toSpringForce(): SpringForce = SpringForce().apply {
            val safeResponse = if (response == 0f) 1f else response
            stiffness = ((2.0 * PI) / safeResponse.toDouble()).pow(2.0).toFloat()
            dampingRatio = (1.0f - bounce).coerceAtLeast(0f)
        }
    }

    private val animCache = ArrayMap<View, MutableMap<String, SpringAnimation>>()

    fun animateProperty(
        view: View,
        key: String,
        property: FloatPropertyCompat<View>,
        finalPosition: Float,
        springType: SpringType,
        startVelocity: Float? = null,
        minVisibleChange: Float? = null,
        onEnd: ((canceled: Boolean) -> Unit)? = null
    ): SpringAnimation {
        val map = animCache.getOrPut(view) { mutableMapOf() }
        val anim = map.getOrPut(key) {
            SpringAnimation(view, property).apply {
                this.spring = springType.toSpringForce()
            }
        }
        anim.spring = springType.toSpringForce()
        startVelocity?.let { anim.setStartVelocity(it) }
        minVisibleChange?.let { anim.minimumVisibleChange = it }
        onEnd?.let { cb ->
            anim.addEndListener { _, canceled, _, _ -> cb(canceled) }
        }
        anim.animateToFinalPosition(finalPosition)
        return anim
    }

    fun animateScale(
        view: View,
        targetScale: Float,
        springType: SpringType = SpringType(bounce = 0.0f, response = 0.2f),
        onEnd: ((canceled: Boolean) -> Unit)? = null
    ) {
        animateProperty(view, "scaleX", DynamicAnimation.SCALE_X, targetScale, springType, onEnd = onEnd)
        animateProperty(view, "scaleY", DynamicAnimation.SCALE_Y, targetScale, springType)
    }

    fun animateTranslationY(
        view: View,
        targetY: Float,
        springType: SpringType = SpringType(bounce = 0.0f, response = 0.4f),
        startVelocity: Float? = null
    ) {
        animateProperty(view, "translationY", DynamicAnimation.TRANSLATION_Y, targetY, springType, startVelocity)
    }

    fun cancel(view: View) {
        animCache[view]?.values?.forEach { it.cancel() }
    }

    fun clearAll() {
        animCache.values.forEach { map -> map.values.forEach { it.cancel() } }
        animCache.clear()
    }
}
