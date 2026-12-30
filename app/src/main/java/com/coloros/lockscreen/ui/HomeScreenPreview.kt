package com.coloros.lockscreen.ui

import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coloros.lockscreen.ui.posteffect.BlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.LocalBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.OemLauncherMaterialSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ------------------------------------------------------------ OEM values (Launcher 17.6.3)
internal object OplusHome {
    const val COLUMNS = 4                      // device_profiles.xml numColumns
    const val ROWS = 6                         // numRows
    val WorkspaceTop = 60.dp                   // oplusLayoutWorkspacePaddingTopDp
    val CellLayoutHeight = 564.dp              // oplusLayoutCellLayoutHeightDp
    val CellPadHor = 16.dp                     // oplusLayoutCellLayoutPaddingHor4colDp
    val IconSize = 56.dp                       // iconImageSize
    val IconPadTop = 9.dp                      // oplusWorkspaceIconPaddingTopDp
    val IconLabelGap = 4.dp                    // oplusIconDrawablePaddingDp
    val LabelHeight = 26.dp                    // oplusIconTextHeightDp
    const val LABEL_SP = 12f                   // iconTextSize
    val HotseatHeight = 74.dp                  // hotseat_height_has_bottom_search_box
    val HotseatBottom = 26.dp                  // ...MarginBottomGestureDp
    val HotseatRadius = 34.dp                  // drawable/hotseat_bg.xml
    const val HOTSEAT_G2 = 3f                  // radius_weight
    const val HOTSEAT_STROKE_PX = 2f           // hotseat_bg_stroke_width
    val HotseatTint = Color(0x4CFFFFFF)        // hotseat_bg_color
    val HotseatStroke = Color(0x2EFFFFFF)      // hotseat_bg_stroke_color
    val SearchHeight = 40.dp                   // bottom_search_box_view_height
    val SearchBottom = 22.dp                   // bottom_search_box_view_bottom_margin
    val IndicatorBox = 28.dp                   // workspace_page_indicator_height
    val Dot = 6.dp                             // oplusIndicatorWidthDp / HeightDp
    val DotGap = 6.dp                          // oplusIndicatorSpacingDp
    val DotOn = Color(0xFFFFFFFF)              // launcher_page_indicator_select_color
    val DotOff = Color(0x4DFFFFFF)             // launcher_page_indicator_unselect_color
    val FolderTint = Color(0x66E0E0E0)         // oplus_folder_bg_dark
    val FolderPad = 7.dp                       // folder_preview_padding
    val FolderGap = 3.dp                       // folder_preview_sub_icon_gap
    const val FOLDER_PREVIEW = 3               // oplusNumFolderPreview

    // NOT confirmed for this use. Replace from smali in Stage 2.
    val IconRadius = 12.dp                     // icon_radius_default; system icon mask not in APK res
    const val ICON_G2 = 4f                     // requested cornerWeight
    val WidgetRadius = 28.dp                   // big_folder_bg_radius reused; widget lives in another APK
    const val BLUR_RADIUS_PX = 0f              // runtime value; 0 skips the dual blur
}

/** Vertical stack, bottom-up from the dock. Rows shrink if the screen is too short for 564dp. */
internal class OplusMetrics(width: Dp, height: Dp) {
    val dockTop = height - OplusHome.HotseatBottom - OplusHome.HotseatHeight
    val searchTop = dockTop - OplusHome.SearchBottom - OplusHome.SearchHeight
    val dotsTop = searchTop - OplusHome.IndicatorBox
    val cellW = (width - OplusHome.CellPadHor * 2) / OplusHome.COLUMNS
    val cellH = minOf(OplusHome.CellLayoutHeight, dotsTop - OplusHome.WorkspaceTop) / OplusHome.ROWS
}

// ------------------------------------------------------------ default_workspace.xml
internal class OemApp(val label: String, val res: String)

private fun app(label: String, res: String = "app_" + label.lowercase().replace(" ", "_")) = OemApp(label, res)

internal class Cell(
    val x: Int,
    val y: Int,
    val label: String,
    val apps: List<OemApp>,
    val folder: Boolean = false,
    val spanX: Int = 1,
    val spanY: Int = 1,
)

private fun one(x: Int, y: Int, a: OemApp) = Cell(x, y, a.label, listOf(a))
private fun folder(x: Int, y: Int, title: String, apps: List<OemApp>, big: Boolean = false) =
    Cell(x, y, title, apps, folder = true, spanX = if (big) 2 else 1, spanY = if (big) 2 else 1)

// Connected styled icons ONLY (fake Chinese placeholder apps removed per user rule)
private val StyledPhone = app("Phone", "app_phone")
private val StyledMessages = app("Messages", "app_messages")
private val StyledOSee = app("OSee", "app_osee")
private val StyledWeather = app("Weather", "app_weather")
private val StyledSettings = app("Settings", "app_settings")
private val StyledPhotos = app("Photos", "app_gallery")
private val StyledCalculator = app("Calculator", "app_calculator")

internal val Screen0 = mutableStateListOf(
    one(0, 4, StyledWeather),
    one(1, 4, StyledPhotos),
    one(2, 4, StyledSettings),
    one(3, 4, StyledCalculator),
    folder(
        0, 5, "Tools",
        listOf(StyledOSee, StyledWeather, StyledCalculator, StyledSettings, StyledPhotos),
        big = false,
    ),
)

internal val Screen1 = mutableStateListOf(
    one(0, 0, StyledOSee),
    folder(
        1, 0, "Essentials",
        listOf(StyledPhone, StyledMessages, StyledPhotos, StyledWeather, StyledSettings, StyledCalculator, StyledOSee),
        big = true,
    ),
)

private val DockApps = listOf(StyledPhone, StyledMessages, StyledPhotos, StyledSettings)

private var openedFolder by mutableStateOf<Cell?>(null)
internal val isFolderOpen: Boolean get() = openedFolder != null

/** Opened folder: title above a rounded card, 3 x 3 per page. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FolderLayer() {
    val folder = openedFolder ?: return

    val scaleAnim = remember(folder) { Animatable(0f) }
    val alphaAnim = remember(folder) { Animatable(0f) }
    var closing by remember(folder) { mutableStateOf(false) }

    LaunchedEffect(folder, closing) {
        if (!closing) {
            // Exact `OplusFolderAnimationManager.java` open alpha = 200ms
            // Exact `FolderExtImplV2.java:538-539` spring = stiffness 299.6188f, dampingRatio 0.8636f
            launch {
                alphaAnim.animateTo(
                    1f,
                    tween(
                        durationMillis = OemTracedAnimations.FOLDER_OPEN_ALPHA_MS,
                        easing = OemTracedAnimations.CouiMoveEase,
                    ),
                )
            }
            scaleAnim.animateTo(1f, OemTracedAnimations.folderExpandSpring())
        } else {
            // Exact `OplusFolderAnimationManager.java` close alpha = 100ms
            launch {
                alphaAnim.animateTo(
                    0f,
                    tween(
                        durationMillis = OemTracedAnimations.FOLDER_CLOSE_ALPHA_MS,
                        easing = OemTracedAnimations.CouiMoveEase,
                    ),
                )
            }
            scaleAnim.animateTo(0f, OemTracedAnimations.folderExpandSpring())
            openedFolder = null
        }
    }
    BackHandler { closing = true }
    val pages = folder.apps.chunked(9)
    val pager = rememberPagerState { pages.size.coerceAtLeast(1) }
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.22f * alphaAnim.value.coerceIn(0f, 1f)))
            .clickable(remember { MutableInteractionSource() }, null) { closing = true },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer {
                    val k = 0.42f + 0.58f * scaleAnim.value
                    scaleX = k; scaleY = k
                    alpha = alphaAnim.value.coerceIn(0f, 1f)
                },
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                folder.label,
                modifier = if (folder.spanX >= 2) Modifier.fillMaxWidth().padding(start = 40.dp) else Modifier,
                color = Color.White,
                fontSize = if (folder.spanX >= 2) 26.sp else 24.sp, // Exact dimens: big_folder_text_size=26dp, folder_name_text_size=24sp
                fontFamily = rememberColorOSFont(600),
                style = ColorOSTextStyle,
            )
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(340.dp)
                    .clip(RoundedCornerShape(30.dp)) // Exact dimen: folder_content_background_radius = 30dp
                    .clickable(remember { MutableInteractionSource() }, null) {},
            ) {
                FolderGlass(Modifier.fillMaxSize(), RoundedCornerShape(30.dp))
                Box(Modifier.fillMaxSize()) {
                    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                        Column(Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 16.dp)) {
                    pages.getOrElse(page) { emptyList() }.chunked(3).forEachIndexed { rIdx, row ->
                        Row(Modifier.height(if (folder.spanX >= 2) 100.dp else 104.dp)) {
                            row.forEachIndexed { cIdx, appEntry ->
                                // Exact `OplusFolderAnimationManager.java` item move/alpha stagger
                                val itemIdx = rIdx * 3 + cIdx
                                val itemProgress = remember(folder, closing) { Animatable(0f) }
                                LaunchedEffect(folder, closing) {
                                    if (!closing) {
                                        kotlinx.coroutines.delay(itemIdx * 18L)
                                        itemProgress.animateTo(1f, OemTracedAnimations.folderItemMoveSpring())
                                    } else {
                                        itemProgress.animateTo(0f, OemTracedAnimations.folderItemAlphaSpring())
                                    }
                                }
                                Column(
                                    Modifier.weight(1f).graphicsLayer {
                                        val p = itemProgress.value
                                        val s = 0.78f + 0.22f * p
                                        scaleX = s; scaleY = s
                                        alpha = p.coerceIn(0f, 1f)
                                        translationY = (1f - p) * 18.dp.toPx()
                                    },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    IconArt(appEntry, Modifier.size(OplusHome.IconSize))
                                    Text(
                                        appEntry.label,
                                        Modifier.padding(top = 6.dp),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontFamily = rememberColorOSFont(500),
                                        style = ColorOSTextStyle,
                                    )
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            }
            }
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pages.size > 1) repeat(pages.size) {
                Box(
                    Modifier.size(6.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = if (it == pager.currentPage) 1f else 0.35f)),
                )
            }
        }
        }
    }
}

// ------------------------------------------------------------ drawer
/** Every app on the home pages, folders included, A to Z. */
internal val drawerApps: List<OemApp> by lazy {
    (Screen0 + Screen1).flatMap { it.apps }.plus(DockApps)
        .plus(app("OSee")).distinctBy { it.label }.sortedBy { it.label.lowercase() }
}

private val categoryNames = linkedMapOf(
    "Communication" to setOf("Phone", "Messages", "Contacts", "Email", "Community", "Weibo", "Zhihu"),
    "Media" to setOf("Photos", "Camera", "Videos", "Music", "Bilibili", "Kuaishou", "Douyin", "Youku", "iQIYI"),
    "Shopping" to setOf("Taobao", "JD", "VIPShop", "Taote", "Pinduoduo", "OPPO Store", "Wallet", "Alipay")
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerIcon(
    a: OemApp, size: Dp, label: Boolean, onLongClick: (Int, Rect) -> Unit, onClick: () -> Unit = {}
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val id = drawableId(a.res)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconArt(a, Modifier.size(size * LocalIconSettings.current.sizeScale)
            .oemOutwardPressFeedback()
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick, onLongClick = { if (id != 0) onLongClick(id, bounds) }))
        if (label) Text(a.label, Modifier.padding(top = 4.dp), color = Color.White, fontSize = 11.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            fontFamily = rememberColorOSFont(500), style = ColorOSTextStyle)
    }
}

@Composable
internal fun DrawerContent(
    query: String, categories: Boolean, state: LazyListState, modifier: Modifier,
    onLongClick: (Int, Rect) -> Unit
) {
    val shown = drawerApps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    if (!categories) {
        LazyColumn(modifier.padding(horizontal = 13.5.dp), state = state) {
            items(shown.chunked(4)) { row ->
                Row(Modifier.fillMaxWidth().height(96.dp)) {
                    row.forEach { Box(Modifier.weight(1f), Alignment.TopCenter) { DrawerIcon(it, 55.dp, true, onLongClick) } }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    } else {
        val named = categoryNames.values.flatten().toSet()
        val groups = categoryNames.map { (n, set) -> n to shown.filter { it.label in set } }
            .plus("Tools" to shown.filterNot { it.label in named })
            .filter { it.second.isNotEmpty() }
        LazyColumn(modifier.padding(horizontal = 16.dp)) {
            items(groups.chunked(2)) { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    pair.forEach { (name, apps) ->
                        val open = { openedFolder = Cell(0, -1, name, apps, true) }
                        Column(Modifier.weight(1f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, ) { open() }, horizontalAlignment = Alignment.CenterHorizontally) {
                            LauncherGlass(
                                Modifier.fillMaxWidth().height(152.dp).oemOutwardPressFeedback(),
                                RoundedCornerShape(28.dp),
                                tint = Color.White.copy(alpha = 0.13f),
                                stroked = true,
                            ) {
                                Column(
                                    Modifier.fillMaxSize().padding(vertical = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    apps.take(4).chunked(2).forEach { two ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                            two.forEach { DrawerIcon(it, 54.dp, false, onLongClick) { open() } }
                                        }
                                    }
                                }
                            }
                            Text(name, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 12.sp,
                                fontFamily = rememberColorOSFont(500), style = ColorOSTextStyle)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private fun Cell.placed(x: Int = this.x, y: Int = this.y, spanX: Int = this.spanX, spanY: Int = this.spanY) =
    Cell(x, y, label, apps, folder, spanX, spanY)

/**
 * Keep [active] where it is and move only the items it covers to the nearest free slot.
 * Always computed from the untouched layout, so neighbours return when it shrinks again.
 * Returns null when the page has no room.
 */
private fun reflow(cells: List<Cell>, active: Cell, minRow: Int): List<Cell>? {
    val used = HashSet<Pair<Int, Int>>()
    fun slots(c: Cell, x: Int = c.x, y: Int = c.y) =
        (0 until c.spanX).flatMap { dx -> (0 until c.spanY).map { dy -> x + dx to y + dy } }
    used += slots(active)
    val out = HashMap<String, Cell>()
    out[active.label] = active
    val moved = ArrayList<Cell>()
    cells.filter { it.label != active.label }.forEach { c ->
        if (slots(c).none { it in used }) { used += slots(c); out[c.label] = c } else moved += c
    }
    for (c in moved.sortedByDescending { it.spanX * it.spanY }) {
        val free = (minRow..OplusHome.ROWS - c.spanY)
            .flatMap { y -> (0..OplusHome.COLUMNS - c.spanX).map { x -> x to y } }
            .filter { (x, y) -> slots(c, x, y).none { it in used } }
            .minByOrNull { (x, y) -> (x - c.x) * (x - c.x) + (y - c.y) * (y - c.y) } ?: return null
        val next = c.placed(free.first, free.second)
        used += slots(next)
        out[c.label] = next
    }
    return cells.map { out.getValue(it.label) }
}

/** Drop [from] on a cell: empty moves it, an app makes a folder, a folder takes it in. */
private fun dropCell(cells: MutableList<Cell>, from: Cell, x: Int, y: Int, minRow: Int) {
    if (x == from.x && y == from.y) return
    val before = cells.toList()
    val target = cells.firstOrNull { it.label != from.label && it.x == x && it.y == y }
    cells.remove(from)
    val result = when {
        target == null -> from.placed(x, y).also { cells.add(it) }
        from.folder -> from.placed(x, y).also {
            cells.remove(target)
            cells.add(it)
            cells.add(target.placed(from.x, from.y))
        }
        else -> Cell(
            x, y,
            if (target.folder) target.label
            else generateSequence(1) { it + 1 }.map { if (it == 1) "Folder" else "Folder $it" }
                .first { name -> cells.none { it.label == name } },
            target.apps + from.apps, true,
            target.spanX, target.spanY,
        ).also { cells.remove(target); cells.add(it) }
    }
    val fixed = reflow(cells.toList(), result, minRow)
    cells.clear()
    cells.addAll(fixed ?: before)
}

// ------------------------------------------------------------ G2 squircle
internal class G2Shape(private val radius: Dp, private val weight: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = min(with(density) { radius.toPx() }, min(size.width, size.height) / 2f)
        val e = 2f / weight
        val path = Path()
        fun corner(cx: Float, cy: Float, startQuadrant: Int) {
            for (i in 0..16) {
                val a = (startQuadrant + i / 16f) * (Math.PI.toFloat() / 2f)
                val c = cos(a)
                val s = sin(a)
                val x = cx + r * Math.signum(c) * kotlin.math.abs(c).pow(e)
                val y = cy + r * Math.signum(s) * kotlin.math.abs(s).pow(e)
                if (startQuadrant == 0 && i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        corner(size.width - r, size.height - r, 0)
        corner(r, size.height - r, 1)
        corner(r, r, 2)
        corner(size.width - r, r, 3)
        path.close()
        return Outline.Generic(path)
    }
}

private val IconShape = G2Shape(OplusHome.IconRadius, OplusHome.ICON_G2)

/** Icon shape after the Rounded corner slider; 0 keeps the launcher shape. */
@Composable
private fun iconShape(): Shape {
    val corner = LocalIconSettings.current.corner
    return if (corner == 0f) IconShape else RoundedCornerShape(percent = (22 + 28 * corner).toInt())
}

// ------------------------------------------------------------ assets/*.glsl ported to AGSL
private const val BLUR_DOWN = """
uniform shader u_texture; uniform float2 u_scale; uniform float u_radius;
half4 main(float2 p) {
    float2 c = p * u_scale; float o = u_radius;
    half4 r = u_texture.eval(c) * 4.0;
    r += u_texture.eval(c - float2(o, o));
    r += u_texture.eval(c - float2(o, -o));
    r += u_texture.eval(c + float2(o, -o));
    r += u_texture.eval(c + float2(o, o));
    return r * 0.125;
}
"""

private const val BLUR_UP = """
uniform shader u_texture; uniform float2 u_scale; uniform float u_radius;
half4 main(float2 p) {
    float2 c = p * u_scale; float o = u_radius;
    half4 r = u_texture.eval(c - float2(o, o));
    r += u_texture.eval(c - float2(o, -o));
    r += u_texture.eval(c + float2(o, -o));
    r += u_texture.eval(c + float2(o, o));
    r += u_texture.eval(float2(c.x - 2.0 * o, c.y));
    r += u_texture.eval(float2(c.x + 2.0 * o, c.y));
    r += u_texture.eval(float2(c.x, c.y - 2.0 * o));
    r += u_texture.eval(float2(c.x, c.y + 2.0 * o));
    return r * 0.125;
}
"""

/** gaussian_blur_fragment_shader.glsl. Not used by the Home surfaces yet. blurOffset is in pixels here. */
internal const val OPLUS_GAUSSIAN_BLUR = """
uniform shader u_texture; uniform int blurRadius; uniform float2 blurOffset; uniform float blurSumWeight;
float getWeight(int i) {
    float sigma = float(blurRadius) / 3.0;
    return (1.0 / sqrt(2.0 * 3.1415926 * sigma * sigma)) * exp(-float(i * i) / (2.0 * sigma * sigma)) / blurSumWeight;
}
half4 main(float2 p) {
    half4 tex = u_texture.eval(p);
    if (blurRadius <= 0) { return tex; }
    float3 sum = float3(tex.rgb) * getWeight(0);
    for (int i = 1; i <= 64; i++) {
        if (i > blurRadius) { break; }
        float w = getWeight(i);
        sum += float3(u_texture.eval(p - blurOffset * float(i)).rgb) * w;
        sum += float3(u_texture.eval(p + blurOffset * float(i)).rgb) * w;
    }
    return half4(half3(sum), tex.a);
}
"""

private const val DISPLAY = """
uniform shader u_texture;
uniform float2 u_resolution; uniform float u_brightness; uniform float2 u_ditherRange;
uniform float u_mirroredScale; uniform int u_blendMode;
uniform float4 u_blend_color_1; uniform float4 u_blend_color_2;

float rand(float2 c) { return fract(sin(dot(c, float2(12.9898, 78.233))) * 43758.5453); }
float3 rgb2hsv(float3 c) {
    float4 K = float4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    float4 p = mix(float4(c.bg, K.wz), float4(c.gb, K.xy), step(c.b, c.g));
    float4 q = mix(float4(p.xyw, c.r), float4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    float e = 1.0e-10;
    return float3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}
float3 hsv2rgb(float3 c) {
    float4 K = float4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    float3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
}
float overlay1(float s, float d) { return (d < 0.5) ? 2.0 * s * d : 1.0 - 2.0 * (1.0 - s) * (1.0 - d); }
float3 overlay3(float3 s, float3 d) { return float3(overlay1(s.x, d.x), overlay1(s.y, d.y), overlay1(s.z, d.z)); }
float3 colorDodge(float3 s, float3 d) { return d / (1.0 - s); }
float3 luminosity(float3 s, float3 d) {
    float dLum = dot(d, float3(0.3, 0.59, 0.11));
    float sLum = dot(s, float3(0.3, 0.59, 0.11));
    float3 c = d + (sLum - dLum);
    float minC = min(min(c.x, c.y), c.z);
    float maxC = max(max(c.x, c.y), c.z);
    if (minC < 0.0) return sLum + ((c - sLum) * sLum) / (sLum - minC);
    else if (maxC > 1.0) return sLum + ((c - sLum) * (1.0 - sLum)) / (maxC - sLum);
    else return c;
}
half4 main(float2 coord) {
    float scale = 1.0;
    if (u_mirroredScale > 0.0001) { scale = 1.0 / u_mirroredScale; }
    float4 col = float4(u_texture.eval(coord * scale + (1.0 - scale) * 0.5 * u_resolution));
    float3 rgb = col.rgb;
    if (u_blendMode == 1) {
        rgb = mix(rgb, u_blend_color_1.rgb, u_blend_color_1.a);
    } else if (u_blendMode == 2) {
        rgb = mix(rgb, luminosity(u_blend_color_1.rgb, rgb), u_blend_color_1.a);
        rgb = mix(rgb, colorDodge(u_blend_color_2.rgb, rgb), u_blend_color_2.a);
    } else if (u_blendMode == 3) {
        rgb = mix(rgb, u_blend_color_1.rgb, u_blend_color_1.a);
        rgb = mix(rgb, colorDodge(u_blend_color_2.rgb, rgb), u_blend_color_2.a);
    } else if (u_blendMode == 4) {
        rgb = mix(rgb, u_blend_color_1.rgb, u_blend_color_1.a);
        rgb = mix(rgb, overlay3(u_blend_color_2.rgb, rgb), u_blend_color_2.a);
    }
    float3 hsv = rgb2hsv(rgb);
    hsv.z *= u_brightness;
    float3 result = hsv2rgb(hsv) + mix(u_ditherRange.x, u_ditherRange.y, rand(coord / u_resolution));
    return half4(half3(result), half(col.a));
}
"""

/** One AGSL pass into a new bitmap of [w] x [h]. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun blurPass(src: Bitmap, w: Int, h: Int, agsl: String, radius: Float): Bitmap {
    val reader = ImageReader.newInstance(
        w, h, PixelFormat.RGBA_8888, 1,
        HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
    )
    val node = RenderNode("oplusBlur").apply { setPosition(0, 0, w, h) }
    val renderer = HardwareRenderer()
    try {
        renderer.setSurface(reader.surface)
        renderer.setContentRoot(node)
        val shader = RuntimeShader(agsl).apply {
            setInputShader("u_texture", BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                .apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
            setFloatUniform("u_scale", src.width.toFloat() / w, src.height.toFloat() / h)
            setFloatUniform("u_radius", radius)
        }
        node.beginRecording().drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { this.shader = shader })
        node.endRecording()
        renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        reader.acquireNextImage().use { image ->
            val buffer = image.hardwareBuffer!!
            val hardware = Bitmap.wrapHardwareBuffer(buffer, ColorSpace.get(ColorSpace.Named.SRGB))!!
            val out = hardware.copy(Bitmap.Config.ARGB_8888, false)
            hardware.recycle()
            buffer.close()
            return out
        }
    } finally {
        renderer.destroy()
        reader.close()
    }
}

/** OplusBlurRendererImp: 4 levels down (size >> i), then 3 up. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun dualBlur(src: Bitmap, radius: Float): Bitmap {
    var current = src
    for (i in 0 until 4) current = blurPass(current, src.width shr i, src.height shr i, BLUR_DOWN, radius)
    for (i in 2 downTo 0) current = blurPass(current, src.width shr i, src.height shr i, BLUR_UP, radius)
    return current
}

@Composable
internal fun rememberLauncherBackdrop(base: BlurredWallpaper?): BlurredWallpaper? {
    val result by produceState<BlurredWallpaper?>(null, base) {
        value = base?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && OplusHome.BLUR_RADIUS_PX > 0f) {
                withContext(Dispatchers.Default) {
                    BlurredWallpaper(dualBlur(it.bitmap, OplusHome.BLUR_RADIUS_PX), it.scale, it.sourceBitmap, it.sourceScale)
                }
            } else it
        }
    }
    return result
}

/** display_fragment_shader.glsl (mode 1, "only mask") over the wallpaper slice behind this surface. */
/** Clear folder glass: saturated blurred wallpaper, a very light tint and a lit rim. */
/** Lightly blurred Home wallpaper for folders, so the shapes behind them stay visible. */
internal val LocalFolderWallpaper = androidx.compose.runtime.compositionLocalOf<BlurredWallpaper?> { null }

@Composable
internal fun FolderGlass(
    modifier: Modifier,
    shape: Shape,
    clear: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val heavy = com.coloros.lockscreen.ui.posteffect.LocalBlurredWallpaper.current
    val light = LocalFolderWallpaper.current
    val blurred = if (clear && heavy != null) light ?: heavy else heavy
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val vivid = remember(clear) {
        androidx.compose.ui.graphics.ColorFilter.colorMatrix(
            androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(if (clear) 1.1f else 1.35f) }
        )
    }
    Box(modifier.onGloballyPositioned { origin = it.positionInRoot() }.clip(shape)) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            blurred?.let {
                drawImage(
                    image = it.bitmap.asImageBitmap(),
                    dstOffset = androidx.compose.ui.unit.IntOffset(-origin.x.toInt(), -origin.y.toInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(
                        (it.bitmap.width * it.scale).toInt(),
                        (it.bitmap.height * it.scale).toInt(),
                    ),
                    colorFilter = vivid,
                )
            }
            drawRect(Color.White.copy(alpha = if (clear) 0.13f else 0.10f))
        }
        content()
        // Hairline light on the top and bottom edges only, none on the sides.
        Box(
            Modifier.matchParentSize().border(
                0.7.dp,
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (clear) 0.24f else 0.50f),
                    0.18f to Color.Transparent,
                    0.82f to Color.Transparent,
                    1f to Color.White.copy(alpha = if (clear) 0.14f else 0.32f),
                ),
                shape,
            )
        )
    }
}

/** Home search pill in the same glass as the edit-mode buttons. */
@Composable
private fun SearchGlassPill(modifier: Modifier, content: @Composable () -> Unit) {
    val profile = LauncherToggleGlassProfiles.top
    val wallpaper = com.coloros.lockscreen.ui.posteffect.LocalBlurredWallpaper.current
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Box(modifier.onGloballyPositioned { origin = it.positionInRoot() }, contentAlignment = Alignment.Center) {
        ColorOS17GlassBox(
            modifier = Modifier.matchParentSize(),
            cornerRadius = 16.dp,
            blurRadiusPx = 25f,
            cornerWeight = 2f,
            isNight = true,
            isActive = false,
            useTileRim = false,
            strokeParams = profile.stroke,
            innerShadowParams = profile.innerShadow,
            blendLayersOverride = profile.blurLayers,
            blurredWallpaper = wallpaper,
            cardOrigin = { origin },
            content = {},
        )
        content()
    }
}

@Composable
internal fun LauncherGlass(
    modifier: Modifier,
    shape: Shape,
    tint: Color = OplusHome.HotseatTint,
    stroked: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val stroke = with(LocalDensity.current) { OplusHome.HOTSEAT_STROKE_PX.toDp() }
    OemLauncherMaterialSurface(
        presetKey = "t",
        cornerRadius = 40.dp,
        shape = shape,
        baseTint = tint,
        modifier = modifier,
    ) {
        content()
        if (stroked) {
            Box(
                Modifier.matchParentSize().border(stroke, OplusHome.HotseatStroke, shape)
            )
        }
    }
}

// ------------------------------------------------------------ icons
@Composable
private fun drawableId(name: String): Int {
    val context = LocalContext.current
    return remember(name) { context.resources.getIdentifier(name, "drawable", context.packageName) }
}

/** Loads the app icon drawable when available; otherwise shows a letter placeholder. */
@Composable
private fun IconArt(app: OemApp, modifier: Modifier) {
    val id = drawableId(app.res)
    if (id != 0) {
        Image(androidx.compose.ui.res.painterResource(id), app.label, modifier.clip(iconShape()))
    } else {
        BoxWithConstraints(
            modifier.clip(IconShape).background(Color(0xFF7D8590)), contentAlignment = Alignment.Center
        ) {
            Text(app.label.take(1), color = Color.White, fontSize = (maxWidth.value * 0.42f).sp,
                fontFamily = rememberColorOSFont(600), style = ColorOSTextStyle)
        }
    }
}

/** A resized app tile: the icon's own edge colour stretches, the artwork stays square. */
@Composable
private fun IconTile(app: OemApp, width: Dp, height: Dp) {
    val context = LocalContext.current
    val id = drawableId(app.res)
    val edge = remember(id) {
        val drawable = if (id != 0) context.getDrawable(id) else null
        if (drawable == null) Color(0xFF7D8590) else {
            val bitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, 48, 48)
            drawable.draw(android.graphics.Canvas(bitmap))
            Color(bitmap.getPixel(24, 3)).also { bitmap.recycle() }
        }
    }
    val side = minOf(width, height)
    Box(
        Modifier.fillMaxSize().clip(G2Shape(side * (12f / 56f), OplusHome.ICON_G2))
            .then(if (kotlin.math.abs((width - height).value) > 1f) Modifier.background(edge) else Modifier),
        contentAlignment = Alignment.Center,
    ) { IconArt(app, Modifier.size(side)) }
}

/** Folder preview. Every icon is keyed, so it flies from its old slot to its new one. */
@Composable
private fun FolderTiles(apps: List<OemApp>, width: Dp, height: Dp, spanX: Int, spanY: Int) {
    val small = spanX == 1 && spanY == 1
    val cols = when {
        small -> 3
        spanY == 1 -> Math.round(spanX * 1.5f)
        spanX == 1 -> 1
        else -> spanX
    }
    val rows = when {
        small -> 3
        spanY == 1 -> 1
        spanX == 1 -> Math.round(spanY * 1.5f)
        else -> spanY
    }
    val pad = if (small) 6.dp else 8.dp
    val slotW = (width - pad * 2) / cols
    val slotH = (height - pad * 2) / rows
    val big = minOf(slotW, slotH) * (if (small) 0.9f else 0.84f)
    val slots = cols * rows
    val direct = if (!small && apps.size > slots) slots - 1 else minOf(apps.size, slots)
    val rest = if (small) 0 else apps.size - direct
    val k = if (rest > 4) 3 else 2
    apps.take(direct + minOf(rest, k * k)).forEachIndexed { i, app ->
        val slot = minOf(i, direct)
        var x = pad + slotW * (slot % cols) + (slotW - big) / 2
        var y = pad + slotH * (slot / cols) + (slotH - big) / 2
        var size = big
        if (i >= direct) {
            size = big / k - 1.dp
            x += (big / k) * ((i - direct) % k)
            y += (big / k) * ((i - direct) / k)
        }
        key(app.res) {
            val spec = OemTracedAnimations.folderItemMoveSpring<Dp>()
            val ax by animateDpAsState(x, spec, label = "x")
            val ay by animateDpAsState(y, spec, label = "y")
            val s by animateDpAsState(size, spec, label = "s")
            IconArt(app, Modifier.offset(ax, ay).size(s.coerceAtLeast(1.dp)))
        }
    }
}

/** One home item at any span. [onResize] gets the span under the finger. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkspaceItem(
    cell: Cell, metrics: OplusMetrics, showName: Boolean, onLongClick: (Int, Rect) -> Unit,
    editing: Boolean, checked: Boolean, onToggle: () -> Unit,
    onResize: (Int, Int) -> Unit, onResizeEnd: () -> Unit,
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val iconId = if (cell.folder) 0 else drawableId(cell.apps.first().res)
    val icons = LocalIconSettings.current
    val base = OplusHome.IconSize * icons.sizeScale
    val left = (metrics.cellW - base) / 2
    val top = OplusHome.IconPadTop
    val targetW = base + metrics.cellW * (cell.spanX - 1)
    val targetH = base + metrics.cellH * (cell.spanY - 1)
    val w by animateDpAsState(targetW, OemTracedAnimations.folderExpandSpring(), label = "w")
    val h by animateDpAsState(targetH, OemTracedAnimations.folderExpandSpring(), label = "h")
    val single = cell.spanX == 1 && cell.spanY == 1

    Box(Modifier.fillMaxSize()) {
        val touch = Modifier
            .wrapContentSize(Alignment.TopStart, unbounded = true)
            .offset(left, top)
            .size(w, h)
            .oemOutwardPressFeedback()
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, 
                onClick = { if (editing) onToggle() else if (cell.folder) openedFolder = cell },
                onLongClick = {
                    if (!editing) {
                        if (cell.folder) LongPressResize.label = cell.label else LongPressResize.clear()
                        LongPressResize.rect = bounds
                        onLongClick(iconId, bounds)
                    }
                })
        if (LongPressResize.label == cell.label) {
            val radius = if (single) 20.dp else 28.dp // folder_bg_radius / big_folder_bg_radius
            val resizeTo: (Dp, Dp) -> Unit = { fw, fh ->
                onResize(
                    1 + Math.round((fw - base) / metrics.cellW),
                    1 + Math.round((fh - base) / metrics.cellH),
                )
            }
            SideEffect {
                LongPressResize.rect = bounds
                LongPressResize.radius = radius
                LongPressResize.onDrag = resizeTo
                LongPressResize.onEnd = onResizeEnd
                LongPressResize.content = { modifier ->
                    if (cell.folder) FolderGlass(modifier, RoundedCornerShape(radius), clear = true) {
                        FolderTiles(cell.apps, w, h, cell.spanX, cell.spanY)
                    } else Box(modifier) { IconTile(cell.apps.first(), w, h) }
                }
            }
        }
        if (cell.folder) {
            val folderShape = RoundedCornerShape(if (single) 20.dp else 28.dp) // folder_bg_radius / big_folder_bg_radius
            FolderGlass(touch, folderShape, clear = true) {
                FolderTiles(cell.apps, w, h, cell.spanX, cell.spanY)
            }
        } else {
            Box(touch) { IconTile(cell.apps.first(), w, h) }
        }
        if (showName && single) {
            Text(
                cell.label,
                Modifier.offset(y = top + base + OplusHome.IconLabelGap).fillMaxWidth().height(OplusHome.LabelHeight),
                color = Color.White, fontSize = (OplusHome.LABEL_SP * icons.labelScale).sp, lineHeight = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                fontFamily = rememberColorOSFont(500), style = ColorOSTextStyle,
            )
        }
        if (editing) {
            Box(
                Modifier.offset(left + w - 11.dp, top - 7.dp).size(16.dp).clip(CircleShape)
                    .background(if (checked) Color(0xFF0A7CFF) else Color(0xCCB9BEC0))
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) { if (checked) Text("✓", color = Color.White, fontSize = 10.sp) }
            if (cell.folder) ResizeFrame(
                left, top, w, h, if (single) 14.dp else 20.dp,
                onDrag = { fw, fh ->
                    onResize(
                        1 + Math.round((fw - base) / metrics.cellW),
                        1 + Math.round((fh - base) / metrics.cellH),
                    )
                },
                onEnd = onResizeEnd,
            )
        }
    }
}

@Composable
private fun SearchContent() {
    Row(
        Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(12.dp)) {
            val w = 1.6.dp.toPx()
            drawCircle(Color.White, size.width * 0.36f, Offset(size.width * 0.42f, size.height * 0.42f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawLine(Color.White, Offset(size.width * 0.68f, size.height * 0.68f), Offset(size.width, size.height), w)
        }
        Spacer(Modifier.width(3.dp))
        Text("Search", color = Color.White, fontSize = 12.sp, fontFamily = rememberColorOSFont(500), style = ColorOSTextStyle)
    }
}

/** Screen 0 or 1. [widget] draws the clock inside the 4x3 slot of screen 0. */
@Composable
internal fun OplusWorkspacePage(
    page: Int,
    metrics: OplusMetrics,
    showNames: Boolean,
    onLongClick: (Int, Rect) -> Unit,
    widget: @Composable () -> Unit,
    editing: Boolean = false,
    selected: Set<String> = emptySet(),
    removed: Set<String> = emptySet(),
    onToggle: (String) -> Unit = {}
) {
    Box(Modifier.fillMaxSize()) {
        if (page == 0) {
            widget()
        }
        Box(Modifier.fillMaxSize()) {
            val cells = if (page == 0) Screen0 else Screen1
            val minRow = if (page == 0) 3 else 0
            // Layout shown while a corner is being dragged; committed on release.
            var preview by remember { mutableStateOf<List<Cell>?>(null) }
            var resizing by remember { mutableStateOf<String?>(null) }
            // Multi-select drag cluster state (active anchor item + finger offset)
            var multiDragAnchor by remember { mutableStateOf<String?>(null) }
            var multiDragPos by remember { mutableStateOf(Offset.Zero) }
            val activeList = (preview ?: cells).filterNot { it.label in removed }
            activeList.forEach { cell ->
                key(cell.label) {
                    var drag by remember { mutableStateOf(Offset.Zero) }
                    val isDraggingThis = drag != Offset.Zero
                    val isClusterFollower = multiDragAnchor != null &&
                        multiDragAnchor != cell.label &&
                        cell.label in selected &&
                        selected.size > 1
                    val followerIdx = if (isClusterFollower) {
                        selected.filter { it != multiDragAnchor }.indexOf(cell.label).coerceAtLeast(0)
                    } else 0
                    val animX by animateDpAsState(
                        targetValue = OplusHome.CellPadHor + metrics.cellW * cell.x,
                        animationSpec = OemTracedAnimations.folderItemMoveSpring(),
                        label = "cellX",
                    )
                    val animY by animateDpAsState(
                        targetValue = OplusHome.WorkspaceTop + metrics.cellH * cell.y,
                        animationSpec = OemTracedAnimations.folderItemMoveSpring(),
                        label = "cellY",
                    )
                    Box(
                        Modifier
                            .offset(x = animX, y = animY)
                            .size(metrics.cellW * cell.spanX, metrics.cellH * cell.spanY)
                            .zIndex(if (isDraggingThis || resizing == cell.label) 3f else if (isClusterFollower) 2f else 0f)
                            .unlockFlyIn()
                            .graphicsLayer {
                                if (isClusterFollower) {
                                    // Curved orbiting trail behind the dragged anchor item
                                    val angle = Math.toRadians(135.0 + followerIdx * 28.0)
                                    val radius = (22f + followerIdx * 8f) * density
                                    translationX = multiDragPos.x + (kotlin.math.cos(angle) * radius).toFloat()
                                    translationY = multiDragPos.y + (kotlin.math.sin(angle) * radius).toFloat()
                                    scaleX = 0.86f
                                    scaleY = 0.86f
                                    alpha = 0.92f
                                } else {
                                    translationX = drag.x
                                    translationY = drag.y
                                    val k = if (isDraggingThis) 1.08f else 1f
                                    scaleX = k; scaleY = k
                                    alpha = 1f
                                }
                            }
                            .pointerInput(editing, cell, selected) {
                                if (editing) detectDragGestures(
                                    onDragStart = {
                                        if (cell.label in selected && selected.size > 1) {
                                            multiDragAnchor = cell.label
                                            multiDragPos = Offset.Zero
                                        }
                                    },
                                    onDragCancel = {
                                        drag = Offset.Zero
                                        multiDragAnchor = null
                                        multiDragPos = Offset.Zero
                                    },
                                    onDragEnd = {
                                        val x = Math.round(cell.x + drag.x / metrics.cellW.toPx())
                                            .coerceIn(0, OplusHome.COLUMNS - cell.spanX)
                                        val y = Math.round(cell.y + drag.y / metrics.cellH.toPx())
                                            .coerceIn(minRow, OplusHome.ROWS - cell.spanY)
                                        drag = Offset.Zero
                                        multiDragAnchor = null
                                        multiDragPos = Offset.Zero
                                        dropCell(cells, cell, x, y, minRow)
                                    },
                                ) { change, amount ->
                                    change.consume()
                                    drag += amount
                                    if (multiDragAnchor == cell.label) {
                                        multiDragPos = drag
                                    }
                                }
                            },
                    ) {
                        WorkspaceItem(
                            cell, metrics, showNames, onLongClick, editing, cell.label in selected,
                            onToggle = { onToggle(cell.label) },
                            onResize = { sx, sy ->
                                resizing = cell.label
                                val next = cell.placed(
                                    spanX = sx.coerceIn(1, OplusHome.COLUMNS - cell.x),
                                    spanY = sy.coerceIn(1, OplusHome.ROWS - cell.y),
                                )
                                if (next.spanX != cell.spanX || next.spanY != cell.spanY) {
                                    reflow(cells.filterNot { it.label in removed }, next, minRow)?.let { preview = it }
                                }
                            },
                            onResizeEnd = {
                                preview?.let { cells.clear(); cells.addAll(it) }
                                preview = null
                                resizing = null
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Page dots, search pill and hotseat: fixed while the pages swipe. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OplusBottomArea(
    metrics: OplusMetrics,
    currentPage: Int,
    pageCount: Int,
    showDock: Boolean,
    onLongClick: (Int, Rect) -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.align(Alignment.TopCenter).offset(y = metrics.dotsTop).height(OplusHome.IndicatorBox)
                .unlockFlyIn()
                .then(
                    if (showDock) Modifier
                    else Modifier.clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                        .padding(horizontal = 12.dp)
                ),
            horizontalArrangement = Arrangement.spacedBy(OplusHome.DotGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pageCount) { pageIdx ->
                if (pageIdx == 0) {
                    // Home page indicator icon (cannot be deleted)
                    val active = currentPage == 0
                    val tint = if (active) OplusHome.DotOn else OplusHome.DotOff
                    Canvas(Modifier.size(10.dp)) {
                        val w = size.width
                        val h = size.height
                        val house = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.5f, h * 0.08f)
                            lineTo(w * 0.94f, h * 0.48f)
                            lineTo(w * 0.80f, h * 0.48f)
                            lineTo(w * 0.80f, h * 0.92f)
                            lineTo(w * 0.20f, h * 0.92f)
                            lineTo(w * 0.20f, h * 0.48f)
                            lineTo(w * 0.06f, h * 0.48f)
                            close()
                        }
                        drawPath(house, color = tint)
                    }
                } else {
                    Box(Modifier.size(OplusHome.Dot).clip(CircleShape)
                        .background(if (pageIdx == currentPage) OplusHome.DotOn else OplusHome.DotOff))
                }
            }
        }
        if (!showDock) return@Box
        SearchGlassPill(
            Modifier.align(Alignment.TopCenter)
                .offset(y = metrics.searchTop + 4.dp).size(96.dp, 32.dp)
                .unlockFlyIn()
                .oemOutwardPressFeedback()
        ) { SearchContent() }
        // Dock icons sit directly on the wallpaper, no plate (matches the OEM recording).
        Box(
            Modifier.fillMaxWidth().padding(horizontal = OplusHome.CellPadHor)
                .offset(y = metrics.dockTop).height(OplusHome.HotseatHeight)
        ) {
            Row(
                Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockApps.forEach { app ->
                    var bounds by remember { mutableStateOf(Rect.Zero) }
                    val id = drawableId(app.res)
                    IconArt(
                        app,
                        Modifier.size(OplusHome.IconSize * LocalIconSettings.current.sizeScale)
                            .unlockFlyIn()
                            .oemOutwardPressFeedback()
                            .onGloballyPositioned { bounds = it.boundsInRoot() }
                            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}, onLongClick = { if (id != 0) onLongClick(id, bounds) })
                    )
                }
            }
        }
    }
}
