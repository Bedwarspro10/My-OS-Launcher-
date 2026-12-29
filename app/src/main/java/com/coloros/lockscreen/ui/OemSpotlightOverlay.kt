package com.coloros.lockscreen.ui

import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
import com.coloros.lockscreen.ui.posteffect.ColorOS17LiquidAcrylicOemData
import com.coloros.lockscreen.ui.posteffect.ColorOS17OemShaderAssets
import kotlin.math.abs

/**
 * Original inline yo1.java RuntimeShader, driven with wo1.u / wo1.A values.
 * Uses the OEM blend mode and exact fade/follow spring response parameters.
 */
@Composable
fun OemSpotlightOverlay(modifier: Modifier = Modifier) {
    if (Build.VERSION.SDK_INT < 33) return
    OemSpotlightOverlayApi33(modifier)
}

@RequiresApi(33)
@Composable
private fun OemSpotlightOverlayApi33(modifier: Modifier) {
    val context = LocalContext.current
    val shaderSource = remember(context) {
        ColorOS17OemShaderAssets.spotlight(context)
    }
    val shader = remember(shaderSource) { RuntimeShader(shaderSource) }
    val spotlight = ColorOS17LiquidAcrylicOemData.spotlightU
    val fadeInSpring = ColorOS17LiquidAcrylicOemData.spotlightFadeInSpring
    val fadeOutSpring = ColorOS17LiquidAcrylicOemData.spotlightFadeOutSpring
    val followSpring = ColorOS17LiquidAcrylicOemData.spotlightFollowHandSpring
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.OVERLAY } }
    val animationScope = rememberCoroutineScope()

    var lightX by remember { mutableFloatStateOf(0f) }
    var lightY by remember { mutableFloatStateOf(0f) }
    var progress by remember { mutableFloatStateOf(0f) }
    var releasing by remember { mutableStateOf(false) }

    androidx.compose.foundation.Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    lightX = down.position.x
                    lightY = down.position.y
                    releasing = false

                    var progressJob: Job? = null
                    var xJob: Job? = null
                    var yJob: Job? = null
                    progressJob = animationScope.launch {
                        animateOemScalar(progress, 1f, 0f, fadeInSpring.bounce, fadeInSpring.response) { progress = it }
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            val tx = change.position.x
                            val ty = change.position.y
                            xJob?.cancel()
                            yJob?.cancel()
                            xJob = animationScope.launch {
                                animateOemScalar(lightX, tx, 0f, followSpring.bounce, followSpring.response) { lightX = it }
                            }
                            yJob = animationScope.launch {
                                animateOemScalar(lightY, ty, 0f, followSpring.bounce, followSpring.response) { lightY = it }
                            }
                        } else {
                            break
                        }
                    }

                    xJob?.cancel()
                    yJob?.cancel()
                    progressJob.cancel()
                    animationScope.launch {
                        releasing = true
                        animateOemScalar(progress, 0f, 0f, fadeOutSpring.bounce, fadeOutSpring.response) { progress = it }
                        progress = 0f
                        releasing = false
                    }
                }
            },
    ) {
        if (progress <= 0.0001f) return@Canvas
        val radius = if (releasing) {
            spotlight.activeRadius + (1f - progress) * (spotlight.releaseRadius - spotlight.activeRadius)
        } else {
            spotlight.startRadius + progress * (spotlight.activeRadius - spotlight.startRadius)
        }
        // wo1.u / wo1.A: OVERLAY, intensity 1, radii 100/400/800, height 80,
        // ambient 0.1, diffuse 0.5. The fade value controls the runtime intensity.
        shader.setFloatUniform("u_lightPosAndHeight", lightX, lightY, radius, progress * spotlight.intensity)
        shader.setFloatUniform("u_lightColorAndAmbient", 1f, 1f, 1f, spotlight.ambient)
        shader.setFloatUniform("u_lightingParams", spotlight.diffuse, spotlight.lightHeight, spotlight.noise, spotlight.dither)
        shader.setFloatUniform("resolution", size.width, size.height)
        paint.shader = shader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
        }
    }
}

private suspend fun animateOemScalar(
    start: Float,
    end: Float,
    initialVelocity: Float,
    bounce: Float,
    response: Float,
    onUpdate: (Float) -> Unit,
) {
    val started = withFrameNanos { it }
    var velocity = initialVelocity
    while (true) {
        val now = withFrameNanos { it }
        val sample = OemSpringPhysics.sample(
            start,
            end,
            initialVelocity,
            (now - started) / 1_000_000_000.0,
            bounce,
            response,
        )
        velocity = sample.velocity
        onUpdate(sample.value)
        if (abs(sample.value - end) < 0.0005f && abs(velocity) < 0.005f) break
    }
    onUpdate(end)
}
