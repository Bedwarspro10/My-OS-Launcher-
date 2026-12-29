package com.android.launcher3.graphics

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build

/**
 * Loads the EXACT ColorOS 17 `assets/barglow.agsl` shader on Android 13+ (API 33+)
 * without requiring system blur/glass frameworks.
 */
class BarGlowEffect(context: Context) {

    private var shaderSource: String? = runCatching {
        context.assets.open("barglow.agsl").bufferedReader().use { it.readText() }
    }.getOrNull()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var runtimeShader: Any? = null

    val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shaderSource != null

    fun applyGlowParams(
        width: Float,
        height: Float,
        barAlpha: Float = 1.0f,
        glowAlpha: Float = 0.85f,
        gradientAlpha: Float = 0.5f,
        bend: Float = 0.0f
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val src = shaderSource ?: return
        runCatching {
            val shader = (runtimeShader as? RuntimeShader) ?: RuntimeShader(src).also {
                runtimeShader = it
            }
            shader.setFloatUniform("viewport", width, height)
            shader.setFloatUniform("texIn_dims", width, height)
            shader.setFloatUniform("bar_alpha", barAlpha)
            shader.setFloatUniform("glow_alpha", glowAlpha)
            shader.setFloatUniform("gradient_alpha", gradientAlpha)
            shader.setFloatUniform("bend", bend)
            shader.setFloatUniform("offsets_bar_gradient", 0f, 0f, 1f, 1f)
            shader.setFloatUniform("paraboladims", width * 0.5f, bend, 4f)
            shader.setFloatUniform("glowparams", 2.0f, glowAlpha)
            shader.setFloatUniform("center", width * 0.5f, height * 0.5f)
            shader.setFloatUniform("glowcolor", 1f, 1f, 1f, glowAlpha)
            shader.setFloatUniform("upShiftColor", 0.55f, 0.78f, 1f, 0.5f)
            shader.setFloatUniform("downShiftColor", 0.9f, 0.65f, 1f, 0.5f)
            paint.shader = shader
        }
    }

    fun draw(canvas: Canvas, width: Float, height: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && paint.shader != null) {
            canvas.drawRect(0f, 0f, width, height, paint)
        }
    }
}
