package com.coloros.lockscreen.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coloros.lockscreen.ui.posteffect.LocalBlurredWallpaper

/** ColorOS top toolbar control: 56..96 x 30dp, 15dp radius, system blur type 11. */
@Composable
internal fun HomeEditTopGlassButton(
    text: String,
    u: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val profile = LauncherToggleGlassProfiles.top
    val wallpaper = LocalBlurredWallpaper.current
    var origin by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .height(30.dp * u)
            .widthIn(min = 56.dp * u, max = 96.dp * u)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .liquidMotion(RoundedCornerShape(profile.cornerRadiusDp.dp * u))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        ColorOS17GlassBox(
            modifier = Modifier.matchParentSize(),
            cornerRadius = profile.cornerRadiusDp.dp * u,
            blurRadiusPx = 25f, // fallback only; launcher type 11 is a privileged live blur service.
            cornerWeight = 2f,
            isNight = true,
            isActive = false,
            useTileRim = false,
            strokeParams = profile.stroke,
            innerShadowParams = profile.innerShadow,
            blendLayersOverride = profile.blurLayers,
            blurredWallpaper = wallpaper,
            cardOrigin = { origin },
            content = {},
        )
        androidx.compose.material3.Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp * u),
            color = Color.White,
            fontSize = 14.sp * u,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** ColorOS bottom action: 64dp item, 48dp circular blurred icon, 4dp title gap, type 12. */
@Composable
internal fun HomeEditBottomGlassAction(
    icon: String,
    label: String,
    u: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val profile = LauncherToggleGlassProfiles.bottom
    val wallpaper = LocalBlurredWallpaper.current
    var origin by remember { mutableStateOf(Offset.Zero) }

    Column(
        modifier = modifier.width(64.dp * u),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp * u)
                .onGloballyPositioned { origin = it.positionInRoot() }
                .liquidMotion(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            ColorOS17GlassBox(
                modifier = Modifier.matchParentSize(),
                cornerRadius = profile.cornerRadiusDp.dp * u,
                blurRadiusPx = 25f, // fallback only; launcher type 12 is a privileged live blur service.
                isCapsule = false,
                cornerWeight = 2f,
                isNight = true,
                isActive = false,
                useTileRim = false,
                strokeParams = profile.stroke,
                innerShadowParams = profile.innerShadow,
                blendLayersOverride = profile.blurLayers,
                blurredWallpaper = wallpaper,
                cardOrigin = { origin },
                content = {},
            )
            LauncherIcon(icon, 22.dp * u, Color.White)
        }
        androidx.compose.material3.Text(
            text = label,
            modifier = Modifier.padding(top = 4.dp * u),
            color = Color.White,
            fontSize = 10.sp * u,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = 12.5.sp * u,
            maxLines = 2,
        )
    }
}
