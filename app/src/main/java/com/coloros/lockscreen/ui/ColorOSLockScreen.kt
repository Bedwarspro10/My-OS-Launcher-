package com.coloros.lockscreen.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coloros.lockscreen.R
import com.coloros.lockscreen.ui.posteffect.LocalBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.LocalCrystalBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.rememberCrystalBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.QS_BLUR_SIGMA_PX
import com.coloros.lockscreen.ui.posteffect.rememberBlurredWallpaper
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import android.graphics.BitmapFactory
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ActiveSheet {
    NONE,
    STEPS,
    WEATHER,
    ALARM,
    MEDIA,
    ASSISTANT,
    CAMERA
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ColorOSLockScreen(editorRequest: String? = null, onEditorRequestHandled: () -> Unit = {}) {
    var isPlaying by remember { mutableStateOf(true) }
    val live = remember { LiveSpaceState() }
    var isAlarmEnabled by remember { mutableStateOf(true) }
    var isFlashlightOn by remember { mutableStateOf(false) }
    var isUnlocked by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    val editorContext = LocalContext.current
    val editor = remember { LockEditorState(editorContext.applicationContext) }
    val scope = rememberCoroutineScope()
    val space = remember { PreviewSpace() }

    // Flux clock AOD <-> Lock morph: 0f = Lock, 1f = AOD.
    // Duration/curve = AnimationController.getClockScaleAnimProp default (0x2bc ms, COMMON_INTERPOLATOR).
    var isAod by remember { mutableStateOf(false) }
    val fluxProgress = remember { Animatable(0f) }
    // Lock <-> Home clock morph. Survives both screens, so the clock is never gone.
    val clock = remember { ClockTransition(isUnlocked) }
    var homeClock by remember { mutableStateOf(ClockSettings.loadHome(editorContext.applicationContext, editor.settings)) }
    // Decoded once, not on every unlock.
    val homeResources = LocalContext.current.resources
    val homeWallpaper = remember {
        android.graphics.BitmapFactory.decodeResource(homeResources, R.drawable.home_wallpaper)
    }
    // Home page survives locking. OneShot runs only if that page holds the clock widget (page 0).
    var homePage by rememberSaveable { mutableStateOf(0) }
    val homeHasClock = homePage == 0
    val canMorph = homeHasClock && !FluxState.removed && clock.lock.ready && clock.home.ready
    val morphing by remember { derivedStateOf { clock.morphing(isUnlocked) } }
    val handover = morphing && canMorph
    val metricsForPlan = homeResources.displayMetrics

    // Starts once both clocks are laid out (the Home one appears a frame after the tap).
    LaunchedEffect(isUnlocked, canMorph) {
        if (!clock.morphing(isUnlocked)) return@LaunchedEffect
        if (canMorph) {
            clock.animate(
                unlocked = isUnlocked,
                lockStacked = editor.settings.layout == ClockLayout.STACKED,
                homeStacked = homeClock.layout == ClockLayout.STACKED,
                screenDiagonal = kotlin.math.hypot(
                    metricsForPlan.widthPixels.toFloat(), metricsForPlan.heightPixels.toFloat(),
                ),
            )
        } else {
            delay(250)          // no clock on the other side (widget removed, other page)
            clock.snap(isUnlocked)
        }
    }

    // Simulator motion (tuned by eye from the reference recordings, not OEM constants):
    // lock controls leave first, the Home wallpaper cross-fades in, then the apps spring into place.
    val chromeAlpha = remember { Animatable(if (isUnlocked) 0f else 1f) }
    val homeFade = remember { Animatable(if (isUnlocked) 1f else 0f) }
    val entrance = remember { UnlockEntrance(isUnlocked) }
    SideEffect {
        entrance.pivot = {
            clock.home.coords?.takeIf { homeHasClock && !FluxState.removed && it.isAttached }?.let {
                it.localToRoot(androidx.compose.ui.geometry.Offset(it.size.width / 2f, it.size.height / 2f))
            }
        }
    }
    LaunchedEffect(isUnlocked) {
        if (isUnlocked) {
            val stillVisible = homeFade.value > 0f
            launch { chromeAlpha.animateTo(0f, tween(160, easing = OemTracedAnimations.CouiMoveEase)) }
            launch { homeFade.animateTo(1f, tween(560, delayMillis = 40, easing = OemTracedAnimations.CouiMoveEase)) }
            entrance.enter(stillVisible)
        } else {
            launch { entrance.leave() }
            launch { homeFade.animateTo(0f, tween(320, delayMillis = 90, easing = OemTracedAnimations.CouiMoveEase)) }
            chromeAlpha.animateTo(1f, tween(280, delayMillis = 180, easing = OemTracedAnimations.CouiMoveEase))
        }
    }

    // AOD container transition is independent from the Launcher OneShot digit handoff.
    LaunchedEffect(isAod, isUnlocked) {
        if (isUnlocked) {
            fluxProgress.animateTo(
                0f,
                tween(
                    durationMillis = FluxClock.UNLOCK_SCALE_DURATION_MS,
                    delayMillis = FluxClock.UNLOCK_DELAY_MS,
                    easing = OppoSprings.UNLOCK.asEasing(),
                ),
            )
        } else {
            fluxProgress.animateTo(
                if (isAod) 1f else 0f,
                tween(FluxClock.CONTAINER_DURATION_MS, easing = OppoSprings.COMMON.asEasing()),
            )
        }
    }

    // Unlocking or editing always returns the Live Space to its pill.
    LaunchedEffect(isUnlocked, editor.editing, isAod) {
        if (isUnlocked || editor.editing || isAod) live.reset()
    }

    // Live Clock State
    var currentTime by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTime = Date()
            delay(1000)
        }
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val hourFormat = remember { SimpleDateFormat("HH", Locale.getDefault()) }
    val minuteFormat = remember { SimpleDateFormat("mm", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("d MMM EEE", Locale.getDefault()) }

    val formattedTime = timeFormat.format(currentTime)
    val formattedHour = hourFormat.format(currentTime)
    val formattedMinute = minuteFormat.format(currentTime)
    val formattedDate = dateFormat.format(currentTime)

    val haptic = LocalHapticFeedback.current
    val appContext = LocalContext.current
    val metrics = appContext.resources.displayMetrics
    var sceneSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(metrics.widthPixels, metrics.heightPixels)) }
    val scene = rememberWallpaperScene(appContext, editor.settings.wall, sceneSize.width, sceneSize.height)
    SideEffect { editor.hasSubject = scene.hasSubject }
    val glassWallpaperBitmap = scene.background
    val wallpaperPainter = remember(glassWallpaperBitmap) { BitmapPainter(glassWallpaperBitmap.asImageBitmap()) }

    val dateFont = rememberColorOSFont(500)   // digital_clock_date_message_style: sans-serif-medium
    val titleFont = rememberColorOSFont(700)

    fun openEditor() {
        if (editor.editing || isUnlocked) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        activeSheet = ActiveSheet.NONE
        isAod = false
        scope.launch { editor.enter() }
    }

    fun editHome() {
        activeSheet = ActiveSheet.NONE
        isAod = false
        isUnlocked = false
        scope.launch {
            editor.enterFromHome {
                isUnlocked = true
                chromeAlpha.snapTo(0f)
                homeFade.snapTo(1f)
                clock.snap(true)
            }
        }
    }

    // Settings asks for one of the editors after applying a wallpaper.
    LaunchedEffect(editorRequest) {
        when (editorRequest) {
            "home" -> editHome()
            "lock", "aod" -> {
                activeSheet = ActiveSheet.NONE
                isAod = false
                isUnlocked = false
                editor.enter()
                editor.page.animateTo(if (editorRequest == "aod") 1f else 0f)
            }
            else -> return@LaunchedEffect
        }
        onEditorRequestHandled()
    }

    // Handle back button when any sheet or unlocked state is active
    BackHandler(enabled = activeSheet != ActiveSheet.NONE || isUnlocked) {
        if (activeSheet != ActiveSheet.NONE) {
            activeSheet = ActiveSheet.NONE
        } else if (isUnlocked) {
            isUnlocked = false
        }
    }
    BackHandler(enabled = editor.editing) {
        when {
            editor.discardOpen -> editor.discardOpen = false
            editor.iconsOpen -> editor.iconsOpen = false
            editor.effectsOpen -> editor.effectsOpen = false
            editor.sheetOpen -> editor.sheetOpen = false
            else -> scope.launch { editor.cancel() }
        }
    }

    LockScreenEditorScreen(editor, glassWallpaperBitmap, formattedHour, formattedMinute, formattedDate) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0C1C))
            .onGloballyPositioned { space.coords = it; sceneSize = it.size }
            .wallpaperGestures(editor)
            .pointerInput(Unit) { detectTapGestures(onLongPress = { openEditor() }) }
    ) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight

        // 1. Full-Screen Background Wallpaper
        Image(
            painter = wallpaperPainter,
            contentDescription = "Wallpaper",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Helper lambda that renders the exact wallpaper slice directly behind any glass card
        val wallpaperSlice: @Composable (IntOffset) -> Unit = { cardPos ->
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = wallpaperPainter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .requiredSize(screenWidth, screenHeight)
                        .offset { IntOffset(-cardPos.x, -cardPos.y) }
                )
            }
        }

        // One full-screen blurred wallpaper shared by every glass card (sampled per card via positionInRoot)
        val density = LocalDensity.current
        val blurredWallpaper by rememberBlurredWallpaper(
            resId = R.drawable.wallpaper_coloros,
            widthPx = with(density) { screenWidth.roundToPx() },
            heightPx = with(density) { screenHeight.roundToPx() },
            sigmaPx = QS_BLUR_SIGMA_PX,
            bitmap = glassWallpaperBitmap,
            retainOriginalForOem = true,
        )
        // Crisp 15px, un-dimmed copy for the 48dp shortcut buttons
        val crystalWallpaper by rememberCrystalBlurredWallpaper(
            resId = R.drawable.wallpaper_coloros,
            widthPx = with(density) { screenWidth.roundToPx() },
            heightPx = with(density) { screenHeight.roundToPx() },
            bitmap = glassWallpaperBitmap,
        )
        CompositionLocalProvider(
            LocalPreviewSpace provides space,
            LocalBlurredWallpaper provides blurredWallpaper,
            LocalCrystalBlurredWallpaper provides crystalWallpaper,
        ) {

        val showHome by remember { derivedStateOf { isUnlocked || homeFade.value > 0f || clock.morphing(isUnlocked) } }
        val showLock by remember { derivedStateOf { !isUnlocked || chromeAlpha.value > 0f || clock.morphing(isUnlocked) } }

        // Lock <-> Home: OPPO keeps the launcher underneath and fades/scales the keyguard layer on top.
        Box(modifier = Modifier.fillMaxSize()) {
            if (showHome) {
              CompositionLocalProvider(LocalUnlockEntrance provides entrance) {
              Box(Modifier.fillMaxSize().graphicsLayer { alpha = homeFade.value }) {
                // Untouched settings keep the launcher's stock artwork and its matching blur asset.
                val homeSettings = editor.settings.home
                val homeShot = rememberHomeWallpaper(appContext, homeSettings, sceneSize.width, sceneSize.height)
                remember {
                    val store = appContext.getSharedPreferences("flux_clock", android.content.Context.MODE_PRIVATE)
                    FluxState.sync = store.getBoolean("sync", false)
                    0
                }
                val editorHost = FluxEditorHost(
                    background = { m ->
                        val shot = homeShot?.takeIf { homeSettings != WallpaperSettings() } ?: homeWallpaper
                        Image(shot.asImageBitmap(), null, m, contentScale = ContentScale.Crop)
                    },
                    preview = { draft, sync, width, height ->
                        HomeClockFace(
                            draft.forHomeWidget(editor.settings, sync), formattedHour, formattedMinute,
                            formattedDate,
                            homeShot?.takeIf { homeSettings != WallpaperSettings() } ?: homeWallpaper,
                            width, height, null, false,
                        )
                    },
                )
                CompositionLocalProvider(LocalFluxEditorHost provides editorHost) {
                HomeScreen(
                    icons = editor.settings.icons,
                    onWallpaperStyle = { editHome() },
                    wallpaper = homeShot?.takeIf { homeSettings != WallpaperSettings() },
                    clockText = formattedTime,
                    clockSettings = homeClock,
                    onClockSettings = { homeClock = it; it.save(editorContext.applicationContext, "home_clock_face") },
                    clockContent = { width, height ->
                        HomeClockFace(
                            homeClock.forHomeWidget(editor.settings, FluxState.sync),
                            formattedHour, formattedMinute, formattedDate,
                            homeShot?.takeIf { homeSettings != WallpaperSettings() } ?: homeWallpaper,
                            width, height, clock.home, handover,
                        )
                    },
                    initialPage = homePage,
                    onPageChanged = { homePage = it },
                    onLockAgain = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        isUnlocked = false
                    }
                )
                }
              }
              }
            }
            if (showLock) {
              Box(modifier = Modifier.fillMaxSize()) {
                // 2. Main Lock Screen Layout
                // Top lock icon. Its Y is set in code on the ROM (not in resources).
                Image(
                    painter = painterResource(R.drawable.ic_cos_lock),
                    contentDescription = "Locked",
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .size(width = 23.dp, height = 32.5.dp)   // 46x65 vector at 1/2
                        .graphicsLayer { alpha = chromeAlpha.value * (1f - editor.morph.value) }
                        .testTag("lock_icon"),
                )
                // Header + clock. In the editor it gets the selection frame and the resize handle.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = dimensionResource(R.dimen.base_clock_margin_top))
                        .graphicsLayer {
                            val sc = 1f + (FluxClock.AOD.scale - 1f) * fluxProgress.value
                            val c = live.compact.coerceIn(0f, 1f)
                            alpha = chromeAlpha.value * (1f - c)
                            scaleX = sc * (1f - 0.45f * c)
                            scaleY = sc * (1f - 0.45f * c)
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                            translationX = 0f
                            translationY = 0f
                        }
                        .combinedClickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (editor.editing) editor.sheetOpen = true else isAod = !isAod
                            },
                            onLongClick = { openEditor() },
                        )
                        .testTag("clock_display"),
                ) {
                    ClockBlockContent(
                        editor.settings, formattedHour, formattedMinute, formattedDate,
                        glassWallpaperBitmap, screenHeight,
                        anchor = if (editor.editing) null else clock.lock,
                        hidden = handover,
                    )
                    if (editor.editing) {
                        val stroke = colorResource(R.color.kgd_style_clock_edit_stroke_color)
                        val radius = dimensionResource(R.dimen.digital_clock_edit_box_sub_radius)
                        Canvas(Modifier.matchParentSize().graphicsLayer { alpha = editor.morph.value }) {
                            val r = radius.toPx()
                            drawRoundRect(
                                stroke, style = Stroke(1.dp.toPx()),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                            )
                            // bottom-right drag handle (thickness is not in the XMLs)
                            drawArc(
                                Color.White, 0f, 90f, false,
                                topLeft = androidx.compose.ui.geometry.Offset(size.width - r * 2, size.height - r * 2),
                                size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                                style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                        val dragRange = with(density) { screenHeight.toPx() } * 0.35f
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .size(48.dp)
                                .pointerInput(dragRange) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        editor.draft = editor.draft.copy(
                                            size = (editor.draft.size + (drag.x + drag.y) / dragRange).coerceIn(0f, 1f)
                                        )
                                    }
                                }
                        )
                    }
                }

                // "+ Widget" slot (editor only)
                if (editor.editing) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = screenHeight * 0.595f)
                            .size(screenWidth * 0.90f, screenHeight * 0.103f)
                            .graphicsLayer { alpha = editor.morph.value }
                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(26.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("⊕ Widget", color = Color.White, fontSize = 17.sp, fontFamily = dateFont, style = ColorOSTextStyle)
                    }
                }

                // Segmented subject in front of the clock.
                scene.foreground?.let { fg ->
                    Image(
                        fg.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { alpha = chromeAlpha.value },
                        contentScale = ContentScale.FillBounds,
                    )
                }

                LiveSpaceBackdrop(live)

                // Bottom dock: 52dp shortcuts vertically centred on the 60dp optical fingerprint ring.
                // Real fingerprint position comes from sensor hardware config; 38dp bottom padding is a stand-in.
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, bottom = 38.dp)
                        .graphicsLayer { alpha = chromeAlpha.value },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val shortcutContext = LocalContext.current
                    OplusLaunchableButton(
                        onClick = {},
                        holdOnly = true,
                        onLongClick = {
                            if (!editor.editing) {
                                val next = !isFlashlightOn
                                runCatching {
                                    val cm = shortcutContext.getSystemService(android.content.Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
                                    val flashId = cm.cameraIdList.firstOrNull { id ->
                                        cm.getCameraCharacteristics(id)
                                            .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                                    }
                                    if (flashId != null) {
                                        cm.setTorchMode(flashId, next)
                                    }
                                }
                                isFlashlightOn = next
                            }
                        },
                        modifier = Modifier.testTag("assistant_button"),
                    ) {
                        OplusLaunchableIcon(
                            icon = if (isFlashlightOn) R.drawable.ic_cos_flashlight_on else R.drawable.ic_cos_flashlight,
                            description = "Flashlight",
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .graphicsLayer { alpha = 1f - editor.morph.value }
                            .drawBehind {
                                val stroke = 3.dp.toPx()
                                val r = (size.minDimension - stroke) / 2f
                                // soft outer glow: wider, fainter rings, then the crisp one
                                for (i in 4 downTo 1) {
                                    drawCircle(Color.White.copy(alpha = 0.06f), r, style = Stroke(stroke + i * 2.dp.toPx()))
                                }
                                drawCircle(Color.White, r, style = Stroke(stroke))
                            }
                            .clip(CircleShape)
                            .clickable(enabled = !editor.editing) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isAod = false
                                isUnlocked = true
                            }
                            .semantics { contentDescription = "Unlock Fingerprint" }
                            .testTag("fingerprint_button"),
                    ) {
                    }

                    OplusLaunchableButton(
                        onClick = {},
                        holdOnly = true,
                        onLongClick = {
                            if (!editor.editing) {
                                val launched = runCatching {
                                    val intent = android.content.Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                                        flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                    shortcutContext.startActivity(intent)
                                    true
                                }.getOrDefault(false)
                                if (!launched) activeSheet = ActiveSheet.CAMERA
                            }
                        },
                        modifier = Modifier.testTag("camera_button"),
                    ) {
                        OplusLaunchableIcon(R.drawable.ic_cos_camera, "Camera")
                    }
                }

                Box(Modifier.fillMaxSize().graphicsLayer { alpha = chromeAlpha.value * (1f - editor.morph.value) }) {
                    if (!editor.editing && !isAod) LiveSpace(
                        live, isPlaying,
                        onTogglePlay = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isPlaying = !isPlaying
                        },
                        enabled = !isUnlocked,
                    )
                }
              }
            }
            ClockMorphOverlay(
                transition = clock,
                visible = handover,
                lockSettings = editor.settings,
                homeSettings = homeClock,
                lockWallpaper = glassWallpaperBitmap,
                homeWallpaper = homeWallpaper,
                wallpaperMix = { homeFade.value },
                date = formattedDate,
            )
        }

        // Active Bottom Sheet Modals
        when (activeSheet) {
            ActiveSheet.STEPS -> {
                StepsDetailSheet(
                    onClose = { activeSheet = ActiveSheet.NONE },
                    wallpaperSlice = wallpaperSlice
                )
            }
            ActiveSheet.WEATHER -> {
                WeatherDetailSheet(
                    onClose = { activeSheet = ActiveSheet.NONE },
                    wallpaperSlice = wallpaperSlice
                )
            }
            ActiveSheet.ALARM -> {
                AlarmDetailSheet(
                    isAlarmEnabled = isAlarmEnabled,
                    onToggleAlarm = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isAlarmEnabled = it
                    },
                    onClose = { activeSheet = ActiveSheet.NONE },
                    wallpaperSlice = wallpaperSlice
                )
            }
            ActiveSheet.MEDIA -> {
                ExpandedMediaSheet(
                    isPlaying = isPlaying,
                    onTogglePlay = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isPlaying = !isPlaying
                    },
                    onClose = { activeSheet = ActiveSheet.NONE },
                    wallpaperSlice = wallpaperSlice
                )
            }
            ActiveSheet.ASSISTANT -> {
                AssistantSheet(
                    isFlashlightOn = isFlashlightOn,
                    onToggleFlashlight = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isFlashlightOn = !isFlashlightOn
                    },
                    onClose = { activeSheet = ActiveSheet.NONE },
                    wallpaperSlice = wallpaperSlice
                )
            }
            ActiveSheet.CAMERA -> {
                CameraSimulationView(
                    onClose = { activeSheet = ActiveSheet.NONE }
                )
            }
            ActiveSheet.NONE -> { /* No modal */ }
        }
        }
    }
}
}

/** The Home widget's clock, rendered natively at the widget's size. */
@Composable
private fun HomeClockFace(
    settings: ClockSettings,
    hour: String,
    minute: String,
    date: String,
    wallpaper: android.graphics.Bitmap,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    anchor: ClockAnchor?,
    hidden: Boolean,
) {
    val compact = height < 130.dp
    val stacked = settings.layout == ClockLayout.STACKED

    @Composable
    fun Face(maxWidth: androidx.compose.ui.unit.Dp, maxHeight: androidx.compose.ui.unit.Dp) = ClockFace(
        hour = hour, minute = minute, wallpaper = wallpaper, font = settings.font,
        stacked = stacked, size = settings.size, textured = settings.textured, tint = settings.shownTint,
        maxWidth = maxWidth, maxHeight = maxHeight.coerceAtLeast(24.dp),
        anchor = anchor, hidden = hidden, weight = settings.weight,
    )

    @Composable
    fun Header() = ClockHeader(date, settings.header, clockHeaderAnchor(anchor, hidden))

    when {
        compact || stacked -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Face(width * if (stacked) 0.4f else 0.55f, height - 16.dp)
            Header()
        }
        settings.layout == ClockLayout.BOTTOM -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Face(width * 0.9f, height - 40.dp)
            Header()
        }
        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Header()
            Face(width * 0.9f, height - 40.dp)
        }
    }
}
