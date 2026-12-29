package com.coloros.lockscreen.ui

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

private class Cell(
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

private val Screen0 = mutableStateListOf(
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

private val Screen1 = mutableStateListOf(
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
    Column(
        Modifier.fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, null) { closing = true }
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
        LauncherGlass(
            Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(340.dp)
                .clickable(remember { MutableInteractionSource() }, null) {},
            RoundedCornerShape(30.dp), // Exact dimen: folder_content_background_radius = 30dp
            tint = Color.White.copy(alpha = 0.18f),
            stroked = true,
        ) {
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
            .combinedClickable(onClick = onClick, onLongClick = { if (id != 0) onLongClick(id, bounds) }))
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
                        Column(Modifier.weight(1f).clickable { open() }, horizontalAlignment = Alignment.CenterHorizontally) {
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

/** Drop [from] on a cell: empty moves it, an app makes a folder, a folder takes it in. */
private fun dropCell(cells: MutableList<Cell>, from: Cell, x: Int, y: Int) {
    if (x == from.x && y == from.y) return
    val target = cells.firstOrNull { it.x == x && it.y == y }
    cells.remove(from)
    when {
        target == null -> cells.add(Cell(x, y, from.label, from.apps, from.folder))
        from.folder -> {
            cells.remove(target)
            cells.add(Cell(x, y, from.label, from.apps, true))
            cells.add(Cell(from.x, from.y, target.label, target.apps, target.folder))
        }
        else -> {
            cells.remove(target)
            cells.add(Cell(x, y, if (target.folder) target.label else "Folder", target.apps + from.apps, true))
        }
    }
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

// ------------------------------------------------------------ unlock entrance
/** 0 = just unlocked, 1 = settled. Read only inside graphicsLayer. */
internal val LocalHomeEnter = staticCompositionLocalOf<() -> Float> { { 1f } }

/** Apps zoom in from slightly larger. The clock is deliberately left out. */
@Composable
private fun Modifier.homeEntrance(): Modifier {
    val enter = LocalHomeEnter.current
    return graphicsLayer {
        val p = enter()
        val s = 1f + 0.28f * (1f - p)
        scaleX = s
        scaleY = s
        alpha = (p * 1.4f).coerceIn(0f, 1f)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkspaceIcon(
    cell: Cell, showName: Boolean, onLongClick: (Int, Rect) -> Unit,
    editing: Boolean, checked: Boolean, onToggle: () -> Unit
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val iconId = if (cell.folder) 0 else drawableId(cell.apps.first().res)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(OplusHome.IconPadTop))
        val icons = LocalIconSettings.current
        val touch = Modifier
            .size(OplusHome.IconSize * icons.sizeScale)
            .oemOutwardPressFeedback()
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            // Simulator: a tap deliberately opens nothing.
            .combinedClickable(
                onClick = { if (editing) onToggle() else if (cell.folder) openedFolder = cell },
                onLongClick = { if (iconId != 0 && !editing) onLongClick(iconId, bounds) })
        if (cell.folder) {
            LauncherGlass(touch, IconShape, OplusHome.FolderTint, stroked = true) {
                val n = OplusHome.FOLDER_PREVIEW
                val mini = (OplusHome.IconSize * icons.sizeScale - OplusHome.FolderPad * 2 - OplusHome.FolderGap * (n - 1)) / n
                Column(Modifier.padding(OplusHome.FolderPad), verticalArrangement = Arrangement.spacedBy(OplusHome.FolderGap)) {
                    cell.apps.take(n * n).chunked(n).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(OplusHome.FolderGap)) {
                            row.forEach { IconArt(it, Modifier.size(mini)) }
                        }
                    }
                }
            }
        } else {
            IconArt(cell.apps.first(), touch)
        }
        if (showName) {
            Spacer(Modifier.height(OplusHome.IconLabelGap))
            Text(
                cell.label, Modifier.height(OplusHome.LabelHeight), color = Color.White,
                fontSize = (OplusHome.LABEL_SP * icons.labelScale).sp, lineHeight = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                fontFamily = rememberColorOSFont(500), style = ColorOSTextStyle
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

@Composable
private fun WorkspaceIconFolderBody(cell: Cell, touch: Modifier, showName: Boolean, icons: IconSettings, onResizeToggle: () -> Unit, editing: Boolean) {
    if (cell.spanX >= 2 && cell.spanY >= 2) {
        // Exact Big Folder 2x2 UI (`big_folder_bg_radius = 28dp`, `big_folder_content_padding = 6dp`)
        Box(touch) {
            LauncherGlass(
                Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 4.dp),
                RoundedCornerShape(28.dp),
                OplusHome.FolderTint,
                stroked = true,
            ) {
                Column(
                    Modifier.fillMaxSize().padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    cell.apps.take(9).chunked(3).forEach { row ->
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { miniApp ->
                                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                    IconArt(miniApp, Modifier.size(34.dp * icons.sizeScale))
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            if (editing) {
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC0A7CFF))
                        .clickable { onResizeToggle() }
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) { Text("Shrink", color = Color.White, fontSize = 10.sp) }
            }
        }
    } else {
        // Exact 1x1 Folder UI (`folder_bg_radius = 20dp`, `folder_preview_padding = 7dp`, `folder_preview_sub_icon_gap = 3dp`)
        Box(touch) {
            LauncherGlass(Modifier.fillMaxSize(), RoundedCornerShape(20.dp), OplusHome.FolderTint, stroked = true) {
                val n = OplusHome.FOLDER_PREVIEW
                val mini = (OplusHome.IconSize * icons.sizeScale - OplusHome.FolderPad * 2 - OplusHome.FolderGap * (n - 1)) / n
                Column(Modifier.padding(OplusHome.FolderPad), verticalArrangement = Arrangement.spacedBy(OplusHome.FolderGap)) {
                    cell.apps.take(n * n).chunked(n).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(OplusHome.FolderGap)) {
                            row.forEach { IconArt(it, Modifier.size(mini)) }
                        }
                    }
                }
            }
            if (editing) {
                Box(
                    Modifier.align(Alignment.BottomCenter)
                        .offset(y = 8.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC0A7CFF))
                        .clickable { onResizeToggle() }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) { Text("2×2", color = Color.White, fontSize = 9.sp) }
            }
        }
    }
    if (showName) {
        Spacer(Modifier.height(OplusHome.IconLabelGap))
        Text(
            cell.label, Modifier.height(OplusHome.LabelHeight), color = Color.White,
            fontSize = (OplusHome.LABEL_SP * icons.labelScale).sp, lineHeight = 13.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            fontFamily = rememberColorOSFont(500), style = ColorOSTextStyle,
        )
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
        Box(Modifier.fillMaxSize().homeEntrance()) {
            val cells = if (page == 0) Screen0 else Screen1
            val icons = LocalIconSettings.current
            cells.filterNot { it.label in removed }.forEachIndexed { idx, cell ->
                androidx.compose.runtime.key(cell.label) {
                    var drag by remember { mutableStateOf(Offset.Zero) }
                    val animX by androidx.compose.animation.core.animateDpAsState(
                        targetValue = OplusHome.CellPadHor + metrics.cellW * cell.x,
                        animationSpec = OemTracedAnimations.folderItemMoveSpring(),
                        label = "cellX",
                    )
                    val animY by androidx.compose.animation.core.animateDpAsState(
                        targetValue = OplusHome.WorkspaceTop + metrics.cellH * cell.y,
                        animationSpec = OemTracedAnimations.folderItemMoveSpring(),
                        label = "cellY",
                    )
                    val animW by androidx.compose.animation.core.animateDpAsState(
                        targetValue = metrics.cellW * cell.spanX,
                        animationSpec = OemTracedAnimations.folderExpandSpring(),
                        label = "cellW",
                    )
                    val animH by androidx.compose.animation.core.animateDpAsState(
                        targetValue = metrics.cellH * cell.spanY,
                        animationSpec = OemTracedAnimations.folderExpandSpring(),
                        label = "cellH",
                    )
                    Box(
                        Modifier
                            .offset(x = animX, y = animY)
                            .size(animW, animH)
                            .zIndex(if (drag != Offset.Zero) 2f else if (cell.spanX >= 2) 0.5f else 0f)
                            .graphicsLayer {
                                translationX = drag.x
                                translationY = drag.y
                                val k = if (drag != Offset.Zero) 1.08f else 1f
                                scaleX = k; scaleY = k
                            }
                            .pointerInput(editing, cell.spanX, cell.spanY) {
                                if (editing) detectDragGestures(
                                    onDragCancel = { drag = Offset.Zero },
                                    onDragEnd = {
                                        val maxCol = (4 - cell.spanX).coerceAtLeast(0)
                                        val maxRow = (6 - cell.spanY).coerceAtLeast(0)
                                        val x = Math.round(cell.x + drag.x / (size.width / cell.spanX.coerceAtLeast(1))).coerceIn(0, maxCol)
                                        val y = Math.round(cell.y + drag.y / (size.height / cell.spanY.coerceAtLeast(1))).coerceIn(if (page == 0) 3 else 0, maxRow)
                                        drag = Offset.Zero
                                        dropCell(cells, cell, x, y)
                                    },
                                ) { change, amount -> change.consume(); drag += amount }
                            },
                    ) {
                        val checked = cell.label in selected
                        if (cell.folder && cell.spanX >= 2) {
                            Column(
                                Modifier.fillMaxSize().clickable { if (editing) onToggle(cell.label) else openedFolder = cell },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                WorkspaceIconFolderBody(
                                    cell = cell,
                                    touch = Modifier.fillMaxWidth().weight(1f),
                                    showName = showNames,
                                    icons = icons,
                                    editing = editing,
                                    onResizeToggle = {
                                        val i = cells.indexOf(cell)
                                        if (i >= 0) cells[i] = Cell(cell.x, cell.y, cell.label, cell.apps, true, 1, 1)
                                    },
                                )
                            }
                        } else {
                            WorkspaceIcon(cell, showNames, onLongClick, editing, checked) { onToggle(cell.label) }
                            if (editing && cell.folder) {
                                Box(
                                    Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xCC0A7CFF))
                                        .clickable {
                                            val i = cells.indexOf(cell)
                                            if (i >= 0) {
                                                val targetX = cell.x.coerceAtMost(2)
                                                val targetY = cell.y.coerceAtMost(4)
                                                cells[i] = Cell(targetX, targetY, cell.label, cell.apps, true, 2, 2)
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) { Text("2×2", color = Color.White, fontSize = 9.sp) }
                            }
                        }
                        if (editing) Box(
                            Modifier.align(Alignment.TopEnd).padding(end = 10.dp).size(18.dp).clip(CircleShape)
                                .background(if (checked) Color(0xFF0A7CFF) else Color(0xCCB9BEC0)),
                            contentAlignment = Alignment.Center,
                        ) { if (checked) Text("✓", color = Color.White, fontSize = 11.sp) }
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
    Box(Modifier.fillMaxSize().homeEntrance()) {
        Row(
            Modifier.align(Alignment.TopCenter).offset(y = metrics.dotsTop).height(OplusHome.IndicatorBox)
                .then(
                    if (showDock) Modifier
                    else Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 14.dp)
                ),
            horizontalArrangement = Arrangement.spacedBy(OplusHome.DotGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pageCount) {
                Box(Modifier.size(OplusHome.Dot).clip(CircleShape)
                    .background(if (it == currentPage) OplusHome.DotOn else OplusHome.DotOff))
            }
        }
        if (!showDock) return@Box
        LauncherGlass(
            Modifier.align(Alignment.TopCenter)
                .offset(y = metrics.searchTop + 4.dp).size(96.dp, 32.dp)
                .oemOutwardPressFeedback(),
            CircleShape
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
                            .oemOutwardPressFeedback()
                            .onGloballyPositioned { bounds = it.boundsInRoot() }
                            .combinedClickable(onClick = {}, onLongClick = { if (id != 0) onLongClick(id, bounds) })
                    )
                }
            }
        }
    }
}
