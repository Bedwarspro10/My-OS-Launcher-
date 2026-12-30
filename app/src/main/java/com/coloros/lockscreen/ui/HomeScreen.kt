package com.coloros.lockscreen.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coloros.lockscreen.R
import com.coloros.lockscreen.ui.posteffect.LocalBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.rememberBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.OemLauncherMaterialSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.paint
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// All numbers are dp on the 359 x 784 screen of the reference recording (1078 x 2354 px).
private const val DESIGN_W = 359f
private const val DESIGN_H = 784f

private data class SimApp(val label: String, val icon: Int, val group: String)

private val Phone = SimApp("Phone", R.drawable.app_phone, "Communication")
private val Messages = SimApp("Messages", R.drawable.app_messages, "Communication")
private val OSee = SimApp("OSee", R.drawable.app_osee, "Tools")
private val Weather = SimApp("Weather", R.drawable.app_weather, "Tools")
private val Settings = SimApp("Settings", R.drawable.app_settings, "Tools")
private val Gallery = SimApp("Photos", R.drawable.app_gallery, "Media")
private val Calculator = SimApp("Calculator", R.drawable.app_calculator, "Tools")

private val AllApps = listOf(Phone, Messages, OSee, Weather, Settings, Gallery, Calculator)

/** Kept outside composition so choices survive lock / unlock. */
private object HomePrefs {
    var columns by mutableIntStateOf(4)
    var hideNames by mutableStateOf(false)
    var removed by mutableStateOf(setOf<String>())
    var scrollEffect by mutableStateOf("Default")
    var resumeEdit = false // return to edit mode after Wallpapers & style
}

private enum class Panel { NONE, WIDGETS, LAYOUT, SETTINGS }
private data class Popup(val app: SimApp?, val bounds: Rect, val inDrawer: Boolean, val backdrop: Bitmap?)

private val Ink = Color(0xFF111111)
private val Red = Color(0xFFE5484D)
private val Accent = Color(0xFF0A7CFF)
private val EditGreen = Color(0x664FA184)
private val SheetBg = Color(0xFFEDEDEF)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onLockAgain: () -> Unit,
    clockText: String = "",
    clockModifier: Modifier = Modifier,
    onClockPositioned: (Rect) -> Unit = {},
    onClockDigitBounds: (Map<String, Rect>) -> Unit = {},
    initialPage: Int = 0,
    onPageChanged: (Int) -> Unit = {},
    clockContent: @Composable (width: Dp, height: Dp) -> Unit = { _, _ -> },
    clockSettings: ClockSettings = ClockSettings(),
    onClockSettings: (ClockSettings) -> Unit = {},
    wallpaper: Bitmap? = null,   // picked or effected Home wallpaper; null keeps the stock one
    onWallpaperStyle: () -> Unit = {},
    icons: IconSettings = IconSettings(),
) {
    val density = LocalDensity.current
    // Ignore the system font size, as the reference layout is fixed.
    CompositionLocalProvider(LocalDensity provides Density(density.density, 1f)) {
        BoxWithConstraints(Modifier.fillMaxSize().testTag("home_screen")) {
            val u = maxWidth.value / DESIGN_W
            val v = maxHeight.value / DESIGN_H
            val screenH = maxHeight
            val scope = rememberCoroutineScope()
            val drawer = remember { Animatable(0f) }
            val pager = rememberPagerState(initialPage = initialPage, pageCount = { 2 })
            // Recompose only when the drawer appears or disappears, not on every drag frame.
            val drawerShown by remember { derivedStateOf { drawer.value > 0f } }
            LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { onPageChanged(it) } }
            var edit by remember { mutableStateOf(HomePrefs.resumeEdit) }
            LaunchedEffect(Unit) { HomePrefs.resumeEdit = false }
            var panel by remember { mutableStateOf(Panel.NONE) }
            // Temporary tracing: remembers who last changed the panel.
            val panelLog = remember { arrayOf("nobody") }
            var popup by remember { mutableStateOf<Popup?>(null) }
            val hostView = androidx.compose.ui.platform.LocalView.current
            var selected by remember { mutableStateOf(setOf<String>()) }
            LaunchedEffect(edit) { if (!edit) selected = emptySet() }

            val focus = LocalFocusManager.current
            fun closeDrawer() {
                focus.clearFocus()
                scope.launch { drawer.animateTo(0f, spring(dampingRatio = 1f, stiffness = 380f)) }
            }

            BackHandler(enabled = popup != null || panel != Panel.NONE || edit || drawerShown) {
                when {
                    popup != null -> popup = null
                    panel != Panel.NONE -> { panelLog[0] = "back"; panel = Panel.NONE }
                    edit -> edit = false
                    else -> closeDrawer()
                }
            }

            val blurAmount by animateFloatAsState(if (popup != null || isFolderOpen) 1f else 0f, tween(220), label = "popupBlur")
            val editAmount by animateFloatAsState(if (edit) 1f else 0f, tween(300), label = "edit")

            // Glass must sample the Home wallpaper, not the Lock wallpaper provided by the parent.
            val homeBlur by rememberBlurredWallpaper(
                resId = R.drawable.home_wallpaper,
                widthPx = constraints.maxWidth,
                heightPx = constraints.maxHeight,
                bitmap = wallpaper,
                retainOriginalForOem = true,
            )
            val backdrop = rememberLauncherBackdrop(homeBlur)
            val metrics = OplusMetrics(maxWidth, maxHeight)
            val openPopup: (Int, Rect) -> Unit = { icon, r ->
                val app = AllApps.firstOrNull { it.icon == icon }
                // icon 0 = folder
                if (app != null || icon == 0) popup = Popup(app, r, false, capturePopupBackdrop(hostView))
            }

            CompositionLocalProvider(LocalBlurredWallpaper provides backdrop, LocalIconSettings provides icons) {
            Box(Modifier.fillMaxSize().blur((18f * blurAmount).dp)) {
                Image(
                    wallpaper?.let { BitmapPainter(it.asImageBitmap()) } ?: painterResource(R.drawable.home_wallpaper),
                    null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                )
                Image(
                    // A custom wallpaper reuses the already blurred backdrop instead of a live blur.
                    wallpaper?.let { BitmapPainter((backdrop?.bitmap ?: it).asImageBitmap()) }
                        ?: painterResource(R.drawable.home_wallpaper_blur), null,
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha = maxOf(drawer.value, editAmount, blurAmount)
                    },
                    contentScale = ContentScale.Crop
                )

                // ---------------- Workspace ----------------
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = (drawer.value * 2f).coerceIn(0f, 1f)
                            alpha = 1f - p
                            scaleX = 1f - 0.04f * p
                            scaleY = 1f - 0.04f * p
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onLongPress = { edit = true },
                                onDoubleTap = { if (!edit) onLockAgain() }
                            )
                        }
                        .pointerInput(Unit) {
                            val travel = size.height * 0.5f
                            val tracker = VelocityTracker()
                            val fling = 800.dp.toPx()
                            // Own the finger position so fast drags never lose deltas.
                            var target = 0f
                            fun settle() {
                                if (edit) return
                                val vy = tracker.calculateVelocity().y
                                val open = if (kotlin.math.abs(vy) > fling) vy < 0f else target > 0.2f
                                scope.launch {
                                    drawer.animateTo(
                                        if (open) 1f else 0f,
                                        spring(dampingRatio = 1f, stiffness = 380f),
                                        initialVelocity = -vy / travel
                                    )
                                }
                            }
                            detectVerticalDragGestures(
                                onDragStart = {
                                    tracker.resetTracking()
                                    target = drawer.value
                                },
                                onDragEnd = { settle() },
                                onDragCancel = { closeDrawer() }
                            ) { change, dy ->
                                tracker.addPosition(change.uptimeMillis, change.position)
                                if (!edit) {
                                    target = (target - dy / travel).coerceIn(0f, 1f)
                                    val value = target
                                    scope.launch { drawer.snapTo(value) }
                                }
                            }
                        }
                ) {
                    HorizontalPager(
                        state = pager,
                        // Edit mode: move the grid below the top buttons.
                        modifier = Modifier.fillMaxSize().graphicsLayer { translationY = editAmount * 32.dp.toPx() }
                    ) { page ->
                        val pageOffset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                        val effectName = HomePrefs.scrollEffect
                        val screenDensity = LocalDensity.current.density
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                val w = size.width.coerceAtLeast(1f)
                                val absPos = kotlin.math.abs(pageOffset)
                                val d = screenDensity
                                cameraDistance = d * 1280f
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f)
                                rotationY = 0f; rotationZ = 0f; scaleX = 1f; scaleY = 1f
                                translationX = 0f; alpha = 1f
                                when (effectName) {
                                    "Cube" -> {
                                        // CubeEffectAgent.java: MAX_ROTATION=90, TARGET_CAMERA_DISTANCE=4200*density
                                        cameraDistance = d * 4200f
                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                                            if (pageOffset > 0f) 1f else 0f, 0.5f,
                                        )
                                        rotationY = if (pageOffset > 0f) absPos * -90f else absPos * 90f
                                    }
                                    "Cylinder" -> {
                                        // CylinderEffectAgent.java: CYLINDER_BACK_ALPHA=150/255
                                        cameraDistance = d * 3500f
                                        rotationY = pageOffset.coerceIn(-1f, 1f) * -90f
                                        val s = 1f - absPos.coerceAtMost(1f) * 0.12f
                                        scaleX = s; scaleY = s
                                        alpha = if (absPos > 0.5f) 150f / 255f else 1f
                                    }
                                    "Rotation" -> {
                                        // RotationEffectAgent.java: HALF_ROUND_ANGLE=180, MAX_SCALE_FACTOR=0.35, dist=3500
                                        cameraDistance = d * 3500f
                                        alpha = if (absPos < 0.5f) 1f else 0f
                                        rotationY = absPos * (if (pageOffset > 0f) -180f else 180f)
                                        val s = (absPos * 0.35f) + (1f - absPos)
                                        scaleX = s; scaleY = s
                                    }
                                    "Stack" -> {
                                        // StackEffectAgent.java: TRANSITION_SCALE_FACTOR=0.74, ZInterpolator(0.5), Accel(0.9)
                                        val clamped = kotlin.math.abs(pageOffset.coerceAtMost(0f))
                                        val zInterp = (1f - (0.5f / (clamped + 0.5f))) / (1f - (0.5f / 1.5f))
                                        val s = (zInterp * 0.74f) + (1f - zInterp)
                                        translationX = pageOffset.coerceAtMost(0f) * w
                                        scaleX = s; scaleY = s
                                        alpha = if (pageOffset < 0f) {
                                            Math.pow((1f - absPos).coerceIn(0f, 1f).toDouble(), 1.8).toFloat()
                                        } else 1f
                                    }
                                    "Slant" -> {
                                        // SlantEffectAgent.java: config_slantEffectMaxRotation=167 -> 16.7 deg
                                        rotationY = 16.7f * pageOffset
                                    }
                                    else -> Unit
                                }
                            },
                        ) {
                            OplusWorkspacePage(
                                page, metrics, !HomePrefs.hideNames, openPopup,
                                widget = { FluxClockWidget(clockSettings, onClockSettings, clockModifier, clockContent, edit,
                                    bottomLimit = OplusHome.WorkspaceTop + metrics.cellH * 3) },
                                editing = edit, selected = selected, removed = HomePrefs.removed,
                                onToggle = { selected = if (it in selected) selected - it else selected + it }
                            )
                        }
                    }

                    OplusBottomArea(metrics, pager.currentPage, pager.pageCount, !edit, openPopup)
                }

                // ---------------- Edit mode ----------------
                if (edit) EditChrome(
                    u = u, v = v,
                    onDone = { edit = false },
                    onPanel = { panelLog[0] = "button $it"; panel = it },
                    count = selected.size,
                    pageCount = pager.pageCount,
                    currentPage = pager.currentPage,
                    selectedKeys = selected,
                    removedKeys = HomePrefs.removed,
                    onCancel = { selected = emptySet() },
                    onRemove = { HomePrefs.removed += selected; selected = emptySet() },
                    onWallpaperStyle = { HomePrefs.resumeEdit = true; onWallpaperStyle() },
                )

                // ---------------- App drawer ----------------
                if (drawerShown) {
                    AppDrawer(
                        u = u, v = v,
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = ((drawer.value - 0.3f) / 0.7f).coerceIn(0f, 1f)
                                translationY = (1f - drawer.value) * screenH.toPx() * 0.18f
                            }
                            .pointerInput(Unit) {
                                var total = 0f
                                detectVerticalDragGestures(
                                    onDragStart = { total = 0f },
                                    onDragEnd = { if (total > 60.dp.toPx()) closeDrawer() }
                                ) { _, dy -> total += dy }
                            },
                        onLongClick = { app, r -> popup = Popup(app, r, true, capturePopupBackdrop(hostView)) }
                    )
                }
            }

            FolderLayer()

            // ---------------- Long-press menu ----------------
            popup?.let { PopupLayer(it, u) { popup = null } }
            LongPressResizeLayer(popupOpen = popup != null) { popup = null }

            // ---------------- Panels ----------------
            val panelContext = LocalContext.current
            // Keep HomePrefs.scrollEffect synced live with home.oplus.SettingsActivity ("effect" int pref)
            DisposableEffect(panelContext) {
                val prefs = panelContext.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
                val map = listOf("Default", "Cylinder", "Cube", "Rotation", "Stack", "Slant")
                fun sync() {
                    val idx = prefs.getInt("effect", 0).coerceIn(0, map.lastIndex)
                    HomePrefs.scrollEffect = map[idx]
                }
                sync()
                val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    if (key == "effect") sync()
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            when (panel) {
                Panel.WIDGETS -> WidgetsPanel(u, v, state = { "panel=$panel edit=$edit last=${panelLog[0]}" }) {
                    panelLog[0] = "sheet close"; panel = Panel.NONE
                }
                Panel.LAYOUT -> LayoutPanel(u, v) { panel = Panel.NONE }
                Panel.SETTINGS -> {
                    LaunchedEffect(panel) {
                        val intent = android.content.Intent(panelContext, home.oplus.SettingsActivity::class.java)
                        panelContext.startActivity(intent)
                        @Suppress("DEPRECATION")
                        (panelContext as? android.app.Activity)?.overridePendingTransition(
                            R.anim.oplus_open_slide_enter,
                            R.anim.oplus_open_slide_exit_flexible,
                        )
                        panel = Panel.NONE
                    }
                }
                Panel.NONE -> Unit
            }
            }
        }
    }
}

// ------------------------------------------------------------------ pieces

@Composable
private fun Label(
    text: String,
    size: Float,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    weight: Int = 500,
    align: TextAlign = TextAlign.Start,
    lines: Int = 1
) {
    Text(
        text, modifier, color = color, fontSize = size.sp, fontFamily = rememberColorOSFont(weight),
        textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis,
        lineHeight = (size * 1.25f).sp, style = ColorOSTextStyle
    )
}

/** One 83dp-wide cell: 55dp icon, label centred 39dp below the icon centre. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppIcon(
    app: SimApp,
    u: Float,
    modifier: Modifier = Modifier,
    cell: Float = 83f,
    iconSize: Float = 55f,
    showName: Boolean = true,
    badge: Boolean = false,
    onLongClick: (Rect) -> Unit = {},
    checked: Boolean = false,
    onClick: () -> Unit = {}
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Column(modifier.width(cell.dp * u), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Image(
                painterResource(app.icon), app.label,
                Modifier
                    .size(iconSize.dp * u)
                    .oemOutwardPressFeedback()
                    .onGloballyPositioned { bounds = it.boundsInRoot() }
                    .clip(RoundedCornerShape(percent = 26))
                    // Outside edit mode a tap opens nothing.
                    .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick, onLongClick = { onLongClick(bounds) })
            )
            if (badge) Box(
                Modifier.align(Alignment.TopEnd).offset(3.dp * u, (-3).dp * u)
                    .size(16.dp * u).clip(CircleShape).background(if (checked) Accent else Color(0xCCB9BEC0)),
                contentAlignment = Alignment.Center
            ) { if (checked) Label("✓", 10f * u, weight = 800) }
        }
        if (showName) Label(
            app.label, 12f * u,
            Modifier.padding(top = 4.dp * u, start = 2.dp * u, end = 2.dp * u),
            align = TextAlign.Center
        )
    }
}

@Composable
private fun AppGrid(
    apps: List<SimApp>,
    u: Float,
    columns: Int,
    modifier: Modifier = Modifier,
    hideNames: Boolean = false,
    badge: Boolean = false,
    selected: Set<String> = emptySet(),
    onClick: (SimApp) -> Unit = {},
    onLongClick: (SimApp, Rect) -> Unit
) {
    val cell = (DESIGN_W - 27f) / columns
    Column(modifier.padding(horizontal = 13.5.dp * u)) {
        apps.chunked(columns).forEach { row ->
            Row(Modifier.height(99.dp * u)) {
                row.forEach { app ->
                    AppIcon(
                        app, u, cell = cell, iconSize = if (columns == 5) 49f else 55f,
                        showName = !hideNames, badge = badge,
                        checked = app.label in selected, onClick = { onClick(app) },
                        onLongClick = { onLongClick(app, it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ClockWidget(
    u: Float,
    v: Float,
    time: String,
    clockModifier: Modifier,
    onPositioned: (Rect) -> Unit,
    onDigitBounds: (Map<String, Rect>) -> Unit,
) {
    val date = remember(time) { SimpleDateFormat("MMM d EEE", Locale.getDefault()).format(Date()) }
    Label(
        "$date  ☀ 2°", 15f * u, Modifier.fillMaxWidth().offset(y = 100.dp * v),
        color = Color.White.copy(alpha = 0.8f), weight = 600, align = TextAlign.Center
    )
    val assets = LocalContext.current.assets
    val face = remember { Typeface.createFromAsset(assets, "fonts/OPPODigit08.ttf") }
    Canvas(
        Modifier
            .offset(55.dp * u, 131.dp * v)
            .size(250.dp * u, 180.dp * v)
            .onGloballyPositioned { coordinates ->
                onPositioned(coordinates.boundsInRoot())
                if (time.length >= 5) {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 200f }
                    val complete = Path().also { paint.getTextPath(time, 0, time.length, 0f, 0f, it) }
                    val sourceBounds = RectF().also { complete.computeBounds(it, true) }
                    if (!sourceBounds.isEmpty) {
                        val transform = Matrix().apply {
                            setRectToRect(
                                sourceBounds,
                                RectF(0f, 0f, coordinates.size.width.toFloat(), coordinates.size.height.toFloat()),
                                Matrix.ScaleToFit.FILL,
                            )
                        }
                        val indices = listOf(
                            0 to OemTimeDigitStaggerPlan.HOUR_TENS,
                            1 to OemTimeDigitStaggerPlan.HOUR_ONES,
                            2 to OemTimeDigitStaggerPlan.TIME_SYMBOL,
                            3 to OemTimeDigitStaggerPlan.MINUTE_TENS,
                            4 to OemTimeDigitStaggerPlan.MINUTE_ONES,
                        )
                        val digitBounds = linkedMapOf<String, Rect>()
                        indices.forEach { (index, key) ->
                            val prefixWidth = if (index == 0) 0f else paint.measureText(time, 0, index)
                            val glyph = Path().also {
                                paint.getTextPath(time, index, index + 1, prefixWidth, 0f, it)
                                it.transform(transform)
                            }
                            val glyphBounds = RectF().also { glyph.computeBounds(it, true) }
                            if (!glyphBounds.isEmpty) {
                                val topLeft = coordinates.localToRoot(Offset(glyphBounds.left, glyphBounds.top))
                                val bottomRight = coordinates.localToRoot(Offset(glyphBounds.right, glyphBounds.bottom))
                                digitBounds[key] = Rect(topLeft, bottomRight)
                            }
                        }
                        onDigitBounds(digitBounds)
                    }
                }
            }
            .then(clockModifier)
            .testTag("home_clock")
    ) {
        if (time.isEmpty()) return@Canvas
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 200f }
        val path = Path()
        paint.getTextPath(time, 0, time.length, 0f, 0f, path)
        val src = RectF()
        path.computeBounds(src, true)
        // Stretch the glyph outlines to the exact tall box seen in the reference.
        path.transform(Matrix().apply {
            setRectToRect(src, RectF(0f, 0f, size.width, size.height), Matrix.ScaleToFit.FILL)
        })
        drawIntoCanvas {
            paint.style = Paint.Style.FILL
            paint.color = android.graphics.Color.argb(90, 225, 255, 240)
            it.nativeCanvas.drawPath(path, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2.dp.toPx()
            paint.color = android.graphics.Color.argb(175, 255, 255, 255)
            it.nativeCanvas.drawPath(path, paint)
        }
    }
}

@Composable
private fun WeatherWidget(u: Float, v: Float) {
    Box(
        Modifier
            .offset(19.dp * u, 345.dp * v)
            .size(156.dp * u, 143.dp * u)
            .clip(RoundedCornerShape(22.dp * u))
            .background(Brush.verticalGradient(listOf(Color(0xFF20234F), Color(0xFF5C5383), Color(0xFFB28A9E))))
            .padding(14.dp * u)
    ) {
        Column {
            Label("📍 Karaj", 12f * u, weight = 700)
            Label("2°", 36f * u, weight = 600)
        }
        Column(Modifier.align(Alignment.BottomStart)) {
            Label("Sunny", 12f * u, weight = 700)
            Label("-3° / 4°", 12f * u, weight = 600)
        }
        Label("☀", 18f * u, Modifier.align(Alignment.TopEnd), color = Color(0xFFFFD84D))
    }
}

@Composable
private fun SuggestionsWidget(u: Float, v: Float, onLongClick: (SimApp, Rect) -> Unit) {
    Box(
        Modifier
            .offset(184.dp * u, 345.dp * v)
            .size(156.dp * u, 143.dp * u)
            .clip(RoundedCornerShape(22.dp * u))
            .background(Color.White.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp * u)) {
            listOf(listOf(Phone, Messages), listOf(Gallery, OSee)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp * u)) {
                    row.forEach { app ->
                        AppIcon(app, u, cell = 55f, showName = false, onLongClick = { onLongClick(app, it) })
                    }
                }
            }
        }
    }
    Label(
        "Suggestions", 11f * u,
        Modifier.offset(184.dp * u, 345.dp * v + 148.dp * u).width(156.dp * u),
        align = TextAlign.Center
    )
}

/**
 * Classifies an app icon bitmap into the exact ColorOS `SubBtnColor.java` bucket:
 * 0=RED, 1=ORANGE/YELLOW, 2=GREEN, 3=BLUE, 4=GRAY, 5=WHITE
 */
private fun classifyIconColor(bitmap: Bitmap?): Int {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return 4
    val stepX = (bitmap.width / 8).coerceAtLeast(1)
    val stepY = (bitmap.height / 8).coerceAtLeast(1)
    var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0
    for (y in stepY / 2 until bitmap.height step stepY) {
        for (x in stepX / 2 until bitmap.width step stepX) {
            val px = bitmap.getPixel(x, y)
            val a = (px ushr 24) and 0xFF
            if (a < 180) continue
            rSum += (px ushr 16) and 0xFF
            gSum += (px ushr 8) and 0xFF
            bSum += px and 0xFF
            count++
        }
    }
    if (count == 0) return 4
    val r = (rSum / count).toInt()
    val g = (gSum / count).toInt()
    val b = (bSum / count).toInt()
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(r, g, b, hsv)
    val h = hsv[0]; val s = hsv[1]; val v = hsv[2]
    return when {
        s < 0.16f && v > 0.78f -> 5 // WHITE
        s < 0.22f -> 4 // GRAY
        h < 22f || h >= 330f -> 0 // RED
        h < 68f -> 1 // ORANGE/YELLOW
        h < 168f -> 2 // GREEN
        else -> 3 // BLUE
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppDrawer(
    u: Float,
    v: Float,
    modifier: Modifier,
    onLongClick: (SimApp, Rect) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var categories by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var sortMode by remember { mutableIntStateOf(0) } // 0=By name, 1=By usage, 2=By install time
    val sortLabels = listOf("By name", "By usage", "By install time")
    var colorFilterOpen by remember { mutableStateOf(false) }
    var selectedColorIdx by remember { mutableIntStateOf(-1) } // -1 = none
    var activeLetter by remember { mutableStateOf<Char?>(null) }
    var openCategory by remember { mutableStateOf<String?>(null) }

    // Exact SubBtnColor.java values from decompiled zip
    val colorSwatches = remember {
        listOf(
            "Red" to Color(0xFFF54900),
            "Orange" to Color(0xFFFF7300),
            "Green" to Color(0xFFBAF758),
            "Blue" to Color(0xFF3EDCFF),
            "Gray" to Color(0xFFB0B0B2),
            "White" to Color(0xFFFFFFFF),
            "Colorful" to Color.Transparent,
        )
    }

    // Exact COUISegmentButtonLayout.java 300ms + dh1 (0.3, 0, 0.1, 1) pill transition
    val pillProgress by animateFloatAsState(
        targetValue = if (categories) 1f else 0f,
        animationSpec = OemTracedAnimations.segmentPillSpec(),
        label = "drawerPill"
    )
    // Exact 3-dot popup menu spring animation
    val menuScale by animateFloatAsState(
        targetValue = if (menuOpen) 1f else 0.84f,
        animationSpec = OemTracedAnimations.menuSpringSpec(),
        label = "menuScale"
    )
    val menuAlpha by animateFloatAsState(
        targetValue = if (menuOpen) 1f else 0f,
        animationSpec = tween(durationMillis = if (menuOpen) OemTracedAnimations.MENU_OPEN_MS else OemTracedAnimations.MENU_CLOSE_MS, easing = OemTracedAnimations.CouiMoveEase),
        label = "menuAlpha"
    )
    val colorBarProgress by animateFloatAsState(
        targetValue = if (colorFilterOpen) 1f else 0f,
        animationSpec = OemTracedAnimations.menuSpringSpec(),
        label = "colorBar"
    )

    val realApps by produceState<List<RealAppEntry>>(initialValue = emptyList()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            RealAppsRepository.loadAllApps(context)
        }
    }

    // Dominant icon color bucket matching SubBtnColor.java (cached per app key)
    val appColorBuckets = remember(realApps) {
        realApps.associate { entry ->
            entry.key to classifyIconColor(entry.iconBitmap)
        }
    }

    val filteredApps = remember(realApps, query, sortMode, selectedColorIdx, appColorBuckets) {
        val q = query.trim()
        val base = realApps.filter { app ->
            val matchesQuery = q.isEmpty() || app.label.contains(q, ignoreCase = true)
            val matchesColor = selectedColorIdx < 0 || selectedColorIdx == 6 || appColorBuckets[app.key] == selectedColorIdx
            matchesQuery && matchesColor
        }
        when (sortMode) {
            2 -> base.sortedByDescending { it.installTimeMs }
            else -> base.sortedBy { it.label.lowercase() }
        }
    }
    val glass = Color.White.copy(alpha = 0.16f)

    // How far the search row must rise to sit just above the keyboard (0 when hidden).
    val ime = WindowInsets.ime
    fun Density.imeShift(screenHeight: Int): Int {
        val keyboard = ime.getBottom(this)
        if (keyboard == 0) return 0
        val wanted = screenHeight - keyboard - (47f * u).dp.roundToPx()
        return (wanted - (721f * v).dp.roundToPx()).coerceAtMost(0)
    }
    var rootHeight by remember { mutableIntStateOf(0) }
    val liftWithKeyboard = Modifier.offset { IntOffset(0, imeShift(rootHeight)) }

    Box(modifier.fillMaxSize().onSizeChanged { rootHeight = it.height }) {
        // Animated All / Categories pill: 130 x 31dp at (115, 50)
        FolderGlass(
            Modifier.offset(115.dp * u, 50.dp * v).size(130.dp * u, 31.dp * u),
            CircleShape,
        ) {
          Box(Modifier.fillMaxSize().padding(1.5.dp * u)) {
            val trackW = 127f * u
            val leftW = trackW / 3f
            val rightW = trackW * 2f / 3f
            // The edge facing the travel direction runs ahead; the other one catches up.
            val pill = updateTransition(categories, label = "pillEdges")
            val pillStart by pill.animateFloat(
                transitionSpec = { spring(dampingRatio = 0.9f, stiffness = if (targetState) 220f else 700f) },
                label = "pillStart",
            ) { if (it) leftW else 0f }
            val pillEnd by pill.animateFloat(
                transitionSpec = { spring(dampingRatio = 0.9f, stiffness = if (targetState) 700f else 220f) },
                label = "pillEnd",
            ) { if (it) trackW else leftW }
            val indicatorX = pillStart
            val indicatorW = (pillEnd - pillStart).coerceAtLeast(0f)
            Box(
                Modifier.fillMaxHeight()
                    .offset(x = indicatorX.dp)
                    .width(indicatorW.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.88f))
            )
            Row(Modifier.fillMaxSize()) {
                listOf("All" to false, "Categories" to true).forEach { (name, value) ->
                    val on = categories == value
                    Box(
                        Modifier.fillMaxHeight().weight(if (value) 2f else 1f)
                            .clip(CircleShape)
                            .oemOutwardPressFeedback()
                            .clickable { categories = value; openCategory = null },
                        contentAlignment = Alignment.Center
                    ) {
                        Label(
                            name,
                            13f * u,
                            color = if (on) Ink else Color.White,
                            weight = 700
                        )
                    }
                }
            }
        }
          }

        // Exact ColorOS 3-dot menu trigger (all_apps_menu)
        Box(
            Modifier.offset(306.dp * u, 44.dp * v).size(42.dp * u)
                .clip(CircleShape)
                .oemOutwardPressFeedback()
                .clickable { menuOpen = !menuOpen; sortMenuOpen = false },
            contentAlignment = Alignment.Center
        ) {
            Label("⋮", 24f * u, weight = 800)
        }

        // Real installed apps grid (no fake apps!)
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        val jump = rememberCoroutineScope()
        CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
            if (!categories) {
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                    state = gridState,
                    modifier = Modifier.fillMaxWidth().offset(y = 88.dp * v)
                        .layout { measurable, constraints ->
                            val h = ((628f * v).dp.roundToPx() + imeShift(rootHeight)).coerceAtLeast(0)
                            val p = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                            layout(p.width, h) { p.place(0, 0) }
                        }
                        .padding(start = 16.dp * u, end = 30.dp * u)
                        .fadeEdges(top = 32.dp * v, bottom = 40.dp * v)
                        .oemRubberBand(),
                    verticalArrangement = Arrangement.spacedBy(16.dp * v),
                    horizontalArrangement = Arrangement.spacedBy(8.dp * u),
                    contentPadding = PaddingValues(top = 32.dp * v, bottom = 40.dp * v),
                ) {
                    items(filteredApps.size, key = { filteredApps[it].key }) { idx ->
                        val app = filteredApps[idx]
                        var itemBounds by remember { mutableStateOf(Rect.Zero) }
                        Column(
                            modifier = Modifier
                                .onGloballyPositioned { itemBounds = it.boundsInRoot() }
                                .oemOutwardPressFeedback()
                                .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, 
                                    onClick = { RealAppsRepository.launchApp(context, app) },
                                    onLongClick = {
                                        onLongClick(
                                            SimApp(app.label, R.drawable.app_settings, app.category),
                                            itemBounds,
                                        )
                                    },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // Exact device_profiles.xml: iconImageSize=56dp, iconTextSize=12sp
                            if (app.iconBitmap != null) {
                                Image(
                                    bitmap = app.iconBitmap.asImageBitmap(),
                                    contentDescription = app.label,
                                    modifier = Modifier.size(56.dp * u).clip(RoundedCornerShape(14.dp * u)),
                                )
                            } else {
                                Box(Modifier.size(56.dp * u).clip(RoundedCornerShape(14.dp * u)).background(Color.White.copy(alpha = 0.2f)))
                            }
                            Spacer(Modifier.height(5.dp * u))
                            Label(app.label, 12f * u, color = Color.White, align = TextAlign.Center)
                        }
                    }
                }
            } else {
                // Exact ColorOS `all_apps_category_item.xml`: 2-column category folder cards
                val grouped = filteredApps.groupBy { it.category }.entries.sortedBy { it.key }
                if (openCategory != null) {
                    val catApps = grouped.firstOrNull { it.key == openCategory }?.value.orEmpty()
                    Column(
                        Modifier.fillMaxWidth().offset(y = 104.dp * v).height((600f * v).dp)
                            .padding(horizontal = 16.dp * u)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clickable { openCategory = null }.padding(vertical = 8.dp * v),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.oem_back_arrow),
                                contentDescription = "Back",
                                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White),
                                modifier = Modifier.size(22.dp * u),
                            )
                            Spacer(Modifier.width(8.dp * u))
                            Label(openCategory!!, 17f * u, color = Color.White, weight = 700)
                        }
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                            verticalArrangement = Arrangement.spacedBy(16.dp * v),
                            horizontalArrangement = Arrangement.spacedBy(8.dp * u),
                            contentPadding = PaddingValues(top = 8.dp * v, bottom = 24.dp * v),
                        ) {
                            items(catApps.size, key = { catApps[it].key }) { idx ->
                                val app = catApps[idx]
                                var itemBounds by remember { mutableStateOf(Rect.Zero) }
                                Column(
                                    Modifier.onGloballyPositioned { itemBounds = it.boundsInRoot() }
                                        .oemOutwardPressFeedback()
                                        .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, 
                                            onClick = { RealAppsRepository.launchApp(context, app) },
                                            onLongClick = { onLongClick(SimApp(app.label, R.drawable.app_settings, app.category), itemBounds) },
                                        ),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    app.iconBitmap?.let {
                                        Image(it.asImageBitmap(), app.label, Modifier.size(56.dp * u).clip(RoundedCornerShape(14.dp * u)))
                                    }
                                    Spacer(Modifier.height(5.dp * u))
                                    Label(app.label, 12f * u, color = Color.White, align = TextAlign.Center)
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxWidth().offset(y = 88.dp * v)
                            .height((628f * v).dp)
                            .fadeEdges(top = 32.dp * v, bottom = 40.dp * v)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp * u, vertical = 32.dp * v)
                            .oemRubberBand(),
                        verticalArrangement = Arrangement.spacedBy(18.dp * v),
                    ) {
                        grouped.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp * u)) {
                                pair.forEach { (cat, list) ->
                                    Column(
                                        Modifier.weight(1f).oemOutwardPressFeedback().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, ) { openCategory = cat },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        // 2x2 ColorOS category card preview (top-left/top-right/bottom-left big icons + bottom-right 2x2 mini cluster)
                                        Box(
                                            Modifier.fillMaxWidth().aspectRatio(1f)
                                                .clip(RoundedCornerShape(28.dp * u))
                                        ) {
                                            FolderGlass(Modifier.matchParentSize(), RoundedCornerShape(28.dp * u))
                                            Column(Modifier.fillMaxSize().padding(14.dp * u), verticalArrangement = Arrangement.spacedBy(10.dp * u)) {
                                                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp * u)) {
                                                    list.getOrNull(0)?.iconBitmap?.let {
                                                        Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp * u)))
                                                    } ?: Spacer(Modifier.weight(1f))
                                                    list.getOrNull(1)?.iconBitmap?.let {
                                                        Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp * u)))
                                                    } ?: Spacer(Modifier.weight(1f))
                                                }
                                                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp * u)) {
                                                    list.getOrNull(2)?.iconBitmap?.let {
                                                        Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp * u)))
                                                    } ?: Spacer(Modifier.weight(1f))
                                                    if (list.size > 4) {
                                                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp * u)) {
                                                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp * u)) {
                                                                list.getOrNull(3)?.iconBitmap?.let {
                                                                    Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp * u)))
                                                                } ?: Spacer(Modifier.weight(1f))
                                                                list.getOrNull(4)?.iconBitmap?.let {
                                                                    Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp * u)))
                                                                } ?: Spacer(Modifier.weight(1f))
                                                            }
                                                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp * u)) {
                                                                list.getOrNull(5)?.iconBitmap?.let {
                                                                    Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp * u)))
                                                                } ?: Spacer(Modifier.weight(1f))
                                                                list.getOrNull(6)?.iconBitmap?.let {
                                                                    Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp * u)))
                                                                } ?: Spacer(Modifier.weight(1f))
                                                            }
                                                        }
                                                    } else {
                                                        list.getOrNull(3)?.iconBitmap?.let {
                                                            Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp * u)))
                                                        } ?: Spacer(Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp * u))
                                        Label(cat, 13f * u, color = Color.White, weight = 600, align = TextAlign.Center)
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // A-Z index rail (# at bottom) with animated floating letter popup bubble (`fastscroll_popup_*`)
        val letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ#"
        if (!categories && WindowInsets.ime.getBottom(LocalDensity.current) == 0) {
            Column(
                Modifier.offset(340.dp * u, 210.dp * v).width(19.dp * u)
                    .pointerInput(filteredApps) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                val idx = ((offset.y / size.height) * letters.length).toInt().coerceIn(0, letters.lastIndex)
                                val ch = letters[idx]
                                activeLetter = ch
                                val target = filteredApps.indexOfFirst { a ->
                                    if (ch == '#') !a.label.first().isLetter() else a.label.first().uppercaseChar() >= ch
                                }
                                if (target >= 0) jump.launch { gridState.scrollToItem(target) }
                            },
                            onDragEnd = { activeLetter = null },
                            onDragCancel = { activeLetter = null },
                            onVerticalDrag = { change, _ ->
                                val idx = ((change.position.y / size.height) * letters.length).toInt().coerceIn(0, letters.lastIndex)
                                val ch = letters[idx]
                                if (activeLetter != ch) {
                                    activeLetter = ch
                                    val target = filteredApps.indexOfFirst { a ->
                                        if (ch == '#') !a.label.first().isLetter() else a.label.first().uppercaseChar() >= ch
                                    }
                                    if (target >= 0) jump.launch { gridState.scrollToItem(target) }
                                }
                            },
                        )
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                letters.forEach { ch ->
                    val isCurrent = activeLetter == ch
                    Label(
                        ch.toString(),
                        if (isCurrent) 13f * u else 10.5f * u,
                        Modifier.height(14.dp * u).clickable {
                            activeLetter = ch
                            val i = filteredApps.indexOfFirst { a ->
                                if (ch == '#') !a.label.first().isLetter()
                                else a.label.first().uppercaseChar() >= ch
                            }
                            if (i >= 0) jump.launch { gridState.animateScrollToItem(i) }
                            jump.launch {
                                kotlinx.coroutines.delay(500)
                                if (activeLetter == ch) activeLetter = null
                            }
                        },
                        color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.58f),
                        weight = if (isCurrent) 800 else 700,
                    )
                }
            }
            // Floating letter popup bubble (`fastscroll_popup_width=40dp`, `fastscroll_popup_height=40dp`, `20sp`)
            activeLetter?.let { ch ->
                val idx = letters.indexOf(ch).coerceAtLeast(0)
                val yOff = 210f * v + idx * 14f * u - 14f * u
                Box(
                    Modifier.offset(282.dp * u, yOff.dp).size(40.dp * u)
                        .clip(CircleShape)
                        .background(Accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Label(ch.toString(), 20f * u, color = Color.White, weight = 700)
                }
            }
        }

        // Animated Color Filter Swatch Bar above search bar (`ColorFilterHelper.java`)
        if (colorFilterOpen || colorBarProgress > 0.02f) {
            Row(
                liftWithKeyboard.offset(16.dp * u, 668.dp * v)
                    .width(327.dp * u)
                    .height(44.dp * u)
                    .graphicsLayer {
                        alpha = colorBarProgress.coerceIn(0f, 1f)
                        translationY = (1f - colorBarProgress) * 18.dp.toPx()
                        scaleX = 0.92f + 0.08f * colorBarProgress
                        scaleY = 0.92f + 0.08f * colorBarProgress
                    }
                    .clip(CircleShape)
                    .background(Color(0xD820242A))
                    .border(0.75.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .padding(horizontal = 12.dp * u),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                colorSwatches.forEachIndexed { idx, (_, swatchColor) ->
                    val selected = selectedColorIdx == idx
                    val swatchScale by animateFloatAsState(
                        targetValue = when {
                            !colorFilterOpen -> 0.25f
                            selected -> 1.24f
                            else -> 1f
                        },
                        animationSpec = spring(
                            dampingRatio = OemTracedAnimations.dampingForBounce(0.0f),
                            stiffness = OemTracedAnimations.stiffnessForResponse(0.3f),
                        ),
                        label = "swatchScale_$idx",
                    )
                    val swatchAlpha by animateFloatAsState(
                        targetValue = if (colorFilterOpen) 1f else 0f,
                        animationSpec = tween(
                            durationMillis = if (colorFilterOpen) 220 else 140,
                            delayMillis = if (colorFilterOpen) (6 - idx) * 24 else idx * 16,
                            easing = OemTracedAnimations.CouiMoveEase,
                        ),
                        label = "swatchAlpha_$idx",
                    )
                    val swatchShift by animateFloatAsState(
                        targetValue = if (colorFilterOpen) 0f else (7 - idx) * 18f,
                        animationSpec = spring(
                            dampingRatio = 0.86f,
                            stiffness = OemTracedAnimations.stiffnessForResponse(0.32f),
                        ),
                        label = "swatchShift_$idx",
                    )
                    Box(
                        Modifier.size(30.dp * u)
                            .graphicsLayer {
                                translationX = swatchShift * u * density
                                scaleX = swatchScale
                                scaleY = swatchScale
                                alpha = swatchAlpha.coerceIn(0f, 1f)
                            }
                            .clickable {
                                selectedColorIdx = if (selected) -1 else idx
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            // Halo drop-shadow circle (`subButtonRadius * 1.5f` from ColorFilterHelper.java)
                            Box(
                                Modifier.size(18.dp * u).clip(CircleShape).background(
                                    if (idx == 6) Color(0x66C567DA) else swatchColor.copy(alpha = 0.52f)
                                )
                            )
                        }
                        if (idx == 6) {
                            Image(
                                painter = painterResource(R.drawable.ic_sub_btn_colorful),
                                contentDescription = "All colors",
                                modifier = Modifier.size(12.dp * u).clip(CircleShape), // color_filter_sub_btn_size
                            )
                        } else {
                            Box(
                                Modifier.size(12.dp * u) // color_filter_sub_btn_size
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(if (selected) 1.dp else 0.5.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                            )
                        }
                    }
                }
            }
        }

        // Feature 1: Original ColorOS 17 OEM glass effect on the app drawer search bar
        // Profile.APP_SEARCH: 150px max MIRROR blur + LUMINOSITY (#1AFFFFFF) + COLOR_DODGE (#1A646464)
        Box(
            liftWithKeyboard.offset(16.dp * u, 721.dp * v).size(276.dp * u, 40.dp * u)
                .clip(RoundedCornerShape(26.dp * u))
                .oemOutwardPressFeedback(),
            contentAlignment = Alignment.CenterStart,
        ) {
            FolderGlass(Modifier.fillMaxSize(), RoundedCornerShape(26.dp * u))
            Row(Modifier.fillMaxSize().padding(horizontal = 14.dp * u), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.oem_search_icon),
                    contentDescription = "Search",
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White.copy(alpha = 0.85f)),
                    modifier = Modifier.size(18.dp * u),
                )
                Spacer(Modifier.width(10.dp * u))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Label("Search for an app", 14f * u, color = Color.White.copy(alpha = 0.72f))
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = (14f * u).sp,
                            fontFamily = rememberColorOSFont(500)),
                        cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Feature 2: Original ColorOS 17 OEM glass effect on the app drawer colour-filter button
        // Profile.COLOR_FILTER_MAIN: 40dp glass disc (20dp radius) morphing into Clear X (`ColorFilterAnimManager.java`)
        val cfIconScale by animateFloatAsState(
            targetValue = if (colorFilterOpen) 0.8f else 1.0f,
            animationSpec = spring(dampingRatio = 1f, stiffness = OemTracedAnimations.stiffnessForResponse(0.3f)),
            label = "cfIconScale",
        )
        val cfIconAlpha by animateFloatAsState(
            targetValue = if (colorFilterOpen) 0f else 1f,
            animationSpec = tween(180, easing = OemTracedAnimations.CouiMoveEase),
            label = "cfIconAlpha",
        )
        val clearIconScale by animateFloatAsState(
            targetValue = if (colorFilterOpen) 1.0f else 0.7f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = OemTracedAnimations.stiffnessForResponse(0.3f)),
            label = "clearIconScale",
        )
        val clearIconAlpha by animateFloatAsState(
            targetValue = if (colorFilterOpen) 1f else 0f,
            animationSpec = tween(180, easing = OemTracedAnimations.CouiMoveEase),
            label = "clearIconAlpha",
        )
        Box(
            liftWithKeyboard.offset(304.dp * u, 721.dp * v).size(40.dp * u)
                .clip(CircleShape)
                .oemOutwardPressFeedback()
                .clickable {
                    if (colorFilterOpen) {
                        colorFilterOpen = false
                        selectedColorIdx = -1
                    } else {
                        colorFilterOpen = true
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            FolderGlass(Modifier.fillMaxSize(), CircleShape)
            Image(
                painter = painterResource(R.drawable.ic_main_btn_color_filter),
                contentDescription = "Color filter",
                modifier = Modifier.size(26.dp * u).graphicsLayer {
                    scaleX = cfIconScale
                    scaleY = cfIconScale
                    alpha = cfIconAlpha.coerceIn(0f, 1f)
                    rotationZ = (1f - cfIconAlpha) * 45f
                },
            )
            Label(
                "×",
                22f * u,
                modifier = Modifier.graphicsLayer {
                    scaleX = clearIconScale
                    scaleY = clearIconScale
                    alpha = clearIconAlpha.coerceIn(0f, 1f)
                },
                color = Color.White,
                weight = 600,
            )
        }

        // Exact OEM App Drawer 3-dot Menu (`OplusLauncherAllAppsContainerView.java:685-735`)
        if (menuOpen || menuAlpha > 0.01f) {
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { menuOpen = false; sortMenuOpen = false }
            )
            val popupDark = androidx.compose.foundation.isSystemInDarkTheme()
            val popupShape = RoundedCornerShape(12.dp * u) // coui_round_corner_m = 12dp
            val popupFg = if (popupDark) Color(0xE6FFFFFF) else Color(0xE6000000)
            val popupBg = if (popupDark) Color(0x99262626) else Color(0xBFEEEEEE) // coui_popup_list_blend_blur_*
            Box(
                Modifier
                    .offset(144.dp * u, 88.dp * v)
                    .widthIn(min = 168.dp * u, max = 256.dp * u) // coui_popup_list_window_min/max_width
                    .graphicsLayer {
                        scaleX = menuScale
                        scaleY = menuScale
                        alpha = menuAlpha
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.9f, 0f)
                    }
                    .clip(popupShape)
            ) {
                FolderGlass(Modifier.matchParentSize(), popupShape)
                Column(
                    Modifier
                        .background(popupBg)
                        .padding(vertical = 8.dp * u),
                ) {
                    if (!sortMenuOpen) {
                        // Option 1: Select (`drawer_app_sort_select`)
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 40.dp * u).clickable { menuOpen = false }
                                .padding(horizontal = 20.dp * u, vertical = 8.dp * u),
                            contentAlignment = Alignment.CenterStart,
                        ) { Label("Select", 16f * u, color = popupFg, weight = 400) }
                        // Option 2: Sort (`drawer_app_sort_sort`) with current value
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 40.dp * u).clickable { sortMenuOpen = true }
                                .padding(horizontal = 20.dp * u, vertical = 8.dp * u),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Label("Sort", 16f * u, Modifier.weight(1f), color = popupFg, weight = 400)
                            Label(sortLabels[sortMode] + " ›", 12f * u, color = popupFg.copy(alpha = 0.6f))
                        }
                        // Option 3: App drawer settings (`branch_drawer_mode_settings`)
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 40.dp * u).clickable {
                                menuOpen = false
                                val intent = android.content.Intent(context, home.oplus.SettingsActivity::class.java)
                                context.startActivity(intent)
                                @Suppress("DEPRECATION")
                                (context as? android.app.Activity)?.overridePendingTransition(
                                    R.anim.oplus_open_slide_enter,
                                    R.anim.oplus_open_slide_exit_flexible,
                                )
                            }.padding(horizontal = 20.dp * u, vertical = 8.dp * u),
                            contentAlignment = Alignment.CenterStart,
                        ) { Label("App drawer settings", 16f * u, color = popupFg, weight = 400) }
                    } else {
                        sortLabels.forEachIndexed { idx, label ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 40.dp * u).clickable {
                                    sortMode = idx
                                    menuOpen = false
                                    sortMenuOpen = false
                                }.padding(horizontal = 20.dp * u, vertical = 8.dp * u),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Label(
                                    label,
                                    16f * u,
                                    Modifier.weight(1f),
                                    color = if (idx == sortMode) Accent else popupFg,
                                    weight = if (idx == sortMode) 600 else 400,
                                )
                                if (idx == sortMode) Label("✓", 15f * u, color = Accent, weight = 700)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupLayer(popup: Popup, u: Float, dismiss: () -> Unit) {
    HomeLongPressPopupLayer(
        appLabel = popup.app?.label ?: "Folder",
        appIconRes = popup.app?.icon ?: 0,
        bounds = popup.bounds,
        inDrawer = popup.inDrawer,
        backdropSnapshot = popup.backdrop,
        scale = u,
        onDismiss = dismiss,
    )
}

private fun capturePopupBackdrop(view: android.view.View): Bitmap? {
    val width = view.width
    val height = view.height
    if (width <= 0 || height <= 0) return null
    return try {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            android.graphics.Canvas(bitmap).apply {
                val save = save()
                view.draw(this)
                restoreToCount(save)
            }
        }
    } catch (_: Throwable) {
        null
    }
}

@Composable
private fun Pill(text: String, u: Float, modifier: Modifier, bg: Color, fg: Color = Color.White, onClick: () -> Unit) {
    Box(
        modifier.height(30.dp * u).widthIn(min = 56.dp * u).oemOutwardPressFeedback().clip(CircleShape).background(bg).clickable { onClick() }
            .padding(horizontal = 14.dp * u),
        contentAlignment = Alignment.Center
    ) { Label(text, 12f * u, color = fg, weight = 700) }
}

@Composable
private fun EditChrome(
    u: Float,
    v: Float,
    onDone: () -> Unit,
    onPanel: (Panel) -> Unit,
    count: Int,
    pageCount: Int,
    currentPage: Int,
    selectedKeys: Set<String>,
    removedKeys: Set<String>,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onWallpaperStyle: () -> Unit,
) {
    val pagesData = listOf(Screen0, Screen1)
    Box(Modifier.fillMaxSize()) {
        HomeEditTopGlassButton(
            text = if (count > 0) "Cancel" else "Group",
            u = u,
            modifier = Modifier.offset(19.dp * u, 46.dp * v),
            onClick = { if (count > 0) onCancel() },
        )
        if (count > 0) Label("$count selected", 13f * u, Modifier.align(Alignment.TopCenter).offset(y = 38.dp * v), weight = 700)
        HomeEditTopGlassButton(
            text = "Done",
            u = u,
            modifier = Modifier.align(Alignment.TopEnd).offset((-19).dp * u, 46.dp * v),
            onClick = onDone,
        )
        if (count > 0) {
            // Live miniature page preview cards matching screenshot 2 & 3
            Row(
                Modifier.align(Alignment.TopCenter).offset(y = 602.dp * v),
                horizontalArrangement = Arrangement.spacedBy(8.dp * u),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(pageCount) { pIdx ->
                    val pageItems = pagesData.getOrElse(pIdx) { emptyList() }.filter { it.label !in removedKeys }
                    val isCurrent = pIdx == currentPage
                    Box(
                        Modifier.size(44.dp * u, 70.dp * v)
                            .clip(RoundedCornerShape(9.dp * u))
                            .background(Color.White.copy(alpha = if (isCurrent) 0.28f else 0.16f))
                            .border(
                                if (isCurrent) 1.5.dp else 0.75.dp,
                                if (isCurrent) Color.White else Color.White.copy(alpha = 0.28f),
                                RoundedCornerShape(9.dp * u),
                            )
                            .padding(horizontal = 4.dp * u, vertical = 5.dp * v)
                    ) {
                        // Draw proportional miniature dots/blocks for real icons, folders & widgets on that page
                        val cellW = (36f * u) / 4f
                        val cellH = (60f * v) / 6f
                        pageItems.forEach { cell ->
                            val isSelected = cell.label in selectedKeys
                            val dotColor = if (isSelected) Accent else Color.White.copy(alpha = 0.78f)
                            val w = (cell.spanX * cellW - 2f * u).coerceAtLeast(3f * u)
                            val h = (cell.spanY * cellH - 2f * v).coerceAtLeast(3f * v)
                            val r = if (cell.spanX >= 2 || cell.spanY >= 2) 3.dp * u else 1.5.dp * u
                            Box(
                                Modifier.offset(x = (cell.x * cellW).dp, y = (cell.y * cellH).dp)
                                    .size(w.dp, h.dp)
                                    .clip(RoundedCornerShape(r))
                                    .background(dotColor)
                            )
                        }
                    }
                }
            }
            // Floating multi-select stacked badge indicator
            Row(
                Modifier.fillMaxWidth().offset(y = 694.dp * v),
                horizontalArrangement = Arrangement.spacedBy(4.dp * u, Alignment.CenterHorizontally),
            ) {
                HomeEditBottomGlassAction("Create folder", "Create folder", u, onClick = {})
                HomeEditBottomGlassAction("Delete", "Remove", u, onClick = onRemove)
            }
        } else {
            Row(
                Modifier.fillMaxWidth().offset(y = 682.dp * v),
                horizontalArrangement = Arrangement.spacedBy(4.dp * u, Alignment.CenterHorizontally),
            ) {
                HomeEditBottomGlassAction("Widgets", "Widgets", u) { onPanel(Panel.WIDGETS) }
                HomeEditBottomGlassAction("Wallpa-\npers & style", "Wallpa-\npers & style", u) { onWallpaperStyle() }
                HomeEditBottomGlassAction("Layout", "Layout", u) { onPanel(Panel.LAYOUT) }
                HomeEditBottomGlassAction("Home screen\nsettings", "Home screen settings", u) { onPanel(Panel.SETTINGS) }
            }
        }
    }
}

/** Swallows touches so nothing underneath a sheet reacts. */
/** Fades scrolling content to nothing at the top and bottom, so there is no straight cut line. */
private fun Modifier.fadeEdges(top: Dp, bottom: Dp) = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val t = top.toPx()
        val b = bottom.toPx()
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black), startY = 0f, endY = t,
            ),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(Color.Black, Color.Transparent), startY = size.height - b, endY = size.height,
            ),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
    }

private fun Modifier.blockTouches() = pointerInput(Unit) { detectTapGestures { } }

@Composable
private fun WidgetsPanel(u: Float, v: Float, state: () -> String, close: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var tab by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var widgetQuery by remember { mutableStateOf("") }
    val iconPx = remember(density, u) { with(density) { (38.dp * u).roundToPx().coerceIn(48, 128) } }

    // Ignore anything that tries to close the sheet while it is still opening, and name it on screen.
    val openedAt = remember { android.os.SystemClock.uptimeMillis() }
    fun early() = android.os.SystemClock.uptimeMillis() - openedAt < 500
    fun say(text: String) = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
    fun dismiss(source: String) {
        if (early()) say("Widgets: early close from $source") else close()
    }
    DisposableEffect(Unit) { onDispose { if (early()) say("Removed: ${state()}") } }

    BackHandler { dismiss("back") }
    LaunchedEffect(Unit) { visible = true }
    val slideY by animateFloatAsState(
        targetValue = if (visible) 0f else 1f,
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = OemTracedAnimations.stiffnessForResponse(0.32f),
        ),
        label = "widgetsSlide",
    )
    val realGroups by produceState<List<RealWidgetGroup>>(initialValue = emptyList(), context) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { RealAppsRepository.loadRealWidgets(context) }.getOrDefault(emptyList())
        }
    }
    val filteredGroups = remember(realGroups, widgetQuery) {
        val q = widgetQuery.trim()
        if (q.isEmpty()) realGroups
        else realGroups.filter { it.appLabel.contains(q, ignoreCase = true) }
    }
    val blurBg = LocalBlurredWallpaper.current

    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = slideY * size.height * 0.28f
                alpha = (1f - slideY * 0.6f).coerceIn(0f, 1f)
            }
            .padding(top = 93.dp * v)
            .clip(RoundedCornerShape(topStart = 30.dp * u, topEnd = 30.dp * u))
            .background(if (blurBg != null) SheetBg.copy(alpha = 0.90f) else SheetBg.copy(alpha = 0.97f))
            .blockTouches()
            .padding(horizontal = 14.dp * u)
    ) {
        Box(Modifier.fillMaxWidth().padding(vertical = 14.dp * u)) {
            Pill("Close", u, Modifier.align(Alignment.CenterStart), Color.White, Ink) { dismiss("Close button") }
            Label("Widgets", 15f * u, Modifier.align(Alignment.Center), color = Ink, weight = 700)
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp * u)) {
                // Shopping bag with checkmark icon (matching ColorOS Widgets header)
                Box(Modifier.size(32.dp * u).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(16.dp * u)) {
                        val w = size.width; val h = size.height
                        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                        drawArc(
                            color = Ink, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                            topLeft = Offset(w * 0.28f, h * 0.06f),
                            size = androidx.compose.ui.geometry.Size(w * 0.44f, h * 0.36f),
                            style = stroke,
                        )
                        val bag = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.14f, h * 0.30f)
                            lineTo(w * 0.86f, h * 0.30f)
                            lineTo(w * 0.92f, h * 0.90f)
                            lineTo(w * 0.08f, h * 0.90f)
                            close()
                        }
                        drawPath(bag, color = Ink, style = stroke)
                        val check = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.34f, h * 0.60f)
                            lineTo(w * 0.46f, h * 0.72f)
                            lineTo(w * 0.68f, h * 0.49f)
                        }
                        drawPath(check, color = Ink, style = stroke)
                    }
                }
                // Exact decompiled coui_search_view_icon_normal
                Box(
                    Modifier.size(32.dp * u).clip(CircleShape).background(Color.White)
                        .clickable { searchOpen = !searchOpen; if (!searchOpen) widgetQuery = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.oem_search_icon),
                        contentDescription = "Search widgets",
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Ink),
                        modifier = Modifier.size(16.dp * u),
                    )
                }
            }
        }
        if (searchOpen) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp * u).height(38.dp * u)
                    .clip(CircleShape).background(Color.White).padding(horizontal = 14.dp * u),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (widgetQuery.isEmpty()) Label("Search widgets", 13f * u, color = Color(0xFF8A8A8F))
                    BasicTextField(
                        value = widgetQuery,
                        onValueChange = { widgetQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Ink, fontSize = (13f * u).sp, fontFamily = rememberColorOSFont(500)),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp * u)) {
            listOf("All", "Featured").forEachIndexed { i, name ->
                Pill(name, u, Modifier.weight(1f), if (tab == i) Color.White else Color(0xFFE2E2E5), Ink) { tab = i }
            }
        }
        if (tab == 0) {
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp * u, bottom = 28.dp * u),
                verticalArrangement = Arrangement.spacedBy(8.dp * u),
            ) {
                item(key = "flux_clock_builtin") {
                    Row(
                        Modifier.fillMaxWidth().height(64.dp * u)
                            .clip(RoundedCornerShape(16.dp * u))
                            .background(Color.White)
                            .clickable { FluxState.removed = false; dismiss("Flux Clock") }
                            .padding(horizontal = 12.dp * u),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(38.dp * u).clip(RoundedCornerShape(11.dp * u)).background(Accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center) {
                            Label("◷", 18f * u, color = Accent, weight = 700)
                        }
                        Column(Modifier.padding(start = 12.dp * u)) {
                            Label("Flux Clock", 13f * u, color = Ink, weight = 700)
                            Label("Built-in • 1 widget", 10f * u, color = Color(0xFF7A7A80))
                        }
                    }
                }
                items(filteredGroups.size, key = { filteredGroups[it].packageName }) { idx ->
                    val group = filteredGroups[idx]
                    val iconBmp = remember(group.packageName, iconPx) {
                        RealAppsRepository.loadWidgetIconSafe(context, group.packageName, iconPx)
                    }
                    Row(
                        Modifier.fillMaxWidth().height(64.dp * u)
                            .clip(RoundedCornerShape(16.dp * u))
                            .background(Color.White)
                            .clickable { dismiss("app row") }
                            .padding(horizontal = 12.dp * u),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (iconBmp != null && !iconBmp.isRecycled) {
                            Image(
                                bitmap = iconBmp.asImageBitmap(),
                                contentDescription = group.appLabel,
                                modifier = Modifier.size(38.dp * u).clip(RoundedCornerShape(11.dp * u)),
                            )
                        } else {
                            Box(
                                Modifier.size(38.dp * u).clip(RoundedCornerShape(11.dp * u)).background(Color(0xFFE5E7EB)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Label(group.appLabel.take(1).uppercase(), 14f * u, color = Color(0xFF6B7280), weight = 700)
                            }
                        }
                        Column(Modifier.padding(start = 12.dp * u).weight(1f)) {
                            Label(group.appLabel, 13f * u, color = Ink, weight = 700)
                            val count = group.widgets.size
                            Label("$count ${if (count == 1) "widget" else "widgets"}", 10f * u, color = Color(0xFF7A7A80))
                        }
                        Label("›", 18f * u, color = Color(0xFF8A8A8F))
                    }
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 14.dp * u),
                verticalArrangement = Arrangement.spacedBy(10.dp * u),
            ) {
                listOf("Flux Clock" to "Restore custom lock/home clock").forEach { (name, sub) ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.fillMaxWidth().height(118.dp * u)
                                .clip(RoundedCornerShape(22.dp * u)).background(Color.White)
                                .clickable { FluxState.removed = false; dismiss("Flux Clock") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Label(name, 16f * u, color = Ink, weight = 700)
                                Label(sub, 12f * u, color = Color(0xFF7A7A80))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Toggle(on: Boolean, u: Float, onChange: (Boolean) -> Unit) {
    val p by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "toggle")
    Box(
        Modifier.size(34.dp * u, 19.dp * u).clip(CircleShape)
            .background(if (on) Accent else Color(0xFFCFCFD4))
            .oemOutwardPressFeedback().clickable { onChange(!on) }.padding(2.dp * u)
    ) {
        Box(Modifier.offset(x = 15.dp * u * p).size(15.dp * u).clip(CircleShape).background(Color.White))
    }
}

@Composable
private fun LayoutPanel(u: Float, v: Float, close: () -> Unit) {
    var columns by remember { mutableIntStateOf(HomePrefs.columns) }
    var hide by remember { mutableStateOf(HomePrefs.hideNames) }
    Box(Modifier.fillMaxSize().blockTouches()) {
        Image(painterResource(R.drawable.home_wallpaper_blur), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Pill("Cancel", u, Modifier.offset(19.dp * u, 46.dp * v), Color.White.copy(alpha = 0.28f), onClick = close)
        Label("Layout", 15f * u, Modifier.align(Alignment.TopCenter).offset(y = 50.dp * v), weight = 700)
        Pill("Apply", u, Modifier.align(Alignment.TopEnd).offset((-19).dp * u, 46.dp * v), Color.White.copy(alpha = 0.28f)) {
            HomePrefs.columns = columns
            HomePrefs.hideNames = hide
            close()
        }
        AppGrid(AllApps, u, columns, Modifier.offset(y = 96.dp * v), hideNames = hide) { _, _ -> }

        // Exact ColorOS `bottom_dialog_toggle_bar_layout.xml` bottom rounded white sheet
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp * u, topEnd = 28.dp * u))
                .background(Color(0xF5F5F6F8))
                .padding(horizontal = 20.dp * u, vertical = 20.dp * u)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp * u)) {
                listOf(4, 5).forEach { n ->
                    val selected = columns == n
                    Column(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(18.dp * u))
                            .background(Color(0xFFECEEEF))
                            .border(
                                width = if (selected) 2.dp else 0.dp,
                                color = if (selected) Accent else Color.Transparent,
                                shape = RoundedCornerShape(18.dp * u),
                            )
                            .oemOutwardPressFeedback()
                            .clickable { columns = n }
                            .padding(vertical = 16.dp * u),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Exact decompiled `item_prview_togglebar_dialog_layout_item_bg` 48x68 phone bezel
                        Box(Modifier.size(48.dp * u, 68.dp * u), contentAlignment = Alignment.Center) {
                            Image(
                                painter = painterResource(R.drawable.item_prview_togglebar_dialog_layout_item_bg),
                                contentDescription = "$n columns preview",
                                modifier = Modifier.fillMaxSize(),
                            )
                            Column(
                                Modifier.fillMaxSize().padding(horizontal = 6.dp * u, vertical = 9.dp * u),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                // Top 2 rows of app icon dots matching column count (4 or 5)
                                repeat(2) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        repeat(n) {
                                            Box(
                                                Modifier.size((if (n == 4) 6.5f else 5f).dp * u)
                                                    .clip(RoundedCornerShape(1.8.dp * u))
                                                    .background(Color.White.copy(alpha = 0.88f))
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                // Dock row of dots
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    repeat(n) {
                                        Box(
                                            Modifier.size((if (n == 4) 6.5f else 5f).dp * u)
                                                .clip(RoundedCornerShape(1.8.dp * u))
                                                .background(Color.White.copy(alpha = 0.72f))
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp * u))
                        Label(
                            "$n columns",
                            12.5f * u,
                            color = if (selected) Accent else Ink,
                            weight = 600,
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp * u))
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color(0x22000000)))
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp * u, bottom = 10.dp * u),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Label("Hide icon names", 15f * u, color = Ink, weight = 600)
                    Spacer(Modifier.height(2.dp * u))
                    Label("Your Home screen layout will change.", 12f * u, color = Color(0xFF6B7078))
                }
                Toggle(hide, u) { hide = it }
            }
        }
    }
}

private data class Item(val title: String, val note: String = "", val value: String = "", val on: Boolean? = null)

@Composable
private fun HomeSettings(u: Float, back: () -> Unit) {
    val groups = listOf(
        "Layout" to listOf(
            Item("Home screen", value = "With drawer"),
            Item("Home screen layout", "Set Home screen app layouts.", "${HomePrefs.columns} Columns"),
            Item("Lock layout", "Lock items on your Home screen to prevent them from being moved or deleted.", on = false),
            Item("Icon autofill", on = true),
            Item("Page indicator settings")
        ),
        "Gestures" to listOf(
            Item("Icon pull-down gesture"),
            Item("Swipe down on Home screen", value = "Notifications & Quick Settings"),
            Item("Swipe right on Home screen", value = "Quick Glance"),
            Item("Pinch out with 2 fingers on the Home screen to clear notification badges", on = true)
        ),
        "Effects" to listOf(
            Item("App animation speed", "Adjust the speed of app startup and closing animations.", "Standard"),
            Item("Transition animations"),
            Item("Optimize widget appearance", on = true)
        )
    )
    Column(Modifier.fillMaxSize().background(Color(0xFFF2F2F4)).blockTouches().statusBarsPadding()) {
        Row(Modifier.padding(14.dp * u), verticalAlignment = Alignment.CenterVertically) {
            // The page is flat grey, so keep the button from sampling the Home wallpaper behind it.
            CompositionLocalProvider(LocalBlurredWallpaper provides null) {
                OemToolbarBackGlassButton(
                    onClick = back,
                    size = 40.dp,
                    isDarkMode = false,
                    fallbackBackdropColor = Color.White,
                )
            }
            Label("Home screen settings", 16f * u, Modifier.padding(start = 10.dp * u), color = Ink, weight = 700)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp * u)) {
            groups.forEach { (title, items) ->
                Label(title, 11f * u, Modifier.padding(start = 14.dp * u, top = 12.dp * u, bottom = 6.dp * u), color = Color(0xFF8A8A8F))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp * u)).background(Color.White)) {
                    items.forEach { item ->
                        var on by remember { mutableStateOf(item.on == true) }
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp * u)
                                .padding(horizontal = 14.dp * u, vertical = 9.dp * u),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Label(item.title, 12.5f * u, color = Ink, weight = 700, lines = 3)
                                if (item.note.isNotEmpty()) Label(item.note, 10.5f * u, color = Color(0xFF7A7A80), lines = 3)
                            }
                            if (item.on != null) Toggle(on, u) { on = it }
                            else Label(
                                "${item.value}  ›", 10.5f * u, Modifier.widthIn(max = 120.dp * u),
                                color = Color(0xFF8A8A8F), align = TextAlign.End, lines = 2
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

/** Home copy of the lock clock. Long-press and drag to move it; the position is saved. */
@Composable
private fun MovableHomeClock(modifier: Modifier, content: @Composable () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("home_clock", android.content.Context.MODE_PRIVATE)
    var position by remember { mutableStateOf(Offset(prefs.getFloat("x", 0f), prefs.getFloat("y", 0f))) }
    fun save() = prefs.edit().putFloat("x", position.x).putFloat("y", position.y).apply()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxX = constraints.maxWidth / 2f
        val maxY = constraints.maxHeight * 0.65f
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 60.dp)
                .offset { IntOffset(position.x.roundToInt(), position.y.roundToInt()) }
                .pointerInput(maxX, maxY) {
                    detectDragGesturesAfterLongPress(onDragEnd = { save() }, onDragCancel = { save() }) { change, drag ->
                        change.consume()
                        position = Offset(
                            (position.x + drag.x).coerceIn(-maxX * 0.6f, maxX * 0.6f),
                            (position.y + drag.y).coerceIn(-40f, maxY),
                        )
                    }
                }
                // Claim the press so the workspace does not also open its edit mode.
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } }
                .then(modifier)
                .testTag("home_clock")
        ) { content() }
    }
}
