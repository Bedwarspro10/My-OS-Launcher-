package com.android.launcher3.anim

import android.view.animation.BaseInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/**
 * Direct Kotlin translation of `com.android.launcher3.anim.OSpringInterpolator`.
 * All formulas and constants (e.g. `3000.0` initial velocity divisor) match the decompiled class.
 */
open class OSpringInterpolator(
    stiffness: Double,
    dampingRatio: Double,
    initialVelocity: Double = 0.0
) : BaseInterpolator() {

    private val unDampedAngularFreq: Double = sqrt(stiffness)
    private val dampingRatio: Double = dampingRatio
    private val initialVel: Double = abs(initialVelocity) / 3000.0
    private val angularFreq: Double
    private val b: Double
    private var finalValue: Float = -1.0f

    init {
        when {
            dampingRatio < 1.0 -> {
                angularFreq = sqrt(1.0 - dampingRatio * dampingRatio) * unDampedAngularFreq
                b = (dampingRatio * unDampedAngularFreq - initialVel) / angularFreq
            }
            dampingRatio.compareTo(1.0) == 0 -> {
                angularFreq = 0.0
                b = -initialVel + unDampedAngularFreq
            }
            else -> {
                angularFreq = 0.0
                b = dampingRatio * unDampedAngularFreq - initialVel
            }
        }
    }

    private fun getOriginInterpolation(input: Float): Float {
        val t = input.toDouble()
        val expTerm = exp(-dampingRatio * unDampedAngularFreq * t)
        val damped = when {
            dampingRatio < 1.0 -> {
                val angle = angularFreq * t
                (sin(angle) * b + cos(angle)) * expTerm
            }
            dampingRatio.compareTo(1.0) == 0 -> {
                exp(-input * unDampedAngularFreq) * (b * t + 1.0)
            }
            else -> {
                val root = sqrt(dampingRatio * dampingRatio - 1.0) * unDampedAngularFreq
                val arg = t * root
                (cosh(arg) * root + sinh(arg) * (dampingRatio * unDampedAngularFreq - initialVel)) * (expTerm / root)
            }
        }
        return (1.0 - damped).toFloat()
    }

    override fun getInterpolation(input: Float): Float {
        if (finalValue == -1.0f) {
            finalValue = getOriginInterpolation(1.0f)
        }
        return if (finalValue != 0f) getOriginInterpolation(input) / finalValue else input
    }
}
