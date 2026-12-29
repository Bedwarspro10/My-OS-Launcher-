package com.coloros.lockscreen.ui.posteffect


/**
 * Source-derived ColorOS 17 Launcher Liquid Acrylic catalogue.
 *
 * Material entries are copied from defpackage.lg1 / kg1.
 * Edge entries are copied from defpackage.wg1 / ug1.
 * Spotlight and spring values are copied from defpackage.wo1 / so1 and lm8 / km8.
 *
 * Values are preserved as source data. This file does not claim that Android's
 * public Compose/AGSL APIs reproduce OEM private SurfaceFlinger behavior.
 */
enum class OemBlendMode { SRC_OVER, COLOR_DODGE, LUMINOSITY, OVERLAY }

data class MaterialPreset(
    val blurRadiusPx: Float,
    val firstColor: String,
    val firstMode: OemBlendMode,
    val secondColor: String,
    val secondMode: OemBlendMode,
)

data class EdgePreset(
    val sourceName: String,
    val strokeType: Int,
    val lineAlpha: Float,
    val lineWidthDp: Float,
    val fadeInAlpha: Float,
    val fadeOutAlpha: Float,
    val fadeWidthScale: Float,
)

data class SpotlightPreset(
    val blendMode: OemBlendMode,
    val intensity: Float,
    val startRadius: Float,
    val activeRadius: Float,
    val releaseRadius: Float,
    val lightHeight: Float,
    val ambient: Float,
    val diffuse: Float,
    val dither: Float,
    val noise: Float,
)

object ColorOS17LiquidAcrylicOemData {
    /** All 24 entries b..y from lg1.<clinit>, in source order. */
    val materialPresets: Map<String, MaterialPreset> = linkedMapOf(
        "b" to MaterialPreset(0.0f, "#00000000", OemBlendMode.SRC_OVER, "#00000000", OemBlendMode.SRC_OVER),
        "c" to MaterialPreset(0.0f, "#66333333", OemBlendMode.COLOR_DODGE, "#99F5F5F5", OemBlendMode.LUMINOSITY),
        "d" to MaterialPreset(0.0f, "#D6333333", OemBlendMode.COLOR_DODGE, "#66F5F5F5", OemBlendMode.LUMINOSITY),
        "e" to MaterialPreset(20.0f, "#66333333", OemBlendMode.COLOR_DODGE, "#99F5F5F5", OemBlendMode.LUMINOSITY),
        "f" to MaterialPreset(25.0f, "#B3666666", OemBlendMode.COLOR_DODGE, "#99F5F5F5", OemBlendMode.LUMINOSITY),
        "g" to MaterialPreset(25.0f, "#1A6E6E6E", OemBlendMode.COLOR_DODGE, "#24F1F1F1", OemBlendMode.LUMINOSITY),
        "h" to MaterialPreset(25.0f, "#CCFFFFFF", OemBlendMode.SRC_OVER, "#00FFFFFF", OemBlendMode.SRC_OVER),
        "i" to MaterialPreset(25.0f, "#3F333333", OemBlendMode.OVERLAY, "#3FFFFFFF", OemBlendMode.LUMINOSITY),
        "j" to MaterialPreset(25.0f, "#7F333333", OemBlendMode.COLOR_DODGE, "#99EFEFEF", OemBlendMode.LUMINOSITY),
        "k" to MaterialPreset(40.0f, "#66A3A1A1", OemBlendMode.COLOR_DODGE, "#99F5F5F5", OemBlendMode.LUMINOSITY),
        "l" to MaterialPreset(40.0f, "#144E4E4E", OemBlendMode.COLOR_DODGE, "#14606060", OemBlendMode.LUMINOSITY),
        "m" to MaterialPreset(0.0f, "#66A3A3A3", OemBlendMode.COLOR_DODGE, "#CEF5F5F5", OemBlendMode.LUMINOSITY),
        "n" to MaterialPreset(0.0f, "#9A9B9B9B", OemBlendMode.COLOR_DODGE, "#9ACECECE", OemBlendMode.LUMINOSITY),
        "o" to MaterialPreset(0.0f, "#CC262626", OemBlendMode.SRC_OVER, "#B37F7F7F", OemBlendMode.OVERLAY),
        "p" to MaterialPreset(0.0f, "#CC262626", OemBlendMode.SRC_OVER, "#B37F7F7F", OemBlendMode.OVERLAY),
        "q" to MaterialPreset(20.0f, "#CC262626", OemBlendMode.SRC_OVER, "#B37F7F7F", OemBlendMode.OVERLAY),
        "r" to MaterialPreset(25.0f, "#80666666", OemBlendMode.OVERLAY, "#B3262626", OemBlendMode.LUMINOSITY),
        "s" to MaterialPreset(25.0f, "#33FFFFFF", OemBlendMode.SRC_OVER, "#00FFFFFF", OemBlendMode.SRC_OVER),
        "t" to MaterialPreset(25.0f, "#3F333333", OemBlendMode.OVERLAY, "#3FFFFFFF", OemBlendMode.LUMINOSITY),
        "u" to MaterialPreset(25.0f, "#7F7F7F7F", OemBlendMode.OVERLAY, "#99262626", OemBlendMode.LUMINOSITY),
        "v" to MaterialPreset(40.0f, "#A6505050", OemBlendMode.LUMINOSITY, "#4CA7A7A7", OemBlendMode.OVERLAY),
        "w" to MaterialPreset(40.0f, "#33B2B2B2", OemBlendMode.LUMINOSITY, "#33303030", OemBlendMode.OVERLAY),
        "x" to MaterialPreset(0.0f, "#DA888888", OemBlendMode.LUMINOSITY, "#80A8A8A8", OemBlendMode.OVERLAY),
        "y" to MaterialPreset(0.0f, "#EE474747", OemBlendMode.LUMINOSITY, "#CE8D8D8D", OemBlendMode.OVERLAY),
    )

    /** All non-zero edge presets exported by wg1.<clinit>; zero presets are included too. */
    val edgePresets: List<EdgePreset> = listOf(
        EdgePreset("a", 0, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
        EdgePreset("b", 1, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
        EdgePreset("c", 2, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
        EdgePreset("d", 1, 0.2f, 2.2f, 0.1f, 1.0f, 1.15f),
        EdgePreset("e", 1, 0.09f, 2.2f, 0.003f, 0.3f, 1.15f),
        EdgePreset("f", 1, 0.2f, 2.0f, 0.1f, 1.0f, 1.0f),
        EdgePreset("g", 1, 0.06f, 2.0f, 0.03f, 0.3f, 1.0f),
        EdgePreset("h", 1, 0.25f, 2.5f, 0.1f, 1.0f, 1.0f),
        EdgePreset("i", 1, 0.075f, 2.5f, 0.03f, 0.3f, 1.0f),
        EdgePreset("j", 1, 0.2f, 2.2f, 0.15f, 1.0f, 1.0f),
        EdgePreset("k", 1, 0.06f, 2.2f, 0.045f, 0.3f, 1.0f),
        EdgePreset("l", 1, 0.2f, 2.3f, 0.1f, 1.0f, 1.0f),
        EdgePreset("m", 1, 0.075f, 2.5f, 0.03f, 0.3f, 1.0f),
        EdgePreset("n", 1, 0.6f, 2.5f, 0.15f, 1.0f, 1.15f),
        EdgePreset("o", 1, 0.024f, 2.5f, 0.03f, 0.3f, 1.15f),
        EdgePreset("p", 2, 0.2f, 1.9f, 0.15f, 1.0f, 1.0f),
        EdgePreset("q", 2, 0.06f, 1.9f, 0.045f, 0.3f, 1.0f),
        EdgePreset("r", 2, 0.25f, 2.5f, 0.3f, 1.0f, 1.0f),
        EdgePreset("s", 2, 0.075f, 2.5f, 0.09f, 0.3f, 2.0f),
        EdgePreset("t", 2, 0.5f, 2.0f, 0.01f, 1.0f, 1.15f),
        EdgePreset("u", 2, 0.8f, 1.8f, 0.1f, 0.0f, 1.0f),
        EdgePreset("v", 2, 0.28f, 2.5f, 0.01f, 0.0f, 1.0f),
        EdgePreset("w", 1, 0.3f, 2.8f, 0.1f, 1.0f, 1.0f),
        EdgePreset("x", 1, 0.12f, 2.8f, 0.03f, 0.3f, 1.0f),
        EdgePreset("y", 1, 0.5f, 2.8f, 0.1f, 1.0f, 1.0f),
        EdgePreset("z", 1, 0.15f, 2.8f, 0.03f, 0.3f, 1.0f),
        EdgePreset("A", 1, 0.5f, 2.8f, 0.05f, 1.0f, 1.0f),
        EdgePreset("B", 1, 0.15f, 2.8f, 0.015f, 0.3f, 1.0f),
        EdgePreset("C", 1, 0.3f, 2.5f, 0.1f, 0.0f, 1.0f),
        EdgePreset("D", 1, 0.3f, 2.5f, 0.04f, 0.0f, 1.0f),
        EdgePreset("E", 1, 0.8f, 3.0f, 0.05f, 0.0f, 1.0f),
        EdgePreset("F", 1, 0.24f, 3.0f, 0.05f, 0.0f, 1.0f),
        EdgePreset("G", 1, 0.5f, 3.0f, 0.01f, 0.0f, 1.0f),
        EdgePreset("H", 1, 0.15f, 3.0f, 0.01f, 0.0f, 1.0f),
        EdgePreset("I", 1, 0.8f, 1.8f, 0.1f, 0.0f, 1.0f),
        EdgePreset("J", 1, 0.18f, 2.5f, 0.01f, 0.0f, 1.0f),
        EdgePreset("K", 1, 0.8f, 1.8f, 0.05f, 0.0f, 1.0f),
        EdgePreset("L", 1, 0.45f, 2.5f, 0.15f, 0.0f, 1.0f),
        EdgePreset("M", 1, 0.8f, 2.0f, 0.1f, 0.0f, 1.0f),
        EdgePreset("N", 1, 0.8f, 2.3f, 0.1f, 0.0f, 1.0f),
        EdgePreset("O", 1, 0.24f, 2.3f, 0.03f, 0.0f, 1.0f),
        EdgePreset("P", 1, 0.6f, 2.2f, 0.01f, 1.0f, 1.0f),
        EdgePreset("Q", 1, 0.18f, 2.2f, 0.003f, 0.3f, 1.0f),
        EdgePreset("R", 1, 0.6f, 2.0f, 0.02f, 1.0f, 1.0f),
        EdgePreset("S", 1, 0.18f, 2.0f, 0.006f, 0.3f, 1.0f),
        EdgePreset("T", 1, 0.8f, 2.5f, 0.03f, 1.0f, 1.0f),
        EdgePreset("U", 1, 0.24f, 2.5f, 0.009f, 0.3f, 1.0f),
        EdgePreset("V", 1, 0.6f, 2.2f, 0.1f, 1.0f, 1.0f),
        EdgePreset("W", 1, 0.18f, 2.2f, 0.03f, 0.3f, 1.0f),
        EdgePreset("X", 1, 0.8f, 2.5f, 0.03f, 1.0f, 1.0f),
        EdgePreset("Y", 1, 0.24f, 2.5f, 0.09f, 0.3f, 1.0f),
        EdgePreset("Z", 1, 0.8f, 2.5f, 0.05f, 1.0f, 1.0f),
        EdgePreset("a0", 1, 0.18f, 2.5f, 0.015f, 0.3f, 1.0f),
        EdgePreset("b0", 1, 0.5f, 2.5f, 0.05f, 1.0f, 1.0f),
        EdgePreset("c0", 2, 0.6f, 1.9f, 0.1f, 1.0f, 1.0f),
        EdgePreset("d0", 2, 0.18f, 1.9f, 0.03f, 0.3f, 1.0f),
        EdgePreset("e0", 2, 0.25f, 2.5f, 0.3f, 1.0f, 1.0f),
        EdgePreset("f0", 2, 0.12f, 2.5f, 0.09f, 0.3f, 2.0f),
        EdgePreset("g0", 2, 0.15f, 1.8f, 0.01f, 0.0f, 1.0f),
        EdgePreset("h0", 1, 0.26f, 2.8f, 0.08f, 1.0f, 0.8f),
        EdgePreset("i0", 1, 0.18f, 2.8f, 0.024f, 0.3f, 0.8f),
        EdgePreset("j0", 1, 0.5f, 2.8f, 0.05f, 1.0f, 1.0f),
        EdgePreset("k0", 1, 0.15f, 2.8f, 0.015f, 0.3f, 1.0f),
        EdgePreset("l0", 1, 0.5f, 2.8f, 0.05f, 1.0f, 1.0f),
        EdgePreset("m0", 1, 0.15f, 2.8f, 0.015f, 0.3f, 1.0f),
        EdgePreset("n0", 1, 0.25f, 2.5f, 0.1f, 0.0f, 1.0f),
        EdgePreset("o0", 1, 0.05f, 2.5f, 0.06f, 0.0f, 1.0f),
        EdgePreset("p0", 1, 0.1f, 3.0f, 0.01f, 0.0f, 1.0f),
        EdgePreset("q0", 1, 0.03f, 3.0f, 0.01f, 0.0f, 1.0f),
        EdgePreset("r0", 1, 0.15f, 3.0f, 0.01f, 0.0f, 1.0f),
        EdgePreset("s0", 1, 0.045f, 3.0f, 0.01f, 0.0f, 1.0f),
        EdgePreset("t0", 1, 0.15f, 1.8f, 0.01f, 0.0f, 1.0f),
        EdgePreset("u0", 1, 0.15f, 1.8f, 0.02f, 0.0f, 1.0f),
        EdgePreset("v0", 1, 0.1f, 2.5f, 0.03f, 0.0f, 1.0f),
        EdgePreset("w0", 1, 0.15f, 2.0f, 0.01f, 0.0f, 1.0f),
        EdgePreset("x0", 1, 0.15f, 2.3f, 0.01f, 0.0f, 1.0f),
        EdgePreset("y0", 1, 0.045f, 2.3f, 0.003f, 0.0f, 1.0f),
        EdgePreset("z0", 1, 0.25f, 1.8f, 0.03f, 0.0f, 1.0f),
        EdgePreset("A0", 1, 0.08f, 1.8f, 0.01f, 0.0f, 1.0f),
        EdgePreset("B0", 1, 0.25f, 1.8f, 0.03f, 0.0f, 1.0f),
        EdgePreset("C0", 1, 0.08f, 1.8f, 0.01f, 0.0f, 1.0f),
    )

    /** wo1.u and wo1.A are equal OEM OVERLAY spotlight configurations. */
    val spotlightU = SpotlightPreset(OemBlendMode.OVERLAY, 1.0f, 100.0f, 400.0f, 800.0f, 80.0f, 0.1f, 0.5f, 0.0f, 0.0f)
    val spotlightA = SpotlightPreset(OemBlendMode.OVERLAY, 1.0f, 100.0f, 400.0f, 800.0f, 80.0f, 0.1f, 0.5f, 0.0f, 0.0f)

    /** lm8 / km8: spring pairs are (bounce, response), not Compose stiffness values. */
    data class SpringPair(val bounce: Float, val response: Float)
    val enlargePressSpring = SpringPair(0.0f, 0.25f)
    val enlargeReleaseSpring = SpringPair(0.7f, 0.45f)
    val spotlightFadeInSpring = SpringPair(0.0f, 0.15f)
    val spotlightFadeOutSpring = SpringPair(0.0f, 0.40f)
    val spotlightFollowHandSpring = SpringPair(0.15f, 0.35f)
    val modernEnlargeScaleRange = 1.0f..1.14f

    const val DUAL_BLUR_ITERATION = 4
    const val CAUSTIC_SHADOW_1 = 0.6f
    const val CAUSTIC_SHADOW_2 = 0.6f
    const val CAUSTIC_SHADOW_RADIUS = 18.0f
    const val CAUSTIC_SHADOW_4 = 0.45f
    const val CAUSTIC_SHADOW_5 = 0.6f

    const val DISPLAY_FRAGMENT = "shaders/oem_coloros17/display_fragment_shader.glsl"
    const val DISPLAY_VERTEX = "shaders/oem_coloros17/display_vertex_shader.glsl"
    const val BLUR_DOWN_FRAGMENT = "shaders/oem_coloros17/blur_down_fragment_shader.glsl"
    const val BLUR_DOWN_VERTEX = "shaders/oem_coloros17/blur_down_vertex_shader.glsl"
    const val BLUR_UP_FRAGMENT = "shaders/oem_coloros17/blur_up_fragment_shader.glsl"
    const val BLUR_UP_VERTEX = "shaders/oem_coloros17/blur_up_vertex_shader.glsl"
    const val GAUSSIAN_BLUR_FRAGMENT = "shaders/oem_coloros17/gaussian_blur_fragment_shader.glsl"
    const val GAUSSIAN_BLUR_VERTEX = "shaders/oem_coloros17/gaussian_blur_vertex_shader.glsl"
    const val CHROMATIC_AGSL = "shaders/oem_coloros17/chromatic.agsl"
    const val BARGLOW_AGSL = "shaders/oem_coloros17/barglow.agsl"
    const val SPOTLIGHT_AGSL = "shaders/oem_coloros17/spotlight.agsl"

    /**
     * Exact ordinal-to-preset lookup from sn2.h(context, strokeEffectType).
     * `ha4.E(context)` is the source dark-theme branch. The original enum class
     * is absent from the supplied dump; ordinals are therefore preserved as keys.
     */
    private val edgeOrdinalPairs: Map<Int, Pair<String, String>> = mapOf(
        0 to ("a" to "a"),
        1 to ("b" to "b"),
        2 to ("c" to "c"),
        3 to ("P" to "d"),
        4 to ("Q" to "e"),
        5 to ("R" to "f"),
        6 to ("S" to "g"),
        7 to ("T" to "h"),
        8 to ("U" to "i"),
        9 to ("V" to "j"),
        10 to ("W" to "k"),
        11 to ("X" to "l"),
        12 to ("Y" to "m"),
        13 to ("Z" to "n"),
        14 to ("a0" to "o"),
        15 to ("b0" to "b0"),
        16 to ("t0" to "I"),
        17 to ("J" to "J"),
        18 to ("u0" to "K"),
        19 to ("v0" to "L"),
        20 to ("w0" to "M"),
        21 to ("x0" to "N"),
        22 to ("y0" to "O"),
        23 to ("c0" to "p"),
        24 to ("d0" to "q"),
        25 to ("e0" to "r"),
        26 to ("f0" to "s"),
        27 to ("t" to "t"),
        28 to ("g0" to "u"),
        29 to ("v" to "v"),
        30 to ("h0" to "w"),
        31 to ("i0" to "x"),
        32 to ("j0" to "y"),
        33 to ("k0" to "z"),
        34 to ("l0" to "A"),
        35 to ("m0" to "B"),
        36 to ("n0" to "C"),
        37 to ("o0" to "D"),
        38 to ("p0" to "E"),
        39 to ("q0" to "F"),
        40 to ("r0" to "G"),
        41 to ("s0" to "H"),
        42 to ("z0" to "z0"),
        43 to ("A0" to "A0"),
        44 to ("B0" to "B0"),
        45 to ("C0" to "C0"),
    )

    fun edgePresetForStyleOrdinal(ordinal: Int, isDarkTheme: Boolean): EdgePreset? {
        val names = edgeOrdinalPairs[ordinal] ?: return null
        val sourceName = if (isDarkTheme) names.first else names.second
        return edgePresets.firstOrNull { it.sourceName == sourceName }
    }

}
