package com.coloros.lockscreen.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class LiveKind { MEDIA, RECORDING, TIMER, STOPWATCH }
internal enum class LiveMode { PILL, STACK, FULL }

private const val TIMER_TOTAL = 60
private val Blue = Color(0xFF2B7BFF)
private val Red = Color(0xFFE5424D)
private val songs = listOf(Triple("Sanam Re", "Mithoon & Arijit", 220), Triple("Midnight City", "M83", 244))

/** Simulated live activities and the motion between their three presentations. */
@Stable
internal class LiveSpaceState {
    var mode by mutableStateOf(LiveMode.PILL)
        private set
    var full by mutableStateOf(LiveKind.MEDIA)

    var timerLeft by mutableIntStateOf(TIMER_TOTAL)
    var timerRunning by mutableStateOf(true)
    var timerOn by mutableStateOf(true)
    var stopwatch by mutableIntStateOf(0)
    var stopwatchRunning by mutableStateOf(true)
    var recording by mutableIntStateOf(0)
    var recordingRunning by mutableStateOf(true)
    var recordingOn by mutableStateOf(true)
    var speaker by mutableStateOf(true)
    var song by mutableIntStateOf(0)
    var position by mutableIntStateOf(12)

    val activities: List<LiveKind>
        get() = buildList {
            add(LiveKind.MEDIA)
            if (recordingOn) add(LiveKind.RECORDING)
            if (timerOn) add(LiveKind.TIMER)
            add(LiveKind.STOPWATCH)
        }

    var pill by mutableStateOf(LiveKind.MEDIA)
    var previous by mutableStateOf(LiveKind.MEDIA)
    var direction = 1

    /** Pill to pill liquid morph, 0..1. */
    val morph = Animatable(1f)
    val stack = Animatable(0f)
    val fullness = Animatable(0f)

    /** How far the lock clock has given way to the small one. */
    val compact: Float get() = maxOf(stack.value, fullness.value)

    fun swipe(scope: CoroutineScope, dir: Int) {
        val list = activities
        if (list.size < 2 || morph.isRunning) return
        val i = list.indexOf(pill).coerceAtLeast(0)
        previous = pill
        direction = dir
        scope.launch {
            morph.snapTo(0f)
            pill = list[(i + dir + list.size) % list.size]
            morph.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
        }
    }

    fun open(scope: CoroutineScope, target: LiveMode, kind: LiveKind = full) {
        full = kind
        mode = target
        // The pill keeps showing something other than the full-screen activity.
        if (target == LiveMode.FULL) {
            val other = if (kind == LiveKind.TIMER) LiveKind.MEDIA else if (timerOn) LiveKind.TIMER else LiveKind.STOPWATCH
            previous = other
            pill = other
        }
        scope.launch { stack.animateTo(if (target == LiveMode.STACK) 1f else 0f, spring(0.85f, 260f)) }
        scope.launch { fullness.animateTo(if (target == LiveMode.FULL) 1f else 0f, spring(0.95f, 220f)) }
    }

    suspend fun reset() {
        mode = LiveMode.PILL
        stack.snapTo(0f)
        fullness.snapTo(0f)
    }

    fun nextSong(step: Int) {
        song = (song + step + songs.size) % songs.size
        position = 0
    }
}

private fun clock(seconds: Int) = "%02d:%02d".format(seconds / 60, seconds % 60)

/** Blur applied in the draw phase, so animating it never recomposes. No-op below Android 12. */
private fun Modifier.liveBlur(radius: () -> Float): Modifier = graphicsLayer {
    val r = radius() * density
    renderEffect = if (Build.VERSION.SDK_INT >= 31 && r > 0.5f) BlurEffect(r, r, TileMode.Decal) else null
}

@Composable
private fun LiveText(text: String, size: TextUnit, color: Color = Color.White, weight: Int = 500, modifier: Modifier = Modifier) {
    Text(
        text, modifier, color = color, fontSize = size, fontFamily = rememberColorOSFont(weight),
        maxLines = 1, overflow = TextOverflow.Ellipsis, style = ColorOSTextStyle,
    )
}

/** Full-screen artwork / timer backdrop. Sits under the flashlight and camera buttons. */
@Composable
internal fun LiveSpaceBackdrop(state: LiveSpaceState) {
    val shown by remember { derivedStateOf { state.fullness.value > 0f } }
    if (!shown) return
    val scope = rememberCoroutineScope()
    Canvas(
        Modifier.fillMaxSize().graphicsLayer { alpha = state.fullness.value }
            .pointerInput(Unit) { detectTapGestures { state.open(scope, LiveMode.PILL) } }
    ) {
        if (state.full == LiveKind.TIMER) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF120818), Color(0xFF3A1A52), Color(0xFF120818))))
        } else {
            val warm = state.song == 0
            drawRect(Brush.verticalGradient(if (warm) listOf(Color(0xFF5B3A34), Color(0xFFB7956B), Color(0xFF2A1D1A))
                else listOf(Color(0xFF101418), Color(0xFF3B4A55), Color(0xFF0B0C0E))))
            drawCircle(
                Brush.radialGradient(listOf(Color(if (warm) 0x99FFD54A else 0x99FF3B6B), Color.Transparent),
                    Offset(size.width * 0.5f, size.height * 0.45f), size.width * 0.7f),
                size.width * 0.7f, Offset(size.width * 0.5f, size.height * 0.45f),
            )
        }
    }
}

/** Pill, expanded stack and full-screen controls. */
@Composable
internal fun LiveSpace(
    state: LiveSpaceState,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    enabled: Boolean,
) {
    val scope = rememberCoroutineScope()
    val playing by rememberUpdatedState(isPlaying)
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            if (state.timerOn && state.timerRunning && state.timerLeft > 0) state.timerLeft--
            if (state.stopwatchRunning) state.stopwatch++
            if (state.recordingOn && state.recordingRunning) state.recording++
            if (playing) {
                state.position++
                if (state.position >= songs[state.song].third) state.nextSong(1)
            }
        }
    }
    BackHandler(enabled = enabled && state.mode != LiveMode.PILL) { state.open(scope, LiveMode.PILL) }

    Box(Modifier.fillMaxSize()) {
        SmallClock(state)
        LiveStack(state, isPlaying, onTogglePlay, enabled)
        LiveFull(state, isPlaying, onTogglePlay)
        LivePill(state, isPlaying, onTogglePlay, enabled)
    }
}

@Composable
private fun SmallClock(state: LiveSpaceState) {
    val shown by remember { derivedStateOf { state.compact > 0f } }
    if (!shown) return
    state.stopwatch // re-read the wall clock each tick
    val now = Date()
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 58.dp)
            .graphicsLayer { alpha = state.compact },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LiveText(SimpleDateFormat("d MMM EEE", Locale.getDefault()).format(now), 15.sp, Color.White.copy(alpha = 0.7f))
        LiveText(
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(now), 72.sp, Color.White.copy(alpha = 0.75f), 800,
            Modifier.graphicsLayer {
                // Smaller still in the full-screen presentations.
                val s = 1f - 0.5f * state.fullness.value
                scaleX = s; scaleY = s
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
            },
        )
    }
}

// ------------------------------------------------------------ pill
@Composable
private fun BoxScope.LivePill(state: LiveSpaceState, isPlaying: Boolean, onTogglePlay: () -> Unit, enabled: Boolean) {
    val scope = rememberCoroutineScope()
    Box(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            .padding(bottom = 116.dp)
            .size(190.dp, 46.dp)
            .graphicsLayer {
                // Drops to the dock row while something is full screen.
                translationY = 72.dp.toPx() * state.fullness.value
                alpha = 1f - state.stack.value
                val s = 1f + 0.25f * state.stack.value
                scaleX = s; scaleY = s
            }
            .then(if (state.mode != LiveMode.STACK && enabled) Modifier.pointerInput(Unit) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (abs(total) > 30.dp.toPx()) state.swipe(scope, if (total > 0) -1 else 1) },
                ) { change, dx -> change.consume(); total += dx }
            }.pointerInput(Unit) {
                detectTapGestures {
                    // In full screen the pill swaps to the activity it shows, if that one has a full view.
                    if (state.mode != LiveMode.FULL) state.open(scope, LiveMode.STACK)
                    else if (state.pill == LiveKind.MEDIA || state.pill == LiveKind.TIMER) {
                        state.open(scope, LiveMode.FULL, state.pill)
                    }
                }
            } else Modifier)
            .testTag("media_capsule"),
        contentAlignment = Alignment.Center,
    ) {
        Liquid(state)
        val kind = state.pill
        Box(
            Modifier.size(155.dp, 45.dp)
                .liveBlur { (sin(PI.toFloat() * state.morph.value)) * 8f }
                .graphicsLayer { alpha = 1f - 0.6f * sin(PI.toFloat() * state.morph.value) }
        ) {
            val old by remember { derivedStateOf { state.morph.value < 0.5f } }
            PillContent(state, if (old) state.previous else kind, isPlaying, onTogglePlay, enabled)
        }
    }
}

/** Two capsules joined by a neck: the outgoing one pulls away while the incoming one grows. */
@Composable
private fun Liquid(state: LiveSpaceState) {
    Canvas(Modifier.fillMaxSize()) {
        val p = state.morph.value
        val h = 45.dp.toPx()
        val full = 155.dp.toPx()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val d = state.direction.toFloat()
        val fill = Color(0xE6262630)
        fun capsule(x: Float, w: Float, hh: Float) {
            if (w <= 1f) return
            drawRoundRect(fill, Offset(x - w / 2, cy - hh / 2), Size(w, hh), CornerRadius(hh / 2))
            drawRoundRect(
                Color(0x26FFFFFF), Offset(x - w / 2, cy - hh / 2), Size(w, hh), CornerRadius(hh / 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1f),
            )
        }
        // side brackets hint that there is more to swipe to
        for (side in listOf(-1f, 1f)) {
            val x = cx + side * (full / 2 + 9.dp.toPx())
            drawLine(Color(0x55FFFFFF), Offset(x, cy - 9.dp.toPx()), Offset(x, cy + 9.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        }
        if (p >= 1f) { capsule(cx, full, h); return@Canvas }
        val half = if (p < 0.5f) p * 2f else (1f - p) * 2f   // 0 -> 1 -> 0
        val bigW = full - 45.dp.toPx() * half
        val smallW = 100.dp.toPx() * half
        val bigX = cx + d * (if (p < 0.5f) 1f else -1f) * (full - bigW) / 2f
        val smallX = cx + d * (if (p < 0.5f) -1f else 1f) * (full - smallW) / 2f
        capsule(bigX, bigW, h)
        capsule(smallX, smallW, h * (0.6f + 0.4f * half))
        val gap = abs(bigX - smallX) - (bigW + smallW) / 2f
        if (half > 0.5f && gap < 14.dp.toPx()) {
            val a = minOf(bigX, smallX) + (if (bigX < smallX) bigW else smallW) / 2f - h * 0.3f
            val b = maxOf(bigX, smallX) - (if (bigX < smallX) smallW else bigW) / 2f + h * 0.3f
            val waist = h * 0.5f * ((half - 0.5f) * 2f).coerceIn(0f, 1f)
            drawPath(Path().apply {
                moveTo(a, cy - h * 0.42f)
                quadraticTo((a + b) / 2, cy - waist * 0.5f, b, cy - h * 0.42f)
                lineTo(b, cy + h * 0.42f)
                quadraticTo((a + b) / 2, cy + waist * 0.5f, a, cy + h * 0.42f)
                close()
            }, fill)
        }
    }
}

@Composable
private fun PillContent(state: LiveSpaceState, kind: LiveKind, isPlaying: Boolean, onTogglePlay: () -> Unit, enabled: Boolean) {
    Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        when (kind) {
            LiveKind.MEDIA -> Art(state, 28.dp)
            LiveKind.TIMER -> Hourglass(22.dp)
            LiveKind.STOPWATCH -> StopwatchGlyph(state, 24.dp)
            LiveKind.RECORDING -> Box(Modifier.size(10.dp).clip(CircleShape).background(Red))
        }
        Column(Modifier.weight(1f).padding(start = 9.dp)) {
            val (top, bottom) = when (kind) {
                LiveKind.MEDIA -> songs[state.song].first to songs[state.song].second
                LiveKind.TIMER -> clock(state.timerLeft) to "Brush teeth"
                LiveKind.STOPWATCH -> clock(state.stopwatch) to "Stopwatch"
                LiveKind.RECORDING -> "Screen recording" to clock(state.recording)
            }
            LiveText(top, 11.sp, weight = 700)
            LiveText(bottom, 10.sp, Color.White.copy(alpha = 0.75f))
        }
        val running = when (kind) {
            LiveKind.MEDIA -> isPlaying
            LiveKind.TIMER -> state.timerRunning
            LiveKind.STOPWATCH -> state.stopwatchRunning
            LiveKind.RECORDING -> state.recordingRunning
        }
        RoundButton(
            if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 32.dp,
            if (kind == LiveKind.MEDIA) Color(0x33FFFFFF) else Blue, enabled = enabled,
            modifier = Modifier.testTag("play_pause_button"),
        ) {
            when (kind) {
                LiveKind.MEDIA -> onTogglePlay()
                LiveKind.TIMER -> state.timerRunning = !state.timerRunning
                LiveKind.STOPWATCH -> state.stopwatchRunning = !state.stopwatchRunning
                LiveKind.RECORDING -> state.recordingRunning = !state.recordingRunning
            }
        }
    }
}

// ------------------------------------------------------------ expanded stack
@Composable
private fun BoxScope.LiveStack(state: LiveSpaceState, isPlaying: Boolean, onTogglePlay: () -> Unit, enabled: Boolean) {
    val shown by remember { derivedStateOf { state.stack.value > 0.001f } }
    if (!shown) return
    val scope = rememberCoroutineScope()
    // Tap outside the cards to collapse.
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { state.open(scope, LiveMode.PILL) } })
    Column(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 112.dp).width(314.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        val list = state.activities
        list.forEachIndexed { i, kind ->
            val below = list.size - 1 - i
            Box(
                Modifier.liveBlur { (1f - state.stack.value).coerceIn(0f, 1f) * 16f }
                    .graphicsLayer {
                        val e = state.stack.value
                        translationY = (1f - e) * (below * 92.dp.toPx() + 20.dp.toPx())
                        val s = 0.5f + 0.5f * e
                        scaleX = s; scaleY = s
                        alpha = (e * 1.3f).coerceIn(0f, 1f)
                    }
            ) {
                OplusSmokedGlassCard(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                        .clickable(remember { MutableInteractionSource() }, null, enabled = enabled) {
                            if (kind == LiveKind.MEDIA || kind == LiveKind.TIMER) state.open(scope, LiveMode.FULL, kind)
                        },
                    cornerRadius = 26.dp,
                ) {
                    when (kind) {
                        LiveKind.MEDIA -> MediaCard(state, isPlaying, onTogglePlay, compactHeader = true)
                        LiveKind.RECORDING -> RecordingCard(state)
                        LiveKind.TIMER -> TimerCard(state, false)
                        LiveKind.STOPWATCH -> StopwatchCard(state)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ full screen
@Composable
private fun BoxScope.LiveFull(state: LiveSpaceState, isPlaying: Boolean, onTogglePlay: () -> Unit) {
    val shown by remember { derivedStateOf { state.fullness.value > 0.001f } }
    if (!shown) return
    val scope = rememberCoroutineScope()
    if (state.full == LiveKind.TIMER) Box(
        Modifier.align(Alignment.Center).size(290.dp)
            .graphicsLayer {
                alpha = state.fullness.value
                val s = 0.8f + 0.2f * state.fullness.value
                scaleX = s; scaleY = s
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val outer = size.minDimension / 2f
            drawCircle(Color(0x33FFFFFF), outer, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            val lit = (120f * state.timerLeft / TIMER_TOTAL).toInt()
            for (i in 0 until 120) {
                val a = (i / 120f * 2f * PI - PI / 2).toFloat()
                val dir = Offset(cos(a), sin(a))
                drawLine(
                    Color.White.copy(alpha = if (i < lit) 0.85f else 0.12f),
                    c + dir * (outer - 14.dp.toPx()), c + dir * (outer - 6.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LiveText("Brush teeth", 14.sp, Color.White.copy(alpha = 0.6f))
            LiveText(clock(state.timerLeft), 40.sp)
        }
    }
    Box(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 112.dp).width(314.dp)
            .liveBlur { (1f - state.fullness.value).coerceIn(0f, 1f) * 14f }
            .graphicsLayer {
                alpha = state.fullness.value
                translationY = (1f - state.fullness.value) * 40.dp.toPx()
            }
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0x33FFFFFF))
            .border(0.5.dp, Color(0x33FFFFFF), RoundedCornerShape(26.dp))
            .pointerInput(Unit) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (abs(total) > 50.dp.toPx() && state.timerOn) state.open(
                            scope, LiveMode.FULL, if (state.full == LiveKind.TIMER) LiveKind.MEDIA else LiveKind.TIMER,
                        )
                    },
                ) { change, dx -> change.consume(); total += dx }
            }
    ) {
        if (state.full == LiveKind.TIMER) TimerCard(state, true)
        else MediaCard(state, isPlaying, onTogglePlay, compactHeader = false)
    }
}

// ------------------------------------------------------------ cards
@Composable
private fun MediaCard(state: LiveSpaceState, isPlaying: Boolean, onTogglePlay: () -> Unit, compactHeader: Boolean) {
    val (title, artist, length) = songs[state.song]
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (compactHeader) Row(verticalAlignment = Alignment.CenterVertically) {
            Art(state, 42.dp)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                LiveText(title, 14.sp, weight = 700)
                LiveText(artist, 12.sp, Color.White.copy(alpha = 0.6f))
            }
            Box(
                Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFFFA3C5A)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.MusicNote, null, Modifier.size(15.dp), tint = Color.White) }
        } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            LiveText(title, 14.sp, weight = 700)
            LiveText(artist, 12.sp, Color.White.copy(alpha = 0.6f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LiveText(clock(state.position), 10.sp, Color.White.copy(alpha = 0.6f))
            GlowSlider(
                state.position / length.toFloat(), Modifier.weight(1f).padding(horizontal = 8.dp).height(28.dp),
                fill = Color(0xFFFFE9B0), thickness = 4.dp,
            ) { state.position = (it * length).toInt().coerceAtMost(length - 1) }
            LiveText(clock(length), 10.sp, Color.White.copy(alpha = 0.6f))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            RoundButton(Icons.Rounded.SkipPrevious, 40.dp, Color.Transparent) { state.nextSong(-1) }
            Spacer(Modifier.width(18.dp))
            RoundButton(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 40.dp, Color(0x33FFFFFF), onClick = onTogglePlay)
            Spacer(Modifier.width(18.dp))
            RoundButton(Icons.Rounded.SkipNext, 40.dp, Color.Transparent) { state.nextSong(1) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Rounded.Podcasts, "Output", Modifier.size(22.dp), tint = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

@Composable
private fun RecordingCard(state: LiveSpaceState) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(Red))
            LiveText("Recording...", 13.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
            LiveText(clock(state.recording), 13.sp)
        }
        Row(Modifier.padding(top = 14.dp)) {
            RoundButton(Icons.Rounded.VolumeUp, 40.dp, if (state.speaker) Color.White else Color(0x26FFFFFF),
                tint = if (state.speaker) Color.Black else Color.White) { state.speaker = !state.speaker }
            Spacer(Modifier.width(12.dp))
            RoundButton(Icons.Rounded.MicOff, 40.dp, Color(0x26FFFFFF)) {}
            Spacer(Modifier.weight(1f))
            RoundButton(if (state.recordingRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 40.dp, Color(0x26FFFFFF)) {
                state.recordingRunning = !state.recordingRunning
            }
            Spacer(Modifier.width(12.dp))
            RoundButton(Icons.Rounded.Stop, 40.dp, Red) { state.recordingOn = false }
        }
    }
}

@Composable
private fun TimerCard(state: LiveSpaceState, alternate: Boolean) {
    // Full screen alternates between the end time and the remaining time.
    var ringsAt by remember { mutableStateOf(alternate) }
    if (alternate) LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            ringsAt = !ringsAt
        }
    }
    Row(Modifier.fillMaxWidth().height(80.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!alternate) Hourglass(34.dp)
        androidx.compose.animation.Crossfade(ringsAt, Modifier.weight(1f).padding(start = if (alternate) 0.dp else 14.dp), label = "rings") { rings ->
            Column {
                val end = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(System.currentTimeMillis() + state.timerLeft * 1000L))
                LiveText(if (rings) "Rings at $end" else clock(state.timerLeft), if (rings) 18.sp else 24.sp, weight = 700)
                LiveText(if (rings) "Timer running..." else "Brush teeth", 11.sp, Color.White.copy(alpha = 0.6f))
            }
        }
        RoundButton(if (state.timerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 40.dp, Blue) {
            state.timerRunning = !state.timerRunning
        }
        Spacer(Modifier.width(12.dp))
        val scope = rememberCoroutineScope()
        RoundButton(Icons.Rounded.Close, 40.dp, Color(0x26FFFFFF)) {
            state.timerOn = false
            state.pill = LiveKind.MEDIA
            state.previous = LiveKind.MEDIA
            if (alternate) state.open(scope, LiveMode.PILL)
        }
    }
}

@Composable
private fun StopwatchCard(state: LiveSpaceState) {
    Row(Modifier.fillMaxWidth().height(78.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        StopwatchGlyph(state, 36.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            LiveText(clock(state.stopwatch), 24.sp, weight = 700)
            LiveText("Stopwatch", 11.sp, Color.White.copy(alpha = 0.6f))
        }
        RoundButton(if (state.stopwatchRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 40.dp, Blue) {
            state.stopwatchRunning = !state.stopwatchRunning
        }
        Spacer(Modifier.width(12.dp))
        RoundButton(Icons.Rounded.Flag, 40.dp, Color(0x26FFFFFF)) {}
    }
}

// ------------------------------------------------------------ pieces
@Composable
private fun RoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector, size: Dp, bg: Color,
    modifier: Modifier = Modifier, tint: Color = Color.White, enabled: Boolean = true, onClick: () -> Unit,
) {
    Box(
        modifier.size(size).oemOutwardPressFeedback().clip(CircleShape).background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(size * 0.55f), tint = tint) }
}

@Composable
private fun Art(state: LiveSpaceState, size: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)).background(
            Brush.linearGradient(if (state.song == 0) listOf(Color(0xFF7A4B3A), Color(0xFFE8C547))
                else listOf(Color(0xFF20262C), Color(0xFFE0335F)))
        )
    )
}

@Composable
private fun Hourglass(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val glass = Path().apply {
            moveTo(w * 0.2f, h * 0.06f); lineTo(w * 0.8f, h * 0.06f); lineTo(w * 0.56f, h * 0.5f)
            lineTo(w * 0.8f, h * 0.94f); lineTo(w * 0.2f, h * 0.94f); lineTo(w * 0.44f, h * 0.5f); close()
        }
        drawPath(glass, Brush.verticalGradient(listOf(Color(0xFF8CC4FF), Color(0xFF2B7BFF))))
        drawLine(Color.White, Offset(w * 0.3f, h * 0.22f), Offset(w * 0.7f, h * 0.22f), h * 0.1f, StrokeCap.Round)
    }
}

@Composable
private fun StopwatchGlyph(state: LiveSpaceState, size: Dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension * 0.42f
        val c = Offset(center.x, center.y + this.size.height * 0.05f)
        drawCircle(Color(0xFF16324F), r, c)
        drawCircle(Blue, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.16f))
        drawLine(Blue, Offset(c.x, c.y - r), Offset(c.x, c.y - r * 1.3f), r * 0.3f, StrokeCap.Round)
        val a = (state.stopwatch % 60 / 60f * 2f * PI - PI / 2).toFloat()
        drawLine(Color.White, c, c + Offset(cos(a), sin(a)) * (r * 0.65f), r * 0.13f, StrokeCap.Round)
    }
}
