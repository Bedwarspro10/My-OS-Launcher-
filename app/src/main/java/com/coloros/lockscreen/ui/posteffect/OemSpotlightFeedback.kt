package com.coloros.lockscreen.ui.posteffect

import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.composed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.coloros.lockscreen.ui.OemSpringPhysics

/**
 * Launcher material touch spotlight using the original yo1 RuntimeShader and wo1 values.
 * The pointer handler is attached to the material surface itself, so child clickable
 * elements (dock icons, folder items, etc.) continue receiving their own click events.
 * The shader is clipped to the material surface bounds and never consumes pointer changes.
 */
fun Modifier.oemSpotlightFeedback(): Modifier = composed {
    if (Build.VERSION.SDK_INT < 33) {
        this
    } else {
        val context = LocalContext.current
        val shaderSource = remember(context) { ColorOS17OemShaderAssets.spotlight(context) }
        val shader = remember(shaderSource) { RuntimeShader(shaderSource) }
        val preset = ColorOS17LiquidAcrylicOemData.spotlightU
        val fadeIn = ColorOS17LiquidAcrylicOemData.spotlightFadeInSpring
        val fadeOut = ColorOS17LiquidAcrylicOemData.spotlightFadeOutSpring
        val follow = ColorOS17LiquidAcrylicOemData.spotlightFollowHandSpring
        val paint = remember {
            Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.OVERLAY }
        }
        val scope = rememberCoroutineScope()
        var lightX by remember { mutableFloatStateOf(0f) }
        var lightY by remember { mutableFloatStateOf(0f) }
        var progress by remember { mutableFloatStateOf(0f) }
        var releasing by remember { mutableStateOf(false) }

        this.pointerInput(shader) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                lightX = down.position.x
                lightY = down.position.y
                releasing = false

                var fadeJob: Job? = scope.launch {
                    animateOemSpotlightScalar(
                        progress, 1f, fadeIn.bounce, fadeIn.response
                    ) { progress = it }
                }
                var xJob: Job? = null
                var yJob: Job? = null

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break

                    val nextX = change.position.x
                    val nextY = change.position.y
                    if (abs(nextX - lightX) > 0.5f) {
                        xJob?.cancel()
                        val fromX = lightX
                        xJob = scope.launch {
                            animateOemSpotlightScalar(
                                fromX, nextX, follow.bounce, follow.response
                            ) { lightX = it }
                        }
                    }
                    if (abs(nextY - lightY) > 0.5f) {
                        yJob?.cancel()
                        val fromY = lightY
                        yJob = scope.launch {
                            animateOemSpotlightScalar(
                                fromY, nextY, follow.bounce, follow.response
                            ) { lightY = it }
                        }
                    }
                }

                xJob?.cancel()
                yJob?.cancel()
                fadeJob?.cancel()
                scope.launch {
                    releasing = true
                    animateOemSpotlightScalar(
                        progress, 0f, fadeOut.bounce, fadeOut.response
                    ) { progress = it }
                    progress = 0f
                    releasing = false
                }
            }
        }.drawWithContent {
            drawContent()
            if (progress > 0.0001f) {
                val radius = if (releasing) {
                    preset.activeRadius + (1f - progress) * (preset.releaseRadius - preset.activeRadius)
                } else {
                    preset.startRadius + progress * (preset.activeRadius - preset.startRadius)
                }
                shader.setFloatUniform(
                    "u_lightPosAndHeight", lightX, lightY, radius, progress * preset.intensity
                )
                shader.setFloatUniform(
                    "u_lightColorAndAmbient", 1f, 1f, 1f, preset.ambient
                )
                shader.setFloatUniform(
                    "u_lightingParams", preset.diffuse, preset.lightHeight, preset.noise, preset.dither
                )
                shader.setFloatUniform("resolution", size.width, size.height)
                paint.shader = shader
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
                }
            }
        }
    }
}

private suspend fun animateOemSpotlightScalar(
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
            start,
            end,
            0f,
            (now - startNanos) / 1_000_000_000.0,
            bounce,
            response,
        )
        update(sample.value)
        if (abs(sample.value - end) < 0.0005f && abs(sample.velocity) < 0.005f) break
    }
    update(end)
}
