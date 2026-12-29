package com.coloros.lockscreen.ui.posteffect

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.EGL14
import android.opengl.EGLConfig as AndroidEglConfig
import android.opengl.EGLContext as AndroidEglContext
import android.opengl.EGLDisplay as AndroidEglDisplay
import android.opengl.EGLSurface as AndroidEglSurface
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import android.opengl.GLUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min


/** RGBA material layer used by display_fragment_shader.glsl. Values are normalized 0..1. */
data class OemDualBlurColor4(val r: Float, val g: Float, val b: Float, val a: Float) {
    companion object {
        val Transparent = OemDualBlurColor4(0f, 0f, 0f, 0f)
    }
}

/**
 * TextureView/EGL host for the OEM GLES renderer. TextureView is used instead of
 * GLSurfaceView so Compose can composite the spotlight and icon above the glass
 * surface, and so rounded transparent pixels remain part of the normal view tree.
 */
class OemDualBlurSurfaceView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private val oemRenderer = OemDualBlurRenderer(context)
    private var renderThread: HandlerThread? = null
    private var renderHandler: Handler? = null
    private var nativeSurface: Surface? = null
    private var eglDisplay: AndroidEglDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: AndroidEglContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: AndroidEglSurface = EGL14.EGL_NO_SURFACE
    @Volatile private var pendingInput: Input? = null

    private data class Input(
        val bitmap: Bitmap,
        val scale: Float,
        val x: Float,
        val y: Float,
        val blur: Float,
        val radius: Float,
        val blendMode: Int,
        val blendColor1: OemDualBlurColor4,
        val blendColor2: OemDualBlurColor4,
    )

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    fun updateSource(
        bitmap: Bitmap,
        bitmapToScreenScale: Float,
        originX: Float,
        originY: Float,
        blurRadiusPx: Float,
        cornerRadiusPx: Float,
        blendMode: Int,
        blendColor1: OemDualBlurColor4,
        blendColor2: OemDualBlurColor4,
    ) {
        val input = Input(bitmap, bitmapToScreenScale, originX, originY, blurRadiusPx, cornerRadiusPx, blendMode, blendColor1, blendColor2)
        // Parent press/spotlight state may recompose every frame. Re-render only when
        // the actual source or sampling geometry changes, not for animation-only state.
        if (pendingInput == input) return
        pendingInput = input
        renderHandler?.post {
            applyPendingInput()
            drawFrame()
        }
    }

    override fun onSurfaceTextureAvailable(surfaceTexture: android.graphics.SurfaceTexture, width: Int, height: Int) {
        val thread = HandlerThread("ColorOS17-OEM-GL")
        thread.start()
        renderThread = thread
        val handler = Handler(thread.looper)
        renderHandler = handler
        handler.post {
            try {
                initializeEgl(surfaceTexture)
                oemRenderer.onSurfaceCreated(null, null)
                oemRenderer.onSurfaceChanged(null, width, height)
                applyPendingInput()
                drawFrame()
                post { visibility = android.view.View.VISIBLE }
            } catch (t: Throwable) {
                post { visibility = android.view.View.INVISIBLE }
                android.util.Log.e("OemDualBlur", "GLES initialization/render failed; Compose bitmap fallback remains visible", t)
            }
        }
    }

    override fun onSurfaceTextureSizeChanged(surfaceTexture: android.graphics.SurfaceTexture, width: Int, height: Int) {
        renderHandler?.post {
            if (makeCurrent()) {
                oemRenderer.onSurfaceChanged(null, width, height)
                drawFrame()
            }
        }
    }

    override fun onSurfaceTextureDestroyed(surfaceTexture: android.graphics.SurfaceTexture): Boolean {
        val latch = CountDownLatch(1)
        val handler = renderHandler
        if (handler != null) {
            handler.post {
                try { releaseEgl() } finally { latch.countDown() }
            }
            latch.await(500, TimeUnit.MILLISECONDS)
        }
        renderHandler = null
        renderThread?.quitSafely()
        renderThread = null
        return true
    }

    override fun onSurfaceTextureUpdated(surfaceTexture: android.graphics.SurfaceTexture) = Unit

    private fun initializeEgl(surfaceTexture: android.graphics.SurfaceTexture) {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "eglGetDisplay failed" }
        val versions = IntArray(2)
        check(EGL14.eglInitialize(eglDisplay, versions, 0, versions, 1)) { "eglInitialize failed" }

        val renderableEs3BitKhr = 0x0040
        val configAttributes = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, renderableEs3BitKhr,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<AndroidEglConfig>(1)
        val count = IntArray(1)
        check(EGL14.eglChooseConfig(eglDisplay, configAttributes, 0, configs, 0, 1, count, 0) && count[0] > 0) {
            "No RGBA8 GLES3 EGL config"
        }
        val contextAttributes = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, contextAttributes, 0)
        check(eglContext != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed" }
        nativeSurface = Surface(surfaceTexture)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], nativeSurface, intArrayOf(EGL14.EGL_NONE), 0)
        check(eglSurface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface failed" }
        check(makeCurrent()) { "eglMakeCurrent failed" }
    }

    private fun makeCurrent(): Boolean =
        eglDisplay != EGL14.EGL_NO_DISPLAY && eglSurface != EGL14.EGL_NO_SURFACE &&
            EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)

    private fun applyPendingInput() {
        val input = pendingInput ?: return
        oemRenderer.updateSource(
            input.bitmap, input.scale, input.x, input.y, input.blur, input.radius,
            input.blendMode, input.blendColor1, input.blendColor2,
        )
    }

    private fun drawFrame() {
        if (!makeCurrent()) return
        try {
            oemRenderer.onDrawFrame(null)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
        } catch (t: Throwable) {
            android.util.Log.e("OemDualBlur", "GLES draw failed", t)
        }
    }

    private fun releaseEgl() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY && makeCurrent()) {
            oemRenderer.releaseGlResources()
        }
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
        nativeSurface?.release()
        nativeSurface = null
        eglSurface = EGL14.EGL_NO_SURFACE
        eglContext = EGL14.EGL_NO_CONTEXT
        eglDisplay = EGL14.EGL_NO_DISPLAY
    }
}

/**
 * Compose host for the GLES engine. [sourceBitmap] must be an unblurred full-screen
 * bitmap snapshot (wallpaper or a view capture), with [bitmapToScreenScale] mapping
 * bitmap pixels to screen pixels.
 */
@Composable
fun OemDualBlurGlassLayer(
    sourceBitmap: Bitmap,
    bitmapToScreenScale: Float,
    originX: Float,
    originY: Float,
    blurRadiusPx: Float = 25f,
    cornerRadiusPx: Float,
    blendMode: Int = 0,
    blendColor1: OemDualBlurColor4 = OemDualBlurColor4.Transparent,
    blendColor2: OemDualBlurColor4 = OemDualBlurColor4.Transparent,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    AndroidView(
        modifier = modifier,
        factory = { OemDualBlurSurfaceView(context) },
        update = { view ->
            view.updateSource(
                sourceBitmap,
                bitmapToScreenScale,
                originX,
                originY,
                blurRadiusPx,
                cornerRadiusPx,
                blendMode,
                blendColor1,
                blendColor2,
            )
        },
    )
}

private class OemDualBlurRenderer(private val context: Context) : GLSurfaceView.Renderer {
    private data class Target(val framebuffer: Int, val texture: Int, val width: Int, val height: Int)

    @Volatile private var source: Bitmap? = null
    @Volatile private var sourceScale = 4f
    @Volatile private var rootX = 0f
    @Volatile private var rootY = 0f
    @Volatile private var blurRadius = 25f
    @Volatile private var cornerRadius = 24f
    @Volatile private var blendMode = 0
    @Volatile private var blendColor1 = OemDualBlurColor4.Transparent
    @Volatile private var blendColor2 = OemDualBlurColor4.Transparent

    private var viewWidth = 1
    private var viewHeight = 1
    private var inputTexture = 0
    private var inputBitmapIdentity = 0
    private var targets = emptyList<Target>()
    private var downProgram = 0
    private var upProgram = 0
    private var displayProgram = 0
    private var quadBuffer: FloatBuffer? = null
    private var roundedBuffer: FloatBuffer? = null
    private var roundedVertexCount = 0
    private var targetsReadyForWidth = 0
    private var targetsReadyForHeight = 0

    fun updateSource(
        bitmap: Bitmap,
        bitmapToScreenScale: Float,
        originX: Float,
        originY: Float,
        blurRadiusPx: Float,
        cornerRadiusPx: Float,
        materialBlendMode: Int,
        materialColor1: OemDualBlurColor4,
        materialColor2: OemDualBlurColor4,
    ) {
        source = bitmap
        sourceScale = bitmapToScreenScale.coerceAtLeast(0.001f)
        rootX = originX
        rootY = originY
        blurRadius = blurRadiusPx.coerceAtLeast(0f)
        cornerRadius = cornerRadiusPx.coerceAtLeast(0f)
        blendMode = materialBlendMode
        blendColor1 = materialColor1
        blendColor2 = materialColor2
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        val downVs = readAsset(ColorOS17LiquidAcrylicOemData.BLUR_DOWN_VERTEX)
        val downFs = readAsset(ColorOS17LiquidAcrylicOemData.BLUR_DOWN_FRAGMENT)
        val upVs = readAsset(ColorOS17LiquidAcrylicOemData.BLUR_UP_VERTEX)
        val upFs = readAsset(ColorOS17LiquidAcrylicOemData.BLUR_UP_FRAGMENT)
        val displayVs = readAsset(ColorOS17LiquidAcrylicOemData.DISPLAY_VERTEX)
        val displayFs = readAsset(ColorOS17LiquidAcrylicOemData.DISPLAY_FRAGMENT)
            .replace("1.f", "1.0")

        downProgram = linkProgram(downVs, downFs)
        upProgram = linkProgram(upVs, upFs)
        displayProgram = linkProgram(displayVs, displayFs)
        quadBuffer = floatBuffer(
            floatArrayOf(
                -1f, -1f, 0f, 0f,
                 1f, -1f, 1f, 0f,
                -1f,  1f, 0f, 1f,
                 1f,  1f, 1f, 1f,
            )
        )
        uploadSourceIfNeeded()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = max(1, width)
        viewHeight = max(1, height)
        GLES30.glViewport(0, 0, viewWidth, viewHeight)
        roundedBuffer = null
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewWidth, viewHeight)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        val bitmap = source ?: return
        uploadSourceIfNeeded()
        ensureTargets(bitmap.width, bitmap.height)
        if (inputTexture == 0 || targets.size != ColorOS17LiquidAcrylicOemData.DUAL_BLUR_ITERATION) return

        val radiusInSourcePixels = blurRadius / sourceScale
        if (radiusInSourcePixels > 0f) {
            // OEM OplusBlurRendererImp: origin -> level 0 -> 1 -> 2 -> 3.
            for (level in 0 until ColorOS17LiquidAcrylicOemData.DUAL_BLUR_ITERATION) {
                val target = targets[level]
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.framebuffer)
                GLES30.glViewport(0, 0, target.width, target.height)
                GLES30.glUseProgram(downProgram)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(
                    GLES30.GL_TEXTURE_2D,
                    if (level == 0) inputTexture else targets[level - 1].texture,
                )
                setInt(downProgram, "u_texture_2D", 0)
                // OplusBlurRendererImp divides the down-pass radius by the DESTINATION
                // FBO dimensions (k54Var.i()/h()), not by the source texture dimensions.
                setVec2(
                    downProgram,
                    "u_tex_offset",
                    radiusInSourcePixels / target.width.toFloat(),
                    radiusInSourcePixels / target.height.toFloat(),
                )
                drawQuad(downProgram, quadBuffer!!)
            }

            // OEM OplusBlurRendererImp: level 3 -> level 2 -> level 1 -> level 0.
            for (level in 2 downTo 0) {
                val target = targets[level]
                val input = targets[level + 1]
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.framebuffer)
                GLES30.glViewport(0, 0, target.width, target.height)
                GLES30.glUseProgram(upProgram)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, input.texture)
                setInt(upProgram, "u_texture_2D", 0)
                setVec2(
                    upProgram,
                    "u_tex_offset",
                    radiusInSourcePixels / input.width.toFloat(),
                    radiusInSourcePixels / input.height.toFloat(),
                )
                drawQuad(upProgram, quadBuffer!!)
            }
        }

        // The OEM renderer draws the original display shader using level 0 when blurred,
        // and the origin texture when radius == 0.
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewWidth, viewHeight)
        GLES30.glUseProgram(displayProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        val displayTexture = if (radiusInSourcePixels > 0f) targets[0].texture else inputTexture
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, displayTexture)
        if (radiusInSourcePixels > 0f) {
            // OplusBlurRendererImp sets the completed blur target to MirroredRepeat.
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_MIRRORED_REPEAT)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_MIRRORED_REPEAT)
        }
        setInt(displayProgram, "u_texture_2D", 0)
        setVec2(displayProgram, "u_resolution", bitmap.width.toFloat(), bitmap.height.toFloat())
        setFloat(displayProgram, "u_brightness", 1f)
        setVec2(displayProgram, "u_ditherRange", 0f, 0f)
        setFloat(displayProgram, "u_mirroredScale", 1f)
        setInt(displayProgram, "u_blendMode", blendMode)
        setVec4(displayProgram, "u_blend_color_1", blendColor1.r, blendColor1.g, blendColor1.b, blendColor1.a)
        setVec4(displayProgram, "u_blend_color_2", blendColor2.r, blendColor2.g, blendColor2.b, blendColor2.a)
        // OplusBlurRendererImp sets u_revert_y=1 for the completed FBO and 0 for the source.
        setInt(displayProgram, "u_revert_y", if (radiusInSourcePixels > 0f) 1 else 0)

        val vertices = buildRoundedRect(bitmap.width, bitmap.height)
        drawMesh(displayProgram, vertices, roundedVertexCount)
        GLES30.glUseProgram(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun uploadSourceIfNeeded() {
        val bitmap = source ?: return
        if (inputTexture != 0 && inputBitmapIdentity == System.identityHashCode(bitmap)) return
        if (inputTexture != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(inputTexture), 0)
            inputTexture = 0
        }
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        inputTexture = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, inputTexture)
        setTextureSampling()
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        inputBitmapIdentity = System.identityHashCode(bitmap)
        targetsReadyForWidth = 0
    }

    private fun ensureTargets(sourceWidth: Int, sourceHeight: Int) {
        if (targetsReadyForWidth == sourceWidth && targetsReadyForHeight == sourceHeight && targets.size == 4) return
        destroyTargets()
        val created = ArrayList<Target>(4)
        for (level in 0 until 4) {
            val w = max(2, sourceWidth shr level)
            val h = max(2, sourceHeight shr level)
            val textureIds = IntArray(1)
            val fboIds = IntArray(1)
            GLES30.glGenTextures(1, textureIds, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureIds[0])
            setTextureSampling()
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                GLES30.GL_RGBA8,
                w,
                h,
                0,
                GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE,
                null,
            )
            GLES30.glGenFramebuffers(1, fboIds, 0)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIds[0])
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D,
                textureIds[0],
                0,
            )
            val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            check(status == GLES30.GL_FRAMEBUFFER_COMPLETE) {
                "OEM dual-blur framebuffer incomplete at level $level: 0x${status.toString(16)}"
            }
            created += Target(fboIds[0], textureIds[0], w, h)
        }
        targets = created
        targetsReadyForWidth = sourceWidth
        targetsReadyForHeight = sourceHeight
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun destroyTargets() {
        if (targets.isEmpty()) return
        GLES30.glDeleteFramebuffers(targets.size, targets.map { it.framebuffer }.toIntArray(), 0)
        GLES30.glDeleteTextures(targets.size, targets.map { it.texture }.toIntArray(), 0)
        targets = emptyList()
    }

    private fun buildRoundedRect(sourceWidth: Int, sourceHeight: Int): FloatBuffer {
        val scale = sourceScale.coerceAtLeast(0.001f)
        val left = (rootX / scale).coerceIn(0f, sourceWidth.toFloat())
        val top = (rootY / scale).coerceIn(0f, sourceHeight.toFloat())
        val right = (left + viewWidth / scale).coerceIn(left, sourceWidth.toFloat())
        val bottom = (top + viewHeight / scale).coerceIn(top, sourceHeight.toFloat())

        val u0 = left / sourceWidth
        val u1 = right / sourceWidth
        // FBO texture v=1 is its top row because the first down pass maps bitmap-top to GL-top.
        val vTop = 1f - top / sourceHeight
        val vBottom = 1f - bottom / sourceHeight

        val r = min(cornerRadius, min(viewWidth, viewHeight) * 0.5f)
        val corners = listOf(
            Triple(viewWidth - r, r, -90f to 0f),
            Triple(viewWidth - r, viewHeight - r, 0f to 90f),
            Triple(r, viewHeight - r, 90f to 180f),
            Triple(r, r, 180f to 270f),
        )
        val perimeter = ArrayList<Pair<Float, Float>>(52)
        val segmentsPerCorner = 12
        for ((cx, cy, angles) in corners) {
            for (step in 0..segmentsPerCorner) {
                val angle = Math.toRadians((angles.first + (angles.second - angles.first) * step / segmentsPerCorner).toDouble())
                perimeter += (cx + r * kotlin.math.cos(angle)).toFloat() to
                    (cy + r * kotlin.math.sin(angle)).toFloat()
            }
        }
        val floats = ArrayList<Float>((perimeter.size + 2) * 4)
        fun append(xPx: Float, yPx: Float) {
            val x = (2f * xPx / viewWidth) - 1f
            val y = 1f - (2f * yPx / viewHeight)
            val tx = u0 + (xPx / viewWidth) * (u1 - u0)
            val ty = vTop + (yPx / viewHeight) * (vBottom - vTop)
            floats += x; floats += y; floats += tx; floats += ty
        }
        append(viewWidth * 0.5f, viewHeight * 0.5f)
        perimeter.forEach { append(it.first, it.second) }
        perimeter.firstOrNull()?.let { append(it.first, it.second) }
        roundedVertexCount = floats.size / 4
        return floatBuffer(floats.toFloatArray())
    }

    private fun drawQuad(program: Int, buffer: FloatBuffer) {
        drawMesh(program, buffer, 4, GLES30.GL_TRIANGLE_STRIP)
    }

    private fun drawMesh(
        program: Int,
        buffer: FloatBuffer,
        count: Int,
        mode: Int = GLES30.GL_TRIANGLE_FAN,
    ) {
        buffer.position(0)
        val pos = GLES30.glGetAttribLocation(program, "a_position")
        val uv = GLES30.glGetAttribLocation(program, "a_texCoord")
        if (pos >= 0) {
            GLES30.glEnableVertexAttribArray(pos)
            GLES30.glVertexAttribPointer(pos, 2, GLES30.GL_FLOAT, false, 16, buffer)
        }
        if (uv >= 0) {
            val uvBuffer = buffer.duplicate().apply { position(2) }
            GLES30.glEnableVertexAttribArray(uv)
            GLES30.glVertexAttribPointer(uv, 2, GLES30.GL_FLOAT, false, 16, uvBuffer)
        }
        GLES30.glDrawArrays(mode, 0, count)
        if (pos >= 0) GLES30.glDisableVertexAttribArray(pos)
        if (uv >= 0) GLES30.glDisableVertexAttribArray(uv)
    }

    private fun setTextureSampling() {
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    private fun readAsset(path: String): String = context.assets.open(path).bufferedReader().use { it.readText() }

    private fun linkProgram(vertexSource: String, fragmentSource: String): Int {
        val vertex = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fragment = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertex)
        GLES30.glAttachShader(program, fragment)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        val log = GLES30.glGetProgramInfoLog(program)
        GLES30.glDeleteShader(vertex)
        GLES30.glDeleteShader(fragment)
        check(status[0] == GLES30.GL_TRUE) { "OEM GLSL program link failed: $log" }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        val log = GLES30.glGetShaderInfoLog(shader)
        check(status[0] == GLES30.GL_TRUE) { "OEM GLSL compile failed: $log" }
        return shader
    }

    private fun setInt(program: Int, name: String, value: Int) {
        val location = GLES30.glGetUniformLocation(program, name)
        if (location >= 0) GLES30.glUniform1i(location, value)
    }

    private fun setFloat(program: Int, name: String, value: Float) {
        val location = GLES30.glGetUniformLocation(program, name)
        if (location >= 0) GLES30.glUniform1f(location, value)
    }

    private fun setVec2(program: Int, name: String, x: Float, y: Float) {
        val location = GLES30.glGetUniformLocation(program, name)
        if (location >= 0) GLES30.glUniform2f(location, x, y)
    }

    private fun setVec4(program: Int, name: String, x: Float, y: Float, z: Float, w: Float) {
        val location = GLES30.glGetUniformLocation(program, name)
        if (location >= 0) GLES30.glUniform4f(location, x, y, z, w)
    }

    fun releaseGlResources() {
        destroyTargets()
        if (inputTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(inputTexture), 0)
        inputTexture = 0
        if (downProgram != 0) GLES30.glDeleteProgram(downProgram)
        if (upProgram != 0) GLES30.glDeleteProgram(upProgram)
        if (displayProgram != 0) GLES30.glDeleteProgram(displayProgram)
        downProgram = 0
        upProgram = 0
        displayProgram = 0
        inputBitmapIdentity = 0
    }

    private fun floatBuffer(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(values); position(0) }
}
