package com.coloros.lockscreen.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coloros.lockscreen.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** Home icon appearance. Defaults leave the launcher exactly as before. */
data class IconSettings(
    val style: Int = 0,
    val artPlus: Boolean = true,
    val size: Float = DEFAULT_SIZE,   // slider position 0..1
    val corner: Float = 0f,           // 0 = default shape, 1 = circle
    val name: Int = 2,                // 0 Small, 2 Medium, 4 Large
    val color: Int = 0,
) {
    val sizeScale: Float get() = if (size <= DEFAULT_SIZE) 0.8f + 0.2f * size / DEFAULT_SIZE
        else 1f + 0.1f * (size - DEFAULT_SIZE) / (1f - DEFAULT_SIZE)
    val labelScale: Float get() = 1f + (name - 2) * 0.08f

    companion object { const val DEFAULT_SIZE = 0.8f }
}

internal val LocalIconSettings = staticCompositionLocalOf { IconSettings() }

private val Blue = Color(0xFF1A8CFF)
private val Grey = Color(0xFF8E8E8E)

private val styles = listOf(
    "Classic" to R.drawable.icon_style_classic, "Flux" to R.drawable.icon_style_flux,
    "Radiance" to R.drawable.icon_style_radiance, "Shadow" to R.drawable.icon_style_shadow,
    "Material" to R.drawable.icon_style_material, "Pebble" to R.drawable.icon_style_pebble,
)

private val swatches = listOf(
    Color(0xFF86E3B0) to Color(0xFF3E7D63), Color(0xFF12F58F) to Color(0xFF0E8A57),
    Color(0xFFB9CDC2) to Color(0xFF5B6E66), Color(0xFFF2AE92) to Color(0xFF3F6E68),
    Color(0xFFFFFFFF) to Color(0xFF444444), Color(0xFFC6DA58) to Color(0xFF66742A),
)

@Composable
private fun PanelText(text: String, size: TextUnit, color: Color = Color.White, weight: Int = 600, modifier: Modifier = Modifier) {
    Text(
        text, modifier, color = color, fontSize = size, fontFamily = rememberColorOSFont(weight),
        textAlign = TextAlign.Start, style = ColorOSTextStyle,
    )
}

@Composable
internal fun IconsPanel(settings: IconSettings, height: androidx.compose.ui.unit.Dp, onChange: (IconSettings) -> Unit, onDismiss: () -> Unit) {
    // Gesture blocks outlive recompositions, so always edit the latest value.
    val current by rememberUpdatedState(settings)
    Column(
        Modifier.fillMaxWidth().height(height)
            .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .background(Color(0xFF1B1B1D))
            .pointerInput(Unit) { detectTapGestures { } }
            .navigationBarsPadding(),
    ) {
        Box(
            Modifier.fillMaxWidth().height(28.dp).pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(35.dp, 4.dp).clip(CircleShape).background(Color(0xFF5C5C5C))) }
        Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) { PanelText("Icons", 14.sp, weight = 700) }

        Row(
            Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 17.dp),
            horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        ) {
            styles.forEachIndexed { i, (label, art) ->
                StyleTile(label, settings.style == i, { onChange(current.copy(style = i)) }) {
                    Image(painterResource(art), label, Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)))
                }
            }
            // The theme store page is not part of the simulator.
            StyleTile("More", false, {}) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF333336)),
                    contentAlignment = Alignment.Center,
                ) { PanelText("○○○", 9.sp, weight = 800) }
            }
        }
        val context = androidx.compose.ui.platform.LocalContext.current
        val version = home.oplus.IconPacks.version.intValue
        Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val chosen = remember(version) { home.oplus.IconPacks.current(context) }
            home.oplus.IconPacks.names.forEachIndexed { i, name ->
                Box(
                    Modifier.clip(CircleShape).background(if (chosen == i) Blue else Color(0xFF333336))
                        .pointerInput(i) { detectTapGestures { home.oplus.IconPacks.select(context, i) } }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) { PanelText(name, 12.sp) }
            }
        }
        Divider(top = 10)

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (settings.style == 0) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(55.dp), verticalAlignment = Alignment.CenterVertically) {
                    PanelText("Bright/Dark display", 12.5.sp, modifier = Modifier.weight(1f))
                    PanelText("Follow system ⌃⌄", 12.5.sp, Grey)
                }
                Divider()
            }
            if (settings.style == 1) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp)) {
                    PanelText("Color", 12.5.sp, modifier = Modifier.weight(1f))
                    PanelText("Match wallpaper color", 12.sp, Grey)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    swatches.forEachIndexed { i, (light, dark) ->
                        Canvas(
                            Modifier.size(34.dp)
                                .then(if (settings.color == i) Modifier.border(1.5.dp, Blue, CircleShape) else Modifier)
                                .pointerInput(i) { detectTapGestures { onChange(current.copy(color = i)) } }
                                .padding(5.dp)
                        ) {
                            drawArc(light, 135f, 180f, true)
                            drawArc(dark, -45f, 180f, true)
                        }
                    }
                }
                Divider()
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        PanelText("ART+ Icons", 12.5.sp)
                        PanelText("Use redesigned icons for third-party apps.", 10.5.sp, Grey, 500)
                    }
                    Box(
                        Modifier.size(42.dp, 23.dp).clip(CircleShape)
                            .background(if (settings.artPlus) Blue else Color(0xFF5A5A5E))
                            .pointerInput(Unit) { detectTapGestures { onChange(current.copy(artPlus = !current.artPlus)) } }
                            .padding(3.dp),
                        contentAlignment = if (settings.artPlus) Alignment.CenterEnd else Alignment.CenterStart,
                    ) { Box(Modifier.size(17.dp).clip(CircleShape).background(Color.White)) }
                }
                Divider()
            }

            val atDefault = abs(settings.size - IconSettings.DEFAULT_SIZE) < 0.02f
            SliderHeader("Icon", if (atDefault) "Default" else "Restore", !atDefault) {
                onChange(current.copy(size = IconSettings.DEFAULT_SIZE))
            }
            IconSlider(settings.size, 0) { onChange(current.copy(size = it)) }
            Divider()

            // Material and Pebble have fixed shapes.
            val fixed = settings.style >= 4
            SliderHeader("Rounded corner", if (fixed || settings.corner == 0f) "Default" else "Restore", !fixed && settings.corner != 0f) {
                onChange(current.copy(corner = 0f))
            }
            Box(Modifier.alpha(if (fixed) 0.35f else 1f)) {
                IconSlider(settings.corner, 3, enabled = !fixed) { onChange(current.copy(corner = it)) }
            }
            Divider()

            SliderHeader("App name", listOf("Small", "Small", "Medium", "Large", "Large")[settings.name], false) {}
            IconSlider(settings.name / 4f, 5) { onChange(current.copy(name = (it * 4).roundToInt())) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StyleTile(label: String, selected: Boolean, onClick: () -> Unit, art: @Composable () -> Unit) {
    val click by rememberUpdatedState(onClick)
    Column(
        Modifier.width(62.dp).pointerInput(Unit) { detectTapGestures { click() } },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(50.dp).then(if (selected) Modifier.border(1.5.dp, Blue, RoundedCornerShape(15.dp)) else Modifier),
            contentAlignment = Alignment.Center,
        ) { art() }
        PanelText(label, 9.5.sp, if (selected) Color.White else Grey, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Divider(top: Int = 0) {
    Box(Modifier.padding(start = 20.dp, end = 20.dp, top = top.dp).fillMaxWidth().height(0.5.dp).background(Color(0xFF333336)))
}

@Composable
private fun SliderHeader(title: String, value: String, resettable: Boolean, onReset: () -> Unit) {
    val reset by rememberUpdatedState(onReset)
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 10.dp)) {
        PanelText(title, 12.5.sp, modifier = Modifier.weight(1f))
        PanelText(
            value, 10.5.sp, if (resettable) Blue else Grey,
            modifier = if (resettable) Modifier.pointerInput(Unit) { detectTapGestures { reset() } } else Modifier,
        )
    }
}

/** Thick capsule slider. [stops] > 0 snaps to that many dots. */
@Composable
private fun IconSlider(value: Float, stops: Int, enabled: Boolean = true, onChange: (Float) -> Unit) {
    GlowSlider(
        value, Modifier.padding(start = 28.dp, end = 28.dp, bottom = 12.dp).fillMaxWidth().height(28.dp),
        stops = stops, snap = stops > 1, thickness = 19.dp, enabled = enabled, onChange = onChange,
    )
}
