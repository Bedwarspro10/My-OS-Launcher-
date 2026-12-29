package com.coloros.lockscreen.ui

import androidx.compose.ui.platform.LocalConfiguration
import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import com.coloros.lockscreen.R

/** Date + optional weather / steps, using the OEM extra-message dimensions and cloud vector. */
@Composable
fun ClockHeader(date: String, widget: HeaderWidget, modifier: Modifier = Modifier) {
    val font = rememberColorOSFont(500)
    val size = 17.sp   // date text size is not in the supplied XMLs
    Row(
        modifier.height(dimensionResource(R.dimen.extra_message_icon_height)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(date, color = Color.White, fontSize = size, fontFamily = font, style = ColorOSTextStyle)
        if (widget != HeaderWidget.NONE) {
            Spacer(Modifier.width(dimensionResource(R.dimen.extra_message_margin_start)))
            val icon = Modifier.size(dimensionResource(R.dimen.weather_icon_size))
            if (widget == HeaderWidget.STEPS) Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, null, icon, Color.White)
            else Image(painterResource(R.drawable.ic_weather_cloudy), null, icon)
            Spacer(Modifier.width(dimensionResource(R.dimen.kgd_style_information_icon_margin)))
            Text(
                if (widget == HeaderWidget.STEPS) "$MOCK_STEPS steps" else MOCK_TEMP,
                color = Color.White, fontSize = size, fontFamily = font, style = ColorOSTextStyle,
            )
        }
    }
}

/** Header + clock in the chosen layout. Widths are the OEM edit-box widths. */
@Composable
fun ClockBlock(
    settings: ClockSettings,
    hour: String,
    minute: String,
    date: String,
    wallpaper: Bitmap,
    screenHeight: Dp,
    modifier: Modifier = Modifier,
    scale: Float = 1f,
) = ClockBlockContent(settings, hour, minute, date, wallpaper, screenHeight, modifier, null, false, scale)

/** [ClockBlock] that reports where it is, so the lock/unlock morph can take over from it. */
@Composable
internal fun ClockBlockContent(
    settings: ClockSettings,
    hour: String,
    minute: String,
    date: String,
    wallpaper: Bitmap,
    screenHeight: Dp,
    modifier: Modifier = Modifier,
    anchor: ClockAnchor?,
    hidden: Boolean,
    scale: Float = 1f,
) {
    val wide = dimensionResource(R.dimen.digital_clock_edit_box_width_center_horizontal_with_colon)
    val tall = dimensionResource(R.dimen.digital_clock_edit_box_width_center_vertical)

    @Composable
    fun Face(width: Dp, stacked: Boolean) = ClockFace(
        hour = hour, minute = minute, wallpaper = wallpaper, font = settings.font,
        stacked = stacked, size = settings.size, textured = settings.textured, tint = settings.shownTint,
        maxWidth = width * scale, maxHeight = screenHeight * 0.46f * scale,
        anchor = anchor, hidden = hidden, weight = settings.weight,
    )

    @Composable
    fun Header() = ClockHeader(date, settings.header, clockHeaderAnchor(anchor, hidden))

    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val box = modifier
        .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 320f))
        .padding(vertical = dimensionResource(R.dimen.gallery_clock_style_widgets_container_padding_vertical))
    when (settings.layout) {
        ClockLayout.TOP -> Column(box.width(wide), horizontalAlignment = Alignment.CenterHorizontally) {
            Header()
            Face(wide, false)
        }
        ClockLayout.BOTTOM -> Column(box.width(wide), horizontalAlignment = Alignment.CenterHorizontally) {
            Face(wide, false)
            Header()
        }
        // Clock on the left, date on the right, as on ColorOS.
        ClockLayout.STACKED -> Row(
            box.fillMaxWidth().padding(start = screenWidth * 0.09f, end = screenWidth * 0.06f),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Face(tall, true)
            Header()
        }
    }
}

/** Reports the header position and hides it while the morph overlay is drawing its own copy. */
@Composable
internal fun clockHeaderAnchor(anchor: ClockAnchor?, hidden: Boolean): Modifier =
    if (anchor == null) Modifier else Modifier
        .onGloballyPositioned { anchor.headerCoords = it }
        .graphicsLayer { alpha = if (hidden) 0f else 1f }
