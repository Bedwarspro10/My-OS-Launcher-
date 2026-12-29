package com.coloros.lockscreen.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import com.coloros.lockscreen.R
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.border
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.coloros.lockscreen.ui.posteffect.BlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.CornerType
import com.coloros.lockscreen.ui.posteffect.GradientStrokeLineAdapter
import com.coloros.lockscreen.ui.posteffect.QS_BLUR_SIGMA_PX
import com.coloros.lockscreen.ui.posteffect.LocalBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.LocalCrystalBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.GradientStrokeLineParams
import com.coloros.lockscreen.ui.posteffect.InnerShadowParams
import com.coloros.lockscreen.ui.posteffect.OppoShaderBuilder
import com.coloros.lockscreen.ui.posteffect.QsBlurConfig
import com.coloros.lockscreen.ui.posteffect.ShaderBlendParam
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * ColorOS 17 Control Center tile glass, driven by OPPO's own AGSL pipeline
 * (com/oplus/posteffect/agsl — see [OppoShaderBuilder] / posteffect/OppoAgslSource.kt).
 *
 * Pipeline (identical order to OPPO's generated shader):
 *   blurred wallpaper (uniBDFBitmap) -> doBlend layers (mode 5 luminosity, mode 3 colorDodge, ...)
 *   -> G2 squircle SDF mask -> GradientStrokeEffect -> InnerShadowEffect.
 *
 * @param isNight / [isActive] select the exact QSBlurConfigProvider tile constants.
 * @param includePanelBackdrop also adds OPPO's PANEL_*_MIX_COLOR layers under the tile (4-layer stack).
 * @param cornerWeight CornerParams.weight passed to `smoothSDF_D` (>= 2 = superellipse exponent; 1.0 = capsule).
 *                     Not stored in any provided smali; 4.0 matches the `lpNorm4` fast path in CornerStringKt.
 * @param strokeParams / [innerShadowParams] explicit overrides. When null and [useTileRim] is true, the ported
 *                     GradientStrokeLineAdapter tile template (contour rim + inner glow) for [isNight]/[isActive] is used.
 *                     The tile-specific numbers are set outside the provided smali (SystemUI view code).
 */
@Composable
fun ColorOS17GlassBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    blurRadiusPx: Float = QS_BLUR_SIGMA_PX,
    isCapsule: Boolean = false,
    isNight: Boolean = true,
    isActive: Boolean = false,
    includePanelBackdrop: Boolean = false,
    cornerWeight: Float = 4f,
    strokeParams: GradientStrokeLineParams? = null,
    innerShadowParams: InnerShadowParams? = null,
    useTileRim: Boolean = true,
    topLayerColor: Color? = null,
    bottomLayerColor: Color? = null,
    blendLayersOverride: List<ShaderBlendParam>? = null,
    blurredWallpaper: BlurredWallpaper? = null,
    cardOrigin: () -> Offset = { Offset.Zero },
    backdropContent: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    val radiusPx = with(LocalDensity.current) { cornerRadius.toPx() }
    val weight = if (isCapsule) 1f else cornerWeight

    val layers = remember(
        isNight, isActive, includePanelBackdrop, topLayerColor, bottomLayerColor, blendLayersOverride
    ) {
        if (blendLayersOverride != null) {
            // Used by launcher toggle controls: two mode-2 overlay colours from BlurUtils.
            blendLayersOverride.toMutableList()
        } else {
            // Tile layers are always the last two entries: [..., top (luminosity), bottom (colorDodge)].
            // Overrides keep OPPO's blend modes and only swap the colors.
            QsBlurConfig.layers(isNight, isActive, includePanelBackdrop).toMutableList().also { l ->
                val t = l.lastIndex - 1
                val b = l.lastIndex
                topLayerColor?.let { l[t] = l[t].copy(color = it.toArgb()) }
                bottomLayerColor?.let { l[b] = l[b].copy(color = it.toArgb()) }
            }
        }
    }
    // GradientStrokeLineAdapter tile template (contour rim + inner glow) unless the caller overrides / opts out
    val tileRim = remember(isNight, isActive) { GradientStrokeLineAdapter.tile(isNight, isActive) }
    val stroke = strokeParams ?: tileRim.strokeParams.takeIf { useTileRim }
    val innerShadow = innerShadowParams ?: tileRim.innerShadowParams.takeIf { useTileRim }
    val strokeOn = stroke?.isValid == true
    val shadowOn = innerShadow?.isEnabled == true

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember(layers, strokeOn, shadowOn) {
            OppoGlassEffect.createShader(
                OppoShaderBuilder.build(
                    blendMask = ShaderBlendParam.maskOf(layers),
                    blendParamCount = layers.size,
                    cornerType = CornerType.G2,
                    strokeEnabled = strokeOn,
                    innerShadowEnabled = shadowOn,
                )
            )
        }
        val blendUniform = remember(layers) { ShaderBlendParam.toFloatArray(layers) }

        if (blurredWallpaper != null) {
            // Single shared full-screen blurred wallpaper sampled at this card's root position.
            val rt = remember(shader) { shader }
            Box(modifier = modifier) {
                Box(
                    modifier = Modifier.fillMaxSize().drawWithCache {
                        val w = size.width
                        val h = size.height
                        OppoGlassEffect.applyUniforms(
                            rt, w, h, radiusPx, weight, blendUniform,
                            stroke.takeIf { strokeOn }, innerShadow.takeIf { shadowOn }
                        )
                        val bmpShader = blurredWallpaper.newShader()
                        val paint = android.graphics.Paint().apply { this.shader = rt }
                        val matrix = android.graphics.Matrix()
                        onDrawBehind {
                            val o = cardOrigin()
                            matrix.setScale(blurredWallpaper.scale, blurredWallpaper.scale)
                            matrix.postTranslate(-o.x, -o.y)
                            bmpShader.setLocalMatrix(matrix)
                            rt.setInputShader("uniBDFBitmap", bmpShader)
                            drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, w, h, paint) }
                        }
                    }
                )
                Box(modifier = Modifier.fillMaxSize(), content = content)
            }
            return
        }
        Box(modifier = modifier) {
            // Backdrop: blur -> OPPO AGSL shader (output is already masked by the G2 SDF, premultiplied)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        renderEffect = OppoGlassEffect.create(
                            shader = shader,
                            width = size.width,
                            height = size.height,
                            radiusPx = radiusPx,
                            weight = weight,
                            blendUniform = blendUniform,
                            blurRadiusPx = blurRadiusPx,
                            stroke = stroke.takeIf { strokeOn },
                            shadow = innerShadow.takeIf { shadowOn },
                        ).asComposeRenderEffect()
                    },
                content = backdropContent
            )
            Box(modifier = Modifier.fillMaxSize(), content = content)
        }
    } else {
        // API < 33 has no RuntimeShader: plain blur + the tile's two mix colors (srcOver). Not OPPO-exact.
        val tile = QsBlurConfig.tile(isNight, isActive)
        val fallbackLayers = if (blendLayersOverride != null) {
            layers
        } else {
            listOf(
                // Preserve the original legacy fallback's bottom-then-top SrcOver draw order.
                ShaderBlendParam(tile.bottomMode, bottomLayerColor?.toArgb() ?: tile.bottomLayerColor),
                ShaderBlendParam(tile.topMode, topLayerColor?.toArgb() ?: tile.topLayerColor),
            )
        }
        Box(modifier = modifier.clip(RoundedCornerShape(cornerRadius))) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            renderEffect = RenderEffect
                                .createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP)
                                .asComposeRenderEffect()
                        }
                    },
                content = backdropContent
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Legacy fallback: blend modes are approximated as SrcOver without RuntimeShader.
                fallbackLayers.forEach { drawRect(Color(it.color)) }
            }
            Box(modifier = Modifier.fillMaxSize(), content = content)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object OppoGlassEffect {
    fun createShader(src: String): RuntimeShader = RuntimeShader(src)

    /** Mirrors DrawableShader.setBaseUniform / setCommonArray / setSize / setMatrix for an identity-mapped layer. */
    fun applyUniforms(
        shader: RuntimeShader,
        width: Float,
        height: Float,
        radiusPx: Float,
        weight: Float,
        blendUniform: FloatArray,
        stroke: GradientStrokeLineParams?,
        shadow: InnerShadowParams?,
    ) {
        val hw = width * 0.5f
        val hh = height * 0.5f
        // DrawableShader.setCommonArray: corner = min(radius + min(1, radius), min(halfW, halfH)); weight = max(0, weight)
        val corner = min(radiusPx + min(1f, radiusPx), min(hw, hh))
        shader.setFloatUniform("u_commonArray", floatArrayOf(hw, hh, hw, hh, hw, hh, corner, maxOf(0f, weight)))
        shader.setFloatUniform("u_size", width, height)
        shader.setFloatUniform("u_corner", 0f)
        shader.setFloatUniform("u_weight", 0f)
        shader.setFloatUniform("u_colorArray", FloatArray(20))
        shader.setIntUniform("uEnableMetaBall", 0)
        shader.setIntUniform("uEnableBlend", 1)
        shader.setFloatUniform("uMatrix", floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f))
        shader.setFloatUniform("uMatrixParams", 1f, 1f, 0f, 0f)
        shader.setFloatUniform("u_multiBlendParams", blendUniform)
        if (stroke != null) shader.setFloatUniform("u_edgeArray", stroke.toUniform())
        if (shadow != null) shader.setFloatUniform("u_shadowArray", shadow.toUniform())
    }

    fun create(
        shader: RuntimeShader,
        width: Float,
        height: Float,
        radiusPx: Float,
        weight: Float,
        blendUniform: FloatArray,
        blurRadiusPx: Float,
        stroke: GradientStrokeLineParams?,
        shadow: InnerShadowParams?,
    ): RenderEffect {
        applyUniforms(shader, width, height, radiusPx, weight, blendUniform, stroke, shadow)
        val blur = RenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP)
        val glass = RenderEffect.createRuntimeShaderEffect(shader, "uniBDFBitmap")
        return RenderEffect.createChainEffect(glass, blur) // blur first, then the OPPO shader
    }
}

/**
 * Convenient wrapper that automatically aligns the wallpaper backdrop slice to this card's screen coordinates
 */
@Composable
fun AlignedGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    blurRadiusPx: Float = QS_BLUR_SIGMA_PX,
    isCapsule: Boolean = false,
    isNight: Boolean = true,
    isActive: Boolean = false,
    includePanelBackdrop: Boolean = false,
    cornerWeight: Float = 4f,
    strokeParams: GradientStrokeLineParams? = null,
    innerShadowParams: InnerShadowParams? = null,
    useTileRim: Boolean = true,
    topLayerColor: Color? = null,
    bottomLayerColor: Color? = null,
    wallpaperSlice: @Composable (IntOffset) -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    var cardOffset by remember { mutableStateOf(IntOffset.Zero) }
    var cardOriginF by remember { mutableStateOf(Offset.Zero) }
    val blurredWallpaper = LocalBlurredWallpaper.current

    ColorOS17GlassBox(
        modifier = modifier.onGloballyPositioned { coords ->
            val pos = coords.positionInRoot()
            cardOffset = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
            cardOriginF = pos
        },
        cornerRadius = cornerRadius,
        blurRadiusPx = blurRadiusPx,
        isCapsule = isCapsule,
        isNight = isNight,
        isActive = isActive,
        includePanelBackdrop = includePanelBackdrop,
        cornerWeight = cornerWeight,
        strokeParams = strokeParams,
        innerShadowParams = innerShadowParams,
        useTileRim = useTileRim,
        topLayerColor = topLayerColor,
        bottomLayerColor = bottomLayerColor,
        blurredWallpaper = blurredWallpaper,
        cardOrigin = { cardOriginF },
        backdropContent = { wallpaperSlice(cardOffset) },
        content = content
    )
}


/**
 * OEM smoked-glass colors for Live Alerts / Live Space.
 * Uses standard SrcOver overlays; intentionally does not use ColorDodge.
 */
object OplusSmokedGlass {
    // CapsuleCardMixedColors (NotificationBlurMixColorParams.smali) - SrcOver smoked glass (NO ColorDodge)
    val CapsuleTop = Color(0x59595959)
    val CapsuleBottom = Color(0x404D4D4D)
    // Exact affordance_background_circle.xml (#808080 @ fillAlpha 0.3) + stroke (#FFFFFF @ strokeAlpha 0.1)
    val LaunchableFill = Color(0x4D808080)
    val LaunchableStroke = Color(0x1AFFFFFF)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private const val OPLUS_SURFACEFLINGER_BLUR_AGSL = """
    uniform shader child;
    uniform float4 uTintColor;
    uniform float uBrightnessRestore;

    mat4 saturationMatrix(float saturation) {
        float3 luminance = float3(0.3086, 0.6094, 0.0820);
        float oneMinusSat = 1.0 - saturation;
        float3 red = float3(luminance.x * oneMinusSat);
        red += float3(saturation, 0.0, 0.0);
        float3 green = float3(luminance.y * oneMinusSat);
        green += float3(0.0, saturation, 0.0);
        float3 blue = float3(luminance.z * oneMinusSat);
        blue += float3(0.0, 0.0, saturation);
        return mat4(red,   0.0,  green,
                    0.0,   blue, 0.0,
                    0.0,   0.0,  0.0,   1.0);
    }

    float3 exclusion(float3 s, float3 d) {
        return s + d - 2.0 * s * d;
    }

    half4 main(float2 uv) {
        float4 blurredColor = child.eval(uv);
        blurredColor.rgb *= uBrightnessRestore;
        // Exact OPPO librenderengineextimpl.so constants:
        float4 saturationedColor = saturationMatrix(1.25) * blurredColor;
        float4 sc_exclusionColor = float4(1.0, 1.0, 1.0, 0.1);
        float3 exclusionColor = exclusion(saturationedColor.xyz, sc_exclusionColor.xyz);
        float3 exclusionBlendColor = mix(saturationedColor.xyz, exclusionColor, sc_exclusionColor.w);
        float3 tintBlendColor = mix(exclusionBlendColor.xyz, uTintColor.xyz, uTintColor.w);
        return float4(tintBlendColor.xyz, blurredColor.a);
    }
"""

@Composable
private fun OplusSurfaceFlingerGlassSurface(
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    tintColor: Color,
    contentAlignment: Alignment = Alignment.TopStart,
    wallpaper: BlurredWallpaper? = LocalBlurredWallpaper.current,
    brightnessRestore: Float = 1.25f,
    content: @Composable BoxScope.() -> Unit,
) {
    val blurred = wallpaper
    var origin by remember { mutableStateOf(Offset.Zero) }
    val space = LocalPreviewSpace.current

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && blurred != null) {
        val shader = remember { RuntimeShader(OPLUS_SURFACEFLINGER_BLUR_AGSL) }
        val bmpShader = remember(blurred) { blurred.newShader() }
        val matrix = remember { android.graphics.Matrix() }
        val paint = remember { android.graphics.Paint().apply { this.shader = shader } }

        Box(
            modifier = modifier
                .onGloballyPositioned { origin = space?.originOf(it) ?: it.positionInRoot() }
                .clip(shape)
                .drawBehind {
                    matrix.setScale(blurred.scale, blurred.scale)
                    matrix.postTranslate(-origin.x, -origin.y)
                    bmpShader.setLocalMatrix(matrix)
                    shader.setInputShader("child", bmpShader)
                    shader.setFloatUniform(
                        "uTintColor",
                        tintColor.red,
                        tintColor.green,
                        tintColor.blue,
                        tintColor.alpha
                    )
                    shader.setFloatUniform("uBrightnessRestore", brightnessRestore)
                    drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
                },
            contentAlignment = contentAlignment,
            content = content,
        )
    } else {
        Box(modifier = modifier.clip(shape), contentAlignment = contentAlignment, content = content)
    }
}

/**
 * ColorOS 17 Live Alerts / Live Space music capsule:
 * OPPO librenderengineextimpl.so shader + CapsuleCardMixedColors (#404D4D4D + #59595959).
 */
@Composable
fun OplusSmokedGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    OplusSurfaceFlingerGlassSurface(
        modifier = modifier.border(
            width = 0.75.dp,
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.08f))
            ),
            shape = shape,
        ),
        shape = shape,
        tintColor = Color(0x4D545454), // Combined #404D4D4D + #59595959
        content = content,
    )
}

/**
 * OEM idle shortcut button = OplusLaunchableImageView background layer-list only
 * (affordance_background_circle + affordance_background_circle_stroke, 48dp). Neither the OEM view,
 * KeyguardQuickAffordanceViewBinder nor OplusKeyguardBottomAreaViewBinder applies any backdrop blur to it.
 * Set true to put a 15dp (keyguard_shortcuts_blur_radius) crystal blur behind it for A/B against a device;
 * where OPPO would apply that blur is NOT confirmed from the files.
 */
const val LAUNCHABLE_BACKDROP_BLUR = true

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OplusLaunchableButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLightScene: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    holdOnly: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val scaleAnim = remember { androidx.compose.animation.core.Animatable(1f) }
    val dragX = remember { androidx.compose.animation.core.Animatable(0f) }
    val dragY = remember { androidx.compose.animation.core.Animatable(0f) }
    val glowAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
    var glowPos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val latestClick by rememberUpdatedState(onClick)
    val latestLongClick by rememberUpdatedState(onLongClick)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    val layers: @Composable BoxScope.() -> Unit = {
        // Verbatim OEM vector drawables (layer ids 0xcc fill #808080 @0.3, 0xcd stroke #FFF @0.1)
        Image(painterResource(R.drawable.affordance_background_circle), null, Modifier.fillMaxSize())
        Image(painterResource(R.drawable.affordance_background_circle_stroke), null, Modifier.fillMaxSize())
        // Continuous finger-tracking radial glow overlay
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val a = glowAlpha.value
            if (a > 0.01f) {
                val center = if (glowPos == androidx.compose.ui.geometry.Offset.Zero) {
                    androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                } else glowPos
                drawCircle(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.55f * a),
                            Color.White.copy(alpha = 0.14f * a),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = size.maxDimension * 0.95f,
                    ),
                    radius = size.maxDimension * 0.95f,
                    center = center,
                )
            }
        }
        OemSpotlightOverlay(Modifier.fillMaxSize())
        CompositionLocalProvider(
            LocalContentColor provides if (isLightScene) Color(0xFF000000) else Color(0xFFFFFFFF)
        ) {
            content()
        }
    }

    val interactiveMod = modifier
        .size(48.dp)
        .graphicsLayer {
            val rx = OemSpringPhysics.rubberBand(dragX.value, 0.55f, 120f)
            val ry = OemSpringPhysics.rubberBand(dragY.value, 0.55f, 120f)
            val stretch = (kotlin.math.hypot(rx, ry) / 140f).coerceAtMost(0.22f)
            val sx = scaleAnim.value + (if (kotlin.math.abs(rx) > kotlin.math.abs(ry)) stretch else -stretch * 0.4f)
            val sy = scaleAnim.value + (if (kotlin.math.abs(ry) > kotlin.math.abs(rx)) stretch else -stretch * 0.4f)
            translationX = rx * 0.55f
            translationY = ry * 0.55f
            scaleX = sx
            scaleY = sy
        }
        .pointerInput(holdOnly) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                glowPos = down.position
                var activated = false
                val holdJob = scope.launch {
                    glowAlpha.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 420f))
                }
                val scaleJob = scope.launch {
                    scaleAnim.animateTo(1.22f, androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 360f))
                }
                val triggerJob = if (latestLongClick != null) {
                    scope.launch {
                        kotlinx.coroutines.delay(420L)
                        activated = true
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        scaleAnim.animateTo(1.36f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 480f))
                        latestLongClick?.invoke()
                    }
                } else null

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.pressed) {
                        val delta = change.position - down.position
                        glowPos = change.position
                        scope.launch { dragX.snapTo(delta.x) }
                        scope.launch { dragY.snapTo(delta.y) }
                    } else {
                        break
                    }
                }
                holdJob.cancel()
                scaleJob.cancel()
                triggerJob?.cancel()
                if (!activated && !holdOnly) {
                    latestClick()
                }
                scope.launch {
                    dragX.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.58f, stiffness = 320f))
                }
                scope.launch {
                    dragY.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.58f, stiffness = 320f))
                }
                scope.launch {
                    scaleAnim.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 340f))
                }
                scope.launch {
                    glowAlpha.animateTo(0f, androidx.compose.animation.core.tween(240))
                }
            }
        }
    if (LAUNCHABLE_BACKDROP_BLUR) {
        OplusSurfaceFlingerGlassSurface(
            modifier = interactiveMod,
            shape = CircleShape,
            tintColor = Color(0x00000000),
            contentAlignment = Alignment.Center,
            wallpaper = LocalCrystalBlurredWallpaper.current ?: LocalBlurredWallpaper.current,
            brightnessRestore = 1.0f,
            content = layers,
        )
    } else {
        Box(modifier = interactiveMod.clip(CircleShape), contentAlignment = Alignment.Center, content = layers)
    }
}

/** 22dp shortcut glyph tinted with the OEM icon color (0x7f0a00ce). */
@Composable
fun OplusLaunchableIcon(@DrawableRes icon: Int, description: String) {
    Image(
        painter = painterResource(icon),
        contentDescription = description,
        modifier = Modifier.size(22.dp),
        colorFilter = ColorFilter.tint(LocalContentColor.current),
    )
}
