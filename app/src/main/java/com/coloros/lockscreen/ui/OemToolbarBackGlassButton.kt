package com.coloros.lockscreen.ui

import android.graphics.BlendMode as AndroidBlendMode
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.composed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.coloros.lockscreen.ui.posteffect.BlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.ColorOS17LiquidAcrylicOemData
import com.coloros.lockscreen.ui.posteffect.EdgePreset
import com.coloros.lockscreen.ui.posteffect.ColorOS17OemShaderAssets
import com.coloros.lockscreen.ui.posteffect.LocalBlurredWallpaper
import com.coloros.lockscreen.ui.posteffect.OemDualBlurGlassLayer
import com.coloros.lockscreen.ui.posteffect.OemMaterialPresetOverlay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Standalone port of the ColorOS 17 Launcher COUIToolbar navigation button.
 *
 * This component is intentionally not installed on or wired to any existing control.
 * Call it from a screen when you decide to use it.
 *
 * Source mapping:
 * - COUIToolbar navigation ImageButton / ToolbarMaterialEffectDelegate
 * - material type 0 -> BlurEffectType.q -> framework top-bar preset
 * - light/dark material layers: lg1.c / lg1.o
 * - circle edge: StrokeEffectType.G (ordinal 28) -> wg1.u / wg1.g0
 * - touch spotlight: SpotLightType.x -> wo1.a0 / wo1.b0
 * - navigation drawable: coui_back_arrow.xml
 *
 * The native Oplus RenderNode edge/background APIs are private platform APIs and cannot
 * be made available to a Motorola app by bundling framework.jar/libhwui.so. This component
 * ports the Launcher COUI edge shader math into an app-side AGSL RuntimeShader and uses
 * the project renderers for its material/backdrop. Pass a full-screen unblurred backdrop
 * snapshot for correct background sampling.
 */
@Composable
fun OemToolbarBackGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Back",
    size: Dp = 48.dp,
    isDarkMode: Boolean? = null,
    backdrop: BlurredWallpaper? = null,
    fallbackBackdropColor: Color? = null,
) {
    val dark = isDarkMode ?: isSystemInDarkTheme()
    val effectiveBackdrop = backdrop ?: LocalBlurredWallpaper.current
    val localDensity = androidx.compose.ui.platform.LocalDensity.current
    var rootPosition by remember { mutableStateOf(Offset.Zero) }

    val materialPreset = remember(dark) {
        ColorOS17LiquidAcrylicOemData.materialPresets.getValue(if (dark) "o" else "c")
    }
    val edgePreset = remember(dark) {
        // COUIToolbar defaults mMaterialType=0. Its circle stroke resolver selects
        // StrokeEffectType.G (ordinal 28): light wg1.u, dark wg1.g0.
        requireNotNull(ColorOS17LiquidAcrylicOemData.edgePresetForStyleOrdinal(28, dark))
    }
    val baseColor = fallbackBackdropColor ?: if (dark) Color(0xFF242424) else Color(0xFFF0F2F4)
    val accessibilityLabel = contentDescription

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .onGloballyPositioned { rootPosition = it.positionInRoot() }
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = accessibilityLabel },
    ) {
        // When a full-screen source is provided, sample the exact button-sized region
        // from that source. The toolbar's lg1.c/lg1.o radius is 0px: it is NOT the 20px
        // Gaussian-blur preset (lg1.e/lg1.q).
        val sourceBackdrop = effectiveBackdrop
        val source = sourceBackdrop?.sourceBitmap
        if (sourceBackdrop != null && source != null) {
            OemDualBlurGlassLayer(
                sourceBitmap = source,
                bitmapToScreenScale = sourceBackdrop.sourceScale,
                originX = rootPosition.x,
                originY = rootPosition.y,
                blurRadiusPx = materialPreset.blurRadiusPx,
                cornerRadiusPx = with(localDensity) { size.toPx() / 2f },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val fallbackBackdrop = effectiveBackdrop
                val fallbackBitmap = fallbackBackdrop?.bitmap
                if (fallbackBackdrop != null && fallbackBitmap != null) {
                    drawImage(
                        image = fallbackBitmap.asImageBitmap(),
                        dstOffset = IntOffset(
                            -rootPosition.x.roundToInt(),
                            -rootPosition.y.roundToInt(),
                        ),
                        dstSize = IntSize(
                            (fallbackBitmap.width * fallbackBackdrop.scale).roundToInt(),
                            (fallbackBitmap.height * fallbackBackdrop.scale).roundToInt(),
                        ),
                    )
                } else {
                    drawCircle(baseColor)
                }
            }
        }

        // Original two compositing layers, in source order, over the sampled backdrop.
        OemMaterialPresetOverlay(materialPreset, Modifier.fillMaxSize())

        // Spotlight type X is a0 (light) / b0 (dark), not the project's existing
        // type-U spotlight used by other controls.
        Box(Modifier.fillMaxSize().toolbarBackButtonSpotlight(dark))

        // Launcher COUI ShadowEdge renderer: NEW_G2 shape + EDGE_STYLE_1 profile.
        // This is not a full circular stroke: blendEdge() computes two independent
        // perimeter-faded highlights (near/far) from f7.d / f7.g and ei.blendEdge().
        Box(Modifier.fillMaxSize().toolbarBackButtonEdge(edgePreset))

        // coui_back_arrow.xml: 24dp vector, 1.4dp stroke, rounded caps and joins.
        Canvas(Modifier.fillMaxSize()) {
            val densityPx = this.density
            val arrowSize = 24.dp.toPx()
            val left = (this.size.width - arrowSize) / 2f
            val top = (this.size.height - arrowSize) / 2f
            val p = Path().apply {
                moveTo(left + 10.1f * densityPx, top + 4.4f * densityPx)
                lineTo(left + 2.5f * densityPx, top + 12.0f * densityPx)
                lineTo(left + 10.1f * densityPx, top + 19.6f * densityPx)
                moveTo(left + 2.5f * densityPx, top + 12.0f * densityPx)
                lineTo(left + 21.5f * densityPx, top + 12.001f * densityPx)
            }
            drawPath(
                path = p,
                color = if (dark) Color.White.copy(alpha = 0.90f) else Color.Black.copy(alpha = 0.90f),
                style = Stroke(width = 1.4f.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
            )
        }
    }
}

/**
 * Port of Launcher `ei.q(ShadowEdge$CornerType.NEW_G2)` for the COUIToolbar circle.
 * `blendEdge()` and the G2 distance/inner-shadow routines are copied in algorithm and
 * parameter order from the decompiled Launcher AGSL builder. The button uses a circular
 * G2 shape (equal bounds and corner radius = half the button size).
 */
private const val TOOLBAR_BACK_EDGE_SHADER = """
uniform float2 u_size;
uniform float u_commonArray[12];
uniform float u_shadow;
uniform float u_shadowArray[16];
uniform float u_edge;
uniform float u_edgeArray[16];

const float EPS = 1e-6;
const float EFFECT_PARAM_THRESHOLD = 0.001;
const float DEFAULT_TRANSITION_PIXELS = 4.0;

struct CommonDataRect {
    vec2 halfResolution;
    vec2 pos;
    vec2 halfSize;
    float coner;
    float weight;
    float preCalcMinC;
};

float getQuadrantValue(vec2 pos, vec4 values) {
    vec2 s = step(vec2(0.0), pos);
    float valueTop = mix(values.x, values.y, s.x);
    float valueBot = mix(values.w, values.z, s.x);
    return mix(valueTop, valueBot, s.y);
}

float noise(vec2 p) {
    return fract(sin(dot(p.yx, vec2(79.1214, 78.233))) * 43760.5453);
}

float softLight(float A, float B) {
    float l = B - (1.0 - 2.0 * A) * B * (1.0 - B);
    float h = B + (2.0 * A - 1.0) * (sqrt(B) - B);
    return mix(l, h, step(0.5, A));
}

float powFast(float x, float n) {
    x = max(x, 1e-8);
    return exp2(log2(x) * n);
}

float lpNorm(vec2 v, float n) {
    v = abs(v);
    float m = max(v.x, v.y);
    if (m < 1e-8) return 0.0;
    vec2 u = v / m;
    float s = powFast(u.x, n) + powFast(u.y, n);
    return m * exp2(log2(max(s, EPS)) / n);
}

float lpNorm4(vec2 v) {
    v = abs(v);
    vec2 v2 = v * v;
    vec2 v4 = v2 * v2;
    return sqrt(sqrt(max(v4.x + v4.y, 0.0)));
}

float sdRoundRect(vec2 p, vec2 halfSize, float corner, float weight, inout vec2 q) {
    q = abs(p) - halfSize + vec2(corner);
    float nClamped = max(weight, 2.0);
    float dCorner = abs(nClamped - 4.0) < 1e-3
        ? lpNorm4(max(q, vec2(0.0)))
        : lpNorm(max(q, vec2(0.0)), nClamped);
    if (q.x > 0.0 && q.y > 0.0) return dCorner - corner;
    return max(q.x, q.y) - corner;
}

float smoothSDF_D(vec2 p, vec2 halfSize, float corner, float weight, inout float aaFactor) {
    vec2 qRect = vec2(0.0);
    float d = sdRoundRect(p, halfSize, corner, weight, qRect);
    float cornerZone = min(qRect.x, qRect.y);
    aaFactor = smoothstep(-DEFAULT_TRANSITION_PIXELS - 2.0,
                          -DEFAULT_TRANSITION_PIXELS * 0.2, cornerZone);
    return d;
}

vec4 blendShadowColor(CommonDataRect rectData, vec4 color, float d, vec2 fragCoord) {
    vec3 fadeColor = vec3(u_shadowArray[0], u_shadowArray[1], u_shadowArray[2]);
    vec3 fadeAlphaParams = vec3(u_shadowArray[3], u_shadowArray[4], u_shadowArray[5]);
    float fadeIn = u_shadowArray[6];
    vec2 fadeOffset = vec2(u_shadowArray[7], u_shadowArray[8]);
    vec2 fadeScale = vec2(u_shadowArray[9], u_shadowArray[10]);
    float fadeInPara1 = u_shadowArray[11];
    float fadeInPara2 = u_shadowArray[12];
    float fadeOut = u_shadowArray[13];
    float fadeOutPara1 = u_shadowArray[14];
    float fadeOutPara2 = u_shadowArray[15];

    vec2 fadeCorner;
    fadeCorner.y = min(rectData.preCalcMinC, max(fadeOut * 1.2, rectData.coner));
    float fadeAlpha = 0.0;

    if (any(greaterThan(fadeAlphaParams.xy, vec2(EFFECT_PARAM_THRESHOLD)))) {
        vec2 posNew = rectData.pos - fadeOffset;
        fadeCorner.x = getQuadrantValue(posNew,
            vec4(u_commonArray[6], u_commonArray[7], u_commonArray[8], u_commonArray[9]));
        float fadeLine = fadeIn * -1.0;
        float fadeSdf = fadeLine;
        vec2 halfSizeFade = rectData.halfSize * fadeScale;
        fadeCorner.x = min(min(halfSizeFade.x, halfSizeFade.y),
                           max(fadeIn * 1.2, fadeCorner.x));
        if (rectData.weight < 2.0 || any(greaterThan(abs(posNew), halfSizeFade - vec2(fadeCorner.x)))) {
            float aaFactor = 1.0;
            fadeSdf = smoothSDF_D(posNew, halfSizeFade, fadeCorner.x, rectData.weight, aaFactor);
            float alpha = smoothstep(fadeLine, 0.0, fadeSdf);
            if (fadeInPara2 > EFFECT_PARAM_THRESHOLD) {
                alpha = pow(alpha, fadeInPara1) * fadeInPara2 + (1.0 - fadeInPara2) * alpha;
            }
            alpha = alpha * (fadeAlphaParams.x - fadeAlphaParams.y) + fadeAlphaParams.y;
            fadeAlpha = alpha;
        } else {
            fadeAlpha = fadeAlphaParams.y;
        }
    }

    if (fadeAlphaParams.z > EFFECT_PARAM_THRESHOLD) {
        float fadeLine = fadeOut * -1.0;
        float fadeSdf = fadeLine;
        if (rectData.weight < 2.0 || any(greaterThan(abs(rectData.pos), rectData.halfSize - vec2(fadeCorner.y)))) {
            if (abs(fadeCorner.y - rectData.coner) < EFFECT_PARAM_THRESHOLD) {
                fadeSdf = d;
            } else {
                float aaFactor = 1.0;
                fadeSdf = smoothSDF_D(rectData.pos, rectData.halfSize, fadeCorner.y, rectData.weight, aaFactor);
            }
            float alpha = smoothstep(fadeLine, 0.0, fadeSdf);
            if (fadeOutPara2 > EFFECT_PARAM_THRESHOLD) {
                alpha = pow(alpha, fadeOutPara1) * fadeOutPara2 + (1.0 - fadeOutPara2) * alpha;
            }
            alpha *= fadeAlphaParams.z;
            fadeAlpha = mix(fadeAlpha, 1.0, alpha);
        }
    }

    vec2 uvPos = fragCoord * 0.013;
    float n = clamp((noise(uvPos) - 0.5) * 0.01 + 0.5, 0.0, 1.0);
    fadeAlpha = clamp(softLight(n, fadeAlpha), 0.0, 1.0);
    vec4 fade = vec4(fadeColor, fadeAlpha);
    fade.rgb *= fade.a;
    vec4 result = vec4(0.0);
    result.rgb = color.rgb * (1.0 - fade.a) + fade.rgb;
    result.a = color.a * (1.0 - fade.a) + fade.a;
    return result;
}

float getDis(vec2 pos, vec2 halfSize) {
    vec2 rect = abs(pos - halfSize);
    return rect.x + rect.y;
}

vec4 blendEdge(CommonDataRect rectData, vec4 color, float d) {
    vec3 lineColor = vec3(u_edgeArray[0], u_edgeArray[1], u_edgeArray[2]);
    vec2 lineNear = vec2(u_edgeArray[3], u_edgeArray[4]);
    vec2 lineFar = vec2(u_edgeArray[5], u_edgeArray[6]);
    vec2 lineAlpha = vec2(u_edgeArray[7], u_edgeArray[8]);
    vec4 lineFade = vec4(u_edgeArray[9], u_edgeArray[10], u_edgeArray[11], u_edgeArray[12]);
    float angle = u_edgeArray[13];
    float para1 = u_edgeArray[14];
    float para2 = u_edgeArray[15];

    if (d < -max(lineNear.y, lineFar.y)) return color;

    float distanceAll = (rectData.halfSize.x + rectData.halfSize.y) * 2.0;
    vec2 halfSize = rectData.halfSize;
    float ratio = mod(angle + halfSize.x / distanceAll * 0.5 + 0.5, 1.0);
    vec2 dirPos = normalize(rectData.pos);
    vec2 dirAbs = abs(dirPos);
    vec2 posN = min(vec2(dirAbs.xy * halfSize.yx / max(vec2(EFFECT_PARAM_THRESHOLD), dirAbs.yx)), halfSize) * sign(dirPos);
    vec2 halfSizeSymbol = vec2(-halfSize.y, halfSize.x);
    float flag = mix(-1.0, 1.0, step(ratio, 0.5)) * dot(halfSizeSymbol, posN);
    float disPoint = distanceAll * min(ratio, 1.0 - ratio) * 2.0;
    float disPos = getDis(posN, halfSize);
    float distanceNear = mix(disPoint + disPos, abs(disPoint - disPos), step(0.0, flag));
    distanceNear = min(2.0 * distanceAll - distanceNear, distanceNear);

    float lineNearAlpha = lineAlpha.x * smoothstep(lineFade.y * distanceAll, lineFade.x * distanceAll, distanceNear);
    float lineFarAlpha = lineAlpha.y * smoothstep(lineFade.w * distanceAll, lineFade.z * distanceAll, distanceAll - distanceNear);
    float lineNearSdf = smoothstep(-lineNear.y, -lineNear.x, d);
    float lineFarSdf = smoothstep(-lineFar.y, -lineFar.x, d);

    if (para2 > EFFECT_PARAM_THRESHOLD) {
        lineNearSdf = pow(lineNearSdf, para1) * para2 + (1.0 - para2) * lineNearSdf;
        lineFarSdf = pow(lineFarSdf, para1) * para2 + (1.0 - para2) * lineFarSdf;
    }
    lineNearAlpha *= lineNearSdf;
    lineFarAlpha *= lineFarSdf;
    float alpha = clamp(lineNearAlpha + lineFarAlpha, 0.0, 1.0);
    vec4 edgeColor = vec4(lineColor, alpha);
    edgeColor.rgb *= edgeColor.a;
    vec4 result = vec4(0.0);
    result.rgb = color.rgb * (1.0 - edgeColor.a) + edgeColor.rgb;
    result.a = color.a * (1.0 - edgeColor.a) + edgeColor.a;
    return result;
}

vec4 main(vec2 fragCoord) {
    CommonDataRect rectData;
    rectData.halfResolution = u_size * 0.5;
    rectData.pos = vec2(fragCoord.x, u_commonArray[1] - fragCoord.y)
        - vec2(u_commonArray[2], u_commonArray[3]) - rectData.halfResolution;
    rectData.halfSize = vec2(u_commonArray[4], u_commonArray[5]) * 0.5;
    vec2 quadrant = step(vec2(0.0), rectData.pos);
    float radiusTop = mix(u_commonArray[6], u_commonArray[7], quadrant.x);
    float radiusBottom = mix(u_commonArray[9], u_commonArray[8], quadrant.x);
    rectData.coner = mix(radiusTop, radiusBottom, quadrant.y);
    rectData.weight = u_commonArray[10];
    rectData.preCalcMinC = min(rectData.halfSize.x, rectData.halfSize.y);

    float aaFactor = 1.0;
    float d = smoothSDF_D(rectData.pos, rectData.halfSize, rectData.coner, rectData.weight, aaFactor);
    float aa = mix(EPS, 1.0, aaFactor);
    float shape = 1.0 - smoothstep(-aa, aa, d);
    if (shape < EFFECT_PARAM_THRESHOLD) return vec4(0.0);

    vec4 color = vec4(0.0);
    if (u_shadow > 0.5) color = blendShadowColor(rectData, color, d, fragCoord);
    if (u_edge > 0.5) color = blendEdge(rectData, color, d);
    return color * shape;
}
"""

/** Exact k10.a0 fade-boundary conversion used when Launcher bo1 builds u_edgeArray. */
private fun writeToolbarFadePair(
    first: Float,
    second: Float,
    scaleX: Float,
    scaleY: Float,
    maxX: Float,
    maxY: Float,
    out: FloatArray,
    index: Int,
) {
    // Exact k10.a0(first, second, scaleX, scaleY, maxX, maxY, ...)
    // conversion. These are normalized perimeter positions, not alpha values.
    val scaledPerimeter = (scaleY + scaleX) * 2f
    val actualPerimeter = (maxY + maxX) * 2f
    val total = first + second
    val band = total * scaledPerimeter
    if (band > scaleX) {
        val secondBand = second * scaledPerimeter
        out[index] = (((band - scaleX) + maxX) - secondBand) / actualPerimeter
        out[index + 1] = secondBand / actualPerimeter
    } else {
        val remaining = scaleX - band
        if (total <= 0f) {
            out[index] = first
            out[index + 1] = second
        } else {
            val factor = (maxX - remaining) / actualPerimeter
            out[index] = first * factor / total
            out[index + 1] = second * factor / total
        }
    }
}

/** Builds the same 16-float edge uniform array as Launcher `bo1.draw()`. */
private fun buildToolbarBackEdgeArray(widthPx: Float, heightPx: Float, density: Float, preset: EdgePreset): FloatArray {
    val densityFactor = max(1f, density) * 0.34f
    val maxX = max(1f, widthPx) / densityFactor
    val maxY = max(1f, heightPx) / densityFactor
    val scaleX = max(1f, 160f / maxX)
    val scaleY = max(1f, 160f / maxY)

    // f7.d / f7.g: EDGE_STYLE_1, shared by light and dark toolbar buttons.
    val near = floatArrayOf(2f, 6f)
    val far = floatArrayOf(2f, 3f)
    val lineScale = (preset.lineWidthDp * density) / max(near.sum(), far.sum())
    val edge = FloatArray(16)
    edge[0] = 1f; edge[1] = 1f; edge[2] = 1f
    val nearStart = max(2f, near[0] * lineScale)
    val nearEnd = max(2f, near[1] * lineScale)
    val farStart = max(2f, far[0] * lineScale)
    val farEnd = max(2f, far[1] * lineScale)
    edge[3] = nearStart
    edge[4] = nearStart + nearEnd
    edge[5] = farStart
    edge[6] = farStart + farEnd
    edge[7] = 0.7f * preset.lineAlpha
    edge[8] = 1.0f * preset.lineAlpha
    writeToolbarFadePair(0.06f, 0.40f, scaleX, scaleY, maxX, maxY, edge, 9)
    writeToolbarFadePair(0.01f, 0.28f, scaleX, scaleY, maxX, maxY, edge, 11)
    edge[13] = 0f
    edge[14] = 4f
    edge[15] = 0.8f
    return edge
}

/** Builds `u_shadowArray` from xz0.A(ShadowStyle.q, isDark) and wg1.u / wg1.g0. */
private fun buildToolbarBackShadowArray(density: Float, preset: EdgePreset): FloatArray {
    val densityFactor = max(1f, density) * 0.34f
    val maxX = max(1f, 160f) / densityFactor
    val maxY = max(1f, 160f) / densityFactor
    return floatArrayOf(
        1f, 1f, 1f,
        0.4f * preset.fadeInAlpha, 0f * preset.fadeInAlpha, 0f * preset.fadeOutAlpha,
        140f * preset.fadeWidthScale * densityFactor,
        0f,
        20f * densityFactor,
        (((1.4f - 1f) * 160f) / maxX) + 1f,
        (((1.35f - 1f) * 160f) / maxY) + 1f,
        4f,
        0.9f,
        20f * preset.fadeWidthScale * densityFactor,
        4f,
        0.7f,
    )
}

/** Draws Launcher `blendShadowColor()` followed by its dual `blendEdge()` highlights. */
private fun Modifier.toolbarBackButtonEdge(preset: EdgePreset): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        this
    } else {
        val shader = remember { RuntimeShader(TOOLBAR_BACK_EDGE_SHADER) }
        val paint = remember {
            Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = AndroidBlendMode.SRC_OVER }
        }
        drawWithContent {
            drawContent()
            val width = size.width
            val height = size.height
            if (width > 0f && height > 0f) {
                val radius = minOf(width, height) * 0.5f
                val common = floatArrayOf(
                    width, height, 0f, 0f, width, height,
                    radius, radius, radius, radius, 2f, 1f,
                )
                shader.setFloatUniform("u_size", width, height)
                shader.setFloatUniform("u_commonArray", common)
                shader.setFloatUniform("u_shadow", 1f)
                shader.setFloatUniform("u_shadowArray", buildToolbarBackShadowArray(density, preset))
                shader.setFloatUniform("u_edge", 1f)
                shader.setFloatUniform("u_edgeArray", buildToolbarBackEdgeArray(width, height, density, preset))
                paint.shader = shader
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, width, height, paint)
                }
            }
        }
    }
}

/** Type-X toolbar spotlight using the original yo1 RuntimeShader and wo1.a0 / wo1.b0 values. */
private fun Modifier.toolbarBackButtonSpotlight(isDark: Boolean): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        this
    } else {
        val context = LocalContext.current
        val shaderSource = remember(context) { ColorOS17OemShaderAssets.spotlight(context) }
        val shader = remember(shaderSource) { RuntimeShader(shaderSource) }
        val blendMode = if (isDark) AndroidBlendMode.PLUS else AndroidBlendMode.OVERLAY
        val intensity = if (isDark) 0.15f else 1.0f
        val activeRadius = 500f
        val releaseRadius = 1000f
        val ambient = 0.4f
        val diffuse = 0.4f
        val lightHeight = 200f
        val noise = 0.08f
        val dither = 0.0f
        val paint = remember(isDark) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.blendMode = blendMode }
        }
        val scope = rememberCoroutineScope()
        var lightX by remember { mutableFloatStateOf(0f) }
        var lightY by remember { mutableFloatStateOf(0f) }
        var progress by remember { mutableFloatStateOf(0f) }
        var releasing by remember { mutableStateOf(false) }

        this.pointerInput(shader, isDark) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                lightX = down.position.x
                lightY = down.position.y
                releasing = false

                val fadeJob: Job = scope.launch {
                    animateToolbarSpotlight(
                        progress, 1f, bounce = 0f, response = 0.15f,
                    ) { progress = it }
                }
                var xJob: Job? = null
                var yJob: Job? = null
                var released = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        released = true
                        break
                    }
                    if (abs(change.position.x - lightX) > 0.5f) {
                        xJob?.cancel()
                        val from = lightX
                        val target = change.position.x
                        xJob = scope.launch {
                            animateToolbarSpotlight(from, target, 0.15f, 0.35f) { lightX = it }
                        }
                    }
                    if (abs(change.position.y - lightY) > 0.5f) {
                        yJob?.cancel()
                        val from = lightY
                        val target = change.position.y
                        yJob = scope.launch {
                            animateToolbarSpotlight(from, target, 0.15f, 0.35f) { lightY = it }
                        }
                    }
                }
                xJob?.cancel()
                yJob?.cancel()
                fadeJob.cancel()
                if (released) {
                    scope.launch {
                        releasing = true
                        animateToolbarSpotlight(progress, 0f, 0f, 0.40f) { progress = it }
                        progress = 0f
                        releasing = false
                    }
                } else {
                    progress = 0f
                    releasing = false
                }
            }
        }.drawWithContent {
            drawContent()
            if (progress > 0.0001f) {
                val radius = if (releasing) {
                    activeRadius + (1f - progress) * (releaseRadius - activeRadius)
                } else {
                    100f + progress * (activeRadius - 100f)
                }
                shader.setFloatUniform("u_lightPosAndHeight", lightX, lightY, radius, progress * intensity)
                shader.setFloatUniform("u_lightColorAndAmbient", 1f, 1f, 1f, ambient)
                shader.setFloatUniform("u_lightingParams", diffuse, lightHeight, noise, dither)
                shader.setFloatUniform("resolution", size.width, size.height)
                paint.shader = shader
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
                }
            }
        }
    }
}

private suspend fun animateToolbarSpotlight(
    start: Float,
    end: Float,
    bounce: Float,
    response: Float,
    update: (Float) -> Unit,
) {
    val startNanos = withFrameNanos { it }
    while (true) {
        val now = withFrameNanos { it }
        val sample = OemSpringPhysics.sample(
            start, end, 0f, (now - startNanos) / 1_000_000_000.0, bounce, response,
        )
        update(sample.value)
        if (abs(sample.value - end) < 0.0005f && abs(sample.velocity) < 0.005f) break
    }
    update(end)
}
