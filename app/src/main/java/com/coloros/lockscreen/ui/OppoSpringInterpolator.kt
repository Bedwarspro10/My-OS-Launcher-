package com.coloros.lockscreen.ui

import android.view.animation.Interpolator
import androidx.compose.animation.core.Easing
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/**
 * 1:1 port of OPPO's `v1.i` (KeyguardPersonalityClocks.apk), the spring-curve Interpolator behind
 * AnimationController.COMMON/DEPTH/MASK_INTERPOLATOR, BaseAnimController.INTERPOLATOR,
 * UNLOCK_ANIM_INTERPOLATOR and AnimHelper.DEPTH_INTERPOLATOR_FROM_*.
 *
 * getInterpolation(t) = a(t) / a(1), where a(t) is the closed-form spring step response
 * (cached a(1) is `f` in the smali).
 */
class OppoSpringInterpolator private constructor(
    stiffness: Double,
    dampingRatio: Double,
    velocity: Double,
    velocityScale: Float,
) : Interpolator {

    private val omega: Double          // v1.i.a
    private val zeta: Double           // v1.i.b
    private val velocityTerm: Double   // v1.i.c
    private val timeScale = 1.0        // v1.i.d (1.0f)
    private val e: Double              // v1.i.e
    private val g: Double              // v1.i.g (underdamped only)
    private var endValue = -1f         // v1.i.f

    init {
        val k = if (stiffness <= 0.0) 40.0 else stiffness
        omega = sqrt(k)
        zeta = if (dampingRatio <= 0.0) 1.15 else dampingRatio
        val scale = if (velocityScale <= 0f) 15000f else velocityScale
        velocityTerm = min(kotlin.math.abs(velocity), 20000.0) / scale.toDouble()
        when {
            zeta < 1.0 -> {
                g = sqrt(1.0 - zeta * zeta) * omega
                e = (zeta * omega - velocityTerm) / g
            }
            zeta == 1.0 -> {
                g = 0.0
                e = -velocityTerm + omega
            }
            else -> {
                g = 0.0
                e = zeta * omega + (-velocityTerm)
            }
        }
    }

    /** v1.i(DDF) / v1.i(DD): stiffness = (2π/response)², damping ratio = 1 - bounce, velocity 0. */
    constructor(response: Double, bounce: Double, velocityScale: Float = 15000f) : this(
        stiffness = (2.0 * Math.PI / (if (response == 0.0) 1.0 else response)).pow(2.0),
        dampingRatio = 1.0 - bounce,
        velocity = 0.0,
        velocityScale = velocityScale,
    )

    /** v1.i.a(F): spring step response, 0 -> 1. */
    private fun step(input: Float): Float {
        val t = (if (input < 0f) 0f else input) * timeScale.toFloat()
        val td = t.toDouble()
        val env = exp(-zeta * omega * td)
        val v: Double = when {
            zeta < 1.0 -> (cos(g * td) + e * sin(g * td)) * env
            zeta == 1.0 -> (e * td + 1.0) * exp(-t.toDouble() * omega)
            else -> {
                val s = sqrt(zeta * zeta - 1.0) * omega
                env / s * (cosh(s * td) * s + sinh(s * td) * (zeta * omega - velocityTerm))
            }
        }
        return (1.0 - v).toFloat()
    }

    override fun getInterpolation(input: Float): Float {
        if (endValue == -1f) {
            val end = step(1f)
            endValue = if (end == 0f || end.isNaN()) 1f else end
        }
        return step(input) / endValue
    }

    fun asEasing(): Easing = Easing { getInterpolation(it) }
}

/** Every v1.i instance the clock animation uses, with the exact constructor args from the smali. */
object OppoSprings {
    /** AnimationController$Companion.COMMON_INTERPOLATOR / BaseAnimController.INTERPOLATOR: v1.i(0.5, 0.0, 6666f) */
    val COMMON = OppoSpringInterpolator(0.5, 0.0, 6666f)
    /** AnimationController$Companion.DEPTH_INTERPOLATOR: v1.i(0.6, 0.0) */
    val DEPTH = OppoSpringInterpolator(0.6, 0.0)
    /** AnimationController$Companion.MASK_INTERPOLATOR: v1.i(0.5, 0.0) */
    val MASK = OppoSpringInterpolator(0.5, 0.0)
    /** BaseAnimController.UNLOCK_ANIM_INTERPOLATOR: v1.i(0.7, 0.0, 6666f) */
    val UNLOCK = OppoSpringInterpolator(0.7, 0.0, 6666f)
    /** AnimHelper.DEPTH_INTERPOLATOR_FROM_AOD_TO_KEYGUARD: v1.i(0.99, 0.0, 6666f) */
    val DEPTH_AOD_TO_KEYGUARD = OppoSpringInterpolator(0.99, 0.0, 6666f)
    /** AnimHelper.DEPTH_INTERPOLATOR_FROM_KEYGUARD_TO_AOD: v1.i(0.55, 0.0, 6666f) */
    val DEPTH_KEYGUARD_TO_AOD = OppoSpringInterpolator(0.55, 0.0, 6666f)
}

/**
 * Flux clock container morph. Curve + duration are from the APK:
 * AnimationController.getClockScaleAnimProp default AnimationProperty(duration = 0x2bc, COMMON_INTERPOLATOR).
 *
 * AOD scene (CenterHorizontalAnimController$Scene$Aod -> ClockContainer.getAppearanceInfoAccordingScene(3, ..)):
 *  - scaleX = scaleY = CLOCK_SCALE_X/Y_IN_AOD = 0.8f (0.9f when CommonUtils.isTabletIvy()), phone value used here
 *  - translationY = dimen center_horizontal_clock_container_extra_y_in_aod (res XML, not in the dumps)
 *    (on SystemUI OPPO uses the system-pushed aodTranslationY burn-in offset instead)
 *  - font: ClockTimeView.getConstFontWeight() returns configFontWeight in every scene, so the weight does
 *    NOT change between Lock and AOD; expectedFontHeight is min(layout expected, configFontHeight)
 */
object FluxClock {
    const val CONTAINER_DURATION_MS = 0x2bc   // 700

    // Scene$Unlock: BaseAnimController$Scene.createUnlockScaleAnimationProperty / createUnlockAlphaAnimationProperty
    const val UNLOCK_SCALE_DURATION_MS = 0x2bc   // 700
    const val UNLOCK_ALPHA_DURATION_MS = 0x5ba   // 1466
    const val UNLOCK_DELAY_MS = 0x13d            // 317

    data class SceneTarget(val scale: Float, val translationYDp: Float, val fontWeight: Int, val fontHeight: Int)

    // Lock: weight/height are ClockTimeView.configFontWeight/Height (0x2bf = 703 / 0x32 = 50).
    val LOCK = SceneTarget(scale = 1f, translationYDp = 0f, fontWeight = 703, fontHeight = 50)

    // AOD: scale verified. translationYDp stays 0 until center_horizontal_clock_container_extra_y_in_aod is known.
    // fontHeight stays 50: the AOD layout's expectedFontHeight is resolved from layout XML at runtime.
    var AOD = SceneTarget(scale = 0.8f, translationYDp = 0f, fontWeight = 703, fontHeight = 50)
}
