package com.coloros.lockscreen.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * App-local reproduction of the Clock APK's per-element OneShot geometry transition.
 * OEM IPC/SurfaceControl hosting is replaced by this composable overlay because both scenes
 * (Keyguard and Launcher) are owned by this simulator process.
 */
@Composable
internal fun OemOneShotDigits(
    progress: () -> Float,
    lockBounds: Map<String, Rect>,
    homeBounds: Map<String, Rect>,
    unlock: Boolean,
    lockLayout: ClockLayout,
    lockFont: ClockFont,
    lockFontSize: Float,
    wallpaper: Bitmap,
    textured: Boolean,
    tint: Int?,
    hour: String,
    minute: String,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val fromBounds = if (unlock) lockBounds else homeBounds
    val toBounds = if (unlock) homeBounds else lockBounds
    val fromKind = if (lockLayout == ClockLayout.STACKED) OemTimeDigitStaggerPlan.LayoutKind.V
        else OemTimeDigitStaggerPlan.LayoutKind.H
    val toKind = fromKind
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    // Stock TimeDigitStaggerPlan receives Math.hypot(displayMetrics.widthPixels, heightPixels).
    val screenDiagonal = remember(metrics.widthPixels, metrics.heightPixels) {
        kotlin.math.hypot(metrics.widthPixels.toFloat(), metrics.heightPixels.toFloat()).coerceAtLeast(1f)
    }
    val includeSymbol = OemTimeDigitStaggerPlan.TIME_SYMBOL in fromBounds ||
        OemTimeDigitStaggerPlan.TIME_SYMBOL in toBounds
    val plan = remember(fromBounds, toBounds, fromKind, toKind, unlock, lockLayout, screenDiagonal, includeSymbol) {
        OemTimeDigitStaggerPlan.compute(
            from = fromBounds,
            to = toBounds,
            fromKind = fromKind,
            toKind = toKind,
            isUnlock = unlock,
            style3 = lockLayout == ClockLayout.STACKED,
            includeSymbol = includeSymbol,
            screenDiagonal = screenDiagonal,
        )
    }

    Box(modifier.fillMaxSize()) {
        plan.order.forEach { key ->
            val from = fromBounds[key]
            val to = toBounds[key]
            if (from != null || to != null) {
                val start = from ?: to!!
                val end = to ?: from!!
                val response = plan.response(key)
                val bounce = plan.bounce(key)
                // LauncherLayoutTransitionProfile.unlockDigitStepSpecs(): translation/scale
                // retain the stagger plan spring; alpha uses nonTransDigitProperty(..., 0.00390625f)
                // which overrides springBounce to 0.3 and springResponse to 0.0.
                val spring = remember(response, bounce) {
                    OppoSpringInterpolator(response.toDouble(), bounce.toDouble())
                }
                val alphaResponse = when {
                    key == OemTimeDigitStaggerPlan.TIME_SYMBOL && unlock -> 0.1f
                    key == OemTimeDigitStaggerPlan.TIME_SYMBOL && !unlock -> 0.25f
                    else -> 0.0f
                }
                val alphaBounce = if (key == OemTimeDigitStaggerPlan.TIME_SYMBOL) 0f else 0.3f
                val alphaSpring = remember(alphaResponse, alphaBounce) {
                    OppoSpringInterpolator(alphaResponse.toDouble(), alphaBounce.toDouble())
                }
                // Read inside graphicsLayer only, so a frame never recomposes the glass layers.
                fun eased() = spring.getInterpolation(progress())
                fun easedAlpha() = alphaSpring.getInterpolation(progress()).coerceIn(0f, 1f)
                // Fade the flying copy into the real Home clock over the last 15% near Home.
                fun handover() = ((if (unlock) 1f - progress() else progress()) / 0.4f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                val startWidth = start.width.coerceAtLeast(1f)
                val startHeight = start.height.coerceAtLeast(1f)
                val deltaCenterX = end.center.x - start.center.x
                val deltaCenterY = end.center.y - start.center.y
                val targetScaleX = end.width.coerceAtLeast(1f) / startWidth
                val targetScaleY = end.height.coerceAtLeast(1f) / startHeight
                val region = when (key) {
                    OemTimeDigitStaggerPlan.HOUR_TENS -> GlassRegion.HOUR_TENS
                    OemTimeDigitStaggerPlan.HOUR_ONES -> GlassRegion.HOUR_ONES
                    OemTimeDigitStaggerPlan.MINUTE_TENS -> GlassRegion.MINUTE_TENS
                    OemTimeDigitStaggerPlan.MINUTE_ONES -> GlassRegion.MINUTE_ONES
                    else -> GlassRegion.TIME_SEPARATOR
                }
                val character = when (key) {
                    OemTimeDigitStaggerPlan.HOUR_TENS -> hour.getOrNull(0)?.toString().orEmpty()
                    OemTimeDigitStaggerPlan.HOUR_ONES -> hour.getOrNull(1)?.toString().orEmpty()
                    OemTimeDigitStaggerPlan.MINUTE_TENS -> minute.getOrNull(0)?.toString().orEmpty()
                    OemTimeDigitStaggerPlan.MINUTE_ONES -> minute.getOrNull(1)?.toString().orEmpty()
                    OemTimeDigitStaggerPlan.TIME_SYMBOL -> ":"
                    else -> ""
                }
                if (character.isNotEmpty()) {
                    val fromFont = lockFont
                    val toFont = lockFont
                    val fromFontSize = lockFontSize
                    val toFontSize = lockFontSize
                    val widthPx = startWidth.roundToInt().coerceAtLeast(1)
                    val heightPx = startHeight.roundToInt().coerceAtLeast(1)
                    val boxW = widthPx + GLYPH_PAD_PX * 2
                    val boxH = heightPx + GLYPH_PAD_PX * 2
                    val w = with(density) { boxW.toDp() }
                    val h = with(density) { boxH.toDp() }
                    Box(
                        Modifier
                            .offset { IntOffset(start.left.roundToInt() - GLYPH_PAD_PX, start.top.roundToInt() - GLYPH_PAD_PX) }
                            .requiredSize(w, h)
                            .graphicsLayer {
                                translationX = deltaCenterX * eased()
                                translationY = deltaCenterY * eased()
                                scaleX = (1f + (targetScaleX - 1f) * eased()).coerceAtLeast(0.05f)
                                scaleY = (1f + (targetScaleY - 1f) * eased()).coerceAtLeast(0.05f)
                                alpha = handover() * (if (from == null) easedAlpha() else if (to == null) 1f - easedAlpha() else 1f)
                            }
                    ) {
                        if (fromFont == toFont && fromFontSize == toFontSize) {
                            OemOneShotGlyph(
                                character = character, font = fromFont, clockSize = fromFontSize, wallpaper = wallpaper,
                                region = region, textured = textured, tint = tint, hasColon = includeSymbol,
                                widthPx = widthPx, heightPx = heightPx, modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = 1f - easedAlpha() }) {
                            OemOneShotGlyph(
                                character = character, font = fromFont, clockSize = fromFontSize, wallpaper = wallpaper,
                                region = region, textured = textured, tint = tint, hasColon = includeSymbol,
                                widthPx = widthPx, heightPx = heightPx, modifier = Modifier.fillMaxSize(),
                            )
                            }
                            Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = easedAlpha() }) {
                            OemOneShotGlyph(
                                character = character, font = toFont, clockSize = toFontSize, wallpaper = wallpaper,
                                region = region, textured = textured, tint = tint, hasColon = includeSymbol,
                                widthPx = widthPx, heightPx = heightPx, modifier = Modifier.fillMaxSize(),
                            )
                            }
                        }
                    }
                }
            }
        }
    }
}
