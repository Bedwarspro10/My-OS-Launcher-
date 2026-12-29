package com.coloros.lockscreen.ui.posteffect

import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.coloros.lockscreen.ui.OemSpringPhysics
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Long-press popup spotlight from launcher wo1.U/wo1.V and yo1.
 * Light intensity is 0.6; dark intensity is 0.1. Position follows the pointer with
 * the OEM 0.15-bounce / 0.35-second spring. This is an app-side AGSL reproduction;
 * it is not the private Oplus SurfaceFlinger spotlight drawable.
 */
fun Modifier.oemPopupSpotlightFeedback(isDark: Boolean): Modifier = composed {
    if (Build.VERSION.SDK_INT < 33) {
        this
    } else {
        val context = LocalContext.current
        val source = remember(context) { ColorOS17OemShaderAssets.spotlight(context) }
        val shader = remember(source) { RuntimeShader(source) }
        val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.OVERLAY } }
        val scope = rememberCoroutineScope()
        var lightX by remember { mutableFloatStateOf(0f) }
        var lightY by remember { mutableFloatStateOf(0f) }
        var progress by remember { mutableFloatStateOf(0f) }
        val intensity = if (isDark) 0.1f else 0.6f

        val fade = remember { arrayOfNulls<Job>(1) }

        this.pointerInput(shader, isDark) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                lightX = down.position.x
                lightY = down.position.y
                var xJob: Job? = null
                var yJob: Job? = null
                fade[0]?.cancel()
                fade[0] = scope.launch {
                    animatePopupScalar(progress, 1f, 0f, 0.15f) { progress = it }
                }

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val nextX = change.position.x
                    val nextY = change.position.y
                    if (abs(nextX - lightX) > 0.5f) {
                        xJob?.cancel()
                        val start = lightX
                        xJob = scope.launch {
                            animatePopupScalar(start, nextX, 0.15f, 0.35f) { lightX = it }
                        }
                    }
                    if (abs(nextY - lightY) > 0.5f) {
                        yJob?.cancel()
                        val start = lightY
                        yJob = scope.launch {
                            animatePopupScalar(start, nextY, 0.15f, 0.35f) { lightY = it }
                        }
                    }
                }

                xJob?.cancel()
                yJob?.cancel()
                fade[0]?.cancel()
                fade[0] = scope.launch {
                    animatePopupScalar(progress, 0f, 0f, 0.40f) { progress = it }
                }
            }
        }.drawWithContent {
            drawContent()
            if (progress > 0.0001f) {
                val radius = 100f + progress * (800f - 100f)
                shader.setFloatUniform("u_lightPosAndHeight", lightX, lightY, radius, progress * intensity)
                shader.setFloatUniform("u_lightColorAndAmbient", 1f, 1f, 1f, 0.4f)
                shader.setFloatUniform("u_lightingParams", 0.4f, 200f, 0.08f, 0f)
                shader.setFloatUniform("resolution", size.width, size.height)
                paint.shader = shader
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
                }
            }
        }
    }
}

private suspend fun animatePopupScalar(
    start: Float,
    end: Float,
    bounce: Float,
    response: Float,
    update: (Float) -> Unit,
) {
    val startNanos = withFrameNanos { it }
    while (true) {
        val now = withFrameNanos { it }
        val sample = OemSpringPhysics.sample(
            start, end, 0f, (now - startNanos) / 1_000_000_000.0, bounce, response,
        )
        update(sample.value)
        if (abs(sample.value - end) < 0.0005f && abs(sample.velocity) < 0.005f) break
    }
    update(end)
}
