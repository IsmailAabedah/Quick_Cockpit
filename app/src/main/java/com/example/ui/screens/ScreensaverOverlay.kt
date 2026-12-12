package com.example.ui.screens

import com.example.ui.components.CockpitIconContainer

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.MediaState
import com.example.model.ScreensaverStyle
import com.example.model.SpeedUnit
import com.example.model.VehicleState
import com.example.model.WeatherState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun ScreensaverOverlay(
    vehicleState: VehicleState,
    mediaState: MediaState,
    liveTrip: LiveTripMetrics,
    weather: WeatherState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val glowTransition = rememberInfiniteTransition()
    val glow by glowTransition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.26f,
        animationSpec = infiniteRepeatable(
            animation = tween(3_600),
            repeatMode = RepeatMode.Reverse
        )
    )

    val unitLabel = if (settings.speedUnit == SpeedUnit.MPH) strings.speedUnitMph else strings.speedUnitKmh
    val timeText = NumeralFormatter.formatTime(nowMs, settings.use24HourClock, settings.numeralStyle)
    val dateText = NumeralFormatter.formatDate(nowMs, settings.calendarType, settings.language, settings.numeralStyle)
    val speedText = NumeralFormatter.formatSpeed(vehicleState.speedKmh.value, settings.speedUnit, settings.numeralStyle)
    val gearText = vehicleState.gear.value?.name ?: "—"
    val isMinimal = settings.screensaverStyle == ScreensaverStyle.MINIMAL
    val showVehicle = settings.screensaverShowVehicleInfo && !isMinimal
    val showMedia = settings.screensaverShowMediaInfo && !isMinimal && mediaState.title.isNotBlank()
    val showWeather = settings.screensaverShowWeatherInfo && settings.showWeatherCard && weather.temperatureC != null
    val profile = LocalCockpitThemeSpec.current.designProfile
    val (screensaverBase, screensaverMid) = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> Color(0xFF02060C) to Color(0xFF0B1523)
        CockpitDesignProfile.OBSIDIAN_SPORT -> Color(0xFF080607) to Color(0xFF210D12)
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> Color(0xFF110D08) to Color(0xFF2A2115)
        CockpitDesignProfile.DAYLIGHT_SILVER -> Color(0xFF071019) to Color(0xFF182A35)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            // The glow's center is intentionally translucent; paint an opaque base first
            // so the launcher underneath can never bleed through the screensaver.
            .background(screensaverBase)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = glow),
                        screensaverMid,
                        screensaverBase
                    )
                )
            )
            .clickable(onClick = onDismiss)
            .testTag("screensaver_overlay")
            .padding(horizontal = 22.dp, vertical = 16.dp)
    ) {
        val compact = maxHeight < 410.dp || maxWidth < 740.dp
        val clockSize = if (compact) 67.sp else 92.sp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CockpitIconContainer(
                        containerSize = 30.dp,
                        highlighted = true,
                        contentPadding = 6.dp,
                        modifier = Modifier.testTag("screensaver_brand_icon")
                    ) {
                        Icon(Icons.Filled.DirectionsCar, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                    }
                    Text(
                        "QUICK COCKPIT",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.68f),
                        letterSpacing = 1.6.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = when (settings.language) {
                        com.example.model.AppLanguage.AR -> "المس الشاشة للعودة"
                        com.example.model.AppLanguage.FA -> "برای بازگشت لمس کنید"
                        com.example.model.AppLanguage.EN -> "TAP TO RETURN"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.36f),
                    letterSpacing = 0.8.sp
                )
            }

            when (settings.screensaverStyle) {
                ScreensaverStyle.MINIMAL -> {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            timeText,
                            fontFamily = DigitalSpeedFontFamily,
                            fontSize = clockSize,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                        Text(
                            dateText,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.62f)
                        )
                    }
                }
                ScreensaverStyle.DIGITAL -> {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            timeText,
                            fontFamily = DigitalSpeedFontFamily,
                            fontSize = clockSize,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                        Text(dateText, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.62f))
                        Spacer(Modifier.height(18.dp))
                        if (showVehicle) {
                            Row(
                                modifier = Modifier.testTag("screensaver_vehicle_chips"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ScreensaverChip(Icons.Filled.Speed, "$speedText $unitLabel")
                                ScreensaverChip(Icons.Filled.DirectionsCar, gearText)
                                ScreensaverChip(Icons.Filled.Thermostat, NumeralFormatter.formatTemp(vehicleState.ambientTempC.value, settings.useFahrenheit, settings.numeralStyle))
                            }
                        }
                        if (showWeather) {
                            Spacer(Modifier.height(7.dp))
                            Text(
                                "${strings.weatherTemp}: ${NumeralFormatter.formatTemp(weather.temperatureC, settings.useFahrenheit, settings.numeralStyle)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.54f)
                            )
                        }
                    }
                }
                ScreensaverStyle.LUXURY -> {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1.15f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                timeText,
                                fontFamily = DigitalSpeedFontFamily,
                                fontSize = clockSize,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                            Text(
                                dateText,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White.copy(alpha = 0.62f)
                            )
                            if (liveTrip.distanceKm > 0.0 || liveTrip.ignitionElapsedSec > 0L) {
                                Text(
                                    text = when (settings.language) {
                                        com.example.model.AppLanguage.AR -> "الرحلة  •  ${NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f كم", liveTrip.distanceKm), settings.numeralStyle)}"
                                        com.example.model.AppLanguage.FA -> "سفر  •  ${NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", liveTrip.distanceKm), settings.numeralStyle)}"
                                        com.example.model.AppLanguage.EN -> "TRIP  •  ${NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", liveTrip.distanceKm), settings.numeralStyle)}"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.48f)
                                )
                            }
                        }

                        if (showVehicle) {
                            Column(
                                modifier = Modifier
                                    .weight(0.88f)
                                    .clip(MaterialTheme.shapes.large)
                                    .background(Color.White.copy(alpha = 0.055f))
                                    .border(1.dp, Color.White.copy(alpha = 0.10f), MaterialTheme.shapes.large)
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("screensaver_vehicle_card"),
                                verticalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = when (settings.language) {
                                            com.example.model.AppLanguage.AR -> "سرعة السيارة"
                                            com.example.model.AppLanguage.FA -> "سرعت خودرو"
                                            com.example.model.AppLanguage.EN -> "VEHICLE SPEED"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.48f)
                                    )
                                    Text(gearText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    "$speedText $unitLabel",
                                    fontFamily = DigitalSpeedFontFamily,
                                    fontSize = if (compact) 31.sp else 38.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Thermostat, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                                    Text(
                                        "${strings.ambientTemp}: ${NumeralFormatter.formatTemp(vehicleState.ambientTempC.value, settings.useFahrenheit, settings.numeralStyle)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.58f),
                                        maxLines = 1
                                    )
                                }
                                if (showWeather) {
                                    Text(
                                        "${strings.weatherTemp}: ${NumeralFormatter.formatTemp(weather.temperatureC, settings.useFahrenheit, settings.numeralStyle)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.58f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showMedia) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(Color.White.copy(alpha = 0.055f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), MaterialTheme.shapes.small)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("screensaver_media_card"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    CockpitIconContainer(
                        containerSize = 30.dp,
                        contentPadding = 6.dp
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mediaState.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (mediaState.artist.isNotBlank()) {
                            Text(mediaState.artist, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.48f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text(
                        text = if (mediaState.isPlaying) "PLAYING" else "PAUSED",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.44f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreensaverChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String
) {
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
        Text(value, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1)
    }
}
