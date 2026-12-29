package com.coloros.lockscreen.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Outline + corner arc. The outline sticks to the finger while dragging, then springs
 * back onto the content ([width] x [height]) on release.
 */
@Composable
internal fun ResizeFrame(
    left: Dp, top: Dp, width: Dp, height: Dp, radius: Dp,
    onDrag: (Dp, Dp) -> Unit,
    onEnd: () -> Unit,
    onStart: () -> Unit = {},
) {
    var finger by remember { mutableStateOf<Pair<Dp, Dp>?>(null) }
    val w by animateDpAsState(
        finger?.first ?: width,
        if (finger != null) snap() else OemTracedAnimations.folderExpandSpring(), label = "frameW",
    )
    val h by animateDpAsState(
        finger?.second ?: height,
        if (finger != null) snap() else OemTracedAnimations.folderExpandSpring(), label = "frameH",
    )
    val density = LocalDensity.current
    val latestWidth by rememberUpdatedState(width)
    val latestHeight by rememberUpdatedState(height)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    val start by rememberUpdatedState(onStart)

    if (finger != null) Canvas(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset(left, top).size(w, h)) {
        drawRoundRect(
            Color.White.copy(alpha = 0.75f),
            cornerRadius = CornerRadius(radius.toPx()),
            style = Stroke(1.2.dp.toPx()),
        )
    }
    Canvas(
        Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
            .offset(left + w - 20.dp, top + h - 20.dp).size(36.dp).pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { finger = latestWidth to latestHeight; start() },
                onDragEnd = { finger = null; end() },
                onDragCancel = { finger = null; end() },
            ) { change, amount ->
                change.consume()
                val now = finger ?: return@detectDragGestures
                val next = with(density) {
                    (now.first + amount.x.toDp()).coerceAtLeast(32.dp) to
                        (now.second + amount.y.toDp()).coerceAtLeast(32.dp)
                }
                finger = next
                drag(next.first, next.second)
            }
        }
    ) {
        // Quarter circle hugging the corner; the corner sits at (20dp, 20dp) of this box.
        val r = 17.dp.toPx()
        val c = 8.dp.toPx()
        drawArc(
            Color.White, 8f, 74f, false, Offset(c, c), Size(r, r),
            style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/** The long-pressed home item, so its arc can sit above the popup's scrim. */
internal object LongPressResize {
    var label by mutableStateOf<String?>(null)
    var rect by mutableStateOf(Rect.Zero)
    var radius by mutableStateOf(14.dp)
    var dragging by mutableStateOf(false)
    var content by mutableStateOf<(@Composable (Modifier) -> Unit)?>(null)
    var onDrag: (Dp, Dp) -> Unit = { _, _ -> }
    var onEnd: () -> Unit = {}

    fun clear() {
        label = null
        dragging = false
        content = null
    }
}

/** Draw this after the popup. Dragging the arc closes the menu and resizes right away. */
@Composable
internal fun LongPressResizeLayer(popupOpen: Boolean, closePopup: () -> Unit) {
    val session = LongPressResize
    LaunchedEffect(popupOpen) { if (!popupOpen && !session.dragging) session.clear() }
    if (session.label == null) return
    val density = LocalDensity.current
    with(density) {
        val left = session.rect.left.toDp()
        val top = session.rect.top.toDp()
        val width = session.rect.width.toDp()
        val height = session.rect.height.toDp()
        Box(Modifier.fillMaxSize()) {
            // Sharp copy of the pressed item while the rest of Home is blurred.
            if (popupOpen) session.content?.invoke(Modifier.offset(left, top).size(width, height))
            ResizeFrame(
                left, top, width, height, session.radius,
                onDrag = { w, h -> session.onDrag(w, h) },
                onStart = { session.dragging = true; closePopup() },
                onEnd = { session.onEnd(); session.clear() },
            )
        }
    }
}
