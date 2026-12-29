package com.coloros.lockscreen.ui

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ColorOS 17 Acrylic Glass Bottom Sheet / Dialog Wrapper
 */
@Composable
fun ColorOSGlassSheet(
    title: String,
    icon: ImageVector,
    onClose: () -> Unit,
    wallpaperSlice: @Composable (IntOffset) -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        AlignedGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { /* do nothing, catch clicks */ },
            cornerRadius = 32.dp,
            blurRadiusPx = 95f,
            useTileRim = false, // sheets map to OPPO's dialog/detail-panel templates, not the tile ones
            wallpaperSlice = wallpaperSlice
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                // Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable { onClose() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                content()
            }
        }
    }
}

/**
 * Health & Steps detailed statistics sheet
 */
@Composable
fun StepsDetailSheet(
    steps: Int = 2926,
    goal: Int = 8000,
    onClose: () -> Unit,
    wallpaperSlice: @Composable (IntOffset) -> Unit
) {
    ColorOSGlassSheet(
        title = "Oppo Health",
        icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
        onClose = onClose,
        wallpaperSlice = wallpaperSlice
    ) {
        val progress = (steps.toFloat() / goal).coerceIn(0f, 1f)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Today's Activity",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 14.sp
                )
                Text(
                    text = "$steps",
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Goal: $goal steps (${(progress * 100).toInt()}%)",
                    color = Color(0xFF68D391),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = Color.White.copy(alpha = 0.15f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(Color(0xFF48BB78), Color(0xFF38B2AC), Color(0xFF4299E1))
                        ),
                        startAngle = -90f,
                        sweepAngle = progress * 360f,
                        useCenter = false,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Health metrics row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricPill(
                modifier = Modifier.weight(1f),
                label = "Calories",
                value = "142 kcal",
                icon = Icons.Rounded.LocalFireDepartment,
                accentColor = Color(0xFFFF8B4D)
            )
            MetricPill(
                modifier = Modifier.weight(1f),
                label = "Distance",
                value = "2.12 km",
                icon = Icons.Rounded.Navigation,
                accentColor = Color(0xFF63B3ED)
            )
            MetricPill(
                modifier = Modifier.weight(1f),
                label = "Active",
                value = "38 min",
                icon = Icons.Rounded.Schedule,
                accentColor = Color(0xFFB794F4)
            )
        }
    }
}

/**
 * Metric pill item
 */
@Composable
private fun MetricPill(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Column {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 11.sp
            )
        }
    }
}

/**
 * Weather detail sheet
 */
@Composable
fun WeatherDetailSheet(
    temperature: String = "19°",
    onClose: () -> Unit,
    wallpaperSlice: @Composable (IntOffset) -> Unit
) {
    ColorOSGlassSheet(
        title = "Weather - Beijing",
        icon = Icons.Rounded.NightsStay,
        onClose = onClose,
        wallpaperSlice = wallpaperSlice
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = temperature,
                    color = Color.White,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Clear Night · Feels like 18°",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp
                )
                Text(
                    text = "High 22° / Low 14°",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.sp
                )
            }

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.NightsStay,
                    contentDescription = null,
                    tint = Color(0xFFFFD54F),
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricPill(
                modifier = Modifier.weight(1f),
                label = "AQI",
                value = "36 · Good",
                icon = Icons.Rounded.Air,
                accentColor = Color(0xFF48BB78)
            )
            MetricPill(
                modifier = Modifier.weight(1f),
                label = "Humidity",
                value = "64%",
                icon = Icons.Rounded.WaterDrop,
                accentColor = Color(0xFF63B3ED)
            )
            MetricPill(
                modifier = Modifier.weight(1f),
                label = "Wind",
                value = "9 km/h NE",
                icon = Icons.Rounded.Thermostat,
                accentColor = Color(0xFFED8936)
            )
        }
    }
}

/**
 * Alarm toggle & settings sheet
 */
@Composable
fun AlarmDetailSheet(
    alarmTime: String = "07:00 AM",
    isAlarmEnabled: Boolean,
    onToggleAlarm: (Boolean) -> Unit,
    onClose: () -> Unit,
    wallpaperSlice: @Composable (IntOffset) -> Unit
) {
    ColorOSGlassSheet(
        title = "Alarm & Clock",
        icon = Icons.Rounded.Alarm,
        onClose = onClose,
        wallpaperSlice = wallpaperSlice
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = alarmTime,
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isAlarmEnabled) "Rings every weekday morning" else "Alarm is currently turned off",
                    color = if (isAlarmEnabled) Color(0xFF68D391) else Color.White.copy(alpha = 0.5f),
                    fontSize = 12.sp
                )
            }

            Switch(
                checked = isAlarmEnabled,
                onCheckedChange = onToggleAlarm,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF48BB78),
                    uncheckedThumbColor = Color.White.copy(alpha = 0.8f),
                    uncheckedTrackColor = Color.White.copy(alpha = 0.2f)
                ),
                modifier = Modifier.testTag("alarm_switch")
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricPill(
                modifier = Modifier.weight(1f),
                label = "Timer",
                value = "Bedtime",
                icon = Icons.Rounded.Bedtime,
                accentColor = Color(0xFF9F7AEA)
            )
            MetricPill(
                modifier = Modifier.weight(1f),
                label = "Stopwatch",
                value = "Ready",
                icon = Icons.Rounded.Timer,
                accentColor = Color(0xFFED8936)
            )
        }
    }
}

/**
 * Expanded full ColorOS Music Player Sheet
 */
@Composable
fun ExpandedMediaSheet(
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit,
    wallpaperSlice: @Composable (IntOffset) -> Unit
) {
    var trackProgress by remember { mutableFloatStateOf(0.42f) }
    var currentSongIndex by remember { mutableIntStateOf(0) }

    val songs = listOf(
        Pair("Sanam Re", "Mithoon & Arijit Singh"),
        Pair("Kesariya", "Pritam & Arijit Singh"),
        Pair("Tum Hi Ho", "Mithoon & Arijit Singh")
    )
    val currentSong = songs[currentSongIndex]

    ColorOSGlassSheet(
        title = "Now Playing",
        icon = Icons.Rounded.MusicNote,
        onClose = onClose,
        wallpaperSlice = wallpaperSlice
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Album Art
            Box(
                modifier = Modifier
                    .size(130.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFFF9A9E), Color(0xFFFECFEF), Color(0xFFFEE140))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFF241528),
                    modifier = Modifier.size(56.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = currentSong.first,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = currentSong.second,
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 13.sp
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Scrubber
            GlowSlider(
                trackProgress,
                Modifier.fillMaxWidth().testTag("music_slider"),
                fill = Color.White.copy(alpha = 0.85f),
                thickness = 8.dp,
            ) { trackProgress = it }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "1:42",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp
                )
                Text(
                    text = "3:58",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Playback controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            currentSongIndex = if (currentSongIndex == 0) songs.size - 1 else currentSongIndex - 1
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous Song",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.width(24.dp))

                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { onTogglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play Pause",
                        tint = Color(0xFF1D1528),
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(modifier = Modifier.width(24.dp))

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            currentSongIndex = (currentSongIndex + 1) % songs.size
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next Song",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

/**
 * Assistant / Flashlight Sheet
 */
@Composable
fun AssistantSheet(
    isFlashlightOn: Boolean,
    onToggleFlashlight: () -> Unit,
    onClose: () -> Unit,
    wallpaperSlice: @Composable (IntOffset) -> Unit
) {
    ColorOSGlassSheet(
        title = "ColorOS Quick Tools",
        icon = Icons.Rounded.AutoAwesome,
        onClose = onClose,
        wallpaperSlice = wallpaperSlice
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .clickable { onToggleFlashlight() }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (isFlashlightOn) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FlashlightOn,
                        contentDescription = null,
                        tint = if (isFlashlightOn) Color.Black else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = "Flashlight",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isFlashlightOn) "Torch is currently ON" else "Torch is turned OFF",
                        color = if (isFlashlightOn) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                }
            }

            Text(
                text = if (isFlashlightOn) "ON" else "OFF",
                color = if (isFlashlightOn) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.6f),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricPill(
                modifier = Modifier.weight(1f),
                label = "AI Summary",
                value = "Breeno Glance",
                icon = Icons.Rounded.AutoAwesome,
                accentColor = Color(0xFF63B3ED)
            )
            MetricPill(
                modifier = Modifier.weight(1f),
                label = "NFC Wallet",
                value = "Tap to Pay",
                icon = Icons.Rounded.CreditCard,
                accentColor = Color(0xFF48BB78)
            )
        }
    }
}

/**
 * Camera Viewfinder Simulation
 */
@Composable
fun CameraSimulationView(
    onClose: () -> Unit
) {
    var selectedLens by remember { mutableStateOf("1x") }
    var photoCount by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Camera Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.2f))
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit Camera",
                        tint = Color.White
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Rounded.FlashAuto, contentDescription = "Flash", tint = Color.White)
                    Icon(Icons.Rounded.HdrOn, contentDescription = "HDR", tint = Color.White)
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                }
            }

            // Viewfinder Grid preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF14141E))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = "Focus",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "ColorOS 17 Hasselblad Camera",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (photoCount > 0) {
                        Text(
                            text = "Captured $photoCount photos",
                            color = Color(0xFF68D391),
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Zoom lenses (0.6x, 1x, 2x, 5x)
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("0.6x", "1x", "2x", "5x").forEach { lens ->
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                if (selectedLens == lens) Color(0xFFFFD54F)
                                else Color.White.copy(alpha = 0.15f)
                            )
                            .clickable { selectedLens = lens },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lens,
                            color = if (selectedLens == lens) Color.Black else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Shutter Button Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Gallery", tint = Color.White)
                }

                // Shutter Button
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { photoCount++ }
                        .testTag("camera_shutter_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.FlipCameraAndroid, contentDescription = "Flip", tint = Color.White)
                }
            }
        }
    }
}
