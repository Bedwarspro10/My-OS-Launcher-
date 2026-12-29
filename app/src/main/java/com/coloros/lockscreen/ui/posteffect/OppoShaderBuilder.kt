package com.coloros.lockscreen.ui.posteffect

/** Mirror of `com.oplus.posteffect.params.CornerType` (ordinal order preserved). Only FULL and G2 are ported. */
internal enum class CornerType { NONE, FULL, CONIC, G2 }

/**
 * Kotlin mirror of `BlurDrawableShaderBaseStringKt.buildShaderString` for the non-metaball path.
 * Assembly order, mask gating and `trimIndent()` calls follow the smali 1:1; all AGSL text comes from [OppoAgslSource].
 *
 * Effect order (IShaderEffect.getOrder): GradientStrokeEffect = 0xC8, InnerShadowEffect = 0x12C.
 */
internal object OppoShaderBuilder {

    fun build(
        blendMask: Int,
        blendParamCount: Int,
        cornerType: CornerType,
        strokeEnabled: Boolean,
        innerShadowEnabled: Boolean,
    ): String {
        require(cornerType == CornerType.G2 || cornerType == CornerType.FULL) {
            "Only CornerType.G2 and CornerType.FULL are ported"
        }
        val sb = StringBuilder()
        val s = OppoAgslSource

        // uniforms
        sb.append(s.BASE_UNIFORMS)
        if (blendParamCount > 0) {
            sb.append(s.BLEND_UNIFORM_PREFIX).append(blendParamCount * 5).append(s.BLEND_UNIFORM_SUFFIX)
        }
        if (strokeEnabled) sb.append(s.STROKE_UNIFORM)
        if (innerShadowEnabled) sb.append(s.SHADOW_UNIFORM)

        // constants / structs
        sb.append(s.CONSTS)
        sb.append(s.STRUCTS)
        if (cornerType == CornerType.G2) sb.append(s.CORNER_CONSTANTS_G2.trimIndent())

        // base methods (appendBaseMethodString order: getColor, random, softLight, getCommonDataRect)
        sb.append(s.BASE_GET_COLOR).append(s.BASE_RANDOM).append(s.BASE_SOFT_LIGHT).append(s.BASE_COMMON_HEAD)
        sb.append(s.BASE_COMMON_TAIL).append(s.BASE_RETURN_RECT)

        // blend algorithms + doBlend
        for ((bit, text) in s.BLEND_ALGORITHMS) if ((blendMask and bit) != 0) sb.append(text)
        if (blendMask != 0) {
            sb.append(s.DO_BLEND_HEAD)
            var first = true
            for ((bit, line) in s.BLEND_OPTIONS) {
                if ((blendMask and bit) != 0) {
                    sb.append(((if (first) "" else "else ") + line).trimIndent())
                    first = false
                }
            }
            sb.append(s.DO_BLEND_RETURN)
        }

        // corner algorithm methods
        sb.append(s.CORNER_RBOX)
        sb.append(if (cornerType == CornerType.G2) s.CORNER_G2_METHODS.trimIndent() else "")

        // effect method definitions
        if (strokeEnabled) sb.append(s.STROKE_GET_DIS).append(s.STROKE_BLEND_EDGE_HEAD).append(s.STROKE_TAIL_OVERLAY)
        if (innerShadowEnabled) {
            sb.append(s.SHADOW_HEAD)
            if (cornerType == CornerType.G2) sb.append(s.SHADOW_FADE_IN_G2).append(s.SHADOW_FADE_OUT_G2)
            else sb.append(s.SHADOW_FADE_IN_FULL).append(s.SHADOW_FADE_OUT_FULL)
            sb.append(s.SHADOW_TAIL)
        }

        // main
        sb.append(s.MAIN_HEAD)
        sb.append(s.MAIN_MATRIX)
        sb.append(s.BLEND_MAIN_HEAD)
        if (blendMask != 0 && blendParamCount > 0) {
            sb.append(
                (s.BLEND_MAIN_LOOP_HEAD + blendParamCount * 5 + s.BLEND_MAIN_LOOP_TAIL).trimIndent()
            )
        }
        sb.append(s.BLEND_MAIN_CLOSE)
        sb.append(s.MAIN_RAW_COORDS_COLOR)
        sb.append(s.SDF_INIT)
        sb.append((if (cornerType == CornerType.G2) s.SDF_G2 else s.SDF_FULL).trimIndent())
        sb.append(s.SHAPE_RESULT)
        sb.append(s.SHAPE_CHECK)
        if (strokeEnabled) sb.append(s.STROKE_MAIN)
        if (innerShadowEnabled) sb.append(s.SHADOW_MAIN)
        sb.append(s.RETURN_SHAPED)
        return sb.toString()
    }
}
