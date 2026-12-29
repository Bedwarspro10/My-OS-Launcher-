package com.coloros.lockscreen.ui

import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.coloros.lockscreen.ui.posteffect.ColorOS17OemShaderAssets
import kotlinx.coroutines.channels.Channel
import kotlin.math.*

/** Keeps value AND velocity when the target moves, so it never restarts mid-drag. */
private class Motion(start: Float, private val eps: Float) {
    var x by mutableFloatStateOf(start)
    private var v = 0f
    private var target = start
    private var w = 0f
    private var z = 1f
    fun snap(t: Float) { x = t; target = t; v = 0f }
    fun to(t: Float, bounce: Float, response: Float) {
        target = t; z = 1f - bounce; w = (2 * PI / response).toFloat()
    }
    val settled get() = abs(x - target) < eps && abs(v) < eps * 60f
    fun step(dt: Float) {
        if (settled) { x = target; v = 0f; return }
        val n = ceil(dt / 0.002f).toInt().coerceAtLeast(1)
        val h = dt / n
        var p = x
        repeat(n) { v += (-w * w * (p - target) - 2f * z * w * v) * h; p += v * h }
        x = p
    }
}

/** beb.a */
private fun rubber(d: Float, curve: Float, limit: Float) =
    sign(d) * (1f - 1f / (abs(d) * curve / limit + 1f)) * limit

/** fb1: pb2 iolMaxScale 1.2, iolK1 350000, iolK2 15. Sizes in px. */
private fun maxDeform(w: Float, h: Float): Float {
    val area = (w * h).toInt()
    val small = min(w, h)
    if (area <= 38416 || small == 0f) return 1.2f
    val cut = 15 / 1000.0 * (max(w, h) / small - 1f) + 350000 / 1000000.0 * ln(area / 38416.0)
    return max((1.2f - 1.03f) * (1.0 - min(cut, 1.0)).toFloat() + 1.03f, 1.03f)
}

/** Press swell, drag stretch, rubber-band shift and finger light in one frame loop. */
fun Modifier.liquidMotion(shape: Shape): Modifier = composed {
    val context = LocalContext.current
    val press = remember { Motion(1f, 0.0005f) }
    val sx = remember { Motion(1f, 0.0005f) }
    val sy = remember { Motion(1f, 0.0005f) }
    val tx = remember { Motion(0f, 0.2f) }
    val ty = remember { Motion(0f, 0.2f) }
    val lx = remember { Motion(0f, 0.5f) }
    val ly = remember { Motion(0f, 0.5f) }
    val glow = remember { Motion(0f, 0.001f) }
    val wake = remember { Channel<Unit>(Channel.CONFLATED) }
    val shader = remember {
        if (Build.VERSION.SDK_INT >= 33) RuntimeShader(ColorOS17OemShaderAssets.spotlight(context)) else null
    }
    val paint = remember { Paint().apply { if (Build.VERSION.SDK_INT >= 29) blendMode = BlendMode.OVERLAY } }
    LaunchedEffect(Unit) {
        val all = listOf(press, sx, sy, tx, ty, lx, ly, glow)
        for (signal in wake) {
            var last = withFrameNanos { it }
            do {
                val now = withFrameNanos { it }
                val dt = ((now - last) / 1e9f).coerceAtMost(0.032f)
                last = now
                all.forEach { it.step(dt) }
            } while (!all.all { it.settled })
        }
    }
    this
        // Before graphicsLayer, so touch positions are not distorted by the scaling.
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                lx.snap(down.position.x); ly.snap(down.position.y)
                press.to(OemSpringPhysics.outwardTargetScale(w, h), 0f, 0.25f)
                glow.to(1f, 0f, 0.15f)
                wake.trySend(Unit)
                do {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    val d: Offset = c.position - down.position
                    // gdb.f: translate 28dp / 0.05, deform 150dp / 0.55, drag spring (0.15, 0.15).
                    val far = 150.dp.toPx()
                    val top = maxDeform(w, h)
                    val ax = abs(d.x)
                    val ay = abs(d.y)
                    val gx = 1f + (top - 1f) * rubber(ax, 0.55f, far) / far
                    val gy = 1f + (top - 1f) * rubber(ay, 0.55f, far) / far
                    // Weighted log mix of the two axes, volume preserving.
                    val k = if (ax + ay > 0f) exp((ax * ln(gx) - ay * ln(gy)) / (ax + ay)) else 1f
                    sx.to(k, 0.15f, 0.15f); sy.to(1f / k, 0.15f, 0.15f)
                    tx.to(rubber(d.x, 0.05f, 28.dp.toPx()), 0.15f, 0.15f)
                    ty.to(rubber(d.y, 0.05f, 28.dp.toPx()), 0.15f, 0.15f)
                    lx.to(c.position.x, 0.15f, 0.35f); ly.to(c.position.y, 0.15f, 0.35f)
                    wake.trySend(Unit)
                } while (c.pressed)
                press.to(1f, 0.7f, 0.45f)
                sx.to(1f, 0.65f, 0.42f); sy.to(1f, 0.65f, 0.42f)
                tx.to(0f, 0.65f, 0.42f); ty.to(0f, 0.65f, 0.42f)
                glow.to(0f, 0f, 0.4f)
                wake.trySend(Unit)
            }
        }
        .graphicsLayer {
            scaleX = press.x * sx.x
            scaleY = press.x * sy.x
            translationX = tx.x
            translationY = ty.x
        }
        .clip(shape)
        .drawWithContent {
            drawContent()
            val a = glow.x.coerceIn(0f, 1f)
            if (Build.VERSION.SDK_INT >= 33 && shader != null && a > 0.001f) {
                shader.setFloatUniform("u_lightPosAndHeight", lx.x, ly.x, 100f + 300f * a, a)
                shader.setFloatUniform("u_lightColorAndAmbient", 1f, 1f, 1f, 0.1f)
                shader.setFloatUniform("u_lightingParams", 0.5f, 80f, 0f, 0f)
                shader.setFloatUniform("resolution", size.width, size.height)
                paint.shader = shader
                drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
            }
        }
}
