package com.coloros.lockscreen.ui.posteffect

import android.content.Context
import android.graphics.Color

/**
 * Loads the original ColorOS 17 Launcher shader text without rewriting it.
 * GLSL files are intended for an OpenGL ES 3.0 pipeline; AGSL files require
 * RuntimeShader and must not be passed to GLES as GLSL.
 */
object ColorOS17OemShaderAssets {
    fun read(context: Context, relativePath: String): String =
        context.assets.open(relativePath).bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun displayFragment(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.DISPLAY_FRAGMENT)

    fun displayVertex(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.DISPLAY_VERTEX)

    fun blurDownFragment(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.BLUR_DOWN_FRAGMENT)

    fun blurDownVertex(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.BLUR_DOWN_VERTEX)

    fun blurUpFragment(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.BLUR_UP_FRAGMENT)

    fun blurUpVertex(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.BLUR_UP_VERTEX)

    fun gaussianBlurFragment(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.GAUSSIAN_BLUR_FRAGMENT)

    fun gaussianBlurVertex(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.GAUSSIAN_BLUR_VERTEX)

    fun chromatic(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.CHROMATIC_AGSL)

    fun barGlow(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.BARGLOW_AGSL)

    fun spotlight(context: Context) =
        read(context, ColorOS17LiquidAcrylicOemData.SPOTLIGHT_AGSL)

    fun materialColors(key: String): Pair<Int, Int> {
        val preset = requireNotNull(ColorOS17LiquidAcrylicOemData.materialPresets[key]) {
            "Unknown ColorOS 17 material preset: $key"
        }
        return Color.parseColor(preset.firstColor) to Color.parseColor(preset.secondColor)
    }
}
