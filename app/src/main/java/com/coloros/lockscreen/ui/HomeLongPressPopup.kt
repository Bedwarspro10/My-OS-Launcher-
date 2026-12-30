package com.coloros.lockscreen.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.zIndex
import androidx.compose.foundation.isSystemInDarkTheme
import com.coloros.lockscreen.ui.posteffect.OemDualBlurColor4
import com.coloros.lockscreen.ui.posteffect.OemDualBlurGlassLayer
import com.coloros.lockscreen.ui.posteffect.oemPopupSpotlightFeedback
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class PopupMenuRow(val title: String, val icon: String, val danger: Boolean = false)

/** App-side long-press popup, following the System Launcher menu layout and material data. */
@Composable
fun HomeLongPressPopupLayer(
    appLabel: String,
    appIconRes: Int,
    bounds: Rect,
    inDrawer: Boolean,
    backdropSnapshot: Bitmap?,
    scale: Float,
    onDismiss: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val density = LocalDensity.current
    val anim = remember(appLabel, bounds, inDrawer) { Animatable(0f) }
    LaunchedEffect(appLabel, bounds, inDrawer) {
        anim.animateTo(1f, tween(250, easing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)))
    }

    val rows = if (inDrawer) listOf(
        PopupMenuRow("App info", "App info"),
        PopupMenuRow("Share", "Share"),
        PopupMenuRow("Edit", "Edit"),
        PopupMenuRow("App Lock", "App Lock"),
        PopupMenuRow("Uninstall", "Uninstall", true),
    ) else if (appIconRes == 0) listOf(
        PopupMenuRow("Open folder", "Edit"),
        PopupMenuRow("Dissolve folder", "Edit"),
        PopupMenuRow("Remove", "Remove", true),
        PopupMenuRow("Edit home screen", "Edit"),
    ) else listOf(
        PopupMenuRow("Remove", "Remove"),
        PopupMenuRow("Uninstall", "Uninstall", true),
        PopupMenuRow("More features", "More features"),
    )

    BoxWithConstraints(
        Modifier.fillMaxSize().background(
            Color(0x4D1C2634).copy(alpha = (77f / 255f) * anim.value)
        ).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClick = onDismiss,
        )
    ) {
        val left = with(density) { bounds.left.toDp() }
        val top = with(density) { bounds.top.toDp() }
        val iconW = with(density) { bounds.width.toDp() }
        val width = 232.dp * scale // deep_shortcut_icon_text_width
        val rowDp = 48.8f // deep_shortcut_icon_text_item_height
        val height = (rowDp * rows.size + 16f).dp * scale
        val above = top > height + 40.dp
        val alignLeft = left + width <= maxWidth - 12.dp
        val x = (if (alignLeft) left else left + iconW - width).coerceIn(12.dp, maxWidth - width - 12.dp)
        val iconH = with(density) { bounds.height.toDp() }
        val rawY = if (above) top - height - 15.dp else top + iconH + 15.dp
        val y = rawY.coerceIn(12.dp, maxHeight - height - 12.dp)
        val cornerDp = 28.dp * scale
        val cornerPx = with(density) { cornerDp.toPx() }
        val originXPx = with(density) { x.toPx() }
        val originYPx = with(density) { y.toPx() }
        val firstColor = if (isDark) {
            OemDualBlurColor4(38f / 255f, 38f / 255f, 38f / 255f, 153f / 255f)
        } else {
            OemDualBlurColor4(238f / 255f, 238f / 255f, 238f / 255f, 191f / 255f)
        }
        val secondColor = if (isDark) {
            OemDualBlurColor4(38f / 255f, 38f / 255f, 38f / 255f, 153f / 255f)
        } else {
            OemDualBlurColor4(205f / 255f, 205f / 255f, 205f / 255f, 153f / 255f)
        }
        val shape = RoundedCornerShape(cornerDp)

        // Sharp duplicate of the pressed icon, matching the launcher's lifted icon treatment.
        // Home items are redrawn by LongPressResizeLayer at their real size.
        if (appIconRes != 0 && (inDrawer || LongPressResize.label == null)) Image(
            painter = painterResource(appIconRes), contentDescription = appLabel,
            modifier = Modifier.offset(left, top).size(iconW)
                .graphicsLayer {
                    val s = 1f + 0.06f * anim.value
                    scaleX = s; scaleY = s
                }.clip(RoundedCornerShape(percent = 26)).zIndex(2f),
            contentScale = ContentScale.Fit,
        )

        Box(
            Modifier.offset(x, y).width(width).height(height)
                .graphicsLayer {
                    val s = 0.6f + 0.4f * anim.value
                    scaleX = s; scaleY = s; alpha = anim.value
                    transformOrigin = TransformOrigin(0.5f, if (above) 1f else 0f)
                }
                .shadow(30.dp * scale, shape, clip = false, spotColor = Color.Black.copy(alpha = 0.5f))
                .clip(shape)
                .oemPopupSpotlightFeedback(isDark),
        ) {
            if (backdropSnapshot != null && !backdropSnapshot.isRecycled) {
                OemDualBlurGlassLayer(
                    sourceBitmap = backdropSnapshot,
                    bitmapToScreenScale = 1f,
                    originX = originXPx,
                    originY = originYPx,
                    blurRadiusPx = 25f,
                    cornerRadiusPx = cornerPx,
                    blendMode = 4,
                    blendColor1 = firstColor,
                    blendColor2 = secondColor,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                val fallback = if (isDark) Color(0x99262626) else Color(0xBFEEEEEE)
                Box(Modifier.matchParentSize().background(fallback, shape))
            }

            val rowHeight = rowDp.dp * scale
            var maskTop by remember(rows.size) { mutableFloatStateOf(8f) }
            var maskVisible by remember(rows.size) { mutableStateOf(false) }
            val maskAlpha by animateFloatAsState(
                if (maskVisible) 1f else 0f,
                tween(if (maskVisible) 70 else 120),
                label = "popupRowMaskAlpha",
            )
            val maskColor = if (isDark) Color(0x26FFFFFF) else Color(0x14000000)
            val maskJob = remember { arrayOfNulls<Job>(1) }
            val scope = rememberCoroutineScope()

            // Shared moving row mask: it follows the finger across rows with the OEM
            // 0.15 s critically-damped spring (the launcher calls lp1.a(0.0f)).
            Box(
                Modifier.matchParentSize().pointerInput(rows.size, rowHeight) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        maskVisible = true
                        fun rowAt(yPx: Float): Int? {
                            val yDp = yPx / density.density / scale
                            val index = ((yDp - 8f) / rowDp).toInt()
                            return index.takeIf { it in rows.indices && yDp >= 8f }
                        }
                        fun moveMask(index: Int) {
                            val target = 8f + index * rowDp
                            maskJob[0]?.cancel()
                            val from = maskTop
                            maskJob[0] = scope.launch {
                                val startNanos = androidx.compose.runtime.withFrameNanos { it }
                                while (true) {
                                    val now = androidx.compose.runtime.withFrameNanos { it }
                                    val sample = OemSpringPhysics.sample(
                                        from, target, 0f,
                                        (now - startNanos) / 1_000_000_000.0,
                                        bounce = 0f,
                                        response = 0.15f,
                                    )
                                    maskTop = sample.value
                                    if (kotlin.math.abs(sample.value - target) < 0.0005f && kotlin.math.abs(sample.velocity) < 0.005f) break
                                }
                                maskTop = target
                            }
                        }
                        var activeRow = rowAt(down.position.y)
                        activeRow?.let(::moveMask)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val nextRow = rowAt(change.position.y)
                            if (nextRow != null && nextRow != activeRow) {
                                activeRow = nextRow
                                moveMask(nextRow)
                            }
                        }
                        maskJob[0]?.cancel()
                        maskVisible = false
                    }
                }
            ) {
                if (maskAlpha > 0.001f) {
                    Box(
                        Modifier.offset(x = 8.dp * scale, y = maskTop.dp * scale)
                            .width(width - 16.dp * scale).height(rowHeight)
                            .alpha(maskAlpha).clip(RoundedCornerShape(16.dp * scale))
                            .background(maskColor)
                    )
                }
                Column(Modifier.fillMaxSize().padding(vertical = 8.dp * scale)) {
                    rows.forEachIndexed { idx, row ->
                        val textColor = when {
                            row.danger -> Color(0xFFE5484D)
                            isDark -> Color(0xE6FFFFFF) // coui_color_primary_neutral night
                            else -> Color(0xE6000000) // coui_color_primary_neutral light
                        }
                        Row(
                            Modifier.fillMaxWidth().height(rowHeight)
                                .clickable { onDismiss() }
                                .padding(start = 16.dp * scale, end = 16.dp * scale), // popup_padding_start / color_popup_padding_end
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Exact 24dp icon + 12dp gap = 52dp text start (color_deep_shortcuts_text_padding_start)
                            Box(Modifier.size(24.dp * scale), contentAlignment = Alignment.Center) {
                                LauncherIcon(row.icon, 24.dp * scale, textColor)
                            }
                            Spacer(Modifier.width(12.dp * scale))
                            androidx.compose.material3.Text(
                                text = row.title,
                                color = textColor,
                                fontSize = 15.sp * scale, // couiTextBodyL
                                lineHeight = (15f * 1.1321f).sp * scale, // coui_spacing_multiplier_body_l
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, // 400
                                maxLines = 1,
                            )
                            if (row.title == "More features") {
                                Spacer(Modifier.weight(1f))
                                androidx.compose.material3.Text(
                                    text = "︿\n﹀",
                                    color = textColor.copy(alpha = 0.35f),
                                    fontSize = 9.sp * scale,
                                    lineHeight = 9.sp * scale,
                                )
                            }
                        }
                        if (idx < rows.lastIndex) {
                            Box(
                                Modifier.fillMaxWidth()
                                    .padding(start = 52.dp * scale, end = 16.dp * scale)
                                    .height(0.33.dp) // coui_list_divider_height
                                    .background(if (isDark) Color(0x1FFFFFFF) else Color(0x14000000))
                            )
                        }
                    }
                }
            }
        }
    }
}
