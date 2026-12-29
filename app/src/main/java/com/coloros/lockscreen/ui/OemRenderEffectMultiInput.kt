package com.coloros.lockscreen.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import java.lang.reflect.Method

/** Exact reflection bridge used by ColorOS GlassEffectBuilder.RenderEffectMultiInput. */
internal object OemRenderEffectMultiInput {
    private const val METHOD_NAME = "createRuntimeShaderEffect"
    @Volatile private var cachedMethod: Method? = null
    @Volatile private var resolveAttempted = false

    private fun resolveCreateMethod(): Method? {
        if (resolveAttempted) return cachedMethod
        synchronized(this) {
            if (resolveAttempted) return cachedMethod
            cachedMethod = try {
                RenderEffect::class.java.getDeclaredMethod(
                    METHOD_NAME,
                    RuntimeShader::class.java,
                    Array<String>::class.java,
                    Array<RenderEffect>::class.java,
                    java.lang.Float.TYPE,
                ).apply { isAccessible = true }
            } catch (_: NoSuchMethodException) {
                try {
                    RenderEffect::class.java.getDeclaredMethod(
                        METHOD_NAME,
                        RuntimeShader::class.java,
                        Array<String>::class.java,
                        Array<RenderEffect>::class.java,
                    ).apply { isAccessible = true }
                } catch (_: Throwable) {
                    null
                }
            } catch (_: Throwable) {
                null
            }
            resolveAttempted = true
            return cachedMethod
        }
    }

    fun create(
        shader: RuntimeShader,
        inputNames: Array<String>,
        inputEffects: Array<RenderEffect?>,
        maxSampleRadius: Float,
    ): RenderEffect? {
        val method = resolveCreateMethod() ?: return null
        return try {
            if (method.parameterTypes.size == 3) {
                method.invoke(null, shader, inputNames, inputEffects) as? RenderEffect
            } else {
                method.invoke(null, shader, inputNames, inputEffects, maxSampleRadius) as? RenderEffect
            }
        } catch (_: Throwable) {
            null
        }
    }
}
