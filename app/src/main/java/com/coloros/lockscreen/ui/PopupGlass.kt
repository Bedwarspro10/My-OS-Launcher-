package com.coloros.lockscreen.ui

import android.graphics.BlendMode
import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.coloros.lockscreen.R
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * COUI pop-list material (RoundFrameLayout): coui_popup_list_blend/mix_blur_light|dark,
 * radius 28dp. OPPO composites these natively (material mode 4); the luminosity + srcOver
 * pairing below is an app-side approximation of that.
 */
fun Modifier.popupGlass(dark: Boolean): Modifier = composed {
    val wall = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.home_wallpaper_blur)
    val root = LocalView.current.rootView
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(28.dp)
    val blend = if (dark) 0x99262626.toInt() else 0xBFEEEEEE.toInt()
    val mix = if (dark) 0x99262626.toInt() else 0x99CDCDCD.toInt()
    val rim = if (dark) 0.4f else 0.9f
    this
        .onGloballyPositioned { origin = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            val s = max(root.width / wall.width.toFloat(), root.height / wall.height.toFloat())
            val w = (wall.width * s).roundToInt()
            val h = (wall.height * s).roundToInt()
            drawImage(
                wall,
                dstOffset = IntOffset(
                    ((root.width - w) / 2f - origin.x).roundToInt(),
                    ((root.height - h) / 2f - origin.y).roundToInt(),
                ),
                dstSize = IntSize(w, h),
            )
            if (Build.VERSION.SDK_INT >= 29) {
                drawIntoCanvas { it.nativeCanvas.drawColor(blend, BlendMode.LUMINOSITY) }
            }
            drawRect(Color(mix))
        }
        .border(
            1.dp,
            Brush.verticalGradient(listOf(Color.White.copy(alpha = rim), Color.White.copy(alpha = rim * 0.15f))),
            shape,
        )
}
