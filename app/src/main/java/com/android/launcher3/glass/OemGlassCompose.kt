package com.android.launcher3.glass

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Jetpack Compose bridge for [OemLauncherGlassSurfaceView].
 *
 * Mounts the exact OEM glass surface profiles directly into the active Compose launcher UI
 * (`HomeScreen.kt` and `HomeScreenPreview.kt`) so all three ColorOS 17 glass surfaces share
 * the exact same wallpaper/snapshot blur cache, material color filters, strokes, and shadows:
 * - [OemLauncherGlassSurfaceView.Profile.APP_SEARCH]: 150px max MIRROR blur + LUMINOSITY + COLOR_DODGE
 * - [OemLauncherGlassSurfaceView.Profile.COLOR_FILTER_MAIN]: 40dp glass disc, shared backdrop cache
 * - [OemLauncherGlassSurfaceView.Profile.FOLDER_SMALL] / [FOLDER_BIG] / [FOLDER_1X2] / [FOLDER_2X1]:
 *   120px fallback blur + OVERLAY theme pair + OEM gradient edge stroke & inner shadow
 */
@Composable
fun OemGlassSurface(
    profile: OemLauncherGlassSurfaceView.Profile,
    modifier: Modifier = Modifier,
    cornerRadius: Dp? = null,
    blurProgress: Float = 1f,
    backdropHostView: View? = null,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            OemLauncherGlassSurfaceView(context, profile = profile).apply {
                cornerRadius?.let { setCornerRadiusDp(it.value) }
                setBlurProgress(blurProgress)
                if (backdropHostView != null && backdropHostView.width > 0 && backdropHostView.height > 0) {
                    refreshBackdropFrom(backdropHostView)
                } else {
                    refreshBackdrop()
                }
            }
        },
        update = { view ->
            cornerRadius?.let { view.setCornerRadiusDp(it.value) }
            view.setBlurProgress(blurProgress)
        },
    )
}
