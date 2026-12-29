package com.android.launcher3.anim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Direct Kotlin translation of ColorOS 17 spring physics solver
 * Decompiled source: `defpackage/lp1.java` and `defpackage/mp.java`.
 *
 * Formulas preserved identically:
 * - `bounce` -> `dampingRatio = 1.0f - bounce`
 * - `response` -> `stiffness = (2π / response)²` (defaults `response = 1.0f` when `0.0f`)
 * - default `stiffness = 1500.0`, default `dampingRatio = 0.5`
 */
class ColorOSSpringForce(
    stiffness: Double = DEFAULT_STIFFNESS,
    dampingRatio: Double = DEFAULT_DAMPING_RATIO
) {
    var naturalFreq: Double = sqrt(stiffness)
        private set
    var dampingRatio: Double = dampingRatio
        private set
    var finalPosition: Double = Double.MAX_VALUE
    var undampedPeriod: Float = 0f
        private set

    private var initialized: Boolean = false
    private var gammaPlus: Double = 0.0
    private var gammaMinus: Double = 0.0
    private var dampedFreq: Double = 0.0

    data class MassState(var value: Float = 0f, var velocity: Float = 0f)

    private val massState = MassState()

    /** Mirrors `lp1.a(float bounce)` */
    fun setBounce(bounce: Float): ColorOSSpringForce = apply {
        val damping = 1.0f - bounce
        require(damping >= 0.0f) { "Damping ratio must be non-negative" }
        setDampingRatio(damping)
    }

    /** Mirrors `lp1.b(float dampingRatio)` */
    fun setDampingRatio(damping: Float): ColorOSSpringForce = apply {
        require(damping >= 0.0f) { "Damping ratio must be non-negative" }
        dampingRatio = damping.toDouble()
        initialized = false
    }

    /** Mirrors `lp1.c(float response)` */
    fun setResponse(response: Float): ColorOSSpringForce = apply {
        val safeResponse = if (response == 0.0f) 1.0f else response
        val stiffness = ((2.0 * PI) / safeResponse.toDouble()).pow(2.0).toFloat()
        require(stiffness > 0.0f) { "Spring stiffness constant must be positive." }
        setStiffness(stiffness)
    }

    /** Mirrors `lp1.d(float stiffness)` */
    fun setStiffness(stiffness: Float): ColorOSSpringForce = apply {
        require(stiffness > 0.0f) { "Spring stiffness constant must be positive." }
        val s = stiffness.toDouble()
        naturalFreq = sqrt(s)
        undampedPeriod = ((2.0 * PI) / sqrt(s)).toFloat()
        initialized = false
    }

    private fun initIfNeeded() {
        if (initialized) return
        check(finalPosition != Double.MAX_VALUE) {
            "Error: Final position of the spring must be set before the animation starts"
        }
        val z = dampingRatio
        val wn = naturalFreq
        when {
            z > 1.0 -> {
                val root = sqrt(z * z - 1.0) * wn
                gammaPlus = -z * wn + root
                gammaMinus = -z * wn - root
            }
            z >= 0.0 && z < 1.0 -> {
                dampedFreq = sqrt(1.0 - z * z) * wn
            }
        }
        initialized = true
    }

    /** Mirrors `lp1.e(double lastDisplacement, double lastVelocity, long timeElapsedMs)` */
    fun updateValues(lastDisplacement: Double, lastVelocity: Double, timeElapsedMs: Long): MassState {
        initIfNeeded()
        val deltaT = timeElapsedMs / 1000.0
        val disp = lastDisplacement - finalPosition
        val z = dampingRatio
        val wn = naturalFreq

        val displacement: Double
        val currentVelocity: Double
        when {
            z > 1.0 -> {
                val coeffA = disp - (gammaMinus * disp - lastVelocity) / (gammaMinus - gammaPlus)
                val coeffB = (gammaMinus * disp - lastVelocity) / (gammaMinus - gammaPlus)
                val expMinus = exp(gammaMinus * deltaT)
                val expPlus = exp(gammaPlus * deltaT)
                displacement = coeffA * expMinus + coeffB * expPlus
                currentVelocity = coeffA * gammaMinus * expMinus + coeffB * gammaPlus * expPlus
            }
            z == 1.0 -> {
                val coeffB = lastVelocity + wn * disp
                val n = disp + coeffB * deltaT
                val e = exp(-wn * deltaT)
                displacement = n * e
                currentVelocity = n * e * -wn + coeffB * e
            }
            else -> {
                val cosCoeff = disp
                val sinCoeff = (z * wn * disp + lastVelocity) / dampedFreq
                val e = exp(-z * wn * deltaT)
                val cosTerm = cos(dampedFreq * deltaT)
                val sinTerm = sin(dampedFreq * deltaT)
                displacement = e * (cosCoeff * cosTerm + sinCoeff * sinTerm)
                currentVelocity = displacement * -wn * z + e * (
                    -dampedFreq * cosCoeff * sinTerm + dampedFreq * sinCoeff * cosTerm
                )
            }
        }
        massState.value = (displacement + finalPosition).toFloat()
        massState.velocity = currentVelocity.toFloat()
        return massState
    }

    companion object {
        const val DEFAULT_STIFFNESS = 1500.0
        const val DEFAULT_DAMPING_RATIO = 0.5

        /** Mirrors `mp.c(response, bounce)` */
        @JvmStatic
        fun fromResponseBounce(response: Float, bounce: Float): ColorOSSpringForce =
            ColorOSSpringForce().setResponse(response).setBounce(bounce)

        /** Mirrors `mp.l(bounce, response)` */
        @JvmStatic
        fun fromBounceResponse(bounce: Float, response: Float): ColorOSSpringForce =
            ColorOSSpringForce().setBounce(bounce).setResponse(response)
    }

    /** Exact ColorOS 17 Spring presets extracted from decompiled sources */
    object Presets {
        /** `PressFeedbackButton.java:137` — `mp.c(0.2f, 0.0f)` */
        fun pressFeedbackButton() = fromResponseBounce(response = 0.2f, bounce = 0.0f)

        /** `PressFeedbackButton.java` `crossFadeTextChange` — response `0.15f`, bounce `0.0f` */
        fun pressFeedbackTextFade() = fromResponseBounce(response = 0.15f, bounce = 0.0f)

        /** `OplusDragLayer.java:1279` — `mp.c(0.5f, 0.4f)` */
        fun dragLayerStretch() = fromResponseBounce(response = 0.5f, bounce = 0.4f)

        /** `FolderExtImplV2.java:538-539` — stiffness `299.6188f`, dampingRatio `0.8636f` */
        fun folderExpand() = ColorOSSpringForce(
            stiffness = 299.6188,
            dampingRatio = 0.8636
        )

        /** `OplusFolderAnimationManager.java:1237` — `mp.l(0.0f, 0.4f)` */
        fun folderItemMove() = fromBounceResponse(bounce = 0.0f, response = 0.4f)

        /** `OplusFolderAnimationManager.java:1719` — `mp.l(0.0f, 0.3f)` */
        fun folderItemAlpha() = fromBounceResponse(bounce = 0.0f, response = 0.3f)

        /** Check if settled within tolerance */
        fun isAtEquilibrium(value: Float, target: Float, velocity: Float, valueThreshold: Float = 0.001f): Boolean =
            abs(value - target) < valueThreshold && abs(velocity) < valueThreshold * 62.5f
    }
}
