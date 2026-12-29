package com.coloros.lockscreen.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.composed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import com.coloros.lockscreen.ui.posteffect.ColorOS17LiquidAcrylicOemData

/** Exact analytic spring evaluator ported from defpackage.lp1.e. */
object OemSpringPhysics {
    data class Sample(val value: Float, val velocity: Float)

    fun sample(
        initial: Float,
        final: Float,
        initialVelocity: Float,
        elapsedSeconds: Double,
        bounce: Float,
        response: Float,
    ): Sample {
        val responseSafe = if (response == 0f) 1f else response
        val omega = (2.0 * Math.PI / responseSafe).coerceAtLeast(1e-6)
        val damping = (1f - bounce).toDouble().coerceAtLeast(0.0)
        val t = elapsedSeconds.coerceAtLeast(0.0)
        val displacement = (initial - final).toDouble()
        val velocity = initialVelocity.toDouble()
        val x: Double
        val v: Double

        if (damping > 1.0) {
            val root = sqrt(damping * damping - 1.0) * omega
            val r1 = root - damping * omega
            val r2 = -damping * omega - root
            val c1 = ((r2 * displacement) - velocity) / (r2 - r1)
            val c2 = displacement - c1
            val e1 = exp(r1 * t)
            val e2 = exp(r2 * t)
            x = c1 * e1 + c2 * e2
            v = c1 * r1 * e1 + c2 * r2 * e2
        } else if (damping == 1.0) {
            val c = omega * displacement + velocity
            val term = c * t + displacement
            val e = exp(-omega * t)
            x = e * term
            v = e * c - omega * e * term
        } else {
            val dampedOmega = sqrt(1.0 - damping * damping) * omega
            val coefficient = (damping * omega * displacement + velocity) / dampedOmega
            val sin = kotlin.math.sin(dampedOmega * t)
            val cos = kotlin.math.cos(dampedOmega * t)
            val e = exp(-damping * omega * t)
            x = (sin * coefficient + cos * displacement) * e
            v = ((cos * coefficient * dampedOmega - sin * displacement * dampedOmega) * e) - damping * omega * x
        }
        return Sample((x + final).toFloat(), v.toFloat())
    }

    /** fk1.A(): aspect-ratio-dependent minimum press progress before release. */
    fun minimumPressProgress(widthPx: Float, heightPx: Float): Float {
        if (widthPx <= 0f || heightPx <= 0f) return 0.2f
        val aspect = max(1f, max(widthPx, heightPx) / min(widthPx, heightPx))
        val baseline = 1.0 / (exp(5.125) + 1.0)
        val sigmoid = 1.0 / (exp((aspect - 3.05) * -2.5) + 1.0)
        val normalized = ((sigmoid - baseline) / (1.0 - baseline)).toFloat().coerceIn(0f, 1f)
        return normalized * 0.10000001f + 0.2f
    }

    /** fk1 PressFeedbackStrategy.r scale target, including the source area/aspect attenuation. */
    fun outwardTargetScale(widthPx: Float, heightPx: Float): Float {
        if (widthPx <= 0f || heightPx <= 0f) return 1.14f
        val area = widthPx * heightPx
        val maxEdge = max(widthPx, heightPx)
        val aspect = maxEdge / min(widthPx, heightPx)
        val aspectBlend = ((aspect - 7f) / 3f).coerceIn(0f, 1f)
        val wideAreaWidth = 12f + (30f - 12f) * (1f - (3f - 2f * aspectBlend) * aspectBlend * aspectBlend)
        val baseScaleFromArea = 48f / maxEdge + 1f
        val ratioMinusOne = aspect - 1f
        val areaBlend = (1.0 - exp(-12.0 * ratioMinusOne.toDouble())).toFloat().coerceIn(0f, 1f)
        val areaScale = sqrt(((if (maxEdge >= 1000f) 8500f else 11000f) / area) + 1f)
        val attenuatedByArea = baseScaleFromArea + (areaScale - baseScaleFromArea) * areaBlend
        val minScale = min(attenuatedByArea, min(1.01f, wideAreaWidth / maxEdge + 1f))
        val maxAspect = max(1f, aspect)
        val sigmoidBase = 1.0 / (exp(4.510000228881836) + 1.0)
        val sigmoid = (1.0 / (exp((maxAspect - 5.1) * -1.1) + 1.0) - sigmoidBase) / (1.0 - sigmoidBase)
        val blendedScale = attenuatedByArea + (minScale - attenuatedByArea) * sigmoid.toFloat().coerceIn(0f, 1f)
        val aspectProgress = ((aspect - 1f) / 4f).coerceIn(0f, 1f)
        val p = 16f * aspectProgress * aspectProgress
        val remain = 1f - aspectProgress
        var scale = 1f + (blendedScale - 1f) * (1f - 0.25f * p * remain * remain)
        if (aspect >= 5f) {
            scale = (((scale - 1f) * maxEdge).coerceIn(8f, wideAreaWidth) / maxEdge) + 1f
        }
        val floor = 1.08f
        val adjustedFloor = (1.14f - floor) * exp((-3f * ratioMinusOne).toDouble()).toFloat() + floor
        return min(adjustedFloor, max(1f, scale)).coerceIn(1f, 1.14f)
    }

    /** Port of beb.a: non-linear rubber-band distance. */
    fun rubberBand(offset: Float, curveRatio: Float, maxDistance: Float): Float {
        if (maxDistance <= 0f) return 0f
        return kotlin.math.sign(offset) *
            (1f - 1f / ((abs(offset) * curveRatio / maxDistance) + 1f)) * maxDistance
    }

    /** Port of beb.h: inverse mapping for a rubber-band offset. */
    fun inverseRubberBand(offset: Float, curveRatio: Float, maxDistance: Float): Float {
        if (maxDistance <= 0f) return offset
        val absolute = abs(offset)
        if (absolute >= maxDistance) return kotlin.math.sign(offset) * maxDistance
        if (curveRatio > 0f) {
            val remaining = maxDistance - absolute
            if (remaining > 0f) {
                val inverse = maxDistance * absolute / (curveRatio * remaining)
                return kotlin.math.sign(offset) * inverse
            }
        }
        return offset
    }

    /** fb1.z(): volume-preserving deformation; one axis is reciprocal of the other. */
    fun elasticScale(
        distance: Float,
        curveRatio: Float,
        maxDistance: Float,
        maxAxisScale: Float,
        horizontal: Boolean,
    ): Pair<Float, Float> {
        if (distance <= 0f || maxDistance <= 0f) return 1f to 1f
        val normalizedRubberDistance = rubberBand(distance, curveRatio, maxDistance) / maxDistance
        val axisScale = 1f + (maxAxisScale - 1f) * normalizedRubberDistance
        val reciprocal = if (axisScale > 0f) 1f / axisScale else 1f
        return if (horizontal) axisScale to reciprocal else reciprocal to axisScale
    }
}

/**
 * Adds the Launcher outward press swell to a clickable Compose surface.
 * The caller keeps its own clickable/combinedClickable for semantics and click dispatch.
 */
fun Modifier.oemOutwardPressFeedback(): Modifier = composed {
    var size by remember { androidx.compose.runtime.mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    val animationScope = rememberCoroutineScope()
    val pressSpring = ColorOS17LiquidAcrylicOemData.enlargePressSpring
    val releaseSpring = ColorOS17LiquidAcrylicOemData.enlargeReleaseSpring

    this
        .onSizeChanged { size = it }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(size) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val target = OemSpringPhysics.outwardTargetScale(size.width.toFloat(), size.height.toFloat())
                val threshold = OemSpringPhysics.minimumPressProgress(size.width.toFloat(), size.height.toFloat())
                var current = 1f
                var currentVelocity = 0f
                var pressJob: Job? = null
                pressJob = animationScope.launch {
                    val started = withFrameNanos { it }
                    while (true) {
                        val now = withFrameNanos { it }
                        val sample = OemSpringPhysics.sample(
                            1f, target, 0f, (now - started) / 1_000_000_000.0,
                            pressSpring.bounce, pressSpring.response,
                        )
                        current = sample.value
                        currentVelocity = sample.velocity
                        scale = current
                        if (abs(current - target) < 0.0005f && abs(currentVelocity) < 0.005f) break
                    }
                    current = target
                    currentVelocity = 0f
                    scale = target
                }

                var releasedNormally = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        releasedNormally = true
                        break
                    }
                }
                pressJob.cancel()
                animationScope.launch {
                    val releaseStart = current
                    val releaseVelocity = currentVelocity
                    val releaseStarted = withFrameNanos { it }
                    while (true) {
                        val now = withFrameNanos { it }
                        val sample = OemSpringPhysics.sample(
                            releaseStart,
                            1f,
                            releaseVelocity,
                            (now - releaseStarted) / 1_000_000_000.0,
                            releaseSpring.bounce,
                            releaseSpring.response,
                        )
                        scale = sample.value
                        if (abs(sample.value - 1f) < 0.0005f && abs(sample.velocity) < 0.005f) break
                    }
                    scale = 1f
                }
            }
        }
}
