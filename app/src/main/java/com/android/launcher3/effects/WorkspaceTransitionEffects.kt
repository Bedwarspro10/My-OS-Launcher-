package com.android.launcher3.effects

import android.view.View
import kotlin.math.abs

/**
 * Exact 6 ColorOS 17 smartphone page transition effects from `res/xml/workspace_effcet.xml`:
 * Default, Cylinder, Cube, Rotation, Stack, Slant.
 */
enum class WorkspaceTransitionEffect(
    val id: String,
    val title: String,
    val thumbnailDrawableName: String
) {
    DEFAULT("default", "Default", "ic_toggle_bar_default_effect_thumbnail"),
    CYLINDER("cylinder", "Cylinder", "ic_toggle_bar_cylinder_effect_thumbnail"),
    CUBE("cube", "Cube", "ic_toggle_bar_cube_effect_thumbnail"),
    ROTATION("rotation", "Rotation", "ic_toggle_bar_rotation_effect_thumbnail"),
    STACK("stack", "Stack", "ic_toggle_bar_stack_effect_thumbnail"),
    SLANT("slant", "Slant", "ic_toggle_bar_slant_effect_thumbnail");

    fun applyTransform(page: View, position: Float) {
        val w = page.width.toFloat().coerceAtLeast(1f)
        val h = page.height.toFloat().coerceAtLeast(1f)
        val density = page.resources.displayMetrics.density
        val absPos = abs(position)

        // Reset defaults before applying effect
        page.cameraDistance = density * STANDARD_CAMERA_DISTANCE
        page.pivotX = w * 0.5f
        page.pivotY = h * 0.5f
        page.rotation = 0f
        page.rotationX = 0f
        page.rotationY = 0f
        page.scaleX = 1f
        page.scaleY = 1f
        page.translationX = 0f
        page.translationY = 0f
        page.alpha = 1f

        when (this) {
            DEFAULT -> {
                // NormalEffectAgent — flat slide
            }
            CYLINDER -> {
                // CylinderEffectAgent constants:
                // CYLINDER_RADIUS_RATIO = 0.452f, CYLINDER_BACK_ALPHA = 150/255 ≈ 0.588f
                val clamped = position.coerceIn(-1f, 1f)
                page.cameraDistance = density * 3500f
                page.rotationY = clamped * -90f
                val scale = 1f - absPos.coerceAtMost(1f) * 0.12f
                page.scaleX = scale
                page.scaleY = scale
                page.alpha = if (absPos > 0.5f) CYLINDER_BACK_ALPHA else 1f
            }
            CUBE -> {
                // Exact CubeEffectAgent.java:
                // MAX_ROTATION = 90.0f, TARGET_CAMERA_DISTANCE = 4200.0f * density
                page.cameraDistance = density * CUBE_TARGET_CAMERA_DISTANCE
                page.pivotY = h * 0.5f
                if (position > 0f) {
                    page.rotationY = absPos * -CUBE_MAX_ROTATION
                    page.pivotX = w
                } else {
                    page.rotationY = absPos * CUBE_MAX_ROTATION
                    page.pivotX = 0f
                }
            }
            ROTATION -> {
                // Exact RotationEffectAgent.java:
                // HALF_ROUND_ANGLE = 180.0f, MAX_SCALE_FACTOR = 0.35f, TARGET_CAMERA_DISTANCE = 3500.0f
                page.cameraDistance = density * ROTATION_TARGET_CAMERA_DISTANCE
                page.pivotX = w * 0.5f
                page.alpha = if (absPos < 0.5f) 1.0f else 0.0f
                val rotAngle = if (position > 0f) -ROTATION_HALF_ROUND_ANGLE else ROTATION_HALF_ROUND_ANGLE
                page.rotationY = absPos * rotAngle
                val scale = (absPos * ROTATION_MAX_SCALE_FACTOR) + (1.0f - absPos)
                page.scaleX = scale
                page.scaleY = scale
            }
            STACK -> {
                // Exact StackEffectAgent.java:
                // TRANSITION_SCALE_FACTOR = 0.74f, ZInterpolator(0.5f), AccelerateInterpolator(0.9f)
                val zInterp = stackZInterpolator(abs(position.coerceAtMost(0f)))
                val scale = (zInterp * STACK_TRANSITION_SCALE_FACTOR) + (1.0f - zInterp)
                val tx = position.coerceAtMost(0f) * w
                val alpha = if (position < 0f) {
                    stackAlphaInterpolator((1.0f - absPos).coerceIn(0f, 1f))
                } else {
                    1.0f
                }
                page.translationX = tx
                page.scaleX = scale
                page.scaleY = scale
                page.alpha = alpha
            }
            SLANT -> {
                // Exact SlantEffectAgent.java:
                // rotationY driven by config_slantEffectMaxRotation / 10f
                val maxRot = getSlantMaxRotation(page)
                val rotY = maxRot * position
                page.pivotX = w * 0.5f
                page.rotationY = rotY
            }
        }
    }

    companion object {
        const val STANDARD_CAMERA_DISTANCE = 1280.0f
        const val CUBE_MAX_ROTATION = 90.0f
        const val CUBE_TARGET_CAMERA_DISTANCE = 4200.0f
        const val ROTATION_HALF_ROUND_ANGLE = 180.0f
        const val ROTATION_MAX_SCALE_FACTOR = 0.35f
        const val ROTATION_TARGET_CAMERA_DISTANCE = 3500.0f
        const val STACK_TRANSITION_SCALE_FACTOR = 0.74f
        const val STACK_FOCAL_LENGTH = 0.5f
        const val CYLINDER_BACK_ALPHA = 150f / 255f

        /** Exact `StackEffectAgent.ZInterpolator(0.5f)` */
        private fun stackZInterpolator(f: Float): Float {
            val fl = STACK_FOCAL_LENGTH
            return (1.0f - (fl / (f + fl))) / (1.0f - (fl / (fl + 1.0f)))
        }

        /** Exact `AccelerateInterpolator(0.9f)` used by `StackEffectAgent` */
        private fun stackAlphaInterpolator(input: Float): Float =
            Math.pow(input.toDouble(), 1.8).toFloat()

        private fun getSlantMaxRotation(view: View): Float {
            val resId = view.resources.getIdentifier(
                "config_slantEffectMaxRotation",
                "integer",
                view.context.packageName
            )
            return if (resId != 0) view.resources.getInteger(resId) / 10.0f else 15.0f
        }

        fun fromId(id: String?): WorkspaceTransitionEffect =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}
