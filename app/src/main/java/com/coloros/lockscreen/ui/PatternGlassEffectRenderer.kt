package com.coloros.lockscreen.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** The seven names are the exact English labels in the ColorOS Wallpapers APK. */
enum class WallpaperPatternEffect(val title: String, val patternType: String, val thumbnailIndex: Int) {
    ORIGINAL("Original", "Customized", 0),
    NARROW_REEDED("Narrow Reeded", "TightStripes", 1),
    WIDE_REEDED("Wide Reeded", "AltStripes", 2),
    LUMINA("Lumina", "SparseStripes", 3),
    GRID("Grid", "RhombusGrid", 4),
    LIQUID("Liquid", "WaterRipples", 5),
    RIPPLE("Ripple", "SpiralGrain", 6);

    companion object {
        fun fromName(value: String?): WallpaperPatternEffect =
            entries.firstOrNull { it.name == value || it.patternType == value } ?: ORIGINAL
    }
}

/**
 * App-owned GLES 3 port of the OEM PatternGlass pipeline.
 *
 * Source-matched parts: PatternShader/BlurShader GLSL, config.json parameters, normal-map assets,
 * layout-size selection, glass scale, normal wrapping/scaling, light vector and two-pass blur.
 * The OEM's private UiPhy worker/texture manager is replaced by a small EGL14/GLES30 offscreen
 * runner; it is not a call into Oplus framework code.
 */
object PatternGlassEffectRenderer {
    private const val TAG = "PatternGlassPort"
    private const val CONFIG_ASSET = "uiphy/patternglass/config.json"
    private const val ASSET_ROOT = "uiphy/patternglass/"
    private const val LAYOUT_WIDTH = 360
    private const val LAYOUT_HEIGHT = 800
    private val lock = Any()
    @Volatile private var cachedConfig: JSONObject? = null
    private val normalCache = HashMap<String, Bitmap>()

    fun render(context: Context, source: Bitmap, effect: WallpaperPatternEffect): Bitmap {
        if (effect == WallpaperPatternEffect.ORIGINAL || source.width <= 0 || source.height <= 0) return source
        return synchronized(lock) {
            runCatching {
                val config = config(context)
                val params = resolveParams(context, source, effect, config)
                GlesRunner().use { it.render(source, params) }
            }.onFailure { Log.e(TAG, "PatternGlass render failed for ${effect.title}; keeping source", it) }
                .getOrElse { source }
        }
    }

    private fun config(context: Context): JSONObject {
        cachedConfig?.let { return it }
        val parsed = context.assets.open(CONFIG_ASSET).bufferedReader().use { JSONObject(it.readText()) }
        cachedConfig = parsed
        return parsed
    }

    private data class Params(
        val normalMap: Bitmap,
        val normalScaleX: Float,
        val normalScaleY: Float,
        val glassScale: Float,
        val lightR: Float,
        val lightG: Float,
        val lightB: Float,
        val lightA: Float,
        val lightX: Float,
        val lightY: Float,
        val lightZ: Float,
        val lightStrength: Float,
        val glassR: Float,
        val glassG: Float,
        val glassB: Float,
        val glassA: Float,
        val thickness: Float,
        val refractivity: Float,
        val specular: Float,
        val blurStep: Int,
        val blurRadius: Int,
    )

    private fun resolveParams(context: Context, source: Bitmap, effect: WallpaperPatternEffect, root: JSONObject): Params {
        val name = effect.patternType
        val pattern = findByName(root.getJSONArray("patterns"), name)
            ?: error("No PatternGlass config for $name")
        val patternProp = selectLayoutProp(pattern.getJSONArray("props"))
        val normalPath = pattern.getString("path")
        val region = patternProp.optJSONArray("region")
        val normal = normalBitmap(context, normalPath, region)
        val density = patternProp.optDouble("layoutScale", 1.0).toFloat()
        val wrapX = patternProp.optString("wrapXMode", "Repeat")
        val wrapY = patternProp.optString("wrapYMode", "Repeat")
        val sx = when (wrapX) {
            "Stretch" -> 1f
            "CropOrStretch" -> min((LAYOUT_WIDTH.toFloat() / normal.width) * density, 1f)
            else -> (LAYOUT_WIDTH.toFloat() / normal.width) * density
        }
        val yRepeat = ((source.height * sx / source.width) * normal.width / normal.height.toFloat())
        val sy = when (wrapY) {
            "Stretch" -> 1f
            "CropOrStretch" -> min(yRepeat, 1f)
            else -> yRepeat
        }

        val lightProp = firstProp(findByName(root.getJSONArray("lights"), name)?.getJSONArray("props"))
        val lightColor = parseColor(lightProp?.optString("color", "#FFFFFFFF") ?: "#FFFFFFFF")
        val angle = Math.toRadians((lightProp?.optDouble("horizontalAngle", 0.0) ?: 0.0) % 180.0)
        val lightR = Color.red(lightColor) / 255f
        val lightG = Color.green(lightColor) / 255f
        val lightB = Color.blue(lightColor) / 255f
        val lightA = Color.alpha(lightColor) / 255f

        val glassProp = firstProp(findByName(root.getJSONArray("glasses"), name)?.getJSONArray("props"))
        val glassColor = parseColor(glassProp?.optString("color", "#00000000") ?: "#00000000")
        val blurProp = firstProp(findByName(root.getJSONArray("blurs"), name)?.getJSONArray("props"))
        val blurStep = blurProp?.optInt("step", -1) ?: -1
        val blurRadius = blurProp?.optInt("radius", -1) ?: -1

        // PatternGlassController.e.d(type, "Lock"): first five use 1.1; Liquid/Ripple use 1.0.
        val glassScale = if (effect == WallpaperPatternEffect.LIQUID || effect == WallpaperPatternEffect.RIPPLE) 1f else 1.1f
        return Params(
            normalMap = normal,
            normalScaleX = sx,
            normalScaleY = sy,
            glassScale = glassScale,
            lightR = lightR, lightG = lightG, lightB = lightB, lightA = lightA,
            lightX = sin(angle).toFloat(), lightY = 0f, lightZ = -cos(angle).toFloat(),
            lightStrength = (lightProp?.optDouble("strength", 0.0) ?: 0.0).toFloat(),
            glassR = Color.red(glassColor) / 255f,
            glassG = Color.green(glassColor) / 255f,
            glassB = Color.blue(glassColor) / 255f,
            glassA = Color.alpha(glassColor) / 255f,
            thickness = (glassProp?.optDouble("thickness", 1.0) ?: 1.0).toFloat(),
            refractivity = (glassProp?.optDouble("refractivity", 0.0) ?: 0.0).toFloat(),
            specular = (glassProp?.optDouble("specular", 0.0) ?: 0.0).toFloat(),
            blurStep = blurStep,
            blurRadius = blurRadius,
        )
    }

    private fun findByName(array: org.json.JSONArray, name: String): JSONObject? {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optString("name") == name) return item
        }
        return null
    }

    private fun firstProp(array: org.json.JSONArray?): JSONObject? = array?.optJSONObject(0)

    private fun selectLayoutProp(array: org.json.JSONArray): JSONObject {
        for (i in 0 until array.length()) {
            val prop = array.optJSONObject(i) ?: continue
            val w = prop.optInt("layoutWidth", Int.MAX_VALUE)
            val h = prop.optInt("layoutHeight", Int.MAX_VALUE)
            if (LAYOUT_WIDTH <= w && LAYOUT_HEIGHT <= h) return prop
        }
        return array.optJSONObject(array.length() - 1) ?: error("No matching PatternGlass layout profile")
    }

    private fun parseColor(value: String): Int = android.graphics.Color.parseColor(value)

    private fun normalBitmap(context: Context, relativePath: String, region: org.json.JSONArray?): Bitmap {
        val key = "$relativePath:$region"
        normalCache[key]?.let { return it }
        val decoded = context.assets.open(ASSET_ROOT + relativePath).use { stream ->
            BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply {
                inScaled = false
                inPremultiplied = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            })
        } ?: error("Unable to decode normal map $relativePath")
        val cropped = if (region != null && region.length() >= 4) {
            val left = region.optInt(0)
            val top = region.optInt(1)
            val right = region.optInt(2)
            val bottom = region.optInt(3)
            if (right > left && bottom > top) {
                Bitmap.createBitmap(decoded, left, top, right - left, bottom - top).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else decoded
        } else decoded
        normalCache[key] = cropped
        return cropped
    }

    private class GlesRunner : AutoCloseable {
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        private val programs = HashMap<String, Int>()
        private val textures = ArrayList<Int>()
        private val framebuffers = ArrayList<Int>()
        private val quad: FloatBuffer = ByteBuffer.allocateDirect(4 * 5 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            // Position is clip-space; UVs are arranged so Android bitmap top-left is screen top-left.
            put(floatArrayOf(
                -1f, -1f, 0f, 0f, 1f,
                 1f, -1f, 0f, 1f, 1f,
                -1f,  1f, 0f, 0f, 0f,
                 1f,  1f, 0f, 1f, 0f,
            )); position(0)
        }

        init { createEgl() }

        private fun createEgl() {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "eglGetDisplay failed" }
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize failed" }
            val attrs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, 0x0040, // EGL_OPENGL_ES3_BIT_KHR
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            check(EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, count, 0) && count[0] > 0) { "No EGL ES3 config" }
            val ctxAttrs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttrs, 0)
            check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed" }
            val pbufferAttrs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], pbufferAttrs, 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface failed" }
            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed" }
        }

        fun render(source: Bitmap, p: Params): Bitmap {
            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "Could not make EGL context current" }
            val width = source.width
            val height = source.height
            GLES30.glViewport(0, 0, width, height)
            GLES30.glDisable(GLES30.GL_BLEND)
            val sourceTex = upload(source, GLES30.GL_CLAMP_TO_EDGE)
            val normalTex = upload(p.normalMap, GLES30.GL_MIRRORED_REPEAT)
            var diffuse = sourceTex
            if (p.blurRadius > 1 && p.blurStep > 0) {
                val blurProgram = program(VERTEX_SHADER, BLUR_FRAGMENT_SHADER)
                val passA = target(width, height)
                val passB = target(width, height)
                val radius = p.blurRadius.toFloat()
                val sigma = 1f / ((radius * (1f / 3f)).pow(2f) * 2f)
                val sum = gaussianWeightSum(p.blurRadius, sigma)
                val base = 1f / sqrt(PI.toFloat() / (1f / ((radius / 3f).pow(2f) * 2f)))
                val weightFactor = base / sum
                drawBlur(blurProgram, sourceTex, passB, width, height, 0f, p.blurStep.toFloat() / height, radius, sigma, weightFactor)
                drawBlur(blurProgram, passB.first, passA, width, height, p.blurStep.toFloat() / width, 0f, radius, sigma, weightFactor)
                diffuse = passA.first
            }
            val patternProgram = program(VERTEX_SHADER, PATTERN_FRAGMENT_SHADER)
            val output = target(width, height)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, output.second)
            GLES30.glViewport(0, 0, width, height)
            GLES30.glUseProgram(patternProgram)
            bindTexture(patternProgram, "uDiffuseTex", diffuse, 0)
            bindTexture(patternProgram, "uNormalTex", normalTex, 1)
            uniform2f(patternProgram, "uNormalScale", p.normalScaleX, p.normalScaleY)
            uniform4f(patternProgram, "uLightColor", p.lightR, p.lightG, p.lightB, p.lightA)
            uniform3f(patternProgram, "uLightDirection", p.lightX, p.lightY, p.lightZ)
            uniform1f(patternProgram, "uLightBrightness", p.lightStrength)
            uniform4f(patternProgram, "uGlassColor", p.glassR, p.glassG, p.glassB, p.glassA)
            uniform1f(patternProgram, "uGlassThickness", p.thickness)
            uniform1f(patternProgram, "uGlassSpecular", p.specular)
            uniform1f(patternProgram, "uGlassRefractivity", p.refractivity)
            uniform1f(patternProgram, "uGlassScale", p.glassScale)
            drawQuad()
            GLES30.glFinish()
            val result = readBitmap(width, height)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            checkGl("PatternGlass")
            return result
        }

        private fun gaussianWeightSum(radius: Int, sigma: Float): Float {
            val base = 1f / sqrt(PI.toFloat() / (1f / ((radius / 3f).pow(2f) * 2f)))
            var sum = base
            for (i in 1 until radius) sum += base * 2f * exp(-(i.toFloat().pow(2f)) * sigma)
            return sum
        }

        private fun drawBlur(program: Int, input: Int, target: Pair<Int, Int>, w: Int, h: Int,
                             dx: Float, dy: Float, radius: Float, sigma: Float, weight: Float) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.second)
            GLES30.glViewport(0, 0, w, h)
            GLES30.glUseProgram(program)
            bindTexture(program, "uDiffuseTex", input, 0)
            uniform2f(program, "uBlurOffset", dx, dy)
            uniform1f(program, "uBlurRadius", radius)
            uniform1f(program, "uBlurSigmaFactor", sigma)
            uniform1f(program, "uBlurWeightFactor", weight)
            drawQuad()
        }

        private fun upload(bitmap: Bitmap, wrap: Int): Int {
            val id = IntArray(1)
            GLES30.glGenTextures(1, id, 0)
            textures += id[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            checkGl("upload bitmap")
            return id[0]
        }

        private fun target(w: Int, h: Int): Pair<Int, Int> {
            val tex = IntArray(1); GLES30.glGenTextures(1, tex, 0); textures += tex[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
            val fbo = IntArray(1); GLES30.glGenFramebuffers(1, fbo, 0); framebuffers += fbo[0]
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex[0], 0)
            val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            check(status == GLES30.GL_FRAMEBUFFER_COMPLETE) { "FBO incomplete: 0x${status.toString(16)}" }
            return tex[0] to fbo[0]
        }

        private fun program(vertex: String, fragment: String): Int {
            val key = fragment.hashCode().toString()
            programs[key]?.let { return it }
            val vs = compile(GLES30.GL_VERTEX_SHADER, vertex)
            val fs = compile(GLES30.GL_FRAGMENT_SHADER, fragment)
            val p = GLES30.glCreateProgram()
            GLES30.glAttachShader(p, vs); GLES30.glAttachShader(p, fs)
            GLES30.glBindAttribLocation(p, 0, "aPos"); GLES30.glBindAttribLocation(p, 1, "aUv")
            GLES30.glLinkProgram(p)
            val status = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, status, 0)
            val log = GLES30.glGetProgramInfoLog(p)
            GLES30.glDeleteShader(vs); GLES30.glDeleteShader(fs)
            check(status[0] == GLES30.GL_TRUE) { "GL program link failed: $log" }
            programs[key] = p
            return p
        }

        private fun compile(type: Int, source: String): Int {
            val shader = GLES30.glCreateShader(type)
            GLES30.glShaderSource(shader, source); GLES30.glCompileShader(shader)
            val status = IntArray(1); GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
            val log = GLES30.glGetShaderInfoLog(shader)
            check(status[0] == GLES30.GL_TRUE) { "GL shader compile failed: $log" }
            return shader
        }

        private fun bindTexture(program: Int, uniform: String, texture: Int, unit: Int) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program, uniform), unit)
        }
        private fun uniform1f(p: Int, n: String, x: Float) { GLES30.glUniform1f(GLES30.glGetUniformLocation(p, n), x) }
        private fun uniform2f(p: Int, n: String, x: Float, y: Float) { GLES30.glUniform2f(GLES30.glGetUniformLocation(p, n), x, y) }
        private fun uniform3f(p: Int, n: String, x: Float, y: Float, z: Float) { GLES30.glUniform3f(GLES30.glGetUniformLocation(p, n), x, y, z) }
        private fun uniform4f(p: Int, n: String, x: Float, y: Float, z: Float, w: Float) { GLES30.glUniform4f(GLES30.glGetUniformLocation(p, n), x, y, z, w) }

        private fun drawQuad() {
            quad.position(0); GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 20, quad)
            quad.position(3); GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 20, quad)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            GLES30.glDisableVertexAttribArray(0); GLES30.glDisableVertexAttribArray(1)
            quad.position(0)
        }

        private fun readBitmap(w: Int, h: Int): Bitmap {
            val buffer = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buffer)
            val bytes = ByteArray(w * h * 4); buffer.position(0); buffer.get(bytes)
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val srcY = h - 1 - y
                for (x in 0 until w) {
                    val i = (srcY * w + x) * 4
                    val r = bytes[i].toInt() and 0xff
                    val g = bytes[i + 1].toInt() and 0xff
                    val b = bytes[i + 2].toInt() and 0xff
                    val a = bytes[i + 3].toInt() and 0xff
                    pixels[y * w + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(pixels, 0, w, 0, 0, w, h) }
        }

        private fun checkGl(where: String) {
            val error = GLES30.glGetError()
            check(error == GLES30.GL_NO_ERROR) { "$where: GLES error 0x${error.toString(16)}" }
        }

        override fun close() {
            if (EGL14.eglGetCurrentContext() == context) {
                if (programs.isNotEmpty()) programs.values.forEach { GLES30.glDeleteProgram(it) }
                if (textures.isNotEmpty()) GLES30.glDeleteTextures(textures.size, textures.toIntArray(), 0)
                if (framebuffers.isNotEmpty()) GLES30.glDeleteFramebuffers(framebuffers.size, framebuffers.toIntArray(), 0)
            }
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
        }
    }

    private const val VERTEX_SHADER = """#version 300 es
        precision highp float;
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec2 aUv;
        out vec2 vUv;
        void main() { gl_Position = vec4(aPos, 1.0); vUv = aUv; }
    """

    // Copied from PatternGlass render/shader/BlurShader.java.
    private const val BLUR_FRAGMENT_SHADER = """#version 300 es
        precision highp float;
        precision highp sampler2D;
        in vec2 vUv; out vec4 outFragColor;
        uniform sampler2D uDiffuseTex;
        uniform vec2 uBlurOffset;
        uniform float uBlurRadius;
        uniform float uBlurSigmaFactor;
        uniform float uBlurWeightFactor;
        const vec2 BORDER = vec2(0.0, 1.0);
        float calcWeight(float i) { return uBlurWeightFactor * exp(-uBlurSigmaFactor * pow(i, 2.0)); }
        vec4 oplusGaussian() {
            vec4 texColor = texture(uDiffuseTex, vUv);
            if (uBlurRadius <= 1.0) return texColor;
            vec3 resultColor = texColor.rgb * calcWeight(0.0);
            for (float i = 1.0; i < uBlurRadius; i++) {
                float weight = calcWeight(i);
                resultColor += texture(uDiffuseTex, clamp(vUv - uBlurOffset * i, BORDER.x, BORDER.y)).rgb * weight;
                resultColor += texture(uDiffuseTex, clamp(vUv + uBlurOffset * i, BORDER.x, BORDER.y)).rgb * weight;
            }
            return vec4(resultColor, texColor.a);
        }
        void main() { outFragColor = oplusGaussian(); }
    """

    // Copied from PatternGlass render/shader/PatternShader.java.
    private const val PATTERN_FRAGMENT_SHADER = """#version 300 es
        precision highp float;
        precision highp sampler2D;
        in vec2 vUv; out vec4 outFragColor;
        uniform sampler2D uDiffuseTex;
        uniform sampler2D uNormalTex;
        uniform vec2 uNormalScale;
        uniform vec4 uLightColor;
        uniform vec3 uLightDirection;
        uniform float uLightBrightness;
        uniform vec4 uGlassColor;
        uniform float uGlassThickness;
        uniform float uGlassSpecular;
        uniform float uGlassRefractivity;
        uniform float uGlassScale;
        const vec3 VIEW_DIRECTION = vec3(0.0, 0.0, -1.0);
        vec4 unpackNormalMap() {
            vec4 normal = texture(uNormalTex, vUv * uNormalScale * uGlassScale + (0.5 - 0.5 * uGlassScale) * uNormalScale);
            if (abs(normal.x - 0.5) < 0.002) normal.x = 0.5;
            if (abs(normal.y - 0.5) < 0.002) normal.y = 0.5;
            return normal * 2.0 - 1.0;
        }
        vec4 calcReflectionColor(vec3 normal) {
            vec3 lightDirection = normalize(uLightDirection);
            vec3 dirBetweenLightAndView = -normalize(VIEW_DIRECTION + lightDirection);
            vec3 reflectDir = reflect(lightDirection, normal);
            float specularWeight = max(0.0, dot(dirBetweenLightAndView, reflectDir));
            float specularRate = pow(specularWeight, uGlassSpecular);
            vec3 specularColor = uLightColor.rgb * specularRate;
            return vec4(specularColor, 1.0);
        }
        vec4 calcRefracedColor(vec3 normal, float thickness) {
            vec3 refractedRayDir = refract(VIEW_DIRECTION, normalize(normal), uGlassRefractivity);
            vec3 outPos = -normalize(refractedRayDir) * thickness;
            vec2 refracedUv = vUv + vec2(outPos.x, outPos.y);
            return any(isnan(refracedUv)) || any(isinf(refracedUv)) ? vec4(0.0) : texture(uDiffuseTex, refracedUv);
        }
        vec4 calcBlendedColor(vec4 reflectedColor, vec4 refracedColor) {
            vec4 resultColor = reflectedColor * uLightBrightness;
            float alpha = refracedColor.a + uGlassColor.a - refracedColor.a * uGlassColor.a;
            if (alpha == 0.0) return resultColor;
            resultColor.rgb += (refracedColor.rgb * refracedColor.a * (1.0 - uGlassColor.a) + uGlassColor.rgb * uGlassColor.a) / alpha;
            resultColor.a = 1.0;
            return resultColor;
        }
        void main() {
            vec4 normalMap = unpackNormalMap();
            vec4 reflectedColor = calcReflectionColor(normalMap.rgb);
            vec4 refracedColor = calcRefracedColor(normalMap.rgb, normalMap.a + uGlassThickness);
            outFragColor = calcBlendedColor(reflectedColor, refracedColor);
        }
    """
}
