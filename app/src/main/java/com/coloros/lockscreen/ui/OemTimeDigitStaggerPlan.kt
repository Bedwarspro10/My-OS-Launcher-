package com.coloros.lockscreen.ui

import android.view.animation.PathInterpolator
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.hypot

/**
 * App-contained port of KeyguardPersonalityClocks' TimeDigitStaggerPlan.
 * Constants, path control points, key names, layout classification and order branches are
 * taken from the stock class. Bounds are supplied by the simulator's own measured views.
 */
internal object OemTimeDigitStaggerPlan {
    const val HOUR_ONES = "time_hour_ones"
    const val HOUR_TENS = "time_hour_tens"
    const val MINUTE_ONES = "time_minute_ones"
    const val MINUTE_TENS = "time_minute_tens"
    const val TIME_SYMBOL = "time_symbol"

    private const val AXIS_EPS_PX = 10f
    private const val BOUNCE_FALLBACK = 0.25f
    private val interpolation = PathInterpolator(1f, 0.3f, 0.6f, 1f)
    private val digits = listOf(HOUR_ONES, HOUR_TENS, MINUTE_ONES, MINUTE_TENS)

    enum class LayoutKind { H, V }
    enum class Case { HH, VV, HV, VH }

    data class Result(
        val order: List<String>,
        val orderIndex: Map<String, Int>,
        val mainResponse: Map<String, Float>,
        val mainBounce: Map<String, Float>,
        val macroDx: Float,
        val macroDy: Float,
        val macroLength: Float,
        val staggerCase: Case,
    ) {
        fun response(key: String): Float = mainResponse[key] ?: 0.4f
        fun bounce(key: String): Float = mainBounce[key] ?: BOUNCE_FALLBACK
    }

    private data class Range(
        val responseBase: Float,
        val responseMin: Float,
        val responseMax: Float,
        val bounceMin: Float,
        val bounceMax: Float,
    )

    // Exact stock TimeDigitStaggerPlan.Companion ranges.
    private val style1Unlock = Range(0.385f, 0.03f, 0.04f, 0.3f, 0.4f)
    private val style1Lock = Range(0.4f, 0.03f, 0.04f, 0.25f, 0.35f)
    private val style3Unlock = Range(0.425f, 0.0f, 0.02f, 0.01f, 0.325f)
    private val style3Lock = Range(0.425f, 0.02f, 0.02f, 0.25f, 0.35f)

    fun compute(
        from: Map<String, Rect>,
        to: Map<String, Rect>,
        fromKind: LayoutKind,
        toKind: LayoutKind,
        isUnlock: Boolean,
        style3: Boolean,
        includeSymbol: Boolean,
        screenDiagonal: Float,
    ): Result {
        val relevant = if (includeSymbol) digits + TIME_SYMBOL else digits
        val fromUnion = unionCenter(from, relevant)
        val toUnion = unionCenter(to, relevant)
        val dx = if (fromUnion != null && toUnion != null) toUnion.first - fromUnion.first else 0f
        val dy = if (fromUnion != null && toUnion != null) toUnion.second - fromUnion.second else 0f
        val case = when {
            fromKind == LayoutKind.H && toKind == LayoutKind.H -> Case.HH
            fromKind == LayoutKind.V && toKind == LayoutKind.V -> Case.VV
            fromKind == LayoutKind.H && toKind == LayoutKind.V -> Case.HV
            else -> Case.VH
        }
        val order = computeOrder(case, dx, dy, from, to, includeSymbol).toMutableList()
        if (includeSymbol && TIME_SYMBOL !in order) order.add(order.size.coerceAtMost(2), TIME_SYMBOL)

        val macroLength = hypot(dx, dy)
        val normalizedMacro = if (screenDiagonal > 1f) (macroLength / screenDiagonal).coerceIn(0f, 1f) else 0f
        val range = when {
            style3 && isUnlock -> style3Unlock
            style3 && !isUnlock -> style3Lock
            isUnlock -> style1Unlock
            else -> style1Lock
        }
        val responseStep = lerp(range.responseMax, range.responseMin, interpolation.getInterpolation(normalizedMacro))
        val tiers = linkedMapOf<String, Int>()
        var index = 0
        order.forEach { key ->
            val specialTier = hhPureVTier(case, dx, dy, order, key)
            tiers[key] = specialTier ?: index
            index++
        }
        val responses = linkedMapOf<String, Float>()
        val bounces = linkedMapOf<String, Float>()
        order.forEach { key ->
            responses[key] = (tiers[key] ?: 0) * responseStep + range.responseBase
            val micro = centerDistance(from[key], to[key])
            val normalizedMicro = if (screenDiagonal > 1f) (micro / screenDiagonal).coerceIn(0f, 1f) else 0f
            bounces[key] = lerp(
                range.bounceMax,
                range.bounceMin,
                interpolation.getInterpolation(normalizedMicro),
            )
        }
        return Result(order, tiers, responses, bounces, dx, dy, macroLength, case)
    }

    private fun computeOrder(
        case: Case,
        dx: Float,
        dy: Float,
        from: Map<String, Rect>,
        to: Map<String, Rect>,
        includeSymbol: Boolean,
    ): List<String> {
        val pureH = abs(dy) <= AXIS_EPS_PX && abs(dx) > AXIS_EPS_PX
        val pureV = abs(dx) <= AXIS_EPS_PX && abs(dy) > AXIS_EPS_PX
        val diagonal = abs(dx) > AXIS_EPS_PX && abs(dy) > AXIS_EPS_PX
        val ho = HOUR_ONES; val ht = HOUR_TENS; val mo = MINUTE_ONES; val mt = MINUTE_TENS
        return when (case) {
            Case.HH -> when {
                pureH && dx > AXIS_EPS_PX -> listOf(mt, mo, ht, ho)
                pureH && dx < -AXIS_EPS_PX -> listOf(ho, ht, mo, mt)
                diagonal || (pureH && abs(dx) <= AXIS_EPS_PX) ->
                    if (dx > AXIS_EPS_PX) listOf(mt, mo, ht, ho) else listOf(ho, ht, mo, mt)
                pureV -> if (includeSymbol && hasBox(from, to, TIME_SYMBOL))
                    listOf(TIME_SYMBOL, ht, mo, ho, mt) else listOf(ht, mo, ho, mt)
                else -> listOf(ho, ht, mo, mt)
            }
            Case.HV -> when {
                pureH && dx > AXIS_EPS_PX -> listOf(mt, mo, ht, ho)
                pureH && dx < AXIS_EPS_PX -> listOf(ho, ht, mo, mt)
                pureV && dy > AXIS_EPS_PX -> listOf(mt, mo, ht, ho)
                pureV && dy < AXIS_EPS_PX -> listOf(ho, ht, mo, mt)
                diagonal && dx > AXIS_EPS_PX -> listOf(mt, mo, ht, ho)
                else -> listOf(ho, ht, mo, mt)
            }
            Case.VH -> when {
                pureH && dx > AXIS_EPS_PX -> listOf(ht, ho, mt, mo)
                pureH && dx < AXIS_EPS_PX -> listOf(ho, ht, mo, mt)
                pureV && dy > AXIS_EPS_PX -> listOf(mt, mo, ht, ho)
                pureV && dy < AXIS_EPS_PX -> listOf(ho, ht, mo, mt)
                diagonal && dx > AXIS_EPS_PX && dy > AXIS_EPS_PX -> listOf(mt, mo, ht, ho)
                diagonal && dx > AXIS_EPS_PX && dy < AXIS_EPS_PX -> listOf(ht, ho, mt, mo)
                diagonal && dx < AXIS_EPS_PX && dy > AXIS_EPS_PX -> listOf(mo, mt, ho, ht)
                else -> listOf(ho, ht, mo, mt)
            }
            Case.VV -> when {
                pureH && dx > AXIS_EPS_PX -> listOf(ht, mt, ho, mo)
                pureH && dx < AXIS_EPS_PX -> listOf(ho, mo, ht, mt)
                pureV && dy > AXIS_EPS_PX -> listOf(mo, mt, ho, ht)
                pureV && dy < AXIS_EPS_PX -> listOf(ho, ht, mo, mt)
                diagonal && dx > AXIS_EPS_PX && dy > AXIS_EPS_PX -> listOf(mt, mo, ht, ho)
                diagonal && dx > AXIS_EPS_PX && dy < AXIS_EPS_PX -> listOf(ht, ho, mt, mo)
                diagonal && dx < AXIS_EPS_PX && dy > AXIS_EPS_PX -> listOf(mo, mt, ho, ht)
                else -> listOf(ho, ht, mo, mt)
            }
        }
    }

    private fun hhPureVTier(case: Case, dx: Float, dy: Float, order: List<String>, key: String): Int? {
        if (case != Case.HH || abs(dx) > AXIS_EPS_PX || abs(dy) <= AXIS_EPS_PX) return null
        val set = order.toSet()
        val digitsSet = digits.toSet()
        val hasSymbol = TIME_SYMBOL in set
        if (set != digitsSet && set != digitsSet + TIME_SYMBOL) return null
        if (key == TIME_SYMBOL) return if (hasSymbol) 0 else null
        return when (key) {
            HOUR_TENS, MINUTE_ONES -> if (hasSymbol) 1 else 0
            HOUR_ONES, MINUTE_TENS -> if (hasSymbol) 2 else 1
            else -> null
        }
    }

    private fun hasBox(from: Map<String, Rect>, to: Map<String, Rect>, key: String) =
        (from[key]?.let { it.width > 0f && it.height > 0f } == true) ||
            (to[key]?.let { it.width > 0f && it.height > 0f } == true)

    private fun unionCenter(bounds: Map<String, Rect>, keys: List<String>): Pair<Float, Float>? {
        val rects = keys.mapNotNull(bounds::get).filter { it.width > 0f && it.height > 0f }
        if (rects.isEmpty()) return null
        val left = rects.minOf { it.left }; val top = rects.minOf { it.top }
        val right = rects.maxOf { it.right }; val bottom = rects.maxOf { it.bottom }
        return ((left + right) * 0.5f) to ((top + bottom) * 0.5f)
    }

    private fun centerDistance(from: Rect?, to: Rect?): Float {
        if (from == null || to == null) return 0f
        return hypot(to.center.x - from.center.x, to.center.y - from.center.y)
    }

    private fun lerp(start: Float, end: Float, fraction: Float) = start + (end - start) * fraction
}
