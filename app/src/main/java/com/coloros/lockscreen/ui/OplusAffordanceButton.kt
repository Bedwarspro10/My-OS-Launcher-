package com.coloros.lockscreen.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.coloros.lockscreen.ui.posteffect.LocalBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.OemDualBlurGlassLayer
import com.coloros.lockscreen.ui.posteffect.OemMaterialPresetOverlay
import com.coloros.lockscreen.ui.posteffect.ColorOS17LiquidAcrylicOemData
import kotlin.math.roundToInt

/**
 * keyguard_bottom_area.xml start_button / end_button:
 * 80x80dp view, 24dp padding to the screen edges, 8dp to the far sides -> 48dp circle.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OplusAffordanceButton(
    @DrawableRes icon: Int,
    description: String,
    isStart: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val blurred = LocalBlurredWallpaper.current
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = modifier
            .size(80.dp)
            .oemOutwardPressFeedback()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(
                start = if (isStart) 24.dp else 8.dp,
                end = if (isStart) 8.dp else 24.dp,
                top = 8.dp,
                bottom = 24.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .onGloballyPositioned { origin = it.positionInRoot() }
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Keep the previous wallpaper blur underneath as a graceful fallback if
            // the device cannot create an ES 3.0 context for the OEM pipeline.
            Box(
                modifier = Modifier.fillMaxSize().drawBehind {
                    blurred?.let {
                        drawImage(
                            image = it.bitmap.asImageBitmap(),
                            dstOffset = IntOffset(-origin.x.roundToInt(), -origin.y.roundToInt()),
                            dstSize = IntSize(
                                (it.bitmap.width * it.scale).roundToInt(),
                                (it.bitmap.height * it.scale).roundToInt(),
                            ),
                        )
                    }
                },
            )
            // Use the copied Launcher dual-blur GLSL engine on the unblurred wallpaper snapshot.
            val rawSource = blurred?.sourceBitmap
            if (rawSource != null) {
                OemDualBlurGlassLayer(
                    sourceBitmap = rawSource,
                    bitmapToScreenScale = blurred.sourceScale,
                    originX = origin.x,
                    originY = origin.y,
                    blurRadiusPx = ColorOS17LiquidAcrylicOemData.materialPresets.getValue("i").blurRadiusPx,
                    cornerRadiusPx = with(density) { 24.dp.toPx() },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawCircle(Color(0x66808080))
                        drawCircle(
                            Brush.verticalGradient(
                                listOf(Color(0x1AFFFFFF), Color.Transparent),
                                endY = size.height / 2f,
                            )
                        )
                        // affordance_background_circle_stroke: 0.3 of a 34 viewport, white 10%
                        val w = size.width * 0.3f / 34f
                        drawCircle(Color.White.copy(alpha = 0.1f), size.width / 2f - w / 2f, style = Stroke(w))
                    },
            )
            // lg1.i / lg1.t: exact 25 px, #3F333333 OVERLAY + #3FFFFFFF LUMINOSITY.
            OemMaterialPresetOverlay(
                preset = ColorOS17LiquidAcrylicOemData.materialPresets.getValue("i"),
                modifier = Modifier.fillMaxSize(),
            )
            OemSpotlightOverlay(Modifier.fillMaxSize())
            Image(painterResource(icon), description, Modifier.size(24.dp))
        }
    }
}
