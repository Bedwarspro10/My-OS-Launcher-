package com.android.launcher3.anim

import android.graphics.Path
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.Interpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator

/**
 * Exact ColorOS 17 interpolator curves extracted from:
 * - `com/android/launcher3/anim/Interpolators.java`
 * - `defpackage/k8b.java`
 */
object ColorOSInterpolators {
    val LINEAR = LinearInterpolator()
    val ACCEL = AccelerateInterpolator()
    val ACCEL_0_75 = AccelerateInterpolator(0.75f)
    val ACCEL_1_5 = AccelerateInterpolator(1.5f)
    val ACCEL_2 = AccelerateInterpolator(2.0f)

    val DEACCEL = DecelerateInterpolator()
    val DEACCEL_0_55 = DecelerateInterpolator(0.55f)
    val DEACCEL_0_65 = DecelerateInterpolator(0.65f)
    val DEACCEL_0_7 = DecelerateInterpolator(0.7f)
    val DEACCEL_1 = DecelerateInterpolator(1.0f)
    val DEACCEL_1_5 = DecelerateInterpolator(1.5f)
    val DEACCEL_1_7 = DecelerateInterpolator(1.7f)
    val DEACCEL_2 = DecelerateInterpolator(2.0f)
    val DEACCEL_2_5 = DecelerateInterpolator(2.5f)
    val DEACCEL_3 = DecelerateInterpolator(3.0f)
    val DEACCEL_5 = DecelerateInterpolator(5.0f)

    val ACCEL_DEACCEL = AccelerateDecelerateInterpolator()
    val FAST_OUT_SLOW_IN = PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)
    val AGGRESSIVE_EASE_IN_OUT = PathInterpolator(0.6f, 0.0f, 0.4f, 1.0f)
    val TASKBAR_INPUT_UNSTASH_OVER_SCROLL = PathInterpolator(0.0f, 0.82f, 0.94f, 0.9f)
    val SPEECH_ASSISTANT = PathInterpolator(0.5f, 0.0018f, 0.55f, 1.0f)
    val HANDLE_RESET_MOVE_INTERPOLATOR = PathInterpolator(0.2f, 0.0f, 0.1f, 1.0f)
    val RECENTS_EASE = PathInterpolator(0.33f, 0.0f, 0.67f, 1.0f)
    val ASSISTANT_SCREEN_BACK = PathInterpolator(0.33f, 0.0f, 0.67f, 1.0f)
    val ASSISTANT_SCREEN_ALPHA_B = PathInterpolator(0.3f, 0.0f, 0.1f, 1.0f)
    val DRAWER_CONTENT_EXIT_ALPHA = PathInterpolator(0.2f, 0.0f, 0.0f, 1.2f)
    val DRAWER_CONTENT_EXIT_TRANSITION_Y = PathInterpolator(0.6f, 0.0f, 0.3f, 1.0f)
    val TOUCH_RESPONSE_INTERPOLATOR = PathInterpolator(0.3f, 0.0f, 0.1f, 1.0f)
    val RECENT_TASK_DRAG_APPEAR_INTERPOLATOR = PathInterpolator(0.33f, 0.0f, 0.67f, 1.0f)
    val RECENT_TASK_DRAG_DISMISS_INTERPOLATOR = PathInterpolator(0.42f, 0.0f, 0.58f, 1.0f)

    // From k8b.java
    val COUI_A = PathInterpolator(0.0f, 0.0f, 0.33f, 1.0f)
    val COUI_B = PathInterpolator(0.17f, 0.0f, 0.33f, 1.0f)
    val COUI_D = PathInterpolator(0.33f, 0.0f, 0.67f, 1.0f)
    val COUI_MOVE_EASE = PathInterpolator(0.17f, 0.17f, 0.1f, 1.0f)   // k8b.e
    val COUI_IN_EASE = PathInterpolator(0.33f, 0.0f, 0.83f, 0.83f)    // k8b.f
    val COUI_G = PathInterpolator(0.3f, 0.0f, 1.0f, 1.0f)
    val COUI_OUT_EASE = PathInterpolator(0.3f, 0.0f, 0.1f, 1.0f)      // k8b.h
    val COUI_BUTTON_ENABLE_FADE = PathInterpolator(0.33f, 0.0f, 0.67f, 1.0f) // k8b.j

    val EXAGGERATED_EASE: PathInterpolator by lazy {
        val path = Path().apply {
            moveTo(0.0f, 0.0f)
            cubicTo(0.05f, 0.0f, 0.133333f, 0.08f, 0.166666f, 0.4f)
            cubicTo(0.225f, 0.94f, 0.5f, 1.0f, 1.0f, 1.0f)
        }
        PathInterpolator(path)
    }

    val OVERSHOOT_1_2 = OvershootInterpolator(1.2f)
    val OVERSHOOT_1_7 = OvershootInterpolator(1.7f)

    val TOUCH_DEFAULT_SECOND_TASK_INTERPOLATOR = OSpringInterpolator(50.0, 1.0, 0.0)
    val TOUCH_DEFAULT_SECOND_TASK_INTERPOLATOR_TILE = OSpringInterpolator(33.0, 0.9, 0.0)

    val INSTANT = Interpolator { 1.0f }

    fun clampToProgress(interpolator: Interpolator, lowerBound: Float, upperBound: Float): Interpolator {
        require(upperBound >= lowerBound) {
            "upperBound ($upperBound) must be greater than lowerBound ($lowerBound)"
        }
        return Interpolator { input ->
            when {
                input < lowerBound -> 0f
                input > upperBound -> 1f
                else -> interpolator.getInterpolation((input - lowerBound) / (upperBound - lowerBound))
            }
        }
    }

    fun reverse(interpolator: Interpolator): Interpolator =
        Interpolator { input -> 1f - interpolator.getInterpolation(1f - input) }
}
