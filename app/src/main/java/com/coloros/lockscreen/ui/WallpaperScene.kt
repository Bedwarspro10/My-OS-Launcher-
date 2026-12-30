package com.coloros.lockscreen.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.util.Log
import androidx.compose.runtime.*
import com.coloros.lockscreen.R
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import kotlin.math.max

data class WallpaperSettings(
    val scale: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val blurOn: Boolean = false,
    val blur: Float = 0.5f,
    val hue: Float = 0f,
    val saturation: Float = 0f,
    val lightness: Float = 0f,
    val lut: String? = null,
    val depth: Boolean = false,
    /** Bumped when a new picture is picked, so Cancel can restore the old one. */
    val file: String? = null,
    val patternEffect: WallpaperPatternEffect = WallpaperPatternEffect.ORIGINAL,
) {
    companion object {
        const val MAX_SCALE = 4f
        const val MAX_SIGMA = 32f
    }
}

class WallpaperScene(val background: Bitmap, val foreground: Bitmap?, val hasSubject: Boolean)

private fun decodeCropped(
    context: Context, file: String?, w: Int, h: Int, res: Int = R.drawable.wallpaper_coloros,
): Bitmap {
    val opts = BitmapFactory.Options().apply { inScaled = false }
    val src = file?.let { BitmapFactory.decodeFile(File(context.filesDir, it).path) }
        ?: BitmapFactory.decodeResource(context.resources, res, opts)
    val s = max(w.toFloat() / src.width, h.toFloat() / src.height)
    val m = Matrix().apply {
        setScale(s, s)
        postTranslate((w - src.width * s) / 2f, (h - src.height * s) / 2f)
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

private fun hasOpaquePixels(bitmap: Bitmap): Boolean {
    val small = Bitmap.createScaledBitmap(bitmap, 32, 64, false)
    return (0 until 32).any { x -> (0 until 64).any { y -> small.getPixel(x, y) ushr 24 > 128 } }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
    addOnCanceledListener { c.cancel() }
}

fun lutNames(context: Context): List<String> =
    context.assets.list("luts").orEmpty().filter { it.endsWith(".png") }

/** Screen-sized wallpaper after the OEM shader chain, plus the ML Kit subject cut-out. */
@Composable
fun rememberWallpaperScene(context: Context, settings: WallpaperSettings, w: Int, h: Int): WallpaperScene {
    val source = remember(settings.file, w, h) { decodeCropped(context, settings.file, w, h) }

    var cutout by remember(source) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(source) {
        // Bundled wallpapers ship their own subject layer, so no segmentation is needed.
        val bundled = settings.file?.removePrefix("wallpaper_asset_")?.let { name ->
            bundledCutout(context, name, w, h)
        }
        if (bundled != null) {
            cutout = bundled
            return@LaunchedEffect
        }
        val client = SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
        )
        try {
            // On a sideloaded app the first calls fail while Play services downloads the model: retry.
            for (attempt in 1..20) {
                val result = runCatching { client.process(InputImage.fromBitmap(source, 0)).await() }
                    .onFailure {
                        if (it is CancellationException) throw it
                        Log.w("Depth", "Segmentation attempt $attempt failed", it)
                    }
                    .getOrNull()
                if (result != null) {
                    // An empty cut-out means "no subject": Depth stays dimmed.
                    cutout = result.foregroundBitmap?.takeIf(::hasOpaquePixels)
                    break
                }
                delay(3_000)
            }
        } finally {
            client.close()
        }
    }

    var out by remember(source) { mutableStateOf(WallpaperScene(source, null, false)) }
    val latest by rememberUpdatedState(settings)
    // snapshotFlow keeps only the newest value while a render is running, so gestures stay live.
    LaunchedEffect(source) {
        snapshotFlow { latest to cutout }.conflate().collect { (settings, cutout) ->
        out = withContext(Dispatchers.Default) {
            val lut = if (Build.VERSION.SDK_INT >= 33) settings.lut?.let { name ->
                context.assets.open("luts/$name").use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })
                }
            } else null
            val gradedBackground = if (Build.VERSION.SDK_INT >= 33) {
                WallpaperPipeline.background(source, settings, lut)
            } else source
            // PatternGlass is a separate OEM stage after the existing crop/grade/blur controls.
            val effectedBackground = PatternGlassEffectRenderer.render(context, gradedBackground, settings.patternEffect)
            val foreground = if (settings.depth && cutout != null && Build.VERSION.SDK_INT >= 33) {
                WallpaperPipeline.foreground(cutout, settings, lut)
            } else cutout?.takeIf { settings.depth }
            WallpaperScene(effectedBackground, foreground, cutout != null)
        }
        }
    }
    return out
}

/** Home wallpaper with its blur and pattern effect. Null until the first render. */
@Composable
fun rememberHomeWallpaper(context: Context, settings: WallpaperSettings, w: Int, h: Int): Bitmap? {
    var out by remember(w, h) { mutableStateOf<Bitmap?>(null) }
    val latest by rememberUpdatedState(settings)
    LaunchedEffect(w, h) {
        if (w <= 0 || h <= 0) return@LaunchedEffect
        snapshotFlow { latest }.conflate().collect { s ->
            out = withContext(Dispatchers.Default) {
                val source = decodeCropped(context, s.file, w, h, R.drawable.home_wallpaper)
                val blurred = if (Build.VERSION.SDK_INT >= 33) {
                    WallpaperPipeline.background(source, s, null)
                } else source
                PatternGlassEffectRenderer.render(context, blurred, s.patternEffect)
            }
        }
    }
    return out
}

/** The wallpaper's _fg layer, center-cropped exactly like its background. */
private fun bundledCutout(context: Context, name: String, w: Int, h: Int): Bitmap? {
    val src = runCatching {
        context.assets.open("wallpapers/${name}_fg.webp").use { BitmapFactory.decodeStream(it) }
    }.getOrNull() ?: return null
    val s = max(w.toFloat() / src.width, h.toFloat() / src.height)
    val m = Matrix().apply { setScale(s, s); postTranslate((w - src.width * s) / 2f, (h - src.height * s) / 2f) }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}
