package com.android.launcher3.glass

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * App-owned bridge for the ColorOS launcher material surfaces.
 *
 * The OEM Launcher calls privileged BlurBaseFactory / OplusBlurProperties APIs which are not
 * available to a normal launcher running on non-Oplus firmware. This view keeps the source
 * profiles and reproduces their visible stack using a wallpaper snapshot, a downsampled blur,
 * material colour processing, and the OEM-derived edge/shadow values.
 *
 * Source facts retained in the profiles:
 * - all-apps search: AllAppsBlurUtils.setBlurProgress(), 150 px maximum, MIRROR tile mode,
 *   local_blur_mix_color_btn=#1AFFFFFF and local_blur_blend_color_btn=#1A646464.
 * - folder scenes: LauncherMaterialEffectUtils.BlurServiceEffectType + OplusPreviewBackground.
 *   Folder service scene IDs: 1=big, 2=small, 15=1x2, 16=2x1. The profile floats below are
 *   the OEM stroke/inner-shadow shader parameters, not blur radii.
 * - folder BlurTransitionDrawable receives blend mode 2 (OVERLAY) plus the Wallpaper/theme pair
 *   from BlurUtils.getBlurColorParams().
 *
 * The private Oplus blur service itself is deliberately not called from this app-side fallback.
 */
class OemLauncherGlassSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
    private val profile: Profile = Profile.APP_SEARCH,
) : View(context, attrs, defStyleAttr) {

    enum class Profile {
        APP_SEARCH,
        COLOR_FILTER_MAIN,
        FOLDER_SMALL,
        FOLDER_BIG,
        FOLDER_1X2,
        FOLDER_2X1,
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shapePath = Path()
    private val bounds = RectF()
    private val srcRect = Rect()
    private val dstRect = Rect()
    private var blurredBackdrop: Bitmap? = null
    private var backdropScale = BACKDROP_DOWNSAMPLE.toFloat()
    private var backdropOriginX = 0
    private var backdropOriginY = 0
    private var hasExplicitBackdropRequest = false
    private var progress = 1f
    private var cornerRadiusPx = 24f * resources.displayMetrics.density
    private val density = resources.displayMetrics.density

    init {
        isClickable = false
        isFocusable = false
        setWillNotDraw(false)
        when (profile) {
            Profile.APP_SEARCH -> cornerRadiusPx = 26f * density
            Profile.COLOR_FILTER_MAIN -> cornerRadiusPx = 26f * density
            Profile.FOLDER_SMALL -> cornerRadiusPx = 16f * density
            Profile.FOLDER_BIG, Profile.FOLDER_1X2, Profile.FOLDER_2X1 -> cornerRadiusPx = 30f * density
        }
    }

    fun setCornerRadiusDp(radiusDp: Float) {
        cornerRadiusPx = radiusDp.coerceAtLeast(0f) * density
        invalidate()
    }

    /** Same 0..1 progress contract used by AllAppsBlurUtils.setBlurProgress(). */
    fun setBlurProgress(value: Float) {
        progress = value.coerceIn(0f, 1f)
        invalidate()
    }

    fun refreshBackdrop() {
        val radius = blurRadiusForProfile()
        LauncherGlassBackdropRepository.load(context, radius) { result ->
            applyBackdrop(result)
        }
    }

    /**
     * Capture the current launcher hierarchy before an overlay is made visible, then blur that
     * snapshot. This more closely matches the OEM live surface blur than wallpaper-only blur.
     * `shareWith` allows the drawer search and colour-filter surfaces to reuse one capture.
     */
    fun refreshBackdropFrom(sourceView: View, shareWith: OemLauncherGlassSurfaceView? = null) {
        val width = sourceView.width
        val height = sourceView.height
        if (width <= 0 || height <= 0) {
            refreshBackdrop()
            shareWith?.refreshBackdrop()
            return
        }
        hasExplicitBackdropRequest = true
        val snapshot = runCatching {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                sourceView.draw(Canvas(bitmap))
            }
        }.getOrNull()
        if (snapshot == null) {
            refreshBackdrop()
            shareWith?.refreshBackdrop()
            return
        }
        val origin = IntArray(2)
        sourceView.getLocationOnScreen(origin)
        LauncherGlassBackdropRepository.loadFromBitmap(
            snapshot,
            blurRadiusForProfile(),
            origin[0],
            origin[1]
        ) { result ->
            applyBackdrop(result)
            shareWith?.applySharedBackdrop(result)
        }
    }

    private fun blurRadiusForProfile(): Int = when (profile) {
        Profile.APP_SEARCH, Profile.COLOR_FILTER_MAIN -> SEARCH_BLUR_RADIUS_PX
        else -> FOLDER_BLUR_RADIUS_FALLBACK_PX
    }

    private fun applyBackdrop(result: LauncherBlurredBackdrop?) {
        blurredBackdrop = result?.bitmap
        backdropScale = result?.scale ?: BACKDROP_DOWNSAMPLE.toFloat()
        backdropOriginX = result?.originX ?: 0
        backdropOriginY = result?.originY ?: 0
        invalidate()
    }

    private fun applySharedBackdrop(result: LauncherBlurredBackdrop?) {
        hasExplicitBackdropRequest = true
        applyBackdrop(result)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!hasExplicitBackdropRequest && blurredBackdrop == null) refreshBackdrop()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        bounds.set(0f, 0f, width.toFloat(), height.toFloat())
        shapePath.reset()
        shapePath.addRoundRect(bounds, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

        val save = canvas.save()
        canvas.clipPath(shapePath)
        drawBackdropCrop(canvas)
        drawMaterialFinish(canvas)
        drawEdgeAndShadow(canvas)
        canvas.restoreToCount(save)
    }

    private fun drawBackdropCrop(canvas: Canvas) {
        val bitmap = blurredBackdrop
        if (bitmap == null || bitmap.isRecycled) {
            paint.colorFilter = null
            canvas.drawColor(fallbackColor())
            return
        }

        val location = IntArray(2)
        getLocationOnScreen(location)
        val sx = ((location[0] - backdropOriginX) / backdropScale).roundToInt()
        val sy = ((location[1] - backdropOriginY) / backdropScale).roundToInt()
        val sw = max(1, (width / backdropScale).roundToInt())
        val sh = max(1, (height / backdropScale).roundToInt())
        val left = sx.coerceIn(0, bitmap.width - 1)
        val top = sy.coerceIn(0, bitmap.height - 1)
        val right = (sx + sw).coerceIn(left + 1, bitmap.width)
        val bottom = (sy + sh).coerceIn(top + 1, bitmap.height)
        srcRect.set(left, top, right, bottom)
        dstRect.set(0, 0, width, height)

        paint.colorFilter = materialColorFilter()
        canvas.drawBitmap(bitmap, srcRect, dstRect, paint)
        paint.colorFilter = null
    }

    private fun materialColorFilter(): android.graphics.ColorFilter? {
        return when (profile) {
            Profile.APP_SEARCH, Profile.COLOR_FILTER_MAIN -> {
                val blurRadius = SEARCH_BLUR_RADIUS_PX * progress
                val atEndpoint = progress == 0f || progress == 1f
                val nearEndpoint = progress < 0.1f || progress > 0.9f
                val useBothFilters = atEndpoint || (nearEndpoint && blurRadius >= 10f)
                val useMixOnly = !atEndpoint && !nearEndpoint && blurRadius >= 30f
                if (!useBothFilters && !useMixOnly) return null

                val alpha = (15f * progress).roundToInt().coerceIn(0, 15)
                if (alpha == 0) return null
                val mix = Color.argb(alpha, 255, 255, 255)
                if (Build.VERSION.SDK_INT >= 29) {
                    // Pass 1: LUMINOSITY mix layer (Pass 2 COLOR_DODGE applied in drawMaterialFinish).
                    BlendModeColorFilter(mix, BlendMode.LUMINOSITY)
                } else {
                    PorterDuffColorFilter(mix, PorterDuff.Mode.SRC_ATOP)
                }
            }
            else -> {
                val pair = folderColors()
                if (Build.VERSION.SDK_INT >= 29) {
                    // Pass 1: OVERLAY blend layer (Pass 2 OVERLAY mix applied in drawMaterialFinish).
                    BlendModeColorFilter(pair.first, BlendMode.OVERLAY)
                } else {
                    PorterDuffColorFilter(Color.argb(70, 82, 99, 102), PorterDuff.Mode.SRC_ATOP)
                }
            }
        }
    }

    private fun drawMaterialFinish(canvas: Canvas) {
        if (profile == Profile.APP_SEARCH || profile == Profile.COLOR_FILTER_MAIN) {
            val blurRadius = SEARCH_BLUR_RADIUS_PX * progress
            val atEndpoint = progress == 0f || progress == 1f
            val nearEndpoint = progress < 0.1f || progress > 0.9f
            val useBothFilters = atEndpoint || (nearEndpoint && blurRadius >= 10f)
            val alpha = (15f * progress).roundToInt().coerceIn(0, 15)
            if (Build.VERSION.SDK_INT >= 29 && useBothFilters && alpha > 0) {
                // Pass 2: Oplus COLOR_DODGE blend layer (#1A646464 scaled by progress).
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alpha, 100, 100, 100)
                    blendMode = BlendMode.COLOR_DODGE
                }
                canvas.drawRoundRect(bounds, cornerRadiusPx, cornerRadiusPx, p)
            }
            return
        }
        val pair = folderColors()
        if (Build.VERSION.SDK_INT >= 29) {
            if (Color.alpha(pair.second) > 0) {
                // Pass 2: Oplus OVERLAY mix layer from BlurUtils.getBlurColorParams().
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = pair.second
                    blendMode = BlendMode.OVERLAY
                }
                canvas.drawRoundRect(bounds, cornerRadiusPx, cornerRadiusPx, p)
            }
        } else {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pair.first; alpha = 72 }
            canvas.drawRoundRect(bounds, cornerRadiusPx, cornerRadiusPx, p)
        }
    }

    private fun drawEdgeAndShadow(canvas: Canvas) {
        // HighlightStrokeSearchBgView and BackgroundContainerView both expose setStrokeAlpha(),
        // but the decompiled method bodies are empty. Do not invent a permanent search/button rim.
        val params = profile.folderEffectParams() ?: return
        val alpha = (params.nearAlpha * progress).coerceIn(0f, 1f)
        val farAlpha = (params.farAlpha * progress).coerceIn(0f, 1f)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(0.8f * density, min(params.nearSolid, params.farSolid) * 0.38f * density)
            shader = LinearGradient(
                0f, bounds.top, 0f, bounds.bottom,
                Color.argb((alpha * 255).roundToInt(), 255, 255, 255),
                Color.argb((farAlpha * 255).roundToInt(), 255, 255, 255),
                Shader.TileMode.CLAMP,
            )
        }
        val inset = line.strokeWidth * 0.55f
        val edgeRect = RectF(bounds).apply { inset(inset, inset) }
        canvas.drawRoundRect(edgeRect, max(0f, cornerRadiusPx - inset), max(0f, cornerRadiusPx - inset), line)

        // Inner-shadow shader values remain source-backed. Distances are scaled for this Canvas
        // fallback because the OEM shader consumes them in its own normalized material space.
        val shadowHeight = max(1f, params.shadowRange * 0.12f * density)
        val shadowOffset = params.shadowOffsetY * 0.06f * density
        val shadowAlpha = (params.shadowMaxAlpha * progress * 255f).roundToInt().coerceIn(0, 255)
        if (shadowAlpha > 0) {
            val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, bounds.top + shadowOffset,
                    0f, bounds.top + shadowOffset + shadowHeight,
                    Color.argb(shadowAlpha, 255, 255, 255),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(bounds, cornerRadiusPx, cornerRadiusPx, shadow)
        }
    }

    private fun folderColors(): Pair<Int, Int> {
        val night = (resources.configuration.uiMode and 0x30) == 0x20
        val bright = LauncherGlassBackdropRepository.isWallpaperBright(context)
        // BlurUtils.BlurMaterialColor; constructor stores (mix, blend), while getBlurColorParams
        // returns (blend, mix).
        val blend = if (!night && bright) Color.parseColor("#1A000000") else Color.parseColor("#66526366")
        val mix = if (!night && bright) Color.TRANSPARENT else Color.parseColor("#FF333333")
        return blend to mix
    }

    private fun fallbackColor(): Int = when (profile) {
        Profile.APP_SEARCH, Profile.COLOR_FILTER_MAIN -> Color.argb(24, 255, 255, 255)
        else -> Color.argb(90, 82, 99, 102)
    }

    private fun Profile.folderEffectParams(): FolderEffectParams? = when (this) {
        Profile.FOLDER_SMALL -> FolderEffectParams(2.5f, 2.0f, 2.0f, 0.30f, 0.40f, 0.30f, 0.30f, 0.10f, 20f, 75f)
        Profile.FOLDER_BIG -> FolderEffectParams(2.0f, 2.0f, 2.0f, 0.30f, 0.40f, 0.30f, 0.25f, 0.10f, 40f, 120f)
        Profile.FOLDER_1X2 -> FolderEffectParams(2.0f, 2.0f, 2.0f, 0.20f, 0.40f, 0.30f, 0.20f, 0.10f, 40f, 176f)
        Profile.FOLDER_2X1 -> FolderEffectParams(2.0f, 2.0f, 2.0f, 0.30f, 0.40f, 0.40f, 0.40f, 0.10f, 40f, 60f)
        else -> null
    }

    private data class FolderEffectParams(
        val nearSolid: Float,
        val farSolid: Float,
        val farFade: Float,
        val nearAlpha: Float,
        val farAlpha: Float,
        val transverseNearFade: Float,
        val transverseFarFade: Float,
        val shadowMaxAlpha: Float,
        val shadowRange: Float,
        val shadowOffsetY: Float,
    )

    companion object {
        private const val SEARCH_BLUR_RADIUS_PX = 150
        // Oplus folder blur uses a private backend. The decompiled properties class logs a
        // fixed 120 base token, but its native units are not equivalent to RenderEffect sigma;
        // 120px here is an explicit app-side visual approximation, not a claimed 1:1 conversion.
        private const val FOLDER_BLUR_RADIUS_FALLBACK_PX = 120
        private const val BACKDROP_DOWNSAMPLE = 4
    }
}

private data class LauncherBlurredBackdrop(
    val bitmap: Bitmap,
    val scale: Float,
    val originX: Int = 0,
    val originY: Int = 0,
)

/** Shared wallpaper capture/blur cache for search, colour-filter and folder glass surfaces. */
private object LauncherGlassBackdropRepository {
    private const val DOWNSAMPLE = 4
    private val lock = Any()
    private val cache = ConcurrentHashMap<String, LauncherBlurredBackdrop>()
    private val pending = HashMap<String, MutableList<(LauncherBlurredBackdrop?) -> Unit>>()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun load(context: Context, blurRadiusPx: Int, callback: (LauncherBlurredBackdrop?) -> Unit) {
        val metrics = context.resources.displayMetrics
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        val key = "$width:$height:$blurRadiusPx"
        cache[key]?.let { callback(it); return }
        var startWorker = false
        synchronized(lock) {
            cache[key]?.let { callback(it); return }
            val callbacks = pending[key]
            if (callbacks != null) callbacks.add(callback)
            else {
                pending[key] = mutableListOf(callback)
                startWorker = true
            }
        }
        if (!startWorker) return
        Thread({
            val result = runCatching { build(context.applicationContext, width, height, blurRadiusPx) }.getOrNull()
            val callbacks = synchronized(lock) {
                if (result != null) cache[key] = result
                pending.remove(key).orEmpty()
            }
            mainHandler.post { callbacks.forEach { it(result) } }
        }, "LauncherGlassBackdrop").start()
    }

    fun loadFromBitmap(
        source: Bitmap,
        blurRadiusPx: Int,
        originX: Int,
        originY: Int,
        callback: (LauncherBlurredBackdrop?) -> Unit,
    ) {
        Thread({
            val result = runCatching {
                buildFromBitmap(source, blurRadiusPx, originX, originY)
            }.getOrNull()
            mainHandler.post { callback(result) }
        }, "LauncherGlassSnapshotBlur").start()
    }

    fun isWallpaperBright(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 27) return false
        return runCatching {
        val colors = WallpaperManager.getInstance(context.applicationContext)
            .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        val color = colors?.primaryColor?.toArgb() ?: return@runCatching false
        val r = Color.red(color) / 255f
        val g = Color.green(color) / 255f
        val b = Color.blue(color) / 255f
        0.2126f * r + 0.7152f * g + 0.0722f * b > 0.58f
        }.getOrDefault(false)
    }

    private fun buildFromBitmap(
        source: Bitmap,
        radiusPx: Int,
        originX: Int,
        originY: Int,
    ): LauncherBlurredBackdrop {
        val smallW = max(1, (source.width + DOWNSAMPLE - 1) / DOWNSAMPLE)
        val smallH = max(1, (source.height + DOWNSAMPLE - 1) / DOWNSAMPLE)
        val small = try {
            Bitmap.createScaledBitmap(source, smallW, smallH, true)
        } finally {
            source.recycle()
        }
        val pixels = IntArray(smallW * smallH)
        small.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        small.recycle()
        boxGaussianBlur(pixels, smallW, smallH, radiusPx.toFloat() / DOWNSAMPLE)
        val blurred = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
        blurred.setPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        return LauncherBlurredBackdrop(blurred, DOWNSAMPLE.toFloat(), originX, originY)
    }

    private fun build(context: Context, screenWidth: Int, screenHeight: Int, radiusPx: Int): LauncherBlurredBackdrop? {
        val wallpaper = runCatching { WallpaperManager.getInstance(context).drawable }.getOrNull() ?: return null
        val sourceW = wallpaper.intrinsicWidth.takeIf { it > 0 } ?: screenWidth
        val sourceH = wallpaper.intrinsicHeight.takeIf { it > 0 } ?: screenHeight
        val full = Bitmap.createBitmap(screenWidth, screenHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(full)
        canvas.drawColor(Color.BLACK)
        val scale = max(screenWidth.toFloat() / sourceW, screenHeight.toFloat() / sourceH)
        val dw = (sourceW * scale).roundToInt()
        val dh = (sourceH * scale).roundToInt()
        val left = (screenWidth - dw) / 2
        val top = (screenHeight - dh) / 2
        wallpaper.setBounds(left, top, left + dw, top + dh)
        wallpaper.draw(canvas)

        val smallW = max(1, (screenWidth + DOWNSAMPLE - 1) / DOWNSAMPLE)
        val smallH = max(1, (screenHeight + DOWNSAMPLE - 1) / DOWNSAMPLE)
        val small = Bitmap.createScaledBitmap(full, smallW, smallH, true)
        full.recycle()
        val pixels = IntArray(smallW * smallH)
        small.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        small.recycle()
        boxGaussianBlur(pixels, smallW, smallH, radiusPx.toFloat() / DOWNSAMPLE)
        val blurred = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
        blurred.setPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        return LauncherBlurredBackdrop(blurred, DOWNSAMPLE.toFloat())
    }

    private fun boxGaussianBlur(pixels: IntArray, width: Int, height: Int, sigma: Float) {
        if (sigma <= 0.5f) return
        val boxes = boxesForGaussian(sigma, 3)
        for (channel in 0..2) {
            val shift = channel * 8
            var source = IntArray(pixels.size) { (pixels[it] ushr shift) and 0xFF }
            var target = IntArray(pixels.size)
            for (boxSize in boxes) {
                val radius = (boxSize - 1) / 2
                for (y in 0 until height) blurLine(source, target, y * width, 1, width, radius)
                for (x in 0 until width) blurLine(target, source, x, width, height, radius)
            }
            for (i in pixels.indices) {
                pixels[i] = (pixels[i] and (0xFF shl shift).inv()) or (source[i].coerceIn(0, 255) shl shift)
            }
        }
        for (i in pixels.indices) pixels[i] = pixels[i] or (0xFF shl 24)
    }

    private fun boxesForGaussian(sigma: Float, count: Int): IntArray {
        val ideal = kotlin.math.sqrt(12f * sigma * sigma / count + 1f)
        var lower = floor(ideal).toInt()
        if (lower % 2 == 0) lower--
        val upper = lower + 2
        val lowerCount = ((12f * sigma * sigma - count * lower * lower - 4f * count * lower - 3f * count) / (-4f * lower - 4f)).roundToInt()
        return IntArray(count) { if (it < lowerCount) lower else upper }
    }

    private fun blurLine(source: IntArray, target: IntArray, offset: Int, stride: Int, length: Int, radius: Int) {
        val divisor = 2 * radius + 1
        var sum = 0
        for (j in -radius..radius) sum += source[offset + mirrorIndex(j, length) * stride]
        for (i in 0 until length) {
            target[offset + i * stride] = (sum + divisor / 2) / divisor
            sum += source[offset + mirrorIndex(i + radius + 1, length) * stride] -
                source[offset + mirrorIndex(i - radius, length) * stride]
        }
    }

    /** Shader.TileMode.MIRROR edge handling used by AllAppsBlurUtils' RenderEffect. */
    private fun mirrorIndex(index: Int, length: Int): Int {
        if (length <= 1) return 0
        val period = length * 2
        val wrapped = ((index % period) + period) % period
        return if (wrapped < length) wrapped else period - 1 - wrapped
    }
}
