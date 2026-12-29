package com.android.launcher3.folder

import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.view.View
import android.view.animation.PathInterpolator

/**
 * Direct Kotlin translation of `com.android.launcher3.folder.FolderTransitionController`.
 *
 * Exact decompiled constants preserved:
 * - `INTERPOLATOR_ZOOM_OUT = PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)`
 * - `INTERPOLATOR_ZOOM_IN = PathInterpolator(0.0f, 0.0f, 0.2f, 1.0f)`
 * - Keyframes: `0.0f → 1.0f`, `0.47f → 0.95f` (`ZOOM_OUT`), `1.0f → 1.0f` (`ZOOM_IN`)
 * - Duration: `633L` ms
 */
object FolderTransitionController {
    val INTERPOLATOR_ZOOM_OUT = PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)
    val INTERPOLATOR_ZOOM_IN = PathInterpolator(0.0f, 0.0f, 0.2f, 1.0f)
    const val TOGGLE_BAR_ZOOM_DURATION_MS = 633L

    fun createToggleBarZoomAnimator(folderView: View, pivotY: Float): ObjectAnimator {
        folderView.pivotY = pivotY
        val kf0 = Keyframe.ofFloat(0.0f, 1.0f)
        val kf1 = Keyframe.ofFloat(0.47f, 0.95f).apply {
            interpolator = INTERPOLATOR_ZOOM_OUT
        }
        val kf2 = Keyframe.ofFloat(1.0f, 1.0f).apply {
            interpolator = INTERPOLATOR_ZOOM_IN
        }
        val sx = PropertyValuesHolder.ofKeyframe(View.SCALE_X, kf0, kf1, kf2)
        val sy = PropertyValuesHolder.ofKeyframe(View.SCALE_Y, kf0, kf1, kf2)
        return ObjectAnimator.ofPropertyValuesHolder(folderView, sx, sy).apply {
            duration = TOGGLE_BAR_ZOOM_DURATION_MS
        }
    }
}
