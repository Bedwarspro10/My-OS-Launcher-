package com.coloros.lockscreen.ui.posteffect

/**
 * GENERATED VERBATIM from OPPO ColorOS 17 com/oplus/posteffect/agsl smali files
 * (BlurDrawableShader{Base,Blend,Corner,Stroke,InnerShadow}StringKt + effects).
 * Every AGSL fragment below is the exact const-string from the smali (decoded, not edited).
 * Assembly order lives in [OppoShaderBuilder], which mirrors `buildShaderString`.
 */
internal object OppoAgslSource {
    /** buildShaderString[1] */
    const val BASE_UNIFORMS: String = """uniform shader uniBDFBitmap;
uniform int uEnableMetaBall;
uniform float2 u_size;
uniform float u_colorArray[20];
uniform float u_corner;
uniform float u_weight;
uniform float u_commonArray[8];
uniform int uEnableBlend;
uniform float3x3 uMatrix;
uniform float4 uMatrixParams;"""

    /** buildShaderString[2] */
    const val BLEND_UNIFORM_PREFIX: String = """uniform float["""

    /** buildShaderString[3] */
    const val BLEND_UNIFORM_SUFFIX: String = """] u_multiBlendParams;"""

    /** buildShaderString[4] */
    const val CONSTS: String = """const float EPS = 1e-6;
const float PI = 3.1415926;
const float ANTIALIASING = 1.5;"""

    /** buildShaderString[5] */
    const val STRUCTS: String = """ struct CommonDataRect{
     float2 halfResolution;
     float2 pos;
     float2 halfSize;
     float coner;
     float weight;
};
struct ShapeResult {float sdf;float mix_c;};"""

    /** buildShaderString[6] */
    const val MAIN_HEAD: String = """half4 main(float2 position) {"""

    /** buildShaderString[7] */
    const val MAIN_MATRIX: String = """float2 matrixScale = max(float2(0.0000001), float2(uMatrixParams[0], uMatrixParams[1]));
float2 matrixTrans = float2(uMatrixParams[2], uMatrixParams[3]);
float2 mapCoords = (uMatrix * float3((position - matrixTrans) / matrixScale / matrixScale, 0.0)).xy;
half4 outputCol = half4(uniBDFBitmap.eval(mapCoords).rgb, 1.0);"""

    /** buildShaderString[8] */
    const val MAIN_RAW_COORDS_COLOR: String = """half4 rawCol = outputCol;
float2 coords = float2(position.x, u_commonArray[1]*2.0-position.y);
CommonDataRect rectData = getCommonDataRect(coords);
half4 inputColor = getColor(rectData);
outputCol = mix(outputCol, half4(inputColor.rgb, 1.0), inputColor.a);"""

    /** buildShaderString[10] */
    const val SDF_INIT: String = """float sdf = 1.0;
float mix_c = 1.0;"""

    /** buildShaderString[11] (CornerType.G2) */
    const val SDF_G2: String = """
    sdf = smoothSDF_D(rectData.pos, rectData.halfSize, rectData.coner, rectData.weight);
"""

    /** buildShaderString[13] (CornerType.FULL) */
    const val SDF_FULL: String = """
    sdf = RBox(rectData.pos, rectData.halfSize, rectData.coner);
"""

    /** buildShaderString[14] */
    const val SHAPE_RESULT: String = """ShapeResult shapeResult = ShapeResult(sdf, mix_c);"""

    /** buildShaderString[15] */
    const val SHAPE_CHECK: String = """     float shape = smoothstep(0.0, -ANTIALIASING, shapeResult.sdf)*shapeResult.mix_c;
//     return half4((sin(shapeResult.sdf)+1.0)*0.5,shape,0.0,1.0);
     if(shape < EPS){
        return half4(0.0);
     }"""

    /** buildShaderString[17] */
    const val RETURN_SHAPED: String = """return outputCol*shape;}"""

    /** appendBaseMethodString[0] */
    const val BASE_SOFT_LIGHT: String = """float softLight(float A,float B) {
    float l=B-(1.-2.*A)*B*(1.-B);
    float h=B+(2.*A-1.)*(sqrt(B)-B);
    return mix(l,h,step(.5,A));
}"""

    /** appendBaseMethodString[1] */
    const val BASE_COMMON_HEAD: String = """CommonDataRect getCommonDataRect(float2 coords) {
    CommonDataRect rectData;
    rectData.halfResolution = float2(u_commonArray[0], u_commonArray[1]);"""

    /** appendBaseMethodString[2] */
    const val BASE_GET_COLOR: String = """vec4 getColor(CommonDataRect rectData){
    vec4 resultColor = vec4(0.0);

    float type = u_colorArray[0];
    float numColor = u_colorArray[1];
    if(numColor <= 1.5){
        resultColor = vec4(u_colorArray[2], u_colorArray[3], u_colorArray[4], u_colorArray[5]);
        return resultColor;
    }

    vec2 halfSize = rectData.halfSize;
    vec2 u_size = halfSize*2.0;
    vec2 pos = rectData.pos;

    vec2 dir = vec2(1.0, 0.0);
    vec2 origin = vec2(0.0, 0.0);

    if(type < 0.5){
        dir = vec2(0.0, -u_size.y);
        origin = vec2(0.0, halfSize.y);
    }else if(type < 1.5){
        dir = vec2(-u_size.x, -u_size.y);
        origin = vec2(halfSize.x, halfSize.y);
    }else if(type < 2.5){
        dir = vec2(-u_size.x, 0.0);
        origin = vec2(halfSize.x, 0.0);
    }else if(type < 3.5){
        dir = vec2(-u_size.x, u_size.y);
        origin = vec2(halfSize.x, -halfSize.y);
    }else if(type < 4.5){
        dir = vec2(0.0, u_size.y);
        origin = vec2(0.0, -halfSize.y);
    }else if(type < 5.5){
        dir = vec2(u_size.x, u_size.y);
        origin = vec2(-halfSize.x, -halfSize.y);
    }else if(type < 6.5){
        dir = vec2(u_size.x, 0.0);
        origin = vec2(-halfSize.x, 0.0);
    }else if(type < 7.5){
        dir = vec2(u_size.x, -u_size.y);
        origin = vec2(-halfSize.x, halfSize.y);
    }

    float valueDot = dot(pos-origin, normalize(dir))/max(length(dir),0.001)*(numColor-1.0);
    vec4 col1 = vec4(u_colorArray[2], u_colorArray[3], u_colorArray[4], u_colorArray[5]);
    vec4 col2 = vec4(u_colorArray[6], u_colorArray[7], u_colorArray[8], u_colorArray[9]);
    vec4 col3 = vec4(u_colorArray[10], u_colorArray[11], u_colorArray[12], u_colorArray[13]);
    vec4 col4 = vec4(u_colorArray[14], u_colorArray[15], u_colorArray[16], u_colorArray[17]);
    if(valueDot<1.0){
        resultColor = mix(col1,col2,valueDot);
    }else if(valueDot<2.0){
        resultColor = mix(col2,col3,valueDot-1.0);
    }else{
        resultColor = mix(col3,col4,valueDot-2.0);
    }
    // resultColor = vec4(vec3(valueDot), 1.0);
    return resultColor;
}"""

    /** appendBaseMethodString[3] */
    const val BASE_RANDOM: String = """float random(float2 st) {
    return fract(sin(dot(st.yx,float2(79.1214,78.233)))*43760.5453);
}"""

    /** appendBaseMethodString[5] (non-metaball) */
    const val BASE_COMMON_TAIL: String = """rectData.pos = coords.xy - float2(u_commonArray[2], u_commonArray[3]);
    rectData.halfSize = float2(u_commonArray[4], u_commonArray[5]);
    rectData.coner =  u_commonArray[6];
    rectData.weight = u_commonArray[7];"""

    /** appendBaseMethodString[6] */
    const val BASE_RETURN_RECT: String = """return rectData;}"""

    /** appendCornerAlgorithmConstantsString (G2) */
    const val CORNER_CONSTANTS_G2: String = """
    const float DEFAULT_TRANSITION_PIXELS = 4.0;
    const float kAbs = 1.0;
    const float rRef = 80.0;
    const float kMax = 26.6;
    const float junctionXBand = 70.0;
    const float junctionYBand = 60.0;
    const float junctionPower = 1.0;
"""

    /** appendCornerAlgorithmMethodString[0] */
    const val CORNER_RBOX: String = """float RBox(float2 p,float2 b,float r){
    float2 q=abs(p)-b+r;
    return min(max(q.x,q.y),0.)+length(max(q,0.))-r;
}"""

    /** appendCornerAlgorithmMethodString[1] (G2) */
    const val CORNER_G2_METHODS: String = """
    float smoothAbs(float x, float k) {
        return sqrt(x * x + k * k);
    }
    float smoothMaxSqrt(float a, float b, float k) {
        float d = a - b;
        return 0.5 * (a + b + sqrt(d * d + k * k));
    }
    float sdCapsule(float2 pLocal, float2 halfSize) {
        bool isVertical = halfSize.x < halfSize.y;
        float2 hs = isVertical ? halfSize.yx : halfSize;
        float2 pl = isVertical ? pLocal.yx : pLocal;

        float2 q = float2(smoothAbs(pl.x, kAbs), smoothAbs(pl.y, kAbs));
        float r = hs.y;
        float a = max(hs.x - r, 0.0);

        // float scale = r / max(rRef, 1e-3);
        float scale = r * 0.0125;
        float kMaxEff = kMax * scale;
        float xBandEff = junctionXBand * scale;
        float yBandEff = junctionYBand * scale;

        float s = q.x - a;
        float xHard = max(s, 0.0);
        float xSoft = (kMaxEff > 0.0) ? smoothMaxSqrt(s, 0.0, kMaxEff) : xHard;
        float wx = 1.0 - smoothstep(0.0, max(xBandEff, 1e-3), abs(s));
        float wy = smoothstep(r - max(yBandEff, 1e-3), r, q.y);
        // float w = pow(clamp(wx * wy, 0.0, 1.0), junctionPower);
        float w = clamp(wx * wy, 0.0, 1.0);
        float x = mix(xHard, xSoft, w);
        return length(float2(x, q.y)) - r;
    }
    float powFast(float x, float n) {
        // 保护极小值，防止 log2(0)
        x = max(x, 1e-8);
        return exp2(log2(x) * n);
    }
    float lpNorm(float2 v, float n) {
        v = abs(v);
        float m = max(v.x, v.y);
        if (m < 1e-8) return 0.0;
        float2 u = v / m;
        float s = powFast(u.x, n) + powFast(u.y, n);
        return m * exp2(log2(max(s, EPS)) / n);
    }
    float lpNorm4(float2 v) {
        v = abs(v);
        float2 v2 = v * v;
        float2 v4 = v2 * v2;
        return sqrt(sqrt(max(v4.x + v4.y, 0.0)));
    }
    float sdRoundRect(float2 p, float2 halfSize, float r, float n) {
        float2 q = abs(p) - halfSize + float2(r);
        float nClamped = max(n, 2.0);
        float dCorner = (abs(nClamped - 4.0) < 1e-3) ? lpNorm4(max(q, 0.0)) : lpNorm(max(q, 0.0), nClamped);
        if (q.x > 0.0 && q.y > 0.0) return dCorner - r;
        else return max(q.x, q.y) - r;
    }
    float smoothSDF_D(float2 p, float2 b, float corner, float weight){
        float rectSdf = 0.0;
        float d_corner_zone = 0.0;
        if (weight  < 2.0) {
            if(weight  > 1.005){
                float t = smoothstep(2.0, 1.0, weight);
                float d_G2 = sdRoundRect( p, b, corner, 2.0);
                float d_Capsule = sdCapsule( p, b);
                rectSdf = mix(d_G2, d_Capsule, t);
            }
            else
            {
                rectSdf = sdCapsule( p, b);
            }
        } else {
            rectSdf = sdRoundRect( p, b, corner, weight);
        }
        // 计算抗锯齿因子 (注意区间：从直线区走向圆角区)
        return rectSdf;
    }
    """

    /** GradientStrokeEffect.appendHeaderUniforms */
    const val STROKE_UNIFORM: String = """uniform float u_edgeArray[16];"""

    /** appendGradientStrokeMethodString[0] */
    const val STROKE_GET_DIS: String = """float getDis(float2 pos,float2 halfsize) {
    float2 rect=abs(pos-halfsize);
    return rect.x+rect.y;
}"""

    /** appendGradientStrokeMethodString[1] */
    const val STROKE_BLEND_EDGE_HEAD: String = """half4 blendEdge(CommonDataRect rectData, half4 color, half4 rawColor, float d, float mix_c) {
    float3 uRectLineColor = float3(u_edgeArray[0], u_edgeArray[1], u_edgeArray[2]);
    float2 uRectLineNear = float2(u_edgeArray[3], u_edgeArray[4]);
    float2 uRectLineFar = float2(u_edgeArray[5], u_edgeArray[6]);
    float2 uRectLineAlpha = float2(u_edgeArray[7], u_edgeArray[8]);
    half4 uRectLineFade = half4(u_edgeArray[9], u_edgeArray[10], u_edgeArray[11], u_edgeArray[12]);
    float uAngle = u_edgeArray[13];
    float uRectLinePara1 = u_edgeArray[14];
    float uRectLinePara2 = u_edgeArray[15];
    float2 rectLineNear=uRectLineNear;
    float2 rectLineFar=uRectLineFar;
    half4 rectLineFade=uRectLineFade;
    if(d<-max(rectLineNear.y,rectLineFar.y)) {
        return color;
    }
    float distanceAll = (rectData.halfSize.x+rectData.halfSize.y)*2.0;
    float2 halfSize = rectData.halfSize;
    float ratio = mod(uAngle+rectData.halfSize.x/distanceAll*0.5+0.5,1.0);
    float2 dir_pos= normalize(rectData.pos);
    float2 dirAbs_pos = abs(dir_pos);
    float2 pos_n = min(float2(dirAbs_pos.xy*halfSize.yx/max(float2(.001),dirAbs_pos.yx)),halfSize)*sign(dir_pos);
    float2 halfSize_symobol = float2(-halfSize.y,halfSize.x);
    float flag = mix(-1.0,1.0, step(ratio,0.5))*dot(halfSize_symobol,pos_n);
    float dis_point = distanceAll*min(ratio,1.0-ratio)*2.0;
    float dis_pos = getDis(pos_n,halfSize);
    float distance_near = mix(dis_point+dis_pos,abs(dis_point-dis_pos),step(0.,flag));
    distance_near=min(2.*distanceAll-distance_near,distance_near);
    float lineNearAlpha = uRectLineAlpha.x*smoothstep(rectLineFade.y*distanceAll, rectLineFade.x*distanceAll, distance_near);
    float lineFarAlpha = uRectLineAlpha.y*smoothstep(rectLineFade.w*distanceAll, rectLineFade.z*distanceAll, distanceAll-distance_near);
    float lineNearSdf=smoothstep(-rectLineNear.y,-rectLineNear.x,d);
    float lineFarSdf=smoothstep(-rectLineFar.y,-rectLineFar.x,d);
    if(uRectLinePara2 > EPS) {
        lineNearSdf = pow(lineNearSdf, uRectLinePara1)*uRectLinePara2+(1.0-uRectLinePara2)*lineNearSdf;
        lineFarSdf = pow(lineFarSdf, uRectLinePara1)*uRectLinePara2+(1.0-uRectLinePara2)*lineFarSdf;
    }
    lineNearAlpha*=lineNearSdf;
    lineFarAlpha*=lineFarSdf;
    float lineAlpha = clamp(lineNearAlpha+lineFarAlpha,0.,1.);"""

    /** appendGradientStrokeMethodString[3] (EdgeType.OVERLAY) */
    const val STROKE_TAIL_OVERLAY: String = """    // 提亮亮度
    float gray = clamp(dot(float3(0.2126, 0.7152, 0.0722), rawColor.rgb)*1.2,0.0,1.0);
    //float edgeImprove = 0.1*pow((1.0 - gray), 4.0);
    float edgeImprove = (1.0 - gray);
    edgeImprove *= edgeImprove;
    edgeImprove *= edgeImprove;
    edgeImprove *= 0.1;
    half4 colorRGBA = clamp(rawColor+half4(float3(edgeImprove),0.0),0.0,1.0);
    colorRGBA.rgb = mix(2.0 * colorRGBA.rgb * uRectLineColor.rgb, 1.0 - 2.0 * (1.0 - colorRGBA.rgb) * (1.0 - uRectLineColor.rgb), step(uRectLineColor.rgb, float3(0.5)));
    return mix(color, colorRGBA, lineAlpha*mix_c);
}"""

    /** appendGradientStrokeMainMethodHeadString */
    const val STROKE_MAIN: String = """outputCol = blendEdge(rectData, outputCol, rawCol, shapeResult.sdf, 1.0);"""

    /** InnerShadowEffect.appendHeaderUniforms */
    const val SHADOW_UNIFORM: String = """uniform float[16] u_shadowArray;"""

    /** appendInnerShadowMethodString[0] */
    const val SHADOW_HEAD: String = """half4 blendShadowColor(float2 coords, CommonDataRect rectData, half4 color, float d, float mix_c) {
    float3 uFadeColor = float3(u_shadowArray[0], u_shadowArray[1], u_shadowArray[2]);
    float3 uFadeAlpha = float3(u_shadowArray[3], u_shadowArray[4], u_shadowArray[5]);
    float uFadeIn = u_shadowArray[6];
    float2 uFadeOffset = float2(u_shadowArray[7], u_shadowArray[8]);
    float2 uFadeScale = float2(u_shadowArray[9], u_shadowArray[10]);
    float uFadeInPara1 =  u_shadowArray[11];
    float uFadeInPara2 =  u_shadowArray[12];
    float uFadeOut = u_shadowArray[13];
    float uFadeOutPara1 =  u_shadowArray[14];
    float uFadeOutPara2 = u_shadowArray[15];
    float preCalcMinC = min(rectData.halfSize.x,rectData.halfSize.y);
    float2 fadeConer;
    fadeConer.y = min(preCalcMinC, max(uFadeOut*1.2, rectData.coner));
  
    float fadeAlpha = 0.0;
    float3 fadeAlphaVec3 = uFadeAlpha;
    float gray = clamp((dot(float3(0.2126, 0.7152, 0.0722), color.rgb) - 0.6) * 1.6, 0.0, 1.0);
    fadeAlphaVec3 =  fadeAlphaVec3*(1.0 - gray)*(1.0-gray);"""

    /** appendInnerShadowMethodString[1] (G2) */
    const val SHADOW_FADE_IN_G2: String = """if(any(greaterThan(fadeAlphaVec3.xy, float2(EPS)))) {
    // FadeIn阴影坐标偏移
    float2 pos_new = (rectData.pos-uFadeOffset);
    float fadeLine = uFadeIn*-1.0;
    float fadeSdf = fadeLine;
    float2 halfSizeFade = rectData.halfSize*uFadeScale;
    fadeConer.x = min(min(halfSizeFade.x, halfSizeFade.y),max(uFadeIn*1.2,rectData.coner));
    // 仅对必要渐变区域进行sdf距离场进行计算
    if(rectData.weight<2.0 || any(greaterThanEqual(abs(pos_new), halfSizeFade - float2(fadeConer.x)))) {
        fadeSdf = smoothSDF_D(pos_new, halfSizeFade, fadeConer.x, rectData.weight);
        float alpha = smoothstep(fadeLine,0.0,fadeSdf)*smoothstep(fadeLine, 0.0, d);
        if(uFadeInPara2>EPS) {
            alpha = pow(alpha, uFadeInPara1)*uFadeInPara2+(1.0-uFadeInPara2)*alpha;
        }
        alpha = alpha*(fadeAlphaVec3.x-fadeAlphaVec3.y) + fadeAlphaVec3.y ;
        fadeAlpha = alpha;
    } else {
        fadeAlpha = fadeAlphaVec3.y;
    }
}"""

    /** appendInnerShadowMethodString[2] (G2) */
    const val SHADOW_FADE_OUT_G2: String = """if(fadeAlphaVec3.z>EPS) {
    float fadeLine =  uFadeOut *-1.0;
    float fadeSdf = fadeLine;
    // 仅对必要渐变区域进行sdf距离场进行计算
    if(rectData.weight<2.0 || any(greaterThanEqual(abs(rectData.pos), rectData.halfSize - float2(fadeConer.y)))) {
        // 如果能够复用描边距离场，不进行额外计算，直接复用
        if(abs(fadeConer.y - rectData.coner) < EPS) {
            fadeSdf = d;
        } else {
            fadeSdf = smoothSDF_D(rectData.pos, rectData.halfSize, fadeConer.y, rectData.weight);
        }
        float alpha = smoothstep(fadeLine,0.0,fadeSdf)*smoothstep(fadeLine, 0.0, d);
        if(uFadeOutPara2>EPS) {
            alpha = pow(alpha, uFadeOutPara1)*uFadeOutPara2+(1.0-uFadeOutPara2)*alpha;
        }
        alpha *= fadeAlphaVec3.z ;
        fadeAlpha = mix(fadeAlpha, 1.0,alpha);
        // fadeAlpha += alpha;
    }
}"""

    /** appendInnerShadowMethodString[5] (FULL) */
    const val SHADOW_FADE_IN_FULL: String = """if(any(greaterThan(fadeAlphaVec3.xy, float2(EPS)))) {
    // FadeIn阴影坐标偏移
    float2 pos_new = (rectData.pos-uFadeOffset);
    float fadeLine = uFadeIn*-1.0;
    float fadeSdf = fadeLine;
    float2 halfSizeFade = rectData.halfSize*uFadeScale;
    fadeConer.x = min(min(halfSizeFade.x, halfSizeFade.y),max(uFadeIn*1.2,rectData.coner));
    // 仅对必要渐变区域进行sdf距离场进行计算
    if(any(greaterThanEqual(abs(pos_new), halfSizeFade - float2(fadeConer.x)))) {
        fadeSdf = RBox(pos_new, halfSizeFade, fadeConer.x);
        float alpha = smoothstep(fadeLine,0.0,fadeSdf)*smoothstep(fadeLine, 0.0, d);
        if(uFadeInPara2>EPS) {
            alpha = pow(alpha, uFadeInPara1)*uFadeInPara2+(1.0-uFadeInPara2)*alpha;
        }
        alpha = alpha*(fadeAlphaVec3.x-fadeAlphaVec3.y) + fadeAlphaVec3.y ;
        fadeAlpha = alpha;
    } else {
        fadeAlpha = fadeAlphaVec3.y;
    }
}"""

    /** appendInnerShadowMethodString[6] (FULL) */
    const val SHADOW_FADE_OUT_FULL: String = """if(fadeAlphaVec3.z>EPS) {
    float fadeLine =  uFadeOut *-1.0;
    float fadeSdf = fadeLine;
    // 仅对必要渐变区域进行sdf距离场进行计算
    if(any(greaterThanEqual(abs(rectData.pos), rectData.halfSize - float2(fadeConer.y)))) {
        // 如果能够复用描边距离场，不进行额外计算，直接复用
        if(abs(fadeConer.y - rectData.coner) < EPS) {
            fadeSdf = d;
        } else {
            fadeSdf = RBox(rectData.pos, rectData.halfSize, fadeConer.y);
        }
        float alpha = smoothstep(fadeLine,0.0,fadeSdf)*smoothstep(fadeLine, 0.0, d);
        if(uFadeOutPara2>EPS) {
            alpha = pow(alpha, uFadeOutPara1)*uFadeOutPara2+(1.0-uFadeOutPara2)*alpha;
        }
        alpha *= fadeAlphaVec3.z ;
        fadeAlpha = mix(fadeAlpha, 1.0,alpha);
        // fadeAlpha += alpha;
    }
}"""

    /** appendInnerShadowMethodString[7] */
    const val SHADOW_TAIL: String = """    // 内阴影噪点计算
    float2 uv_pos=coords.xy*0.013;
    float n=clamp((random(uv_pos)-.5)*0.008+.5,0.,1.);
    fadeAlpha=clamp(softLight(n,fadeAlpha),0.0,1.0);
    half4 fadeColor = half4(uFadeColor, fadeAlpha*mix_c);
    fadeColor.rgb = color.rgb+fadeColor.rgb;
    return half4(clamp(mix(color.rgb, fadeColor.rgb, fadeColor.a), 0.0,1.0),1.0);
}"""

    /** appendInnerShadowMainMethodString */
    const val SHADOW_MAIN: String = """outputCol = blendShadowColor(coords, rectData, outputCol, shapeResult.sdf, 1.0);"""

    /** appendBlendOptionMethodString[0] */
    const val DO_BLEND_HEAD: String = """vec4 doBlend(vec4 col, float blendMode, vec4 blendColor) {"""

    /** appendBlendOptionMethodString[11] */
    const val DO_BLEND_RETURN: String = """return col;}"""

    /** appendBlendMainMethodString[0] */
    const val BLEND_MAIN_HEAD: String = """if (uEnableBlend != 0) {"""

    /** appendBlendMainMethodString[1] */
    const val BLEND_MAIN_LOOP_HEAD: String = """
            for (int i = 0; i < """

    /** appendBlendMainMethodString[2] */
    const val BLEND_MAIN_LOOP_TAIL: String = """; i += 5) {
                outputCol = doBlend(outputCol, u_multiBlendParams[i], 
                    vec4(u_multiBlendParams[i + 1], u_multiBlendParams[i + 2], u_multiBlendParams[i + 3], u_multiBlendParams[i + 4])
                );}"""

    /** appendBlendMainMethodString[3] */
    const val BLEND_MAIN_CLOSE: String = """}"""

    /** appendBlendAlgorithmMethodString — index i is gated by mask bit (0x2 shl i), i.e. 0x2,0x4,0x8,0x10,0x20,0x40,0x80,0x100,0x200 */
    val BLEND_ALGORITHMS: List<Pair<Int, String>> = listOf(
        0x2 to """
    float overlay(float s, float d) {
        return (d < 0.5) ? 2.0 * s * d : 1.0 - 2.0 * (1.0 - s) * (1.0 - d);
    }
    vec3 overlay(vec3 s, vec3 d) {
        vec3 c;c.x = overlay(s.x,d.x);c.y = overlay(s.y,d.y);c.z = overlay(s.z,d.z);return c;
    }""",
        0x4 to """
    float colorDodge(float s, float d) {return d / (1.0 - s + 0.00000001);}
    vec3 colorDodge(vec3 s, vec3 d) {
        vec3 c;c.x = colorDodge(s.x,d.x);c.y = colorDodge(s.y,d.y);c.z = colorDodge(s.z,d.z);return c;
    }""",
        0x8 to """
    vec4 colorDodgeBlend(vec4 src, vec4 dst) {
        float alpha_out = src.a + dst.a - src.a * dst.a;
        vec3 color_out = vec3(0.0);
        for (int i = 0; i < 3; i++) {
            if (dst[i] == 0.0) {
                color_out[i] = src[i] * (1.0 - dst.a);
            } else {
                float c = abs(src.a - src[i]);
                if (c == 0.0) {
                    color_out[i] = src.a * dst.a + src[i] * (1.0 - dst.a) + dst[i] * (1.0 - src.a);
                } else {
                    c = min(dst.a, (dst[i] * src.a) / (c + 0.00000001));
                    color_out[i] = (c * src.a + src[i] * (1.0 - dst.a)) + dst[i] * (1.0 - src.a);
                }
            }
        }
        return vec4(color_out, alpha_out);
    }""",
        0x10 to """
    vec3 luminosity( vec3 s, vec3 d ) {
        float dLum = dot(d, vec3(0.3, 0.59, 0.11));
        float sLum = dot(s, vec3(0.3, 0.59, 0.11));
        float lum = sLum - dLum;
        vec3 c = d + lum;
        float minC = min(min(c.x, c.y), c.z);
        float maxC = max(max(c.x, c.y), c.z);
        if(minC < 0.0) return sLum + ((c - sLum) * sLum) / (sLum - minC);
        else if(maxC > 1.0) return sLum + ((c - sLum) * (1.0 - sLum)) / (maxC - sLum);
        else return c;
    }""",
        0x20 to """
    vec4 lighter(vec4 src, vec4 dst) {
        float r = (1.0 - dst.a) * src.r + (1.0 - src.a) * dst.r + max(src.r, dst.r);
        float g = (1.0 - dst.a) * src.g + (1.0 - src.a) * dst.g + max(src.g, dst.g);
        float b = (1.0 - dst.a) * src.b + (1.0 - src.a) * dst.b + max(src.b, dst.b);
        float a = src.a + dst.a  - src.a * dst.a;
        return vec4(r, g, b, a);
    }""",
        0x40 to """
    vec3 rgb2hsv(vec3 c) {
        vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
        vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
        vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
        float d = q.x - min(q.w, q.y);
        float e = 1.0e-10;
        return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
    }
    vec3 hsv2rgb(vec3 c) {
        vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
        vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
        return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
    }
    vec4 saturation(vec4 src, vec4 dst) {
        float a = src.a + dst.a - src.a * dst.a;
        vec3 srcHsv = rgb2hsv(src.rgb);
        vec3 dstHsv = rgb2hsv(dst.rgb);
        dstHsv.y = srcHsv.y;
        return vec4(hsv2rgb(dstHsv), a);
    }""",
        0x80 to """
    float softLight(vec2 s, vec2 d) {
        if (2.0*s.x <= s.y) {
            return (d.x*d.x*(s.y - 2.0*s.x) / (d.y + 0.00000001)) + (1.0 - d.y)*s.x + d.x*(-s.y + 2.0*s.x + 1.0);
        } else if (4.0 * d.x <= d.y) {
            float DSqd = d.x*d.x;
            float DCub = DSqd*d.x;
            float DaSqd = d.y*d.y;
            float DaCub = DaSqd*d.y;
            return (DaSqd*(s.x - d.x*(3.0*s.y - 6.0*s.x - 1.0)) + 12.0*d.y*DSqd*(s.y - 2.0*s.x) - 16.0*DCub * (s.y - 2.0*s.x) - DaCub*s.x) / (DaSqd + 0.00000001);
        } else {
            return d.x*(s.y - 2.0*s.x + 1) + s.x - sqrt(d.y*d.x)*(s.y - 2.0*s.x) - d.y*s.x;
        }
    }
    vec4 soft_light(vec4 src, vec4 dst) {
        if (dst.a == 0.0) { return src; }
        float a = src.a + (1.0 - src.a) * dst.a;
        float r = softLight(vec2(src.r, src.a), vec2(dst.r, dst.a));
        float g = softLight(vec2(src.g, src.a), vec2(dst.g, dst.a));
        float b = softLight(vec2(src.b, src.a), vec2(dst.b, dst.a));
        return vec4(clamp(r, 0.0, 1.0), clamp(g, 0.0, 1.0), clamp(b, 0.0, 1.0), a);
    }""",
        0x100 to """
    vec4 plusDarker(vec4 src, vec4 dst) {
        float r = clamp(src.r + dst.r - 1.0, 0.0, 1.0);
        float g = clamp(src.g + dst.g - 1.0, 0.0, 1.0);
        float b = clamp(src.b + dst.b - 1.0, 0.0, 1.0);
        float a = clamp(src.a + dst.a - 1.0, 0.0, 1.0);
        return vec4(r, g , b, a);
    }""",
        0x200 to """
    vec4 plusLighter(vec4 src, vec4 dst) {
        float r = clamp(src.r + dst.r, 0.0, 1.0);
        float g = clamp(src.g + dst.g, 0.0, 1.0);
        float b = clamp(src.b + dst.b, 0.0, 1.0);
        float a = clamp(src.a + dst.a, 0.0, 1.0);
        return vec4(r, g , b, a);
    }""",
    )

    /** appendBlendOptionMethodString — `if (blendMode == m)` lines, gated by mask bit (1 shl (m-1)) */
    val BLEND_OPTIONS: List<Pair<Int, String>> = listOf(
        0x1 to """if (blendMode == 1) { col.xyz = mix(col.xyz, blendColor.xyz, blendColor.w);}""",
        0x2 to """if (blendMode == 2) { col.xyz = mix(col.xyz, overlay(blendColor.xyz, col.xyz), blendColor.w);}""",
        0x4 to """if (blendMode == 3) { col.xyz = mix(col.xyz, colorDodge(blendColor.xyz, col.xyz), blendColor.w);}""",
        0x8 to """if (blendMode == 4) { col = colorDodgeBlend(blendColor, col);}""",
        0x10 to """if (blendMode == 5) { col.xyz = mix(col.xyz, luminosity(blendColor.xyz, col.xyz), blendColor.w);}""",
        0x20 to """if (blendMode == 6) { col = lighter(blendColor, col);}""",
        0x40 to """if (blendMode == 7) { col = saturation(blendColor, col);}""",
        0x80 to """if (blendMode == 8) { col = soft_light(blendColor, col);}""",
        0x100 to """if (blendMode == 9) { col = plusDarker(blendColor, col);}""",
        0x200 to """if (blendMode == 10) {col = plusLighter(blendColor, col);}""",
    )
}
