package com.coloros.lockscreen.ui.posteffect

import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode as ComposeBlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp

/**
 * Applies the two original lg1/ kg1 material colour layers over the rendered
 * wallpaper backdrop in source order. Compose routes these blend operations
 * through Android's Skia backend, matching the corresponding Android BlendMode
 * equations without substituting a hand-written blend approximation.
 */
@Composable
fun OemMaterialPresetOverlay(
    preset: MaterialPreset,
    modifier: Modifier = Modifier,
) {
    val firstColor = Color(AndroidColor.parseColor(preset.firstColor))
    val secondColor = Color(AndroidColor.parseColor(preset.secondColor))
    val firstMode = preset.firstMode.toComposeMode()
    val secondMode = preset.secondMode.toComposeMode()
    Canvas(modifier) {
        drawRect(firstColor, blendMode = firstMode)
        drawRect(secondColor, blendMode = secondMode)
    }
}

private fun OemBlendMode.toComposeMode(): ComposeBlendMode = when (this) {
    OemBlendMode.SRC_OVER -> ComposeBlendMode.SrcOver
    OemBlendMode.COLOR_DODGE -> ComposeBlendMode.ColorDodge
    OemBlendMode.LUMINOSITY -> ComposeBlendMode.Luminosity
    OemBlendMode.OVERLAY -> ComposeBlendMode.Overlay
}


/**
 * Launcher-facing surface that samples the same full-screen wallpaper source,
 * executes the OEM dual-blur pipeline, then applies a selected lg1/ kg1 material
 * preset in its original two-layer order. `presetKey="t"` is used by immersive
 * home-screen pills; `presetKey="i"` is used by keyguard affordance buttons.
 */
@Composable
fun OemLauncherMaterialSurface(
    presetKey: String,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(cornerRadius),
    baseTint: Color = Color.Transparent,
    spotlight: Boolean = true,
    // A live OEM GL layer costs one TextureView, thread and EGL context each; too slow for the launcher.
    liveGl: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val blurred = LocalBlurredWallpaper.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    var origin by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val preset = ColorOS17LiquidAcrylicOemData.materialPresets.getValue(presetKey)
    Box(
        modifier = modifier
            .then(if (spotlight) Modifier.oemSpotlightFeedback() else Modifier)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .clip(shape),
    ) {
        val source = if (liveGl) blurred?.sourceBitmap else null
        if (blurred != null && source != null) {
            OemDualBlurGlassLayer(
                sourceBitmap = source,
                bitmapToScreenScale = blurred.sourceScale,
                originX = origin.x,
                originY = origin.y,
                blurRadiusPx = preset.blurRadiusPx,
                cornerRadiusPx = with(density) { cornerRadius.toPx() },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                blurred?.let {
                    drawImage(
                        image = it.bitmap.asImageBitmap(),
                        dstOffset = androidx.compose.ui.unit.IntOffset(
                            -origin.x.toInt(), -origin.y.toInt()
                        ),
                        dstSize = androidx.compose.ui.unit.IntSize(
                            (it.bitmap.width * it.scale).roundToInt(),
                            (it.bitmap.height * it.scale).roundToInt(),
                        ),
                    )
                }
            }
        }
        // The launcher background tint is drawn below the two OEM material layers.
        // This keeps the source order: backdrop -> view tint -> lg1/kg1 blend layers -> content.
        if (baseTint.alpha > 0f) {
            Canvas(Modifier.fillMaxSize()) { drawRect(baseTint) }
        }
        OemMaterialPresetOverlay(preset, Modifier.fillMaxSize())
        content()
    }
}
