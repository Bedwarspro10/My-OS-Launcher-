package com.coloros.lockscreen.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The one bar used across the UI: swells under the finger and shrinks back on release,
 * glows at the touch point, and stretches past its ends.
 */
@Composable
internal fun GlowSlider(
    value: Float,
    modifier: Modifier = Modifier,
    stops: Int = 0,               // > 1 draws that many dots
    snap: Boolean = false,        // true: the value only lands on the dots
    track: Brush? = null,         // custom track; null = blue progress fill
    fill: Color = Color(0xFF1A8CFF),
    thickness: Dp = 19.dp,
    enabled: Boolean = true,
    onChange: (Float) -> Unit,
) {
    val change by rememberUpdatedState(onChange)
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    var fingerX by remember { mutableFloatStateOf(0f) }
    val stretch = remember { Animatable(0f) }   // signed px: negative = left end
    val press by animateFloatAsState(
        if (pressed) 1f else 0f, tween(if (pressed) 120 else 320), label = "barPress",
    )
    Canvas(
        modifier.heightIn(min = 28.dp).pointerInput(enabled, stops, snap, thickness) {
            if (!enabled) return@pointerInput
            val r = thickness.toPx() / 2f
            val limit = 9.dp.toPx()
            fun move(x: Float) {
                fingerX = x
                var next = ((x - r) / (size.width - r * 2)).coerceIn(0f, 1f)
                if (snap && stops > 1) next = (next * (stops - 1)).roundToInt() / (stops - 1f)
                change(next)
                val past = if (x < 0f) x else if (x > size.width) x - size.width else 0f
                // Rubber band: follows the finger less the further it goes, never beyond the limit.
                val pull = limit * past / (abs(past) + limit * 4f)
                scope.launch { stretch.snapTo(pull) }
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                pressed = true
                try {
                    move(down.position.x)
                    while (true) {
                        val event = awaitPointerEvent()
                        val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!pointer.pressed) break
                        pointer.consume()
                        move(pointer.position.x)
                    }
                } finally {
                    pressed = false
                    scope.launch { stretch.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 400f)) }
                }
            }
        }
    ) {
        val r = thickness.toPx() / 2f
        val half = r + 2.dp.toPx() * press
        val cy = size.height / 2f
        val left = minOf(stretch.value, 0f)
        val right = size.width + maxOf(stretch.value, 0f)
        val knob = left + half + (right - left - half * 2) * value.coerceIn(0f, 1f)
        val fillEnd = knob + half
        val path = Path().apply { addRoundRect(RoundRect(left, cy - half, right, cy + half, CornerRadius(half))) }
        clipPath(path) {
            if (track != null) {
                drawRect(track, Offset(left, cy - half), Size(right - left, half * 2))
            } else {
                drawRect(Color(0xFF454545), Offset(left, cy - half), Size(right - left, half * 2))
                drawRoundRect(fill, Offset(left, cy - half), Size(fillEnd - left, half * 2), CornerRadius(half))
            }
            if (press > 0f) {
                val center = Offset(fingerX.coerceIn(left, right), cy)
                val radius = 80.dp.toPx()
                // Cyan light on the filled part, white light on the empty part.
                if (track == null) clipRect(right = fillEnd) {
                    drawRect(Brush.radialGradient(listOf(Color(0xFF2FE6FF).copy(alpha = press), Color.Transparent), center, radius))
                }
                clipRect(left = if (track == null) fillEnd else left) {
                    drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.6f * press), Color.Transparent), center, radius))
                }
            }
        }
        for (i in 0 until stops) {
            val x = left + half + (right - left - half * 2) * i / (stops - 1)
            drawCircle(Color.White.copy(alpha = if (x <= knob) 0.9f else 0.35f), 2.5.dp.toPx(), Offset(x, cy))
        }
        drawCircle(Color.White, r * 0.62f, Offset(knob, cy))
    }
}
