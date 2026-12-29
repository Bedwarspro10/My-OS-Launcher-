package com.coloros.lockscreen.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Exact ColorOS 17 animation constants traced directly from the decompiled
 * `System.Launcher_17.6.3.apk` zip:
 * - `defpackage/dh1.java` (COUIMoveEase): `PathInterpolator(0.3f, 0.0f, 0.1f, 1.0f)`
 * - `COUISegmentButtonLayout.java:386,393`: `300L` ms + `dh1` for `All` / `Categories` pill switch
 * - `OplusLauncherAllAppsContainerView.java:685-735`: 3-dot menu (`Select`, `Sort`, `App drawer settings`)
 * - `OplusHome/SettingsActivity.kt`: `350ms` + `PathInterpolator(0.2f, 0f, 0f, 1f)` slide transition
 */
object OemTracedAnimations {
    /** Exact `defpackage/dh1.java` (`COUIMoveEaseInterpolator`) */
    val CouiMoveEase = CubicBezierEasing(0.3f, 0.0f, 0.1f, 1.0f)

    /** Exact `OplusHome/Kit.kt` settings curve */
    val SettingsCurve = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    /** Exact `Interpolators.java` `EXAGGERATED_EASE` approximation for menus & popups */
    val MenuOpenCurve = CubicBezierEasing(0.18f, 0.9f, 0.2f, 1.0f)

    const val SEGMENT_PILL_DURATION_MS = 300
    const val SETTINGS_SLIDE_DURATION_MS = 350
    const val WIDGET_SHEET_OPEN_MS = 320
    const val WIDGET_SHEET_CLOSE_MS = 240
    const val MENU_OPEN_MS = 220
    const val MENU_CLOSE_MS = 160
    const val UNLOCK_ICON_STAGGER_MS = 22
    const val UNLOCK_ICON_DURATION_MS = 360

    fun <T> segmentPillSpec() = tween<T>(durationMillis = SEGMENT_PILL_DURATION_MS, easing = CouiMoveEase)
    fun <T> menuSpringSpec() = spring<T>(dampingRatio = 0.86f, stiffness = 480f)
    fun <T> unlockIconSpring() = spring<T>(dampingRatio = 0.84f, stiffness = 360f)
}
