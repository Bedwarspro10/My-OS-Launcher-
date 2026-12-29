package com.coloros.lockscreen.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlin.math.PI
import kotlin.math.pow

/**
 * Exact ColorOS 17 animation constants traced directly from the decompiled
 * `System.Launcher_17.6.3.apk` zip:
 * - `defpackage/dh1.java` (COUIMoveEase): `PathInterpolator(0.3f, 0.0f, 0.1f, 1.0f)`
 * - `COUISegmentButtonLayout.java:386,393`: `300L` ms + `dh1` for `All` / `Categories` pill switch
 * - `OplusFolderAnimationManager.java`: open alpha `200ms`, close alpha `100ms`,
 *   item move spring `mp.l(bounce=0f, response=0.4f)`, item alpha spring `mp.l(bounce=0f, response=0.3f)`
 * - `FolderExtImplV2.java:538-539`: stiffness `299.6188f`, dampingRatio `0.8636f`
 * - `com/android/keyguardservice/b.java` & `defpackage/cmb.java`:
 *   exact Lockscreen-to-Homescreen unlock animation constants!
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

    // Exact `OplusFolderAnimationManager.java` constants
    const val FOLDER_OPEN_ALPHA_MS = 200
    const val FOLDER_CLOSE_ALPHA_MS = 100
    const val FOLDER_EXPAND_STIFFNESS = 299.6188f
    const val FOLDER_EXPAND_DAMPING_RATIO = 0.8636f

    // Exact `com/android/keyguardservice/b.java` + `defpackage/cmb.java` unlock constants
    const val UNLOCK_COLUMN_STAGGER_STEP = 2.0f
    const val UNLOCK_START_X_OFFSET_DP = 400f // CardLoadTrackEvent.ProcessCode.CARD_LOAD
    const val UNLOCK_START_Y_OFFSET_DP = 500f
    const val UNLOCK_HOTSEAT_BOUNCE = 0.35f
    const val UNLOCK_HOTSEAT_RESPONSE = 0.48f
    const val UNLOCK_HOTSEAT_PROGRESS_FRACTION = 0.3f
    const val UNLOCK_ITEM_RESPONSE_BASE = 0.3f
    const val UNLOCK_ITEM_RESPONSE_STAGGER_STEP = 0.02f

    /** Converts ColorOS `(response, bounce)` to Android Compose `stiffness = (2π/response)²` */
    fun stiffnessForResponse(response: Float): Float {
        val safe = if (response == 0f) 1f else response
        return ((2.0 * PI) / safe.toDouble()).pow(2.0).toFloat()
    }

    /** Converts ColorOS `bounce` to `dampingRatio = 1.0f - bounce` */
    fun dampingForBounce(bounce: Float): Float = (1.0f - bounce).coerceAtLeast(0f)

    fun <T> segmentPillSpec() = tween<T>(durationMillis = SEGMENT_PILL_DURATION_MS, easing = CouiMoveEase)
    fun <T> menuSpringSpec() = spring<T>(dampingRatio = 0.86f, stiffness = 480f)

    /** Exact `FolderExtImplV2.java:538-539` */
    fun <T> folderExpandSpring() = spring<T>(
        dampingRatio = FOLDER_EXPAND_DAMPING_RATIO,
        stiffness = FOLDER_EXPAND_STIFFNESS,
    )

    /** Exact `OplusFolderAnimationManager.java` item move spring `mp.l(0f, 0.4f)` */
    fun <T> folderItemMoveSpring() = spring<T>(
        dampingRatio = dampingForBounce(0.0f),
        stiffness = stiffnessForResponse(0.4f),
    )

    /** Exact `OplusFolderAnimationManager.java` item alpha spring `mp.l(0f, 0.3f)` */
    fun <T> folderItemAlphaSpring() = spring<T>(
        dampingRatio = dampingForBounce(0.0f),
        stiffness = stiffnessForResponse(0.3f),
    )

    /** Exact `cmb.java` hotseat & page indicator unlock spring (bounce=0.35, response=0.48) */
    fun <T> unlockHotseatSpring() = spring<T>(
        dampingRatio = dampingForBounce(UNLOCK_HOTSEAT_BOUNCE),
        stiffness = stiffnessForResponse(UNLOCK_HOTSEAT_RESPONSE),
    )

    /** Exact `cmb.java` per-item unlock spring with column stagger */
    fun <T> unlockItemSpring(colDistance: Int) = spring<T>(
        dampingRatio = 0.86f,
        stiffness = stiffnessForResponse(
            UNLOCK_ITEM_RESPONSE_BASE + colDistance * UNLOCK_ITEM_RESPONSE_STAGGER_STEP
        ),
    )
}
