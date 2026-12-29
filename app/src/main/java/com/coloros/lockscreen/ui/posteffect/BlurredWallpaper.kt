package com.coloros.lockscreen.ui.posteffect

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * ONE full-screen, pre-blurred wallpaper shared by every glass card.
 * Each card samples it through its own `positionInRoot()` (see [ColorOS17GlassBox]) so nothing is
 * cropped per card and nothing can fall outside the wallpaper bounds (no more black cards).
 *
 * [bitmap] is stored downsampled (1/[DOWNSAMPLE], or 1/[CRYSTAL_DOWNSAMPLE] for crystal); [scale] maps bitmap px -> screen px.
 */
class BlurredWallpaper(
    val bitmap: Bitmap,
    val scale: Float,
    /** Unblurred, full-resolution wallpaper snapshot retained for the OEM GLES dual-blur renderer. */
    val sourceBitmap: Bitmap? = null,
    /** Screen pixels represented by one sourceBitmap pixel. Full-resolution source uses 1f. */
    val sourceScale: Float = 1f,
) {
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun newShader(): BitmapShader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        .apply { setFilterMode(BitmapShader.FILTER_MODE_LINEAR) }

    companion object {
        const val DOWNSAMPLE = 4
        const val CRYSTAL_DOWNSAMPLE = 2
    }
}

/**
 * `blur_radius_platform_config` (resource 0x7f0b0013) = 250 in SystemUI's resources.arsc. That is a window-blur
 * radius, not a Gaussian sigma; the equivalent RenderEffect sigma is [QS_BLUR_SIGMA_PX].
 */
const val QS_BLUR_RADIUS_PLATFORM_CONFIG: Float = 250f

/** Gaussian sigma (screen px) used for the glass backdrop. The 1/4-res bitmap blurs with sigma 20. */
const val QS_BLUR_SIGMA_PX: Float = 80f

val LocalBlurredWallpaper = compositionLocalOf<BlurredWallpaper?> { null }

/** Confirmed from OEM dimens.xml: keyguard_shortcuts_blur_radius (0x7f070dbb) = 15.0dp (read via getDimensionPixelSize). */
const val KEYGUARD_SHORTCUTS_BLUR_RADIUS_DP: Float = 15f

val LocalCrystalBlurredWallpaper = compositionLocalOf<BlurredWallpaper?> { null }

/** Crisp, un-dimmed variant of the same wallpaper for [LocalCrystalBlurredWallpaper]. */
@Composable
fun rememberCrystalBlurredWallpaper(resId: Int, widthPx: Int, heightPx: Int, bitmap: Bitmap? = null): State<BlurredWallpaper?> {
    val context = LocalContext.current
    val radiusPx = KEYGUARD_SHORTCUTS_BLUR_RADIUS_DP * LocalDensity.current.density
    return produceState<BlurredWallpaper?>(null, resId, widthPx, heightPx, radiusPx, bitmap) {
        value = withContext(Dispatchers.Default) {
            build(
                context, resId, widthPx, heightPx,
                sigmaPx = radiusPx,
                downsample = BlurredWallpaper.CRYSTAL_DOWNSAMPLE,
                brightness = 1.0f,
                override = bitmap,
                retainOriginalForOem = false,
            )
        }
    }
}

/** Builds the blurred wallpaper off the main thread. [sigmaPx] is in SCREEN pixels (same unit as RenderEffect.createBlurEffect);
 * the blur itself runs on the 1/[BlurredWallpaper.DOWNSAMPLE] bitmap with sigma = sigmaPx / DOWNSAMPLE (80 -> 20). */
@Composable
fun rememberBlurredWallpaper(
    resId: Int,
    widthPx: Int,
    heightPx: Int,
    sigmaPx: Float = QS_BLUR_SIGMA_PX,
    bitmap: Bitmap? = null,
    retainOriginalForOem: Boolean = false,
): State<BlurredWallpaper?> {
    val context = LocalContext.current
    return produceState<BlurredWallpaper?>(null, resId, widthPx, heightPx, sigmaPx, bitmap, retainOriginalForOem) {
        value = withContext(Dispatchers.Default) {
            build(context, resId, widthPx, heightPx, sigmaPx, override = bitmap, retainOriginalForOem = retainOriginalForOem)
        }
    }
}

private fun build(
    context: Context,
    resId: Int,
    widthPx: Int,
    heightPx: Int,
    sigmaPx: Float,
    downsample: Int = BlurredWallpaper.DOWNSAMPLE,
    brightness: Float = 1.0f,
    override: Bitmap? = null,
    retainOriginalForOem: Boolean = false,
): BlurredWallpaper {
    val d = downsample
    val tw = max(1, (widthPx + d - 1) / d)
    val th = max(1, (heightPx + d - 1) / d)

    val opts = BitmapFactory.Options().apply { inScaled = false }
    val src = override ?: BitmapFactory.decodeResource(context.resources, resId, opts)

    // ContentScale.Crop + Alignment.Center, exactly like the full-screen wallpaper Image
    val s = max(tw.toFloat() / src.width, th.toFloat() / src.height)
    val m = Matrix().apply {
        setScale(s, s)
        postTranslate((tw - src.width * s) / 2f, (th - src.height * s) / 2f)
    }
    val cropped = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        if (brightness != 1.0f) {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(brightness, brightness, brightness, 1f) })
        }
    }
    Canvas(cropped).drawBitmap(src, m, paint)

    // Keep a full-resolution, unblurred screen crop for the OEM dual-blur engine.
    // The source renderer uses screen-pixel FBO sizes; retaining a 1:1 source avoids
    // changing the OEM blur footprint through the quarter-resolution fallback.
    val sourceForOem = if (retainOriginalForOem) {
        Bitmap.createBitmap(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { full ->
            val fullScale = max(widthPx.toFloat() / src.width, heightPx.toFloat() / src.height)
            val fullMatrix = Matrix().apply {
                setScale(fullScale, fullScale)
                postTranslate((widthPx - src.width * fullScale) / 2f, (heightPx - src.height * fullScale) / 2f)
            }
            Canvas(full).drawBitmap(src, fullMatrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
    } else null
    if (override == null) src.recycle()
    val px = IntArray(tw * th)
    cropped.getPixels(px, 0, tw, 0, 0, tw, th)
    cropped.recycle()
    gaussianBlur(px, tw, th, sigmaPx / d)

    val out = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
    out.setPixels(px, 0, tw, 0, 0, tw, th)
    return BlurredWallpaper(out, d.toFloat(), sourceForOem, 1f)
}

/** 3-pass box blur ≈ Gaussian(sigma), edge-clamped (matches Shader.TileMode.CLAMP of RenderEffect blur). */
private fun gaussianBlur(px: IntArray, w: Int, h: Int, sigma: Float) {
    if (sigma <= 0.5f) return
    val boxes = boxesForGauss(sigma, 3)
    for (c in 0..2) {
        val shift = c * 8
        var a = IntArray(w * h) { (px[it] shr shift) and 0xFF }
        var b = IntArray(w * h)
        for (size in boxes) {
            val r = (size - 1) / 2
            for (y in 0 until h) blurLine(a, b, y * w, 1, w, r)
            for (x in 0 until w) blurLine(b, a, x, w, h, r)
        }
        for (i in px.indices) {
            px[i] = (px[i] and (0xFF shl shift).inv()) or (a[i].coerceIn(0, 255) shl shift)
        }
    }
    for (i in px.indices) px[i] = px[i] or (0xFF shl 24)
}

private fun boxesForGauss(sigma: Float, n: Int): IntArray {
    val wIdeal = sqrt(12f * sigma * sigma / n + 1f)
    var wl = floor(wIdeal).toInt()
    if (wl % 2 == 0) wl--
    val wu = wl + 2
    val mIdeal = (12f * sigma * sigma - n * wl * wl - 4f * n * wl - 3f * n) / (-4f * wl - 4f)
    val m = mIdeal.roundToInt()
    return IntArray(n) { if (it < m) wl else wu }
}

private fun blurLine(src: IntArray, dst: IntArray, off: Int, stride: Int, n: Int, r: Int) {
    val div = 2 * r + 1
    var sum = r * src[off]
    for (j in 0..r) sum += src[off + min(j, n - 1) * stride]
    for (i in 0 until n) {
        dst[off + i * stride] = (sum + div / 2) / div
        sum += src[off + min(i + r + 1, n - 1) * stride] - src[off + max(i - r, 0) * stride]
    }
}
