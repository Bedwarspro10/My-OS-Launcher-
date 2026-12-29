package com.coloros.lockscreen.ui

import com.coloros.lockscreen.ui.posteffect.BlurredWallpaper
import androidx.compose.ui.graphics.toArgb
import com.coloros.lockscreen.ui.posteffect.LocalBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.rememberBlurredWallpaper
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coloros.lockscreen.R
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
private fun dim(id: Int): Dp = dimensionResource(id)

/** A dimen declared in sp/dp, used as a text size. */
@Composable
private fun textDim(id: Int): TextUnit {
    val size = dimensionResource(id)
    return with(LocalDensity.current) { size.toSp() }
}

@Composable
private fun UiText(
    text: String, size: TextUnit, color: Color = Color.White, modifier: Modifier = Modifier,
) = Text(
    text, modifier, color = color, fontSize = size, maxLines = 1,
    fontFamily = rememberColorOSFont(500), style = ColorOSTextStyle,
)

@Composable
private fun Modifier.press(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.93f else 1f, spring(stiffness = 700f), label = "press")
    return graphicsLayer { scaleX = s; scaleY = s }
        .clickable(source, indication = null, enabled = enabled, onClick = onClick)
}

@Composable
private fun Modifier.swallow() = clickable(remember { MutableInteractionSource() }, indication = null) {}

/** Two-finger zoom / pan of the wallpaper in the editor (one finger stays the page swipe). */
fun Modifier.wallpaperGestures(state: LockEditorState): Modifier = pointerInput(state.editing) {
    if (!state.editing) return@pointerInput
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } >= 2) {
                val w = state.draft.wall
                val scale = (w.scale * event.calculateZoom()).coerceIn(1f, WallpaperSettings.MAX_SCALE)
                val pan = event.calculatePan()
                val limit = 0.5f - 0.5f / scale
                state.draft = state.draft.copy(
                    wall = w.copy(
                        scale = scale,
                        panX = (w.panX + pan.x / (size.width * scale)).coerceIn(-limit, limit),
                        panY = (w.panY + pan.y / (size.height * scale)).coerceIn(-limit, limit),
                    )
                )
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

/**
 * Editor around the live lock screen, laid out from theme_edit_activity.xml. [lock] is the same
 * composition in both states, so entering is a morph of the lock screen into the preview card.
 */
@Composable
fun LockScreenEditorScreen(
    state: LockEditorState,
    wallpaper: Bitmap,
    hour: String,
    minute: String,
    date: String,
    lock: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            // New file name each time, so Cancel still has the previous picture.
            val name = "wallpaper_${System.currentTimeMillis()}"
            context.contentResolver.openInputStream(uri)?.use { input ->
                File(context.filesDir, name).outputStream().use { input.copyTo(it) }
            }
            state.draft = if (state.page.value < -0.5f) {
                state.draft.copy(home = WallpaperSettings(file = name))
            } else state.draft.copy(wall = WallpaperSettings(file = name))
        }
    }

    // While rising from Home (or falling back), keep the Home wallpaper behind instead of a blank screen.
    if (state.rise.value > 0f) Image(
        painterResource(R.drawable.home_wallpaper_blur), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop
    )

    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer { translationY = state.rise.value * size.height }.background(Color.Black)
    ) {
        val w = maxWidth
        val h = maxHeight
        // Card = the space between title_layout and theme_edit_utils, at screen aspect ratio.
        val titleTop = dim(R.dimen.theme_edie_title_top_margin)
        val titleHeight = dim(R.dimen.theme_edie_title_layout_height)
        val cardTop = titleTop + titleHeight + dim(R.dimen.theme_edit_viewpager_margin_top)
        val utilsHeight = dim(R.dimen.theme_edit_utils_item_height) + dim(R.dimen.theme_edit_utils_margin_bottom)
        val cardScale = (h - cardTop - utilsHeight) / h
        val radius = dim(R.dimen.theme_edit_card_corner_radius)
        val gap = dim(R.dimen.theme_edit_page_transformer_margin)
        val density = LocalDensity.current
        val stridePx = with(density) { (w * cardScale + gap).toPx() }
        val cardTopPx = with(density) { cardTop.toPx() }
        val radiusPx = with(density) { radius.toPx() }

        val pager = Modifier.pointerInput(state.editing, stridePx) {
            if (!state.editing) return@pointerInput
            detectHorizontalDragGestures(
                onDragEnd = {
                    val target = state.page.value.roundToInt().toFloat()
                    scope.launch { state.page.animateTo(target, spring(0.9f, 300f)) }
                },
                onDragCancel = { scope.launch { state.page.animateTo(state.page.value.roundToInt().toFloat()) } },
            ) { _, dx ->
                if (!state.sheetOpen && !state.effectsOpen && !state.iconsOpen && !state.discardOpen) {
                    scope.launch { state.page.snapTo((state.page.value + dx / stridePx).coerceIn(-1f, 1f)) }
                }
            }
        }

        // index: 0 lock, -1 Always-On Display, +1 the other neighbour.
        fun Modifier.card(index: Int) = graphicsLayer {
            val p = state.morph.value
            val s = 1f + (cardScale - 1f) * p
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(0.5f, 0f)
            translationY = cardTopPx * p
            translationX = stridePx * (index + state.page.value)
            shape = RoundedCornerShape(radiusPx / cardScale * p)
            clip = p > 0f
        }.drawWithContent {
            drawContent()
            val p = state.morph.value
            if (p > 0f) {
                val r = radiusPx / cardScale * p
                drawRoundRect(
                    Color.White.copy(alpha = 0.2f * p), style = Stroke(1.dp.toPx()),
                    cornerRadius = CornerRadius(r, r),
                )
            }
        }

        val homeShot = rememberHomeWallpaper(
            context.applicationContext, state.settings.home,
            with(density) { w.roundToPx() }, with(density) { h.roundToPx() },
        )

        Box(Modifier.fillMaxSize().then(pager)) {
            if (state.editing) {
                Box(Modifier.fillMaxSize().card(-1)) { AodPreview(state, wallpaper, hour, minute, date) }
                CompositionLocalProvider(LocalIconSettings provides state.settings.icons) {
                    Box(Modifier.fillMaxSize().card(1)) { HomeCard(homeShot) }
                }
            }
            Box(Modifier.fillMaxSize().card(0)) { lock() }
        }

        if (!state.editing) return@BoxWithConstraints

        val backdrop by rememberBlurredWallpaper(
            resId = R.drawable.wallpaper_coloros,
            widthPx = with(density) { w.roundToPx() },
            heightPx = with(density) { h.roundToPx() },
            bitmap = wallpaper,
            retainOriginalForOem = true,
        )
        CompositionLocalProvider(LocalBlurredWallpaper provides backdrop) {

        val chrome = Modifier.graphicsLayer { alpha = state.morph.value }
        val onAod by remember { derivedStateOf { state.page.value > 0.5f } }
        val onHome by remember { derivedStateOf { state.page.value < -0.5f } }

        // title_layout
        Box(chrome.fillMaxWidth().padding(top = titleTop).height(titleHeight)) {
            val side = dim(R.dimen.theme_edit_button_margin_left_right)
            TopPill(
                stringResource(R.string.theme_edit_cancel), colorResource(R.color.color_theme_edit_button),
                colorResource(R.color.color_theme_edit_button_text),
                Modifier.align(Alignment.CenterStart).padding(start = side),
            ) { scope.launch { state.cancel() } }
            Crossfade(
                if (onAod) 1 else if (onHome) -1 else 0, Modifier.align(Alignment.Center), label = "title",
            ) {
                UiText(
                    when (it) { 1 -> "Always-On Display"; -1 -> "Home screen"; else -> stringResource(R.string.lock_style) },
                    14.sp, colorResource(R.color.color_theme_edit_preview_title),
                )
            }
            TopPill(
                stringResource(R.string.theme_edit_apply), colorResource(R.color.coui_color_primary_blue),
                Color.White, Modifier.align(Alignment.CenterEnd).padding(end = side),
            ) { scope.launch { state.apply() } }
        }

        // theme_edit_utils
        Box(
            chrome.align(Alignment.BottomCenter)
                .padding(bottom = dim(R.dimen.theme_edit_utils_margin_bottom))
                .height(dim(R.dimen.theme_edit_utils_item_height))
                .padding(top = dim(R.dimen.theme_edit_util_margin_top)),
        ) {
            AnimatedContent(
                if (onAod) 1 else if (onHome) -1 else 0,
                transitionSpec = { fadeIn(tween(220, 90)) togetherWith fadeOut(tween(120)) },
                label = "dock",
            ) { card ->
                Row {
                    if (card == 1) {
                        DockButton("Full screen", null, !state.partialAod) { state.partialAod = false }
                        DockButton("Partial screen", null, state.partialAod) { state.partialAod = true }
                    } else if (card == -1) {
                        DockButton("Wallpaper", null, thumb = homeShot) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        DockButton("Effects", R.drawable.ic_style) { state.effectsOpen = true }
                        DockButton("Icons", R.drawable.ic_icon) { state.iconsOpen = true }
                    } else {
                        DockButton(stringResource(R.string.lock_style), R.drawable.lock_wallpaper_style_icon) {
                            state.sheetOpen = true
                        }
                        DockButton(stringResource(R.string.change_wallpaper), R.drawable.ic_lock_change_wallpaper) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        DockButton(stringResource(R.string.wallpaper_effect), R.drawable.ic_style) { state.effectsOpen = true }
                        val on = state.draft.wall.depth && state.hasSubject
                        DockButton(
                            stringResource(R.string.wallpaper_depth),
                            if (on) R.drawable.ic_depth_checked else R.drawable.ic_depth,
                            selected = on, enabled = state.hasSubject,
                        ) { state.draft = state.draft.copy(wall = state.draft.wall.copy(depth = !on)) }
                    }
                }
            }
        }

        // Panels: tap outside closes, top bar stays usable.
        if (state.sheetOpen || state.effectsOpen || state.iconsOpen) {
            Box(
                Modifier.fillMaxSize().padding(top = titleTop + titleHeight)
                    .pointerInput(Unit) { detectTapGestures { state.sheetOpen = false; state.effectsOpen = false; state.iconsOpen = false } }
            )
        }
        Sheet(state.sheetOpen, Modifier.align(Alignment.BottomCenter)) {
            ClockPanel(state, wallpaper, h * 0.5f, hour, minute) { state.sheetOpen = false }
        }
        Sheet(state.effectsOpen, Modifier.align(Alignment.BottomCenter)) {
            EffectsPanel(state) { state.effectsOpen = false }
        }
        Sheet(state.iconsOpen, Modifier.align(Alignment.BottomCenter)) {
            IconsPanel(
                state.draft.icons, h * 0.52f,
                onChange = { state.draft = state.draft.copy(icons = it) },
            ) { state.iconsOpen = false }
        }

        AnimatedVisibility(state.discardOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).swallow())
        }
        Sheet(state.discardOpen, Modifier.align(Alignment.BottomCenter)) {
            // Dialog strings and metrics are not among the supplied XMLs.
            Column(
                Modifier.navigationBarsPadding().padding(16.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(dim(R.dimen.coui_round_corner_xxxl)))
                    .background(colorResource(R.color.coui_color_background_elevated)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                UiText("Discard changes?", 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TopPill("Keep editing", colorResource(R.color.coui_color_card), Color.White, Modifier.weight(1f)) {
                        state.discardOpen = false
                    }
                    TopPill("Discard", colorResource(R.color.coui_color_card), Color(0xFFFF4A40), Modifier.weight(1f)) {
                        scope.launch { state.discard() }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun Sheet(visible: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible, modifier,
        enter = slideInVertically(tween(450, easing = OppoSprings.COMMON.asEasing())) { it },
        exit = slideOutVertically(tween(350, easing = OppoSprings.COMMON.asEasing())) { it },
    ) { content() }
}

/** The Home edit-mode glass, optionally tinted. */
@Composable
private fun GlassSurface(modifier: Modifier, circle: Boolean, tint: Color?, content: @Composable () -> Unit) {
    val profile = if (circle) LauncherToggleGlassProfiles.bottom else LauncherToggleGlassProfiles.top
    val shape = if (circle) CircleShape else RoundedCornerShape(percent = 50)
    val corner = if (circle) profile.cornerRadiusDp.dp else 18.dp
    var origin by remember { mutableStateOf(Offset.Zero) }
    // For a coloured button the glass refracts a solid colour in place of the wallpaper.
    // Like ColorOS, the glass sits on a flat colour: neutral grey unless the button has its own.
    val fill = tint ?: Color(0xFF2E2E30)
    val colorBackdrop = remember(fill) {
        BlurredWallpaper(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(fill.toArgb()) }, 1f)
    }
    Box(
        modifier.onGloballyPositioned { origin = it.positionInRoot() }.liquidMotion(shape),
        contentAlignment = Alignment.Center,
    ) {
        // Layer 1: the button's own colour. Layer 2: glass. Layer 3: text or icon.
        Box(Modifier.matchParentSize().clip(shape).background(fill))
        ColorOS17GlassBox(
            modifier = Modifier.matchParentSize(),
            cornerRadius = corner,
            blurRadiusPx = 25f,
            isCapsule = !circle,
            cornerWeight = 2f,
            isNight = true,
            isActive = false,
            useTileRim = false,
            strokeParams = profile.stroke,
            innerShadowParams = profile.innerShadow,
            blendLayersOverride = profile.blurLayers,
            blurredWallpaper = colorBackdrop,
            cardOrigin = { origin },
            content = {},
        )
        content()
    }
}

@Composable
private fun TopPill(text: String, color: Color, textColor: Color, modifier: Modifier, onClick: () -> Unit) {
    // Neutral buttons are clear glass; only real colours tint it.
    val tint = color.takeIf { it.red != it.blue || it.green != it.blue }
        ?.takeIf { maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) > 0.2f }
    GlassSurface(
        modifier
            .widthIn(min = dim(R.dimen.theme_edit_button_width))
            .heightIn(min = dim(R.dimen.theme_edit_button_height))
            .press(onClick = onClick),
        circle = false, tint = tint,
    ) {
        Box(Modifier.padding(horizontal = 12.dp)) { UiText(text, 14.sp, textColor) }
    }
}

/** One theme_edit_lock_utils cell. A null icon draws the Effects / AOD glyphs, which were not supplied. */
@Composable
private fun DockButton(
    label: String, icon: Int?, selected: Boolean = false, enabled: Boolean = true, thumb: Bitmap? = null,
    onClick: () -> Unit,
) {
    Column(
        Modifier.padding(horizontal = dim(R.dimen.theme_edit_lock_utils_item_margin))
            .width(dim(R.dimen.icon_title_theme_edit_size))
            .graphicsLayer { alpha = if (enabled) 1f else 0.3f }
            .press(enabled, onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlassSurface(
            Modifier.size(dim(R.dimen.theme_edit_sea_glass_cell_size)),
            circle = true, tint = if (selected) Color(0xFF1A8CFF) else null,
        ) {
            val glyph = Modifier.size(dim(R.dimen.theme_edit_lock_change_wallpaper_icon_inset))
            if (thumb != null) {
                Image(
                    thumb.asImageBitmap(), null, Modifier.fillMaxSize().padding(3.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
                UiText("+", 22.sp)
            } else if (icon != null) {
                Image(painterResource(icon), null, glyph)
            } else {
                Canvas(glyph) {
                    val s = size.width
                    val ink = Color.White
                    drawArc(ink, -90f, 180f, true, Offset(s * 0.1f, s * 0.1f), Size(s * 0.8f, s * 0.8f))
                    for (ix in 0..2) for (iy in 0..4) {
                        drawCircle(ink, s * (0.02f + ix * 0.008f), Offset(s * (0.14f + ix * 0.12f), s * (0.22f + iy * 0.14f)))
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))   // ChoosePanelCheckBoxTitle marginTop
        UiText(label, textDim(R.dimen.theme_edit_utils_title_size), colorResource(R.color.coui_color_label_on_color))
    }
}

@Composable
private fun AodPreview(state: LockEditorState, wallpaper: Bitmap, hour: String, minute: String, date: String) {
    val space = remember { PreviewSpace() }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).onGloballyPositioned { space.coords = it }) {
        val h = maxHeight
        CompositionLocalProvider(LocalPreviewSpace provides space) {
            Crossfade(state.partialAod, animationSpec = tween(350), label = "aod") { partial ->
                if (!partial) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.45f }) {
                        Image(wallpaper.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        ClockBlock(
                            state.draft, hour, minute, date, wallpaper, h,
                            Modifier.align(Alignment.TopCenter).padding(top = dim(R.dimen.base_clock_margin_top)),
                        )
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize().padding(top = dim(R.dimen.base_clock_margin_top)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        UiText("$hour:$minute", 32.sp)
                        UiText(date, 14.sp, Color(0xFFBBBBBB))
                    }
                }
            }
        }
    }
}

/** coui panel chrome: 36dp drag view, title, scrolling body. */
@Composable
private fun PanelFrame(title: String, maxHeight: Dp, onDismiss: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val corner = dim(R.dimen.coui_round_corner_xxxl)
    Column(
        Modifier.fillMaxWidth().heightIn(max = maxHeight)
            .clip(RoundedCornerShape(topStart = corner, topEnd = corner))
            .background(colorResource(R.color.coui_color_background_elevated)).swallow(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().height(24.dp).pointerInput(Unit) {
                detectTapGestures { onDismiss() }
            },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(dim(R.dimen.coui_panel_drag_view_width), 4.dp).clip(CircleShape)
                    .background(colorResource(R.color.coui_panel_bar_view_color))
            )
        }
        Spacer(Modifier.height(dim(R.dimen.kgd_style_title_margin_top)))
        UiText(title, 16.sp, colorResource(R.color.coui_color_label_primary))
        Spacer(Modifier.height(dim(R.dimen.kgd_style_toolbar_margin_bottom)))
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(bottom = dim(R.dimen.kgd_style_margin_bottom)),
            content = body,
        )
    }
}

@Composable
private fun Chip(
    selected: Boolean, modifier: Modifier, onClick: () -> Unit,
    fill: Brush = SolidColor(colorResource(R.color.coui_color_fill_thin)),
    content: @Composable () -> Unit,
) {
    val ring by animateFloatAsState(if (selected) 1f else 0f, tween(200), label = "ring")
    val line = dim(R.dimen.kgd_style_font_rc_item_line)
    val corner = dim(R.dimen.coui_round_corner_m)
    Box(
        modifier.press(onClick = onClick)
            .border(line, colorResource(R.color.coui_color_primary_blue).copy(alpha = ring), RoundedCornerShape(corner))
            .padding(dim(R.dimen.kgd_style_font_rc_item_padding))
            .clip(RoundedCornerShape(corner))
            .background(fill),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Line(top: Dp, bottom: Dp) = Box(
    Modifier.padding(horizontal = dim(R.dimen.kgd_style_information_line_margin_se))
        .padding(top = top, bottom = bottom).fillMaxWidth().height(1.dp)
        .background(colorResource(R.color.coui_color_divider))
)

/** layout_keyguard_style_edit_panel_root: information, layout, font, colour panels. */
@Composable
private fun ClockPanel(
    state: LockEditorState, wallpaper: Bitmap, maxHeight: Dp, hour: String, minute: String, onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val s = state.draft
    fun set(next: ClockSettings) { state.draft = next }
    val start = dim(R.dimen.kgd_style_color_padding_start)
    val spacing = dim(R.dimen.kgd_style_font_rc_item_margin_right)

    PanelFrame(stringResource(R.string.kgd_style_clock_and_color), maxHeight, onDismiss) {
        // layout_keyguard_style_information_panel
        Row(
            Modifier.padding(top = dim(R.dimen.kgd_style_information_margin_top))
                .horizontalScroll(rememberScrollState()).padding(horizontal = start),
            horizontalArrangement = Arrangement.spacedBy(dim(R.dimen.kgd_style_information_margin_right)),
        ) {
            HeaderWidget.entries.forEach { widget ->
                Chip(
                    s.header == widget,
                    Modifier.widthIn(min = dim(R.dimen.kgd_style_information_width))
                        .height(dim(R.dimen.kgd_style_information_height)),
                    { set(s.copy(header = widget)) },
                ) {
                    Box(Modifier.padding(horizontal = dim(R.dimen.kgd_style_information_padding))) {
                        UiText(
                            when (widget) {
                                HeaderWidget.NONE -> stringResource(R.string.kgd_style_information_none)
                                HeaderWidget.WEATHER -> "☁ $MOCK_TEMP"
                                HeaderWidget.STEPS -> "$MOCK_STEPS steps"
                            }, 14.sp,
                        )
                    }
                }
            }
        }
        Line(
            dim(R.dimen.kgd_style_information_line_margin_independent_space),
            dim(R.dimen.kgd_style_information_line_margin_combination_space),
        )

        // clock layout carousel (its item size is not in the XMLs)
        Row(Modifier.fillMaxWidth().padding(horizontal = start), horizontalArrangement = Arrangement.spacedBy(spacing)) {
            ClockLayout.entries.forEach { layout ->
                Chip(s.layout == layout, Modifier.weight(1f).height(140.dp), { set(s.copy(layout = layout)) }) {
                    val stacked = layout == ClockLayout.STACKED
                    val bar: @Composable () -> Unit = {
                        Box(Modifier.size(32.dp, 4.dp).clip(CircleShape).background(Color(0xFF777777)))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (layout != ClockLayout.BOTTOM) bar()
                        ClockFace(
                            hour, minute, wallpaper, s.font, stacked, 0.82f, false, null,
                            maxWidth = if (stacked) 48.dp else 80.dp, maxHeight = 110.dp,
                        )
                        if (layout == ClockLayout.BOTTOM) bar()
                    }
                }
            }
        }
        Spacer(Modifier.height(dim(R.dimen.kgd_style_font_style_margin_bottom)))

        // layout_keyguard_style_font_panel
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = start),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            ClockFont.entries.forEach { font ->
                Chip(
                    s.font == font,
                    Modifier.size(dim(R.dimen.kgd_style_font_rc_item_width), dim(R.dimen.kgd_style_font_rc_item_height)),
                    { set(s.copy(font = font)) },
                ) {
                    val face = remember(font) {
                        androidx.compose.ui.text.font.FontFamily(buildOppoClockTypeface(context, font.asset, font.weight, 1))
                    }
                    Text(
                        "21", color = Color.White, fontFamily = face,
                        fontSize = textDim(R.dimen.kgd_style_font_size_fixed), style = ColorOSTextStyle,
                    )
                }
            }
        }
        Spacer(Modifier.height(dim(R.dimen.kgd_style_font_style_margin_bottom)))
        Row(
            Modifier.fillMaxWidth().height(dim(R.dimen.kgd_style_font_seekbar_layout_height))
                .padding(horizontal = dim(R.dimen.kgd_style_font_seekbar_rl_padding)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val margin = dim(R.dimen.kgd_style_font_seekbar_text_margin)
            val big = textDim(R.dimen.kgd_style_font_seekbar_text_size)
            UiText("A", big, Color(0xFF999999), Modifier.padding(start = margin))
            Bar(s.font.weightFraction(s.weight), Modifier.weight(1f).padding(horizontal = margin)) {
                set(state.draft.copy(weight = it))
            }
            UiText("A", big, modifier = Modifier.padding(end = margin))
        }
        Spacer(Modifier.height(dim(R.dimen.kgd_style_font_rl_margin_bottom)))
        Line(dim(R.dimen.kgd_style_font_line_margin_top_space), dim(R.dimen.kgd_style_font_line_margin_bottom_space))
        Spacer(Modifier.height(8.dp))

        // layout_keyguard_style_color_panel
        Row(
            Modifier.padding(horizontal = dim(R.dimen.kgd_style_color_texture_contrast_row_padding_start)),
            horizontalArrangement = Arrangement.spacedBy(dim(R.dimen.kgd_style_texture_contrast_column_spacing)),
        ) {
            listOf(true to R.string.kgd_style_color_texture, false to R.string.kgd_style_color_contrast)
                .forEach { (textured, name) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Chip(
                            s.textured == textured,
                            Modifier.fillMaxWidth().height(dim(R.dimen.kgd_style_color_texture_card_height)),
                            { set(s.copy(textured = textured)) },
                            Brush.linearGradient(listOf(Color(0xFF4E4A86), Color(0xFFB58FD0), Color(0xFFE88A80))),
                        ) {
                            UiText(
                                "$hour:$minute", textDim(R.dimen.kgd_style_color_texture_preview_time_size),
                                Color.White.copy(alpha = if (textured) 0.65f else 1f),
                            )
                        }
                        Spacer(Modifier.height(dim(R.dimen.kgd_style_color_texture_label_margin_top)))
                        UiText(stringResource(name), textDim(R.dimen.kgd_style_color_texture_label_text_size))
                    }
                }
        }
        Spacer(Modifier.height(dim(R.dimen.kgd_style_color_texture_row_margin_bottom)))

        val swatches = listOf(
            R.color.kgd_style_universal_color_light_blue, R.color.kgd_style_universal_color_blue,
            R.color.kgd_style_universal_color_purple, R.color.kgd_style_universal_color_light_purple,
            R.color.kgd_style_universal_color_yellow, R.color.kgd_style_universal_color_light_yellow,
            R.color.kgd_style_universal_color_light_orange, R.color.kgd_style_universal_color_orange,
            R.color.kgd_style_universal_color_green, R.color.kgd_style_universal_color_light_green,
            R.color.kgd_style_high_sat_color_light_red, R.color.kgd_style_high_sat_color_orange,
            R.color.kgd_style_high_sat_color_yellow, R.color.kgd_style_high_sat_color_light_green,
            R.color.kgd_style_high_sat_color_green, R.color.kgd_style_high_sat_color_blue_green,
            R.color.kgd_style_high_sat_color_light_blue_green, R.color.kgd_style_high_sat_color_light_blue,
            R.color.kgd_style_high_sat_color_blue, R.color.kgd_style_high_sat_color_light_purple,
            R.color.kgd_style_high_sat_color_purple, R.color.kgd_style_high_sat_color_silver_grey,
        ).map { colorResource(it).toArgb() }
        val dropper = remember(wallpaper) { wallpaperAccent(wallpaper) }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = start),
            horizontalArrangement = Arrangement.spacedBy(dim(R.dimen.kgd_style_color_item_icon_view_margin_horizontal)),
        ) {
            (listOf(dropper) + swatches).forEachIndexed { i, c ->
                val selected = s.tint == c
                Box(
                    Modifier.size(dim(R.dimen.kgd_style_color_item_icon_view_size))
                        .press { set(s.copy(tint = if (selected) null else c, lightness = 0.5f)) }
                        .border(
                            dim(R.dimen.kgd_style_font_rc_item_line),
                            if (selected) colorResource(R.color.coui_color_primary_blue) else Color.Transparent, CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(dim(R.dimen.kgd_style_color_item_icon_size))) {
                        drawCircle(Color(c))
                        if (i == 0) {   // eyedropper
                            val d = size.width
                            drawLine(Color.Black, Offset(d * .33f, d * .68f), Offset(d * .6f, d * .41f), d * .09f, StrokeCap.Round)
                            drawCircle(Color.Black, d * .11f, Offset(d * .65f, d * .36f))
                        }
                    }
                }
            }
        }
        val tint = s.tint
        AnimatedVisibility(tint != null) {
            Bar(
                s.lightness,
                Modifier.fillMaxWidth().height(dim(R.dimen.kgd_style_color_lightness_bar_height))
                    .padding(horizontal = dim(R.dimen.kgd_style_color_seekbar_padding_left)),
                Brush.horizontalGradient(listOf(Color.Black, Color(tint ?: 0), Color.White)),
            ) { set(state.draft.copy(lightness = it)) }
        }
        Spacer(Modifier.height(dim(R.dimen.kgd_style_color_margin_bottom)))
    }
}

/** COUI seek bar: 20dp track, 28dp thumb area. [track] null = blue progress fill. */
@Composable
private fun Bar(value: Float, modifier: Modifier, track: Brush? = null, onChange: (Float) -> Unit) {
    GlowSlider(
        value, modifier, track = track, fill = colorResource(R.color.coui_color_primary_blue),
        thickness = dim(R.dimen.kgd_style_color_seekbar_max_height), onChange = onChange,
    )
}

/** Wallpaper Effects sheet: a blur slider with seven stops above the PatternGlass selector. */
@Composable
private fun EffectsPanel(state: LockEditorState, onDismiss: () -> Unit) {
    val onHome = state.page.value < -0.5f
    fun current() = if (onHome) state.draft.home else state.draft.wall
    val wall = current()
    fun set(next: WallpaperSettings) {
        state.draft = if (onHome) state.draft.copy(home = next) else state.draft.copy(wall = next)
    }
    val blue = Color(0xFF1A8CFF)

    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp))
            .background(Color(0xFF1C1C1C)).swallow().navigationBarsPadding(),
    ) {
        Box(
            Modifier.fillMaxWidth().height(26.dp).pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(35.dp, 4.dp).clip(CircleShape).background(Color(0xFF5C5C5C))) }
        Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
            UiText(stringResource(R.string.wallpaper_effect), 15.sp)
        }
        Spacer(Modifier.height(20.dp))
        UiText("Blur", 11.sp, Color(0xFF8E8E8E), Modifier.padding(start = 26.dp).height(16.dp))
        Spacer(Modifier.height(8.dp))
        BlurSlider(
            if (wall.blurOn) wall.blur else 0f,
            Modifier.padding(horizontal = 26.dp).fillMaxWidth().height(28.dp),
        ) { set(current().copy(blur = it, blurOn = it > 0f)) }
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            WallpaperPatternEffect.entries.forEach { effect ->
                val thumb = when (effect) {
                    WallpaperPatternEffect.ORIGINAL -> R.drawable.ic_wallpaper_filter_0
                    WallpaperPatternEffect.NARROW_REEDED -> R.drawable.ic_wallpaper_filter_1
                    WallpaperPatternEffect.WIDE_REEDED -> R.drawable.ic_wallpaper_filter_2
                    WallpaperPatternEffect.LUMINA -> R.drawable.ic_wallpaper_filter_3
                    WallpaperPatternEffect.GRID -> R.drawable.ic_wallpaper_filter_4
                    WallpaperPatternEffect.LIQUID -> R.drawable.ic_wallpaper_filter_5
                    WallpaperPatternEffect.RIPPLE -> R.drawable.ic_wallpaper_filter_6
                }
                val selected = wall.patternEffect == effect
                Column(
                    Modifier.width(74.dp).press { set(current().copy(patternEffect = effect)) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(74.dp)
                            .border(2.dp, if (selected) blue else Color.Transparent, RoundedCornerShape(16.dp))
                            .padding(4.dp),
                    ) {
                        Image(
                            painterResource(thumb), effect.title,
                            Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    UiText(effect.title, 10.sp)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

/** Seven-stop blur bar. */
@Composable
private fun BlurSlider(value: Float, modifier: Modifier, onChange: (Float) -> Unit) {
    GlowSlider(value, modifier, stops = 7, onChange = onChange)
}

/** Home screen preview for the editor: the effected wallpaper with icons, page dots and dock. */
@Composable
private fun HomeCard(wallpaper: Bitmap?) {
    val icons = LocalIconSettings.current
    val shape = RoundedCornerShape(percent = (26 + 24 * icons.corner).toInt())
    Box(Modifier.fillMaxSize()) {
        if (wallpaper != null) {
            Image(wallpaper.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(
            Modifier.fillMaxWidth().padding(top = 120.dp, start = 18.dp, end = 18.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            listOf(
                listOf(
                    R.drawable.app_phone to "Phone", R.drawable.app_messages to "Messages",
                    R.drawable.app_osee to "OSee", R.drawable.app_weather to "Weather",
                ),
                listOf(
                    R.drawable.app_settings to "Settings", R.drawable.app_gallery to "Photos",
                    R.drawable.app_calculator to "Calculator",
                ),
            ).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { (icon, name) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(painterResource(icon), null, Modifier.size(60.dp * icons.sizeScale).clip(shape))
                            Spacer(Modifier.height(6.dp))
                            UiText(name, (12f * icons.labelScale).sp)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(2) { Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(if (it == 0) 1f else 0.4f))) }
            }
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                listOf(R.drawable.app_phone, R.drawable.app_messages, R.drawable.app_osee, R.drawable.app_gallery)
                    .forEach { Image(painterResource(it), null, Modifier.size(60.dp * icons.sizeScale).clip(shape)) }
            }
        }
    }
}
