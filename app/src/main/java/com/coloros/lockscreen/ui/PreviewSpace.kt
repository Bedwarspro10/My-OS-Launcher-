package com.coloros.lockscreen.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot

/**
 * The full-screen coordinate space a lock screen is laid out in. Glass layers sample the wallpaper
 * relative to THIS, not the window, so refraction/blur stay aligned while the whole lock screen is
 * scaled into the editor card.
 */
class PreviewSpace {
    var coords: LayoutCoordinates? = null

    fun originOf(child: LayoutCoordinates): Offset {
        if (!child.isAttached) return Offset.Zero
        val root = coords
        return if (root != null && root.isAttached && root.findRootCoordinates() === child.findRootCoordinates()) {
            root.localPositionOf(child, Offset.Zero)
        } else {
            child.positionInRoot()
        }
    }
}

val LocalPreviewSpace = compositionLocalOf<PreviewSpace?> { null }
