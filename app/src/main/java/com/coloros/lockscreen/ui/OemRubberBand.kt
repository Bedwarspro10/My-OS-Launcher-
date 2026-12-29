package com.coloros.lockscreen.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import kotlin.math.sign
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val CURVE = 0.55f

/** Launcher-style rubber band for a vertical list: follows the finger, springs back. */
internal fun Modifier.oemRubberBand(): Modifier = composed {
    var raw by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableFloatStateOf(1f) }
    val scope = rememberCoroutineScope()
    val connection = remember {
        object : NestedScrollConnection {
            var job: Job? = null

            fun release(velocity: Float) {
                job?.cancel()
                job = scope.launch {
                    animate(raw, 0f, velocity, spring(dampingRatio = 1f, stiffness = 260f)) { value, _ -> raw = value }
                }
            }

            // Finger moving back toward rest: unwind the stretch before the list scrolls.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                job?.cancel()
                val dy = available.y
                if (raw == 0f || dy == 0f || sign(dy) == sign(raw)) return Offset.Zero
                val next = raw + dy
                val used = if (sign(next) != sign(raw)) -raw else dy
                raw += used
                return Offset(0f, used)
            }

            // Whatever the list could not scroll becomes stretch.
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                raw += available.y
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (raw == 0f) return Velocity.Zero
                release(available.y)
                return available
            }

            // A fling that reaches the edge bounces once.
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.y != 0f) release(available.y * 0.5f)
                return available
            }
        }
    }
    this
        .onSizeChanged { height = it.height.toFloat().coerceAtLeast(1f) }
        .nestedScroll(connection)
        .graphicsLayer { translationY = OemSpringPhysics.rubberBand(raw, CURVE, height) }
}
