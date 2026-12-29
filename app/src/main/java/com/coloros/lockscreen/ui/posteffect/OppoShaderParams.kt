package com.coloros.lockscreen.ui.posteffect

import android.graphics.Color

/** `com.oplus.posteffect.agsl.ShaderBlendParam` — mode is the `doBlend` id (2 = OVERLAY, 3 = DODGE_BG/colorDodge, 5 = LUMINOSITY). */
data class ShaderBlendParam(val mode: Int, val color: Int) {
    companion object {
        const val MODE_OVERLAY = 2
        const val MODE_COLOR_DODGE = 3
        const val MODE_LUMINOSITY = 5

        /** `ShaderBlendParam$Companion.toFloatArray` — [mode, r, g, b, a] (0..1) per entry. */
        fun toFloatArray(list: List<ShaderBlendParam>): FloatArray {
            val out = FloatArray(list.size * 5)
            list.forEachIndexed { i, p ->
                val o = i * 5
                out[o] = p.mode.toFloat()
                out[o + 1] = Color.red(p.color) / 255f
                out[o + 2] = Color.green(p.color) / 255f
                out[o + 3] = Color.blue(p.color) / 255f
                out[o + 4] = Color.alpha(p.color) / 255f
            }
            return out
        }

        /** DrawableShader.updateShaderBlendParams: mode m sets mask bit (1 shl (m - 1)). */
        fun maskOf(list: List<ShaderBlendParam>): Int =
            list.fold(0) { acc, p -> if (p.mode in 1..10) acc or (1 shl (p.mode - 1)) else acc }
    }
}

/** `com.oplusos.systemui.common.blurability.MixColorWithShader(topMode, topLayerColor, bottomMode, bottomLayerColor)`. */
data class MixColorWithShader(
    val topMode: Int,
    val topLayerColor: Int,
    val bottomMode: Int,
    val bottomLayerColor: Int,
)

/**
 * Exact constants from `QSBlurConfigProvider.<clinit>` and `NotifiAndQsPlatformBlurExKt.<clinit>`,
 * plus the layer ordering of `ShaderBlendParamHelper.updateMixMultiShaderParams`.
 */
object QsBlurConfig {
    // QS_INACTIVE_*_MIX_COLOR  (mode 5 top / mode 3 bottom)
    val QS_INACTIVE_NIGHT = MixColorWithShader(5, Color.parseColor("#40404040"), 3, Color.parseColor("#667B7B7B"))
    val QS_INACTIVE_LIGHT = MixColorWithShader(5, Color.parseColor("#19404040"), 3, Color.parseColor("#4D737373"))

    // QS_ACTIVE_*_MIX_COLOR  (DEFAULT_ACTIVE_*)
    val QS_ACTIVE_NIGHT = MixColorWithShader(5, Color.parseColor("#7DE6E6E6"), 3, Color.parseColor("#40CCCCCC"))
    val QS_ACTIVE_LIGHT = MixColorWithShader(5, Color.parseColor("#73E6E6E6"), 3, Color.parseColor("#40CCCCCC"))

    // NotifiAndQsPlatformBlurExKt.PANEL_*_MIX_COLOR (background layer under the tile when the panel stack is enabled)
    val PANEL_NIGHT = MixColorWithShader(5, Color.parseColor("#A6000000"), 2, Color.parseColor("#33999999"))
    val PANEL_LIGHT = MixColorWithShader(5, Color.parseColor("#98050505"), 2, Color.parseColor("#66999999"))

    fun tile(isNight: Boolean, isActive: Boolean): MixColorWithShader = when {
        isNight && isActive -> QS_ACTIVE_NIGHT
        isNight -> QS_INACTIVE_NIGHT
        isActive -> QS_ACTIVE_LIGHT
        else -> QS_INACTIVE_LIGHT
    }

    /** ShaderBlendParamHelper.colorWithBlurAmount: alpha = (alpha * blurAmount).toInt(), RGB kept. */
    private fun colorWithBlurAmount(color: Int, blurAmount: Float): Int {
        val a = (Color.alpha(color) * blurAmount).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    /**
     * Order from updateMixMultiShaderParams: [background top, background bottom, foreground top, foreground bottom].
     * Background = panel mix (alpha scaled by blurAmount), foreground = tile mix (unscaled).
     * With [includePanelBackdrop] = false only the tile's two layers are emitted.
     */
    fun layers(
        isNight: Boolean,
        isActive: Boolean,
        includePanelBackdrop: Boolean,
        blurAmount: Float = 1f,
    ): List<ShaderBlendParam> {
        val tile = tile(isNight, isActive)
        val out = ArrayList<ShaderBlendParam>(4)
        if (includePanelBackdrop) {
            val panel = if (isNight) PANEL_NIGHT else PANEL_LIGHT
            out += ShaderBlendParam(panel.topMode, colorWithBlurAmount(panel.topLayerColor, blurAmount))
            out += ShaderBlendParam(panel.bottomMode, colorWithBlurAmount(panel.bottomLayerColor, blurAmount))
        }
        out += ShaderBlendParam(tile.topMode, tile.topLayerColor)
        out += ShaderBlendParam(tile.bottomMode, tile.bottomLayerColor)
        return out
    }
}

/** `GradientStrokeLineParams` — defaults identical to OPPO (all zero = invalid/disabled). */
data class GradientStrokeLineParams(
    val strokeLineColor: Int = Color.WHITE,
    val strokeLineVerticalNearSolid: Float = 0f,
    val strokeLineVerticalNearFade: Float = 0f,
    val strokeLineVerticalFarSolid: Float = 0f,
    val strokeLineVerticalFarFade: Float = 0f,
    val strokeLineAlphaNear: Float = 0f,
    val strokeLineAlphaFar: Float = 0f,
    val strokeLineTransverseNearSolid: Float = 0f,
    val strokeLineTransverseNearFade: Float = 0f,
    val strokeLineTransverseFarSolid: Float = 0f,
    val strokeLineTransverseFarFade: Float = 0f,
    val ratio: Float = 0f,
    val strokeLinePow: Float = 0f,
    val strokeLineMix: Float = 0f,
) {
    /** GradientStrokeLineParams.isValid() */
    val isValid: Boolean get() = strokeLineAlphaNear > 0f || strokeLineAlphaFar > 0f

    /** GradientStrokeLineParamsKt.setGradientStrokeLineUniform → `u_edgeArray[16]` */
    fun toUniform(): FloatArray = floatArrayOf(
        Color.red(strokeLineColor) / 255f,
        Color.green(strokeLineColor) / 255f,
        Color.blue(strokeLineColor) / 255f,
        strokeLineVerticalNearSolid,
        strokeLineVerticalNearFade + strokeLineVerticalNearSolid,
        strokeLineVerticalFarSolid,
        strokeLineVerticalFarFade + strokeLineVerticalFarSolid,
        strokeLineAlphaNear,
        strokeLineAlphaFar,
        strokeLineTransverseNearSolid,
        strokeLineTransverseNearFade + strokeLineTransverseNearSolid,
        strokeLineTransverseFarSolid,
        strokeLineTransverseFarFade + strokeLineTransverseFarSolid,
        ratio,
        strokeLinePow,
        strokeLineMix,
    )
}

/** `InnerShadowParams` — defaults identical to OPPO (disabled). */
data class InnerShadowParams(
    val shadowColor: Int = Color.WHITE,
    val offsetShadowMaxAlpha: Float = 0f,
    val offsetShadowMinAlpha: Float = 0f,
    val noOffsetShadowAlpha: Float = 0f,
    val offsetShadowRange: Float = 0f,
    val offsetShadowX: Float = 0f,
    val offsetShadowY: Float = 0f,
    val offsetShadowScaleX: Float = 1f,
    val offsetShadowScaleY: Float = 1f,
    val offsetShadowPow: Float = 1f,
    val offsetShadowMix: Float = 0f,
    val noOffsetShadowRange: Float = 0f,
    val noOffsetShadowPow: Float = 1f,
    val noOffsetShadowMix: Float = 0f,
) {
    /** InnerShadowEffect.isEnabled() */
    val isEnabled: Boolean
        get() = (offsetShadowMaxAlpha > 0f || noOffsetShadowAlpha > 0f || offsetShadowMinAlpha > 0f) &&
            (offsetShadowRange > 0f || noOffsetShadowRange > 0f)

    /** InnerShadowParamsKt.setInnerShadowUniform → `u_shadowArray[16]` */
    fun toUniform(): FloatArray = floatArrayOf(
        Color.red(shadowColor) / 255f,
        Color.green(shadowColor) / 255f,
        Color.blue(shadowColor) / 255f,
        offsetShadowMaxAlpha,
        offsetShadowMinAlpha,
        noOffsetShadowAlpha,
        offsetShadowRange,
        offsetShadowX,
        offsetShadowY,
        offsetShadowScaleX,
        offsetShadowScaleY,
        offsetShadowPow,
        offsetShadowMix,
        noOffsetShadowRange,
        noOffsetShadowPow,
        noOffsetShadowMix,
    )
}
