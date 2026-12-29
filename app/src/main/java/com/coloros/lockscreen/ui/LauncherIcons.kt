package com.coloros.lockscreen.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.Icon
import com.coloros.lockscreen.R

/** Monochrome popup menu icons, tinted to match the row text. */
private val menuIcons = mapOf(
    "App info" to R.drawable.ic_system_shortcut_detail_info,
    "Remove" to R.drawable.ic_system_shortcut_delete,
    "Uninstall" to R.drawable.ic_system_shortcut_uninstall,
    "Edit" to R.drawable.ic_system_shortcut_app_edit,
    "More features" to R.drawable.launcher_system_shortcut_ic_more,
)

/** Edit bar artwork, drawn untinted to keep its shading. */
private val toggleBarIcons = mapOf(
    "Widgets" to R.drawable.ic_togglebar_widget_item,
    "Wallpa-\npers & style" to R.drawable.ic_togglebar_wallpaper_item,
    "Layout" to R.drawable.ic_togglebar_layout_item,
    "Home screen\nsettings" to R.drawable.ic_togglebar_settings_item,
    "Create folder" to R.drawable.ic_togglebar_folder,
    "Delete" to R.drawable.ic_togglebar_remove,
)

private val paths = mapOf(
    "Share" to "M7 12L17 6M7 12l10 6M7 12h.1M17 6h.1M17 18h.1",
    "App Lock" to "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 16h6v4h-6zM15 16v-1a2 2 0 0 1 4 0v1",
)

@Composable
fun LauncherIcon(name: String, size: Dp, color: Color) {
    menuIcons[name]?.let {
        Icon(painterResource(it), null, Modifier.size(size), tint = color)
        return
    }
    toggleBarIcons[name]?.let {
        // The PNG canvas includes padding and spans the full 48dp button (callers pass 22dp).
        Image(painterResource(it), null, Modifier.size(size * (48f / 22f)))
        return
    }
    val path = paths[name]?.let { PathParser().parsePathString(it).toPath() } ?: return
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, color, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
