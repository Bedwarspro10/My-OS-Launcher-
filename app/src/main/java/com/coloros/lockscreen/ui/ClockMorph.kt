package com.coloros.lockscreen.ui

/**
 * Outline morph between two glyphs. Pure Kotlin (no Android types).
 * A contour is POINTS x/y pairs, evenly spaced, in the glyph's own 0..1 box.
 * This is the simulator's own technique: no outline morph was found in the OEM Clock sources,
 * but it lets two different fonts turn into each other without a crossfade.
 */
internal object ClockMorph {
    const val POINTS = 120

    class Pair(val from: FloatArray, val to: FloatArray)

    fun pair(from: List<FloatArray>, to: List<FloatArray>): List<Pair> {
        val (fromOuter, fromHoles) = split(from)
        val (toOuter, toHoles) = split(to)
        return match(fromOuter, toOuter) + match(fromHoles, toHoles)
    }

    private fun area(c: FloatArray): Float {
        var sum = 0f
        val n = c.size / 2
        for (i in 0 until n) {
            val j = (i + 1) % n
            sum += c[2 * i] * c[2 * j + 1] - c[2 * j] * c[2 * i + 1]
        }
        return sum / 2f
    }

    /** Outer contours turn the same way as the largest one; holes turn the other way. */
    private fun split(contours: List<FloatArray>): kotlin.Pair<List<FloatArray>, List<FloatArray>> {
        val sorted = contours.sortedByDescending { kotlin.math.abs(area(it)) }
        val outerSign = sorted.firstOrNull()?.let { area(it) >= 0f } ?: true
        return sorted.partition { (area(it) >= 0f) == outerSign }
    }

    private fun match(a: List<FloatArray>, b: List<FloatArray>): List<Pair> =
        List(maxOf(a.size, b.size)) { i ->
            val x = a.getOrNull(i)
            val y = b.getOrNull(i)
            when {
                x != null && y != null -> warp(x, align(x, y))
                x != null -> Pair(x, collapsed(x))
                else -> Pair(collapsed(y!!), y)
            }
        }

    /**
     * Matches points by position AND outline direction, keeping their order, so a corner or notch
     * travels to the matching corner even when the two outlines have very different lengths per side.
     */
    private fun warp(a: FloatArray, b: FloatArray): Pair {
        val n = a.size / 2
        fun cost(i: Int, j: Int): Float {
            fun x(c: FloatArray, k: Int) = c[2 * (k % n)]
            fun y(c: FloatArray, k: Int) = c[2 * (k % n) + 1]
            fun direction(c: FloatArray, k: Int): kotlin.Pair<Float, Float> {
                val dx = x(c, k + 3) - x(c, k + n - 3)
                val dy = y(c, k + 3) - y(c, k + n - 3)
                val length = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1e-6f)
                return dx / length to dy / length
            }
            val dx = x(a, i) - x(b, j)
            val dy = y(a, i) - y(b, j)
            val (ax, ay) = direction(a, i)
            val (bx, by) = direction(b, j)
            return dx * dx + dy * dy + 0.08f * (1f - (ax * bx + ay * by))
        }
        val size = n + 1            // one extra point closes the loop
        val total = Array(size) { FloatArray(size) }
        for (i in 0 until size) for (j in 0 until size) {
            total[i][j] = cost(i, j) + when {
                i == 0 && j == 0 -> 0f
                i == 0 -> total[0][j - 1]
                j == 0 -> total[i - 1][0]
                else -> minOf(total[i - 1][j - 1], total[i - 1][j], total[i][j - 1])
            }
        }
        val path = mutableListOf<kotlin.Pair<Int, Int>>()
        var i = n
        var j = n
        while (i > 0 || j > 0) {
            path += i to j
            when {
                i == 0 -> j--
                j == 0 -> i--
                total[i - 1][j - 1] <= total[i - 1][j] && total[i - 1][j - 1] <= total[i][j - 1] -> { i--; j-- }
                total[i - 1][j] <= total[i][j - 1] -> i--
                else -> j--
            }
        }
        path += 0 to 0
        path.reverse()
        val from = FloatArray(path.size * 2)
        val to = FloatArray(path.size * 2)
        path.forEachIndexed { k, (p, q) ->
            from[2 * k] = a[2 * (p % n)]; from[2 * k + 1] = a[2 * (p % n) + 1]
            to[2 * k] = b[2 * (q % n)]; to[2 * k + 1] = b[2 * (q % n) + 1]
        }
        return Pair(from, to)
    }

    /** A contour with no partner shrinks into (or grows from) its own centre. */
    private fun collapsed(c: FloatArray): FloatArray {
        var cx = 0f
        var cy = 0f
        for (i in 0 until c.size / 2) { cx += c[2 * i]; cy += c[2 * i + 1] }
        cx /= c.size / 2
        cy /= c.size / 2
        return FloatArray(c.size) { if (it % 2 == 0) cx else cy }
    }

    /** Same winding as [a], starting at the point that makes the total travel smallest. */
    private fun align(a: FloatArray, b: FloatArray): FloatArray {
        val n = a.size / 2
        val source = if ((area(a) >= 0f) == (area(b) >= 0f)) b else FloatArray(b.size) {
            val p = n - 1 - it / 2
            b[2 * p + it % 2]
        }
        var best = 0
        var bestCost = Float.MAX_VALUE
        for (shift in 0 until n) {
            var cost = 0f
            for (i in 0 until n) {
                val j = (i + shift) % n
                val dx = a[2 * i] - source[2 * j]
                val dy = a[2 * i + 1] - source[2 * j + 1]
                cost += dx * dx + dy * dy
                if (cost >= bestCost) break
            }
            if (cost < bestCost) { bestCost = cost; best = shift }
        }
        return FloatArray(b.size) { source[2 * ((it / 2 + best) % n) + it % 2] }
    }
}
