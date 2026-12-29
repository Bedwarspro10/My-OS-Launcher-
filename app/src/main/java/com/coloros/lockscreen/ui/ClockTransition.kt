package com.coloros.lockscreen.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** Where one real clock (Lock or Home) sits and what it is drawing. */
internal class ClockAnchor {
    // Plain fields: read by the overlay while it is animating.
    var coords: LayoutCoordinates? = null
    var headerCoords: LayoutCoordinates? = null

    var attached by mutableStateOf(false)
    var glyphs by mutableStateOf<ClockGlyphs?>(null)

    val ready get() = attached && glyphs != null && coords?.isAttached == true
}

private val Regions = listOf(
    GlassRegion.HOUR_TENS, GlassRegion.HOUR_ONES, GlassRegion.MINUTE_TENS,
    GlassRegion.MINUTE_ONES, GlassRegion.TIME_SEPARATOR,
)

private fun staggerKey(region: GlassRegion) = when (region) {
    GlassRegion.HOUR_TENS -> OemTimeDigitStaggerPlan.HOUR_TENS
    GlassRegion.HOUR_ONES -> OemTimeDigitStaggerPlan.HOUR_ONES
    GlassRegion.MINUTE_TENS -> OemTimeDigitStaggerPlan.MINUTE_TENS
    GlassRegion.MINUTE_ONES -> OemTimeDigitStaggerPlan.MINUTE_ONES
    else -> OemTimeDigitStaggerPlan.TIME_SYMBOL
}

/** Affine map from [source]-local pixels to [target]-local pixels, including any scaling layers. */
private fun matrixBetween(target: LayoutCoordinates, source: LayoutCoordinates): Matrix {
    val w = source.size.width.coerceAtLeast(1).toFloat()
    val h = source.size.height.coerceAtLeast(1).toFloat()
    val o = target.localPositionOf(source, Offset.Zero)
    val x = target.localPositionOf(source, Offset(w, 0f))
    val y = target.localPositionOf(source, Offset(0f, h))
    return Matrix().apply {
        setValues(floatArrayOf((x.x - o.x) / w, (y.x - o.x) / h, o.x, (x.y - o.y) / w, (y.y - o.y) / h, o.y, 0f, 0f, 1f))
    }
}

private fun ClockAnchor.boxes(target: LayoutCoordinates): Map<GlassRegion, RectF> {
    val source = coords ?: return emptyMap()
    val glyphs = glyphs ?: return emptyMap()
    if (!target.isAttached || !source.isAttached) return emptyMap()
    if (target.findRootCoordinates() !== source.findRootCoordinates()) return emptyMap()
    val m = matrixBetween(target, source)
    return glyphs.paths.mapValues { (_, path) ->
        RectF().also { path.computeBounds(it, true); m.mapRect(it) }
    }
}

/**
 * Progress of the five time elements: 0 = Lock, 1 = Home. Response and bounce come from the OEM
 * TimeDigitStaggerPlan; the spring keeps its velocity when the direction is reversed mid-flight.
 */
internal class ClockTransition(startUnlocked: Boolean) {
    val lock = ClockAnchor()
    val home = ClockAnchor()
    var overlayCoords: LayoutCoordinates? = null

    private val springs = Regions.associateWith { Animatable(if (startUnlocked) 1f else 0f) }

    fun progress(region: GlassRegion) = springs.getValue(region).value

    fun morphing(unlocked: Boolean): Boolean {
        val target = if (unlocked) 1f else 0f
        return springs.values.any { it.isRunning || it.value != target }
    }

    suspend fun snap(unlocked: Boolean) {
        springs.values.forEach { it.snapTo(if (unlocked) 1f else 0f) }
    }

    suspend fun animate(unlocked: Boolean, lockStacked: Boolean, homeStacked: Boolean, screenDiagonal: Float) {
        val overlay = overlayCoords ?: return snap(unlocked)
        fun keyed(anchor: ClockAnchor) = anchor.boxes(overlay).entries.associate { (region, r) ->
            staggerKey(region) to androidx.compose.ui.geometry.Rect(r.left, r.top, r.right, r.bottom)
        }
        val lockBoxes = keyed(lock)
        val homeBoxes = keyed(home)
        fun kind(stacked: Boolean) =
            if (stacked) OemTimeDigitStaggerPlan.LayoutKind.V else OemTimeDigitStaggerPlan.LayoutKind.H
        val plan = OemTimeDigitStaggerPlan.compute(
            from = if (unlocked) lockBoxes else homeBoxes,
            to = if (unlocked) homeBoxes else lockBoxes,
            fromKind = kind(if (unlocked) lockStacked else homeStacked),
            toKind = kind(if (unlocked) homeStacked else lockStacked),
            isUnlock = unlocked,
            style3 = lockStacked,
            includeSymbol = !lockStacked || !homeStacked,
            screenDiagonal = screenDiagonal,
        )
        coroutineScope {
            springs.forEach { (region, animatable) ->
                val key = staggerKey(region)
                // The recording's unlock flight is slower than the stock plan and does not overshoot.
                // The plan's per-digit stagger is kept.
                val response = plan.response(key) * if (unlocked) 1.45f else 1.05f
                val omega = (2.0 * Math.PI / response).toFloat()
                launch {
                    animatable.animateTo(
                        if (unlocked) 1f else 0f,
                        spring(
                            dampingRatio = if (unlocked) 0.94f else 0.9f,
                            stiffness = omega * omega,
                            visibilityThreshold = 0.0005f,
                        ),
                    )
                }
            }
        }
    }
}

/** Contours of one glyph, resampled and normalised to the glyph's own box. */
private fun contours(path: Path): List<FloatArray> {
    val box = RectF().also { path.computeBounds(it, true) }
    val w = box.width().coerceAtLeast(1f)
    val h = box.height().coerceAtLeast(1f)
    val measure = PathMeasure(path, true)
    val out = mutableListOf<FloatArray>()
    val pos = FloatArray(2)
    do {
        val length = measure.length
        if (length > 1f) out += FloatArray(ClockMorph.POINTS * 2).also { points ->
            for (i in 0 until ClockMorph.POINTS) {
                measure.getPosTan(length * i / ClockMorph.POINTS, pos, null)
                points[2 * i] = (pos[0] - box.left) / w
                points[2 * i + 1] = (pos[1] - box.top) / h
            }
        }
    } while (measure.nextContour())
    return out
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** [shape] is clamped (no inside-out glyphs); [box] may overshoot, which gives the spring bounce. */
private fun glyphPath(
    from: Path?,
    to: Path?,
    pairs: List<ClockMorph.Pair>,
    box: RectF,
    shape: Float,
): Path {
    val exact = when {
        to == null || (shape <= 0f && from != null) -> from
        from == null || shape >= 1f -> to
        else -> null
    }
    if (exact != null) {
        val source = RectF().also { exact.computeBounds(it, true) }
        return Path(exact).apply {
            transform(Matrix().apply { setRectToRect(source, box, Matrix.ScaleToFit.FILL) })
        }
    }
    val out = Path()
    out.fillType = from!!.fillType
    for (pair in pairs) {
        for (i in 0 until pair.from.size / 2) {
            val x = box.left + box.width() * lerp(pair.from[2 * i], pair.to[2 * i], shape)
            val y = box.top + box.height() * lerp(pair.from[2 * i + 1], pair.to[2 * i + 1], shape)
            if (i == 0) out.moveTo(x, y) else out.lineTo(x, y)
        }
        out.close()
    }
    return out
}

private class Buffers {
    private var bitmaps: Array<Bitmap>? = null
    private var index = 0

    /** Two buffers, so the one being drawn on screen is never the one being painted. */
    fun next(width: Int, height: Int): Bitmap {
        var current = bitmaps
        if (current == null || current[0].width < width || current[0].height < height) {
            val w = max(width, current?.get(0)?.width ?: 0)
            val h = max(height, current?.get(0)?.height ?: 0)
            current = Array(2) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
            bitmaps = current
        }
        index = 1 - index
        return current[index].also { it.eraseColor(0) }
    }
}

private class Frame(val bitmap: Bitmap, val left: Int, val top: Int, val hasColon: Float)

/**
 * The single clock that is on screen while unlocking or locking. At 0 it is pixel-for-pixel the
 * Lock clock, at 1 the Home clock, so swapping with the real ones cannot be seen.
 */
@Composable
internal fun ClockMorphOverlay(
    transition: ClockTransition,
    visible: Boolean,
    lockSettings: ClockSettings,
    homeSettings: ClockSettings,
    lockWallpaper: Bitmap,
    homeWallpaper: Bitmap,
    wallpaperMix: () -> Float,
    date: String,
) {
    Box(Modifier.fillMaxSize().onGloballyPositioned { transition.overlayCoords = it }) {
        val overlay = transition.overlayCoords
        val from = transition.lock.glyphs
        val to = transition.home.glyphs
        if (!visible || overlay == null || from == null || to == null) return@Box

        val pairs = remember(from, to) {
            Regions.associateWith { region ->
                val a = from.paths[region]
                val b = to.paths[region]
                if (a != null && b != null) ClockMorph.pair(contours(a), contours(b)) else emptyList()
            }
        }
        val buffers = remember { Buffers() }
        val lockBoxes = transition.lock.boxes(overlay)
        val homeBoxes = transition.home.boxes(overlay)
        val mix = wallpaperMix().coerceIn(0f, 1f)
        val average = Regions.take(4).map { transition.progress(it) }.average().toFloat()

        val lockGlass = if (lockSettings.textured && Build.VERSION.SDK_INT >= 33) 1f else 0f
        val homeGlass = if (homeSettings.textured && Build.VERSION.SDK_INT >= 33) 1f else 0f
        val glass = lerp(lockGlass, homeGlass, average.coerceIn(0f, 1f))

        val paths = linkedMapOf<GlassRegion, Pair<Path, Float>>()
        val union = RectF()
        for (region in Regions) {
            val a = lockBoxes[region]
            val b = homeBoxes[region]
            if (a == null && b == null) continue
            val t = transition.progress(region)
            val start = a ?: b!!
            val end = b ?: a!!
            val box = RectF(
                lerp(start.left, end.left, t), lerp(start.top, end.top, t),
                lerp(start.right, end.right, t), lerp(start.bottom, end.bottom, t),
            )
            // A separator that exists on one side only fades; the digits are always opaque.
            val alpha = when {
                a == null -> t.coerceIn(0f, 1f)
                b == null -> 1f - t.coerceIn(0f, 1f)
                else -> 1f
            }
            paths[region] = glyphPath(from.paths[region], to.paths[region], pairs.getValue(region), box, t.coerceIn(0f, 1f)) to alpha
            union.union(box)
        }
        if (union.isEmpty) return@Box

        val pad = max(union.width(), union.height()) * 0.04f + 16f
        union.inset(-pad, -pad)
        val left = floor(union.left).toInt()
        val top = floor(union.top).toInt()
        val bitmap = buffers.next(ceil(union.width()).toInt() + 1, ceil(union.height()).toInt() + 1)
        val colon = lerp(
            if (from.paths.containsKey(GlassRegion.TIME_SEPARATOR)) 1f else 0f,
            if (to.paths.containsKey(GlassRegion.TIME_SEPARATOR)) 1f else 0f,
            average.coerceIn(0f, 1f),
        )
        val frame = Frame(bitmap, left, top, colon)

        fun paintClock(target: Bitmap, colorFor: (GlassRegion) -> Int) {
            val canvas = AndroidCanvas(target)
            canvas.translate(-left.toFloat(), -top.toFloat())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paths.forEach { (region, entry) ->
                paint.color = colorFor(region)
                paint.alpha = (entry.second * 255).roundToInt()
                canvas.drawPath(entry.first, paint)
            }
        }

        val density = LocalDensity.current
        val placement = Modifier
            .offset { IntOffset(frame.left, frame.top) }
            .wrapContentSize(androidx.compose.ui.Alignment.TopStart, unbounded = true)
            .size(with(density) { bitmap.width.toDp() }, with(density) { bitmap.height.toDp() })

        if (glass > 0f && Build.VERSION.SDK_INT >= 33) {
            paintClock(bitmap) { it.grayCode }
            GlassMorphLayer(
                frame = frame,
                mix = mix,
                lockWallpaper = lockWallpaper,
                homeWallpaper = homeWallpaper,
                lockTint = lockSettings.shownTint,
                homeTint = homeSettings.shownTint,
                screenW = overlay.size.width,
                screenH = overlay.size.height,
                alpha = glass,
                modifier = placement,
            )
        }
        if (glass < 1f) {
            val solid = remember { Buffers() }.next(bitmap.width, bitmap.height)
            val color = androidx.core.graphics.ColorUtils.blendARGB(
                lockSettings.shownTint ?: AndroidColor.WHITE,
                homeSettings.shownTint ?: AndroidColor.WHITE,
                average.coerceIn(0f, 1f),
            )
            paintClock(solid) { color }
            Box(
                placement
                    .graphicsLayer { alpha = 1f - glass }
                    .drawBehind { drawIntoCanvas { it.nativeCanvas.drawBitmap(solid, 0f, 0f, null) } }
            )
        }

        MorphHeader(transition, overlay, date, lockSettings.header, homeSettings.header, average)
    }
}

/** Date/weather row: travels with the clock. */
@Composable
private fun MorphHeader(
    transition: ClockTransition,
    overlay: LayoutCoordinates,
    date: String,
    lockHeader: HeaderWidget,
    homeHeader: HeaderWidget,
    progress: Float,
) {
    fun rect(c: LayoutCoordinates?): RectF? {
        if (c == null || !c.isAttached) return null
        val r = RectF(0f, 0f, c.size.width.toFloat(), c.size.height.toFloat())
        matrixBetween(overlay, c).mapRect(r)
        return r
    }
    val a = rect(transition.lock.headerCoords) ?: return
    val b = rect(transition.home.headerCoords) ?: return
    val t = progress.coerceIn(0f, 1f)

    @Composable
    fun draw(source: RectF, widget: HeaderWidget, amount: Float) {
        val scale = lerp(a.height(), b.height(), progress) / source.height().coerceAtLeast(1f)
        val cx = lerp(a.centerX(), b.centerX(), progress)
        val cy = lerp(a.centerY(), b.centerY(), progress)
        var own by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        Box(
            Modifier
                .wrapContentSize(androidx.compose.ui.Alignment.TopStart, unbounded = true)
                .onGloballyPositioned { own = it.size }
                .graphicsLayer {
                    val fit = if (own.height > 0) source.height() / own.height else 1f
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale * fit
                    scaleY = scale * fit
                    translationX = cx - own.width * scaleX / 2f
                    translationY = cy - own.height * scaleY / 2f
                    this.alpha = if (own.height > 0) amount else 0f
                }
        ) { ClockHeader(date, widget) }
    }
    if (lockHeader == homeHeader) {
        draw(if (t < 0.5f) a else b, lockHeader, 1f)
    } else {
        draw(a, lockHeader, 1f - t)
        draw(b, homeHeader, t)
    }
}

/** Same OEM shader as the real clocks, with Lock as the "From" wallpaper and Home as the "To" one. */
@RequiresApi(33)
@Composable
private fun GlassMorphLayer(
    frame: Frame,
    mix: Float,
    lockWallpaper: Bitmap,
    homeWallpaper: Bitmap,
    lockTint: Int?,
    homeTint: Int?,
    screenW: Int,
    screenH: Int,
    alpha: Float,
    modifier: Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val shader = remember {
        RuntimeShader(loadGlassShaderSource(context)).also { OppoGlassUniforms.applyStatic(it, true) }
    }
    val blur = remember { RenderEffect.createBlurEffect(10f, 10f, Shader.TileMode.CLAMP) }

    fun wallpaper(bitmap: Bitmap) =
        BitmapShader(bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
            val scale = max(screenW.toFloat() / bitmap.width, screenH.toFloat() / bitmap.height)
            setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate(
                    (screenW - bitmap.width * scale) / 2f - frame.left,
                    (screenH - bitmap.height * scale) / 2f - frame.top,
                )
            })
            setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        }

    fun mask(tint: Int?) = if (tint != null) (tint and 0x00FFFFFF) or (0x8C shl 24) else 0
    val from = mask(lockTint)
    val to = mask(homeTint)
    // Transparent side borrows the other side's RGB, so a tint fades in without going through black.
    val color = androidx.core.graphics.ColorUtils.blendARGB(
        if (lockTint == null) to and 0x00FFFFFF else from,
        if (homeTint == null) from and 0x00FFFFFF else to,
        mix,
    )
    OppoGlassUniforms.applyDynamic(
        shader, frame.bitmap.width.toFloat(), frame.bitmap.height.toFloat(),
        screenW.toFloat(), screenH.toFloat(), frame.hasColon > 0.5f,
        { GlassBlend.fromWallpaperBlendInt(AndroidColor.WHITE, false) }, { color },
    )
    shader.setFloatUniform("u_StateMix", mix)
    shader.setFloatUniform("u_HasColonMix", frame.hasColon)
    shader.setInputShader("u_ClockTex", BitmapShader(frame.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
    shader.setInputShader("formWallpaperTexture", wallpaper(lockWallpaper))
    shader.setInputShader("toWallpaperTexture", wallpaper(homeWallpaper))
    // createRuntimeShaderEffect copies the uniforms, so a new effect is made for every frame.
    val effect = RenderEffect.createChainEffect(
        RenderEffect.createRuntimeShaderEffect(shader, "u_BlurClockTex"), blur,
    ).asComposeRenderEffect()

    Box(
        modifier
            .graphicsLayer {
                this.alpha = alpha
                renderEffect = effect
                clip = false
            }
            .drawBehind { drawIntoCanvas { it.nativeCanvas.drawBitmap(frame.bitmap, 0f, 0f, null) } }
    )
}
