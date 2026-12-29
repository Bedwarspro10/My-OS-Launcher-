package com.coloros.lockscreen.ui.posteffect

import android.graphics.Color

/**
 * Port of `com.oplusos.systemui.common.util.GradientStrokeLineAdapter` tile templates.
 *
 * Each template is `StrokeParamsTemplate(strokeParams, innerShadowParams, opticsParams)` built in
 * `GradientStrokeLineAdapter$$ExternalSyntheticLambda0` from the `MixColorTile*Adapter` constants:
 *   tileInActiveTemplate      (lambda 0)  = Inactive stroke / Inactive inner shadow
 *   tileActiveTemplate        (lambda 2)  = Active stroke   / Active inner shadow
 *   tileInActiveTemplateDark  (lambda 18) = InactiveDark stroke / InactiveDark inner shadow
 *   tileActiveTemplateDark    (lambda 19) = ActiveDark stroke   / ActiveDark inner shadow
 * Optics params (TileInactive/ActiveOpticsParams) are NOT ported here — OpticsEffect isn't part of [OppoShaderBuilder].
 *
 * Every number below is a `const` from `MixColorTileStrokeLineAdapter.<clinit>` /
 * `MixColorTileInnerShadowAdapter.<clinit>`. Constructor order is
 * GradientStrokeLineParams(color, vNearSolid, vNearFade, vFarSolid, vFarFade, alphaNear, alphaFar,
 * tNearSolid, tNearFade, tFarSolid, tFarFade, ratio, pow, mix) and
 * InnerShadowParams(color, maxAlpha, minAlpha, noOffsetAlpha, range, x, y, scaleX, scaleY, pow, mix,
 * noOffsetRange, noOffsetPow, noOffsetMix).
 */
data class StrokeParamsTemplate(
    val strokeParams: GradientStrokeLineParams,
    val innerShadowParams: InnerShadowParams,
)

object GradientStrokeLineAdapter {

    // MixColorTileStrokeLineAdapter default colors (alpha is not uploaded to u_edgeArray, only rgb)
    private val STROKE_COLOR_ACTIVE = Color.parseColor("#C4FFFFFF")        // DEFAULT_ACTIVE / DEFAULT_DARK_ACTIVE
    private val STROKE_COLOR_INACTIVE = Color.parseColor("#D8FFFFFF")      // DEFAULT_INACTIVE
    private val STROKE_COLOR_INACTIVE_DARK = Color.parseColor("#A5FFFFFF") // DEFAULT_DARK_INACTIVE

    // MixColorTileInnerShadowAdapter.DEFAULT_SHADOW_COLOR
    private val SHADOW_COLOR = Color.parseColor("#FFFFFFFF")

    /** MixColorTileStrokeLineAdapter.INACTIVE_STROKE_LINE_PARAMS */
    private val INACTIVE_STROKE = GradientStrokeLineParams(
        strokeLineColor = STROKE_COLOR_INACTIVE,
        strokeLineVerticalNearSolid = 2f, strokeLineVerticalNearFade = 7f,
        strokeLineVerticalFarSolid = 2f, strokeLineVerticalFarFade = 4f,
        strokeLineAlphaNear = 0.25f, strokeLineAlphaFar = 0.6f,
        strokeLineTransverseNearSolid = 0.25f, strokeLineTransverseNearFade = 0.35f,
        strokeLineTransverseFarSolid = 0.15f, strokeLineTransverseFarFade = 0.35f,
        ratio = 0f, strokeLinePow = 10f, strokeLineMix = 0.5f,
    )

    /** MixColorTileStrokeLineAdapter.ACTIVE_STROKE_LINE_PARAMS */
    private val ACTIVE_STROKE = GradientStrokeLineParams(
        strokeLineColor = STROKE_COLOR_ACTIVE,
        strokeLineVerticalNearSolid = 1f, strokeLineVerticalNearFade = 8f,
        strokeLineVerticalFarSolid = 2f, strokeLineVerticalFarFade = 1f,
        strokeLineAlphaNear = 0.5f, strokeLineAlphaFar = 0.5f,
        strokeLineTransverseNearSolid = 0.3f, strokeLineTransverseNearFade = 0.3f,
        strokeLineTransverseFarSolid = 0.3f, strokeLineTransverseFarFade = 0.3f,
        ratio = 0f, strokeLinePow = 10f, strokeLineMix = 0.5f,
    )

    /** MixColorTileStrokeLineAdapter.INACTIVE_STROKE_LINE_PARAMS_DARK = base(alphaNear 0.7, alphaFar 0.8).withAlpha(0.5f) */
    private val INACTIVE_STROKE_DARK = GradientStrokeLineParams(
        strokeLineColor = STROKE_COLOR_INACTIVE_DARK,
        strokeLineVerticalNearSolid = 2f, strokeLineVerticalNearFade = 7f,
        strokeLineVerticalFarSolid = 2f, strokeLineVerticalFarFade = 4f,
        strokeLineAlphaNear = 0.7f * 0.5f, strokeLineAlphaFar = 0.8f * 0.5f,
        strokeLineTransverseNearSolid = 0.25f, strokeLineTransverseNearFade = 0.35f,
        strokeLineTransverseFarSolid = 0.15f, strokeLineTransverseFarFade = 0.35f,
        ratio = 0f, strokeLinePow = 10f, strokeLineMix = 0.5f,
    )

    /** MixColorTileStrokeLineAdapter.ACTIVE_STROKE_LINE_PARAMS_DARK (same numbers as light active, color #C4FFFFFF) */
    private val ACTIVE_STROKE_DARK = ACTIVE_STROKE

    private fun shadow(maxAlpha: Float, y: Float) = InnerShadowParams(
        shadowColor = SHADOW_COLOR,
        offsetShadowMaxAlpha = maxAlpha, offsetShadowMinAlpha = 0f, noOffsetShadowAlpha = 0f,
        offsetShadowRange = 40f, offsetShadowX = 0f, offsetShadowY = y,
        offsetShadowScaleX = 1.3f, offsetShadowScaleY = 1.3f,
        offsetShadowPow = 20f, offsetShadowMix = 0.5f,
        noOffsetShadowRange = 6f, noOffsetShadowPow = 20f, noOffsetShadowMix = 0.3f,
    )

    /** MixColorTileInnerShadowAdapter.INACTIVE_INNER_SHADOW_PARAMS / ACTIVE_INNER_SHADOW_PARAMS (identical constants) */
    private val INACTIVE_SHADOW = shadow(0.15f, 36f)
    private val ACTIVE_SHADOW = shadow(0.15f, 36f)

    /** MixColorTileInnerShadowAdapter.INACTIVE_INNER_SHADOW_PARAMS_DARK */
    private val INACTIVE_SHADOW_DARK = shadow(0.07f, 25f)

    /** MixColorTileInnerShadowAdapter.ACTIVE_INNER_SHADOW_PARAMS_DARK */
    private val ACTIVE_SHADOW_DARK = shadow(0.15f, 36f)

    val tileInActiveTemplate = StrokeParamsTemplate(INACTIVE_STROKE, INACTIVE_SHADOW)
    val tileActiveTemplate = StrokeParamsTemplate(ACTIVE_STROKE, ACTIVE_SHADOW)
    val tileInActiveTemplateDark = StrokeParamsTemplate(INACTIVE_STROKE_DARK, INACTIVE_SHADOW_DARK)
    val tileActiveTemplateDark = StrokeParamsTemplate(ACTIVE_STROKE_DARK, ACTIVE_SHADOW_DARK)

    fun tile(isNight: Boolean, isActive: Boolean): StrokeParamsTemplate = when {
        isNight && isActive -> tileActiveTemplateDark
        isNight -> tileInActiveTemplateDark
        isActive -> tileActiveTemplate
        else -> tileInActiveTemplate
    }
}
