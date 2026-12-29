package com.coloros.lockscreen.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Widget heights for 4x1, 4x2, 4x3, 4x4. Estimated from the screen recording. */
private val Sizes = listOf(84f, 190f, 280f, 360f)

internal object FluxState {
    var removed by mutableStateOf(false)
    var size by mutableIntStateOf(2)
    var sync by mutableStateOf(false)
}

@Composable
internal fun FluxClockWidget(
    settings: ClockSettings,
    onSettings: (ClockSettings) -> Unit,
    modifier: Modifier,
    content: @Composable (width: Dp, height: Dp) -> Unit,
    homeEditing: Boolean = false,
    bottomLimit: Dp = 420.dp,
) {
    if (FluxState.removed) return
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("flux_clock", Context.MODE_PRIVATE) }
    remember { FluxState.size = prefs.getInt("size", 2); 0 }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val height = remember { Animatable(prefs.getFloat("h", Sizes[FluxState.size])) }
    // Negative = never resized: use the full width.
    val width = remember { Animatable(prefs.getFloat("w", -1f)) }
    var y by remember { mutableFloatStateOf(prefs.getFloat("y", 56f)) }
    var x by remember { mutableFloatStateOf(prefs.getFloat("x", 0f)) }
    var framed by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val smooth = spring<Float>(dampingRatio = 0.82f, stiffness = 300f)

    BackHandler(framed || menu || editing) { framed = false; menu = false; editing = false }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxW = (maxWidth - 36.dp).value
        val shownW = if (width.value < 0f) maxW else width.value.coerceAtMost(maxW)
        val carded = framed || homeEditing
        // The clock stays in the area above the first icon row.
        val maxH = (bottomLimit.value - 30f).coerceAtLeast(Sizes.first())
        val shownH = height.value.coerceAtMost(maxH)
        val shownY = y.coerceIn(30f, (bottomLimit.value - shownH).coerceAtLeast(30f))
        fun save(w: Float, h: Float) = prefs.edit().putFloat("w", w).putFloat("h", h).putInt("size", FluxState.size).apply()
        if (framed || menu) Box(Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures { framed = false; menu = false }
        })
        Box(
            Modifier.padding(horizontal = 18.dp).offset(x = x.dp, y = shownY.dp)
                .size(shownW.dp, shownH.dp)
                .pointerInput(homeEditing) {
                    if (!homeEditing) detectTapGestures(onLongPress = { framed = true; menu = true })
                }
                .pointerInput(carded, maxW, bottomLimit) {
                    if (carded) detectDragGestures(
                        onDragStart = { menu = false },
                        onDragEnd = { prefs.edit().putFloat("x", x).putFloat("y", y).apply() }
                    ) { change, d ->
                        change.consume()
                        val w = if (width.value < 0f) maxW else width.value
                        x = (x + d.x / density).coerceIn(0f, (maxW - w).coerceAtLeast(0f))
                        val limit = (bottomLimit.value - height.value.coerceAtMost(maxH)).coerceAtLeast(30f)
                        y = (y.coerceIn(30f, limit) + d.y / density).coerceIn(30f, limit)
                    }
                }
        ) {
            // Frosted card behind the clock, only while it can be edited.
            if (carded) LauncherGlass(
                Modifier.fillMaxSize(), RoundedCornerShape(24.dp), Color(0x33FFFFFF), stroked = true,
            )
            BoxWithConstraints(
                Modifier.fillMaxSize().padding(if (carded) 8.dp else 0.dp).then(modifier), Alignment.Center,
            ) { content(maxWidth, maxHeight) }
            if (carded) ResizeFrame(
                0.dp, 0.dp, shownW.dp, shownH.dp, 24.dp,
                onDrag = { fw, fh ->
                    menu = false
                    // 4dp steps: free sizing without re-rendering the clock bitmap on every pixel.
                    val w = (kotlin.math.round(fw.value / 4f) * 4f).coerceIn(120f, maxW)
                    val h = (kotlin.math.round(fh.value / 4f) * 4f).coerceIn(Sizes.first(), minOf(Sizes.last(), maxH))
                    scope.launch {
                        if (width.value < 0f) width.snapTo(maxW)
                        x = x.coerceAtMost((maxW - w).coerceAtLeast(0f))
                        launch { width.animateTo(w, smooth) }
                        height.animateTo(h, smooth)
                    }
                },
                onEnd = {
                    val w = width.targetValue
                    save(w, height.targetValue)
                },
            )
        }
        if (menu) Column(
            Modifier.align(Alignment.TopEnd).padding(end = 28.dp)
                .offset(y = (y + minOf(height.value, 260f) + 10f).dp).width(190.dp)
                .clip(RoundedCornerShape(20.dp)).background(Color(0xF22C2C2E)).padding(vertical = 8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Sizes.indices.forEach { i ->
                    Box(Modifier.size(36.dp).clickable {
                        FluxState.size = i
                        save(-1f, Sizes[i])
                        scope.launch { width.snapTo(-1f); height.animateTo(Sizes[i], smooth) }
                    }, Alignment.Center) {
                        Box(Modifier.size(20.dp, (8 + i * 4).dp).border(1.5.dp,
                            if (FluxState.size == i) Color(0xFF4DA3FF) else Color.White, RoundedCornerShape(3.dp)))
                    }
                }
            }
            MenuRow("Edit widget") { menu = false; framed = false; editing = true }
            MenuRow("Remove widget") { menu = false; framed = false; FluxState.removed = true }
        }
        if (editing) ClockWidgetEditor(settings, onSettings) { editing = false }
    }
}

@Composable
private fun MenuRow(text: String, onClick: () -> Unit) {
    Text(text, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp),
        color = Color.White, fontSize = 14.sp)
}

/** What the full-screen editor needs from the screen that owns the clock. */
internal class FluxEditorHost(
    val background: @Composable (Modifier) -> Unit,
    val preview: @Composable (draft: ClockSettings, sync: Boolean, width: Dp, height: Dp) -> Unit,
)

internal val LocalFluxEditorHost = compositionLocalOf<FluxEditorHost?> { null }

/** The widget has one font of its own; with sync on it follows the Lock screen clock. */
internal fun ClockSettings.forHomeWidget(lock: ClockSettings, sync: Boolean) = copy(
    font = if (sync) lock.font else ClockFont.SERIF,
    weight = if (sync) lock.weight else -1f,
    layout = ClockLayout.TOP,
    tint = null,
)

private val SheetColor = Color(0xFF1C1C1E)
private val ChipColor = Color(0xFF333335)
private val SelectBlue = Color(0xFF1A8CFF)

@Composable
private fun ClockWidgetEditor(settings: ClockSettings, onApply: (ClockSettings) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val host = LocalFluxEditorHost.current
    var draft by remember { mutableStateOf(settings) }
    var sync by remember { mutableStateOf(FluxState.sync) }

    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val dialogSpace = remember { PreviewSpace() }
        CompositionLocalProvider(LocalPreviewSpace provides dialogSpace) {
        Box(Modifier.fillMaxSize().background(Color.Black).onGloballyPositioned { dialogSpace.coords = it }) {
            host?.background?.invoke(Modifier.fillMaxSize().blur(36.dp))
            Box(Modifier.fillMaxSize().background(Color(0x80000000)))

            Row(
                Modifier.fillMaxWidth().padding(start = 23.dp, end = 23.dp, top = 39.dp),
                Arrangement.SpaceBetween,
            ) {
                EditorPill("Cancel", close)
                EditorPill("Apply") {
                    FluxState.sync = sync
                    context.getSharedPreferences("flux_clock", Context.MODE_PRIVATE)
                        .edit().putBoolean("sync", sync).apply()
                    onApply(draft)
                    close()
                }
            }

            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(top = 80.dp), Alignment.Center) {
                    BoxWithConstraints(
                        Modifier.padding(horizontal = 39.dp, vertical = 16.dp).widthIn(max = 280.dp).fillMaxWidth()
                            .heightIn(max = 308.dp).fillMaxHeight()
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp)),
                        Alignment.Center,
                    ) {
                        host?.preview?.invoke(draft, sync, maxWidth, maxHeight)
                    }
                }
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp))
                        .background(SheetColor).navigationBarsPadding(),
                ) {
                    Spacer(Modifier.height(22.dp))
                    Box(Modifier.fillMaxWidth().height(26.dp), Alignment.Center) {
                        Text("Clock widget", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.height(24.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 23.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        HeaderWidget.entries.forEach { widget ->
                            val label = when (widget) {
                                HeaderWidget.NONE -> "None"
                                HeaderWidget.WEATHER -> "\u2601 $MOCK_TEMP"
                                HeaderWidget.STEPS -> "$MOCK_STEPS steps"
                            }
                            Row(
                                Modifier.height(48.dp).widthIn(min = 96.dp).selectable(draft.header == widget)
                                    .background(ChipColor).clickable { draft = draft.copy(header = widget) }
                                    .padding(horizontal = 16.dp),
                                Arrangement.Center, Alignment.CenterVertically,
                            ) {
                                if (widget == HeaderWidget.STEPS) {
                                    Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, null, Modifier.size(18.dp), Color.White)
                                }
                                Text(label, color = Color.White, fontSize = 16.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Box(Modifier.padding(horizontal = 23.dp).fillMaxWidth().height(1.dp).background(Color(0xFF303032)))
                    Spacer(Modifier.height(18.dp))
                    Row(
                        Modifier.padding(horizontal = 23.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        listOf(true to "Texture", false to "Contrast").forEach { (textured, name) ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.fillMaxWidth().height(48.dp).selectable(draft.textured == textured)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF45388A), Color(0xFFB286CC), Color(0xFFE8867E)),
                                            )
                                        )
                                        .clickable { draft = draft.copy(textured = textured) },
                                    Alignment.Center,
                                ) {
                                    Text(
                                        SimpleDateFormat("HH:mm", Locale.US).format(Date()),
                                        color = Color.White.copy(alpha = if (textured) 0.75f else 1f),
                                        fontSize = 20.sp, fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(name, color = Color(0xFFCCCCCC), fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(27.dp))
                    Row(
                        Modifier.fillMaxWidth().clickable { sync = !sync }.padding(horizontal = 23.dp),
                        Arrangement.SpaceBetween, Alignment.CenterVertically,
                    ) {
                        Text("Sync with Lock screen clock", color = Color.White, fontSize = 16.sp)
                        val knob by animateDpAsState(if (sync) 22.dp else 3.dp, label = "sync")
                        Box(
                            Modifier.size(43.dp, 24.dp).clip(CircleShape)
                                .background(if (sync) SelectBlue else Color(0xFF555557)),
                        ) {
                            Box(Modifier.offset(x = knob, y = 3.dp).size(18.dp).clip(CircleShape).background(Color.White))
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        }
    }
}

/** Rounded corners, plus the blue ring when chosen. */
private fun Modifier.selectable(selected: Boolean) = this
    .border(2.dp, if (selected) SelectBlue else Color.Transparent, RoundedCornerShape(16.dp))
    .padding(if (selected) 3.dp else 0.dp)
    .clip(RoundedCornerShape(13.dp))

@Composable
private fun EditorPill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(66.dp, 30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))
            .clickable(onClick = onClick),
        Alignment.Center,
    ) { Text(text, color = Color.White, fontSize = 13.sp) }
}
