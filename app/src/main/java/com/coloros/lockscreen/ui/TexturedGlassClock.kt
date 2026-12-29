package com.coloros.lockscreen.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Path
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.max

/**
 * Port of OPPO's Textured Glass Clock (KeyguardPersonalityClocks.apk,
 * `...livecontent.effect.shader.glass.GlassShader` + `GlassEffectBuilder`).
 *
 * VERBATIM from the APK:
 *  - AGSL: assets/shaders/glass_shader.agsl (decoded from GlassShader.SOURCE, byte for byte)
 *  - every static uniform value (GlassShader.applyStaticUniforms / applyBlendColorUniforms)
 *  - region ids, gray codes (GlassConstants.TextColor / GlassParaTable.locationColorFor)
 *  - blend-mode numbers and GlassBlendMode.fromWallpaperBlendInt
 *  - red "1" rule (DigitalClockColorCoordinator.resolveUseOnePlusRedLayer)
 *  - font + variation string (ClockTimeView defaults / CommonUtils.buildTypeFace):
 *    "'wght' W, 'opsz' 1010, 'HGHT' H" on OPPOSerif.ttf (CommonUtils.isTunableFont), letterSpacing -0.07f
 *    (OplusKeyguardStyleFontAdapter)
 *
 * DEVIATIONS forced by a non-system app (see reply): the hidden multi-input
 * RenderEffect.createRuntimeShaderEffect(shader, names[], effects[], maxSampleRadius) is replaced by
 * the public single-input effect (blurred clock -> u_BlurClockTex) + setInputShader for u_ClockTex and
 * the wallpaper textures. The maxSampleRadius argument has no public equivalent.
 * Requires API 33 (RuntimeShader); below that the solid (contrast) clock is shown.
 */

/** GlassRegion ids (GlassRegion.regionId) and their gray codes (GlassParaTable.locationColorFor). */
internal enum class GlassRegion(val id: Int, val grayCode: Int) {
    HOUR_TENS(0, 0xFFB3B3B3.toInt()),
    HOUR_ONES(1, 0xFFE6E6E6.toInt()),
    MINUTE_TENS(2, 0xFFCCCCCC.toInt()),
    MINUTE_ONES(3, 0xFFFFFFFF.toInt()),
    TIME_SEPARATOR(4, 0xFF999999.toInt()),
    DATE_MESSAGE(5, 0xFF808080.toInt()),
}

/** GlassBlendMode.engineValue */
internal object GlassBlend {
    const val DARK_WALLPAPER = 0f
    const val LIGHT_WALLPAPER = 1f
    const val ONE_PLUS = 2f
    const val NEUTRAL_DARK_WALLPAPER = 3f
    const val EFFECT_WALLPAPER = 4f

    /** GlassBlendMode.Companion.fromWallpaperBlendInt(color, isOnePlusRed) */
    fun fromWallpaperBlendInt(wallpaperTextColor: Int, isOnePlusRed: Boolean): Float = when {
        isOnePlusRed -> ONE_PLUS
        wallpaperTextColor == -0x1 -> DARK_WALLPAPER
        wallpaperTextColor == -0x7f7f80 -> NEUTRAL_DARK_WALLPAPER
        wallpaperTextColor == -0x1000000 -> LIGHT_WALLPAPER
        wallpaperTextColor == -0xfbfbfc -> EFFECT_WALLPAPER
        else -> DARK_WALLPAPER
    }
}

@RequiresApi(33)
internal object OppoGlassUniforms {

    /** GlassShader.applyStaticUniforms + applyBlendColorUniforms + applyP3ColorSpaceUniform. */
    fun applyStatic(s: RuntimeShader, isP3: Boolean) {
        s.setFloatUniform("u_GlowPower", 2.2f)
        s.setFloatUniform("u_GlowDirScale", 2.0f, 1.0f)
        s.setFloatUniform("u_GlowOffset", 0f, 0f)
        s.setFloatUniform("u_GlowExposureIntensity", 0.05f)
        s.setFloatUniform("u_GlowColor", 1f, 1f, 1f, 1f)
        s.setFloatUniform("u_GlowRedColor", 1f, 0.0784f, 0.0784f, 1f)
        s.setFloatUniform("u_GlowLightDir", 0f, 1f, -0.07f)
        s.setFloatUniform("u_GlowLightFocus", 6.5f)
        s.setFloatUniform("u_GlowIntensityMode0", 1f)
        s.setFloatUniform("u_GlowIntensityMode1", 0f)
        s.setFloatUniform("u_GlowIntensityMode3", 0.7f)
        s.setFloatUniform("u_GlowIntensityMode4", 0.8f)
        s.setFloatUniform("u_RefractionIntensityScale", 0.55f)
        s.setFloatUniform("u_RefractionRange", 0.55f, 0.55f)
        s.setFloatUniform("u_DispersionIntensityScale", 0.2f)
        s.setFloatUniform("u_ShadowOffset", 0f, 0f)
        s.setFloatUniform("u_ShadowDistance", 1f)
        s.setFloatUniform("u_ShadowSoftness", 1f)
        s.setFloatUniform("u_InnerShadowColor", 0f, 0f, 0f, 0.07f)
        s.setFloatUniform("u_StrokePower", 1f)
        s.setFloatUniform("u_StrokeDirScale", 1f, 1f)
        s.setFloatUniform("u_StrokeExposureIntensity", 1f)
        s.setFloatUniform("u_StrokeExposureIntensityMode4", 0.5f)
        s.setFloatUniform("u_StrokeIntensity", 0.7f)
        s.setFloatUniform("u_StrokeIntensityMode3", 0.35f)
        s.setFloatUniform("u_StrokeIntensityMode4", 0.5f)
        s.setFloatUniform("u_StrokeRedExposureIntensity", 1f)
        s.setFloatUniform("u_StrokeRedIntensity", 0.2f)
        s.setFloatUniform("u_StrokeLightDir", 0.5f, -0.2f, -0.5f)
        s.setFloatUniform("u_StrokeRedColor", 1f, 0.0784f, 0.0784f, 1f)

        // applyBlendColorUniforms
        s.setFloatUniform("u_OnePlusTop", 1f, 0.2118f, 0.2118f, 0.7f)
        s.setFloatUniform("u_OnePlusMiddle", 1f, 0.1765f, 0.1765f, 0.65f)
        s.setFloatUniform("u_OnePlusBot", 0.8549f, 0.8549f, 0.8549f, 0.4f)

        s.setFloatUniform("u_NoColonLightTop", 0.2f, 0.2f, 0.2f, 0.4f)
        s.setFloatUniform("u_NoColonLightBot", 0.10196f, 0.10196f, 0.10196f, 0.85f)
        s.setFloatUniform("u_NoColonLightBotAlt", 0.10196f, 0.10196f, 0.10196f, 0.75f)

        s.setFloatUniform("u_NoColonDarkTop", 1f, 1f, 1f, 0.2f)
        s.setFloatUniform("u_NoColonDarkMiddle", 0.8549f, 0.8549f, 0.8549f, 0.55f)
        s.setFloatUniform("u_NoColonDarkMiddleAlt", 0.8549f, 0.8549f, 0.8549f, 0.45f)
        s.setFloatUniform("u_NoColonDarkBot", 0.4f, 0.4f, 0.4f, 0.6f)

        s.setFloatUniform("u_HasColonLightTop", 0.2f, 0.2f, 0.2f, 0.4f)
        s.setFloatUniform("u_HasColonLightBot", 0.10196f, 0.10196f, 0.10196f, 0.75f)

        s.setFloatUniform("u_HasColonDarkTop", 1f, 1f, 1f, 0.2f)
        s.setFloatUniform("u_HasColonDarkMiddle", 0.8549f, 0.8549f, 0.8549f, 0.55f)
        s.setFloatUniform("u_HasColonDarkBot", 0.4f, 0.4f, 0.4f, 0.6f)

        s.setFloatUniform("u_NoColonDark3Top", 1f, 1f, 1f, 0.2f)
        s.setFloatUniform("u_NoColonDark3Middle", 0.8549f, 0.8549f, 0.8549f, 0.2f)
        s.setFloatUniform("u_NoColonDark3MiddleAlt", 0.8549f, 0.8549f, 0.8549f, 0.14f)
        s.setFloatUniform("u_NoColonDark3Bot", 0.4f, 0.4f, 0.4f, 0.6f)

        s.setFloatUniform("u_HasColonDark3Top", 1f, 1f, 1f, 0.2f)
        s.setFloatUniform("u_HasColonDark3Middle", 0.8549f, 0.8549f, 0.8549f, 0.14f)
        s.setFloatUniform("u_HasColonDark3Bot", 0.4f, 0.4f, 0.4f, 0.6f)

        s.setFloatUniform("u_NoColonDark4Top", 1f, 1f, 1f, 0.2f)
        s.setFloatUniform("u_NoColonDark4Middle", 0.8549f, 0.8549f, 0.8549f, 0.45f)
        s.setFloatUniform("u_NoColonDark4MiddleAlt", 0.8549f, 0.8549f, 0.8549f, 0.35f)
        s.setFloatUniform("u_NoColonDark4Bot", 0.4f, 0.4f, 0.4f, 0.6f)

        s.setFloatUniform("u_HasColonDark4Top", 1f, 1f, 1f, 0.2f)
        s.setFloatUniform("u_HasColonDark4Middle", 0.8549f, 0.8549f, 0.8549f, 0.4f)
        s.setFloatUniform("u_HasColonDark4Bot", 0.4f, 0.4f, 0.4f, 0.6f)

        s.setFloatUniform("u_IsP3ColorSpace", if (isP3) 1f else 0f)
    }

    /** GlassEffectBuilder.applyAllUniforms + applyRegionUniforms (state "From" only, mixProgress = 0). */
    fun applyDynamic(
        s: RuntimeShader,
        layerW: Float,
        layerH: Float,
        screenW: Float,
        screenH: Float,
        hasColon: Boolean,
        blendFor: (GlassRegion) -> Float,
        maskFor: (GlassRegion) -> Int,
    ) {
        s.setFloatUniform("u_resolution", max(layerW, 1f), max(layerH, 1f))
        s.setFloatUniform("u_ScreenResolution", max(screenW, 1f), max(screenH, 1f))
        s.setFloatUniform("u_Alpha", 1f)
        s.setFloatUniform("u_StateMix", 0f)              // mixProgress default
        s.setFloatUniform("u_RefractMix", 1f)            // glassMix default
        s.setFloatUniform("u_HasColonMix", if (hasColon) 1f else 0f)
        s.setFloatUniform("u_AnimMix", 0f)
        s.setFloatUniform("u_ShowSDF", 0f)
        s.setFloatUniform("u_OnlyViewContext", 0f)

        for (r in GlassRegion.values()) {
            val b = blendFor(r)
            // ARGB tint; 0 == GlassRegionConfig default maskColor (no tint).
            val c = maskFor(r)
            val mask = floatArrayOf(
                AndroidColor.red(c) / 255f,
                AndroidColor.green(c) / 255f,
                AndroidColor.blue(c) / 255f,
                AndroidColor.alpha(c) / 255f,
            )
            when {
                r.id in 0..3 -> {
                    s.setFloatUniform("u_DigitBlendMode${r.id}_From", b)
                    s.setFloatUniform("u_DigitBlendMode${r.id}_To", b)
                    s.setFloatUniform("u_ColorMask${r.id}", mask)
                }
                r.id == 4 -> {
                    s.setFloatUniform("_BlendMode_From", b)
                    s.setFloatUniform("_BlendMode_To", b)
                    s.setFloatUniform("u_ColorMask", mask)
                }
                else -> {
                    s.setFloatUniform("u_ExtraInfoBlendMode_From", b)
                    s.setFloatUniform("u_ExtraInfoBlendMode_To", b)
                    s.setFloatUniform("u_ExtraInfoColorMask", mask)
                }
            }
        }
    }
}

/** Loads the unmodified OPPO AGSL (decoded from GlassShader.SOURCE). */
internal fun loadGlassShaderSource(context: Context): String =
    context.assets.open("shaders/glass_shader.agsl").bufferedReader().use { it.readText() }

/**
 * FontTypefaceCache.buildTypeface: Typeface.Builder(assets, path).setWeight(w).setItalic(false)
 * .setFontVariationSettings("'wght' W, 'opsz' 1010, 'HGHT' H").
 * Defaults 703 / 50 are ClockTimeView's configFontWeight / configFontHeight.
 */
internal fun buildOppoClockTypeface(
    context: Context,
    assetPath: String,
    weight: Int,
    height: Int,
): Typeface {
    val settings = "'wght' $weight, 'opsz' 1010, 'HGHT' $height"
    return try {
        Typeface.Builder(context.assets, assetPath)
            .setWeight(weight)
            .setItalic(false)
            .setFontVariationSettings(settings)
            .build() ?: Typeface.DEFAULT
    } catch (t: Throwable) {   // same catch-all as CommonUtils.buildTypeFace -> Typeface.DEFAULT
        Typeface.DEFAULT
    }
}

/** Fonts from KeyguardPersonalityClocks. [tall] fonts have a live HGHT axis. Order = editor chip order. */
enum class ClockFont(val asset: String, val weight: Int, val tall: Boolean = false) {
    SANS("fonts/OPPOSans4.0.ttf", 703, true),
    SERIF("fonts/OPPOSerif.ttf", 703, true),
    DIGIT00("fonts/OPPODigit00.ttf", 703, true),
    ROMA("fonts/NuovoRomaSerif.ttf", 600),
    DIGIT01("fonts/OPPODigit01.ttf", 600),
    DIGIT06("fonts/OPPODigit06.ttf", 600),
    DIGIT04("fonts/OPPODigit04.ttf", 500),
    DIGIT07("fonts/OPPODigit07.ttf", 600),
    DIGIT08("fonts/OPPODigit08.ttf", 400),
    SANS_NO("fonts/OPPOSans4.0No.ttf", 400),
    MODAK("fonts/OPPOModakHeavyExport.ttf", 700),
    GALADA("fonts/OPPOGaladaRegularExport.ttf", 400),
    SHENQI("fonts/OPPOShenqiRegular.ttf", 400),
    WENDAO("fonts/OPPOWendaoRegular.ttf", 400),
}

private const val LETTER_SPACING = -0.04f

/** The wght axis of each bundled font file. Equal ends mean the font has a single weight. */
internal val ClockFont.weightRange: IntRange
    get() = when (this) {
        ClockFont.SANS, ClockFont.SERIF, ClockFont.DIGIT00 -> 1..1000
        ClockFont.MODAK -> 700..700
        ClockFont.GALADA, ClockFont.SHENQI, ClockFont.WENDAO -> 400..400
        else -> 100..700
    }

internal fun ClockFont.weightFor(fraction: Float): Int =
    if (fraction < 0f) weight
    else (weightRange.first + (weightRange.last - weightRange.first) * fraction).toInt()

/** Where the thickness slider sits for a saved value. */
internal fun ClockFont.weightFraction(saved: Float): Float = when {
    saved >= 0f -> saved
    weightRange.first == weightRange.last -> 0.5f
    else -> (weight - weightRange.first).toFloat() / (weightRange.last - weightRange.first)
}

private fun digitPaint(tf: Typeface, px: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = tf
    textSize = px
    letterSpacing = LETTER_SPACING
    textAlign = Paint.Align.CENTER
}

private class Metrics(paint: Paint, stacked: Boolean) {
    val digitW: Float
    val colonW: Float = paint.measureText(":")
    val top: Int
    val glyphH: Int
    val gap: Float = paint.textSize * 0.06f
    val w: Float
    val h: Float

    init {
        val r = Rect()
        var dw = 0f
        var t = 0
        var b = 0
        for (c in "0123456789") {
            dw = max(dw, paint.measureText(c.toString()))
            paint.getTextBounds(c.toString(), 0, 1, r)
            t = minOf(t, r.top)
            b = maxOf(b, r.bottom)
        }
        digitW = dw
        top = t
        glyphH = b - t
        w = if (stacked) dw * 2 else dw * 4 + colonW
        h = if (stacked) glyphH * 2 + gap else glyphH.toFloat()
    }
}

/** Glyph outlines of one clock face. The bitmap on screen and the morph are both made from these. */
internal class ClockGlyphs(val width: Int, val height: Int, val paths: Map<GlassRegion, Path>)

/**
 * [size] is the editor slider (0..1). Tall fonts keep their width and solve HGHT so the block reaches
 * the requested height; fixed fonts scale uniformly.
 */
private fun buildClockGlyphs(
    context: Context,
    font: ClockFont,
    hour: String,
    minute: String,
    stacked: Boolean,
    size: Float,
    maxW: Float,
    maxH: Float,
    weight: Float,
): ClockGlyphs {
    val wght = font.weightFor(weight)
    val probe = 200f
    var typeface = buildOppoClockTypeface(context, font.asset, wght, 1)
    var targetW = maxW
    if (font.tall) {
        // The slider drives the font's own HGHT axis over its full 1..1000 range.
        typeface = buildOppoClockTypeface(context, font.asset, wght, (1 + 999 * size).toInt())
    } else {
        targetW = maxW * (0.45f + 0.5f * size)
    }
    val paint = digitPaint(typeface, probe)
    val first = Metrics(paint, stacked)
    paint.textSize = probe * minOf(targetW / first.w, maxH / first.h)
    val m = Metrics(paint, stacked)
    val pad = paint.textSize * 0.04f
    val baseline = pad - m.top
    val chars = hour + minute
    val regions = listOf(
        GlassRegion.HOUR_TENS, GlassRegion.HOUR_ONES, GlassRegion.MINUTE_TENS, GlassRegion.MINUTE_ONES,
    )
    val paths = linkedMapOf<GlassRegion, Path>()
    regions.forEachIndexed { i, region ->
        val x = if (stacked) pad + m.digitW * (i % 2 + 0.5f)
        else pad + m.digitW * (i + 0.5f) + if (i >= 2) m.colonW else 0f
        val y = if (stacked && i >= 2) baseline + m.glyphH + m.gap else baseline
        paths[region] = Path().also { paint.getTextPath(chars[i].toString(), 0, 1, x, y, it) }
    }
    if (!stacked) {
        paths[GlassRegion.TIME_SEPARATOR] = Path().also {
            paint.getTextPath(":", 0, 1, pad + m.digitW * 2f + m.colonW * 0.5f, baseline, it)
        }
    }
    return ClockGlyphs(
        ceil(m.w + pad * 2).toInt().coerceAtLeast(1),
        ceil(m.h + pad * 2).toInt().coerceAtLeast(1),
        paths,
    )
}

private fun renderClockBitmap(glyphs: ClockGlyphs, colorFor: (GlassRegion) -> Int): Bitmap {
    val bmp = Bitmap.createBitmap(glyphs.width, glyphs.height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    glyphs.paths.forEach { (region, path) ->
        paint.color = colorFor(region)
        canvas.drawPath(path, paint)
    }
    return bmp
}

@RequiresApi(33)
private fun buildGlassEffect(
    source: String,
    clock: Bitmap,
    wallpaper: Bitmap,
    layerOrigin: Offset,
    screenW: Int,
    screenH: Int,
    hasColon: Boolean,
    isP3: Boolean,
    blendFor: (GlassRegion) -> Float,
    maskFor: (GlassRegion) -> Int,
): RenderEffect {
    val shader = RuntimeShader(source)
    OppoGlassUniforms.applyStatic(shader, isP3)
    OppoGlassUniforms.applyDynamic(
        shader, clock.width.toFloat(), clock.height.toFloat(),
        screenW.toFloat(), screenH.toFloat(), hasColon, blendFor, maskFor,
    )

    // u_ClockTex: raw clock texture, identity-mapped to the layer.
    shader.setInputShader(
        "u_ClockTex",
        BitmapShader(clock, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP),
    )

    // Wallpaper textures: MIRROR tiling, filter mode 2 (GlassEffectBuilder.bitmapShader).
    // Matrix maps wallpaper pixels -> layer coords for an Image drawn with ContentScale.Crop.
    val scale = max(screenW.toFloat() / wallpaper.width, screenH.toFloat() / wallpaper.height)
    val ox = (screenW - wallpaper.width * scale) / 2f
    val oy = (screenH - wallpaper.height * scale) / 2f
    val m = Matrix().apply {
        setScale(scale, scale)
        postTranslate(ox - layerOrigin.x, oy - layerOrigin.y)
    }
    fun wallpaperShader() = BitmapShader(wallpaper, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
        setLocalMatrix(m)
        setFilterMode(BitmapShader.FILTER_MODE_LINEAR)   // == 2
    }
    shader.setInputShader("formWallpaperTexture", wallpaperShader())
    shader.setInputShader("toWallpaperTexture", wallpaperShader())

    // GlassEffectBuilder.buildFullRenderEffect: u_BlurClockTex = clock layer blurred (10, 10, CLAMP).
    val blur = RenderEffect.createBlurEffect(10f, 10f, Shader.TileMode.CLAMP)
    val glass = RenderEffect.createRuntimeShaderEffect(shader, "u_BlurClockTex")
    return RenderEffect.createChainEffect(glass, blur)
}

/** One clock, two modes: OPPO glass shader (Texture, API 33+) or solid (Contrast). */
@Composable
internal fun ClockFace(
    hour: String,
    minute: String,
    wallpaper: Bitmap,
    font: ClockFont,
    stacked: Boolean,
    size: Float,
    textured: Boolean,
    tint: Int?,
    maxWidth: Dp,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    anchor: ClockAnchor? = null,
    hidden: Boolean = false,
    weight: Float = -1f,
) {
    if (hour.length < 2 || minute.length < 2) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val maxW = with(density) { maxWidth.toPx() }
    val maxH = with(density) { maxHeight.toPx() }
    val glass = textured && Build.VERSION.SDK_INT >= 33

    val glyphs = remember(hour, minute, font, stacked, size, maxW, maxH, weight) {
        buildClockGlyphs(context, font, hour, minute, stacked, size, maxW, maxH, weight)
    }
    val bitmap = remember(glyphs, glass, tint) {
        renderClockBitmap(glyphs) { region -> if (glass) region.grayCode else tint ?: AndroidColor.WHITE }
    }
    if (anchor != null) {
        SideEffect { anchor.glyphs = glyphs }
        DisposableEffect(anchor) { onDispose { anchor.attached = false; anchor.coords = null } }
    }
    val observer = if (anchor != null) Modifier.onGloballyPositioned {
        anchor.coords = it
        anchor.attached = true
    } else Modifier
    val box = with(density) { Modifier.size(bitmap.width.toDp(), bitmap.height.toDp()) }
    val content = Modifier.drawBehind {
        drawIntoCanvas { it.nativeCanvas.drawBitmap(bitmap, 0f, 0f, null) }
    }

    // Hidden on the OUTER layer: the glass shader reads its own clock texture, so hiding only the
    // content would leave a faint dark clock behind.
    val shown = modifier.then(box).then(observer).graphicsLayer { alpha = if (hidden) 0f else 1f }
    if (!glass) {
        Box(shown.then(content))
    } else {
        Box(shown) {
            GlassClockLayer(
                bitmap = bitmap,
                wallpaper = wallpaper,
                hasColon = !stacked,
                blendFor = { GlassBlend.fromWallpaperBlendInt(AndroidColor.WHITE, false) },
                maskFor = { if (tint != null) (tint and 0x00FFFFFF) or (0x8C shl 24) else 0 },
                key = listOf(hour, tint),
                modifier = box.then(content),
            )
        }
    }
}

@RequiresApi(33)
@Composable
private fun GlassClockLayer(
    bitmap: Bitmap,
    wallpaper: Bitmap,
    hasColon: Boolean,
    blendFor: (GlassRegion) -> Float,
    maskFor: (GlassRegion) -> Int,
    key: Any,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    val source = remember { loadGlassShaderSource(context) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val space = LocalPreviewSpace.current
    val spaceSize = space?.coords?.takeIf { it.isAttached }?.size?.takeIf { it.width > 0 && it.height > 0 }

    val effect = remember(bitmap, wallpaper, origin, spaceSize, hasColon, key) {
        buildGlassEffect(
            source = source,
            clock = bitmap,
            wallpaper = wallpaper,
            layerOrigin = origin,
            screenW = spaceSize?.width ?: metrics.widthPixels,
            screenH = spaceSize?.height ?: metrics.heightPixels,
            hasColon = hasColon,
            isP3 = true,                        // GlassEffectBuilder default
            blendFor = blendFor,
            maskFor = maskFor,
        ).asComposeRenderEffect()
    }

    Box(
        Modifier
            .onGloballyPositioned { origin = space?.originOf(it) ?: it.positionInRoot() }
            .graphicsLayer {
                renderEffect = effect
                clip = false
            }
            .then(modifier),
    )
}

const val GLYPH_PAD_PX = 16

private fun renderSingleGlyphBitmap(
    context: Context,
    character: String,
    font: ClockFont,
    clockSize: Float,
    color: Int,
    width: Int,
    height: Int,
): Bitmap {
    val hght = if (font.tall) (1f + 999f * clockSize).toInt() else 1
    val tf = buildOppoClockTypeface(context, font.asset, font.weight, hght)
    val paint = digitPaint(tf, 400f).apply {
        textAlign = Paint.Align.LEFT
        this.color = color
    }
    val path = Path()
    paint.getTextPath(character, 0, character.length, 0f, 0f, path)
    val bounds = RectF()
    path.computeBounds(bounds, true)
    val bm = Bitmap.createBitmap(width + 32, height + 32, Bitmap.Config.ARGB_8888)
    if (bounds.isEmpty) return bm
    val m = Matrix().apply {
        setRectToRect(bounds, RectF(16f, 16f, 16f + width, 16f + height), Matrix.ScaleToFit.FILL)
    }
    path.transform(m)
    AndroidCanvas(bm).drawPath(path, paint)
    return bm
}

@Composable
internal fun OemOneShotGlyph(
    character: String,
    font: ClockFont,
    clockSize: Float,
    wallpaper: Bitmap,
    region: GlassRegion,
    textured: Boolean,
    tint: Int?,
    hasColon: Boolean,
    widthPx: Int,
    heightPx: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val color = if (textured && Build.VERSION.SDK_INT >= 33) region.grayCode else tint ?: AndroidColor.WHITE
    val bm = remember(character, font, clockSize, color, widthPx, heightPx) {
        renderSingleGlyphBitmap(context, character, font, clockSize, color, widthPx, heightPx)
    }
    val content = Modifier.drawBehind {
        drawIntoCanvas { it.nativeCanvas.drawBitmap(bm, 0f, 0f, null) }
    }
    if (textured && Build.VERSION.SDK_INT >= 33) {
        GlassClockLayer(
            bitmap = bm,
            wallpaper = wallpaper,
            hasColon = hasColon,
            blendFor = { GlassBlend.fromWallpaperBlendInt(AndroidColor.WHITE, false) },
            maskFor = { if (tint != null) (tint and 0x00FFFFFF) or (0x8C shl 24) else 0 },
            key = listOf(character, font, region, tint),
            modifier = modifier.then(content),
        )
    } else {
        Box(modifier.then(content))
    }
}
