package com.coloros.lockscreen.ui

import android.graphics.Color as AndroidColor
import com.coloros.lockscreen.ui.posteffect.GradientStrokeLineParams
import com.coloros.lockscreen.ui.posteffect.InnerShadowParams
import com.coloros.lockscreen.ui.posteffect.ShaderBlendParam

/**
 * Source-derived edit-mode material profiles from ColorOS 17 System Launcher:
 * LauncherMaterialEffectUtils.BlurServiceEffectType (IDs 11 and 12),
 * BlurUtils.BlurMaterialColor, nb4 and bv4.
 *
 * The IDs document which system blur service the OEM calls. A third-party Compose
 * app cannot call that privileged Launcher blur service; these values reproduce
 * its public shader/stroke/shadow parameters in the bundled AGSL renderer instead.
 */
internal data class LauncherToggleGlassProfile(
    val blurServiceType: Int,
    val scene: String,
    val cornerRadiusDp: Float,
    val blurLayers: List<ShaderBlendParam>,
    val stroke: GradientStrokeLineParams,
    val innerShadow: InnerShadowParams,
)

internal object LauncherToggleGlassProfiles {
    // lg1.i preset: #3F333333 overlay + #3FFFFFFF luminosity.
    // Not the launcher's BlurUtils pair: painted as two overlay layers, that pair
    // (with an opaque #FF333333) turned the buttons almost black.
    private val normalOverlayLayers = listOf(
        ShaderBlendParam(2, AndroidColor.parseColor("#3F333333")),
        ShaderBlendParam(5, AndroidColor.parseColor("#3FFFFFFF")),
    )

    // LauncherMaterialEffectUtils.TOGGLE_TOP_BUTTON (blur service type 11).
    val top = LauncherToggleGlassProfile(
        blurServiceType = 11,
        scene = "toggle_top_button",
        cornerRadiusDp = 15f,
        blurLayers = normalOverlayLayers,
        stroke = GradientStrokeLineParams(
            strokeLineColor = AndroidColor.WHITE,
            strokeLineVerticalNearSolid = 2.0f,
            strokeLineVerticalNearFade = 4.5f,
            strokeLineVerticalFarSolid = 2.5f,
            strokeLineVerticalFarFade = 2.0f,
            strokeLineAlphaNear = 0.35f,
            strokeLineAlphaFar = 0.4f,
            strokeLineTransverseNearSolid = 0.05f,
            strokeLineTransverseNearFade = 0.5f,
            strokeLineTransverseFarSolid = 0.05f,
            strokeLineTransverseFarFade = 0.35f,
            ratio = 0.0f,
            strokeLinePow = 0.8f,
            strokeLineMix = 0.5f,
        ),
        innerShadow = InnerShadowParams(
            shadowColor = AndroidColor.WHITE,
            offsetShadowMaxAlpha = 0.1f,
            offsetShadowMinAlpha = 0f,
            noOffsetShadowAlpha = 0.04f,
            offsetShadowRange = 40f,
            offsetShadowX = 0f,
            offsetShadowY = 30f,
            offsetShadowScaleX = 1.2f,
            offsetShadowScaleY = 1.8f,
            offsetShadowPow = 10f,
            offsetShadowMix = 0.5f,
            noOffsetShadowRange = 9f,
            noOffsetShadowPow = 4f,
            noOffsetShadowMix = 0.5f,
        ),
    )

    // LauncherMaterialEffectUtils.TOGGLE_BOTTOM_BUTTON (blur service type 12).
    val bottom = LauncherToggleGlassProfile(
        blurServiceType = 12,
        scene = "toggle_press_feedback",
        cornerRadiusDp = 24f,
        blurLayers = normalOverlayLayers,
        stroke = GradientStrokeLineParams(
            strokeLineColor = AndroidColor.WHITE,
            strokeLineVerticalNearSolid = 2.0f,
            strokeLineVerticalNearFade = 4.5f,
            strokeLineVerticalFarSolid = 2.0f,
            strokeLineVerticalFarFade = 2.0f,
            strokeLineAlphaNear = 0.3f,
            strokeLineAlphaFar = 0.4f,
            strokeLineTransverseNearSolid = 0.05f,
            strokeLineTransverseNearFade = 0.45f,
            strokeLineTransverseFarSolid = 0.05f,
            strokeLineTransverseFarFade = 0.3f,
            ratio = 0.0f,
            strokeLinePow = 0.8f,
            strokeLineMix = 0.5f,
        ),
        innerShadow = InnerShadowParams(
            shadowColor = AndroidColor.WHITE,
            offsetShadowMaxAlpha = 0.1f,
            offsetShadowMinAlpha = 0f,
            noOffsetShadowAlpha = 0.04f,
            offsetShadowRange = 40f,
            offsetShadowX = 0f,
            offsetShadowY = 50f,
            offsetShadowScaleX = 1.2f,
            offsetShadowScaleY = 1.8f,
            offsetShadowPow = 10f,
            offsetShadowMix = 0.5f,
            noOffsetShadowRange = 9f,
            noOffsetShadowPow = 4f,
            noOffsetShadowMix = 0.5f,
        ),
    )
}
