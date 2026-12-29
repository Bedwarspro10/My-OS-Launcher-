package com.coloros.lockscreen.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.hypot

/**
 * Home items entrance, measured from the reference recording: after the clock has almost landed,
 * every item zooms from ~3x down to 1x AROUND THE HOME CLOCK WIDGET. Items farther from the clock
 * settle slightly later. Moving or resizing the widget moves the focal point with it.
 */
internal class UnlockEntrance(startUnlocked: Boolean) {
    /** Seconds since the unlock started. */
    private val time = Animatable(if (startUnlocked) END else 0f)
    /** 0 = on Home, 1 = flown out towards Lock. */
    private val exit = Animatable(0f)

    /** Centre of the Home clock in root pixels; null when this page has no clock. */
    var pivot: () -> Offset? = { null }

    suspend fun enter(homeStillVisible: Boolean) = coroutineScope {
        if (homeStillVisible && exit.value > 0f) {
            // Lock was interrupted: come back from where the items are now.
            launch { exit.animateTo(0f, tween(260)) }
        } else {
            exit.snapTo(0f)
            time.snapTo(0f)
        }
        time.animateTo(END, tween(((END - time.value) * 1000).toInt(), easing = LinearEasing))
    }

    suspend fun leave() {
        exit.animateTo(1f, tween(EXIT_MS, easing = FastOutLinearInEasing))
    }

    /** 0 = far out and invisible, 1 = in place. [distance] is in screen heights. */
    fun progress(distance: Float): Float {
        val t = (time.value - DELAY).coerceAtLeast(0f)
        val w = (2.0 * PI).toFloat() / (RESPONSE + RESPONSE_PER_SCREEN * distance)
        val settled = if (time.value >= END) 1f else 1f - (1f + w * t) * exp(-w * t)
        return settled * (1f - exit.value)
    }

    companion object {
        private const val DELAY = 0.38f               // slightly faster pause while the clock flies (~80ms snappier)
        private const val RESPONSE = 0.31f            // slightly snappier spring response next to the clock
        private const val RESPONSE_PER_SCREEN = 0.13f // extra for far items (dock)
        private const val END = 1.35f
        private const val EXIT_MS = 200
        const val START_SCALE = 3f
    }
}

internal val LocalUnlockEntrance = staticCompositionLocalOf<UnlockEntrance?> { null }

private class Place { var center by mutableStateOf(Offset.Unspecified); var height = 1f }

/** Put on each icon / widget / pill. Never on the clock. */
@Composable
internal fun Modifier.unlockFlyIn(): Modifier {
    val entrance = LocalUnlockEntrance.current ?: return this
    val place = remember { Place() }
    // onGloballyPositioned sits before graphicsLayer, so it reports the resting position.
    return onGloballyPositioned {
        place.center = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
        place.height = it.findRootCoordinates().size.height.toFloat().coerceAtLeast(1f)
    }.graphicsLayer {
        val center = place.center
        if (center == Offset.Unspecified) {
            alpha = if (entrance.progress(0f) >= 1f) 1f else 0f
            return@graphicsLayer
        }
        val root = place.height
        val focus = entrance.pivot() ?: Offset(center.x, root * 0.25f)
        val away = center - focus
        val p = entrance.progress(hypot(away.x, away.y) / root)
        val scale = 1f + (UnlockEntrance.START_SCALE - 1f) * (1f - p)
        scaleX = scale
        scaleY = scale
        translationX = away.x * (scale - 1f)
        translationY = away.y * (scale - 1f)
        alpha = (p * 2.2f).coerceIn(0f, 1f)
    }
}
