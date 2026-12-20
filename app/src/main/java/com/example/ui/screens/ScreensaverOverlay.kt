package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.MediaState
import com.example.model.ScreensaverStyle
import com.example.model.SpeedUnit
import com.example.model.VehicleState
import com.example.model.WeatherState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.theme.NumeralFormatter
import kotlinx.coroutines.delay
import java.util.Locale

private val ScreensaverPanelShape = RoundedCornerShape(13.dp)
private val ScreensaverChipShape = RoundedCornerShape(9.dp)

internal fun screensaverBackdropColors(
    profile: CockpitDesignProfile,
    accent: Color,
    glow: Float
): List<Color> {
    val (base, middle) = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> Color(0xFF02060C) to Color(0xFF0B1523)
        CockpitDesignProfile.OBSIDIAN_SPORT -> Color(0xFF080607) to Color(0xFF210D12)
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> Color(0xFF110D08) to Color(0xFF2A2115)
        CockpitDesignProfile.DAYLIGHT_SILVER -> Color(0xFF071019) to Color(0xFF182A35)
    }

    // The first radial stop is intentionally translucent to reveal the cockpit.
    // Keep this as a separate pure function so the visual contract is testable
    // without capturing an Android window in Robolectric.
    return listOf(
        accent.copy(alpha = glow.coerceIn(0.08f, 0.28f)),
        middle,
        base
    )
}

internal fun screensaverBackdropBrush(
    profile: CockpitDesignProfile,
    accent: Color,
    glow: Float
): Brush = Brush.radialGradient(
    colors = screensaverBackdropColors(profile, accent, glow)
)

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
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(3_600),
            repeatMode = RepeatMode.Reverse
        )
    )

    val accent = MaterialTheme.colorScheme.primary
    val profile = LocalCockpitThemeSpec.current.designProfile
    val unitLabel = if (settings.speedUnit == SpeedUnit.MPH) strings.speedUnitMph else strings.speedUnitKmh
    val timeText = NumeralFormatter.formatTime(nowMs, settings.use24HourClock, settings.numeralStyle)
    val dateText = NumeralFormatter.formatDate(nowMs, settings.calendarType, settings.language, settings.numeralStyle)
    val speedText = NumeralFormatter.formatSpeed(vehicleState.speedKmh.value, settings.speedUnit, settings.numeralStyle)
    val gearText = vehicleState.gear.value?.name ?: "—"
    val ambientText = NumeralFormatter.formatTemp(
        vehicleState.ambientTempC.value,
        settings.useFahrenheit,
        settings.numeralStyle
    )
    val weatherText = weather.temperatureC?.let {
        NumeralFormatter.formatTemp(it, settings.useFahrenheit, settings.numeralStyle)
    }
    val isMinimal = settings.screensaverStyle == ScreensaverStyle.MINIMAL
    val showVehicle = settings.screensaverShowVehicleInfo && !isMinimal
    val showMedia = settings.screensaverShowMediaInfo && !isMinimal && mediaState.title.isNotBlank()
    val showWeather = settings.screensaverShowWeatherInfo && settings.showWeatherCard && weatherText != null

    val localTimeLabel = when (settings.language) {
        AppLanguage.AR -> "الوقت المحلي"
        AppLanguage.FA -> "ساعت محلی"
        AppLanguage.EN -> "LOCAL TIME"
    }
    val tapLabel = when (settings.language) {
        AppLanguage.AR -> "المس الشاشة للعودة"
        AppLanguage.FA -> "برای بازگشت لمس کنید"
        AppLanguage.EN -> "TAP TO RETURN"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(screensaverBackdropBrush(profile, accent, glow))
            .clickable(onClick = onDismiss)
            .testTag("screensaver_overlay")
            .padding(horizontal = 25.dp, vertical = 17.dp)
    ) {
        val compact = maxHeight < 410.dp || maxWidth < 740.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ScreensaverHeader(
                tapLabel = tapLabel,
                accent = accent,
                modifier = Modifier.fillMaxWidth()
            )

            when (settings.screensaverStyle) {
                ScreensaverStyle.MINIMAL -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("screensaver_clock_content"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        ScreensaverClock(
                            timeText = timeText,
                            dateText = dateText,
                            label = null,
                            accent = accent,
                            clockSize = if (compact) 78.sp else 106.sp,
                            horizontalAlignment = Alignment.CenterHorizontally
                        )
                    }
                }

                ScreensaverStyle.DIGITAL -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("screensaver_clock_content"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        ScreensaverClock(
                            timeText = timeText,
                            dateText = dateText,
                            label = localTimeLabel,
                            accent = accent,
                            clockSize = if (compact) 68.sp else 94.sp,
                            horizontalAlignment = Alignment.CenterHorizontally
                        )

                        Spacer(Modifier.height(12.dp))

                        if (showVehicle) {
                            Row(
                                modifier = Modifier.testTag("screensaver_vehicle_chips"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ScreensaverChip(Icons.Filled.Speed, "$speedText $unitLabel", accent)
                                ScreensaverChip(Icons.Filled.DirectionsCar, gearText, accent)
                                ScreensaverChip(Icons.Filled.Thermostat, ambientText, accent)
                            }
                        }

                        if (showWeather) {
                            Spacer(Modifier.height(7.dp))
                            Text(
                                "${strings.weatherTemp}: $weatherText",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.64f),
                                maxLines = 1
                            )
                        }
                    }
                }

                ScreensaverStyle.LUXURY -> {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("screensaver_clock_content"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1.12f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ScreensaverClock(
                                timeText = timeText,
                                dateText = dateText,
                                label = localTimeLabel,
                                accent = accent,
                                clockSize = if (compact) 61.sp else 84.sp,
                                horizontalAlignment = Alignment.Start
                            )

                            if (liveTrip.distanceKm > 0.0 || liveTrip.ignitionElapsedSec > 0L) {
                                val tripText = when (settings.language) {
                                    AppLanguage.AR -> "الرحلة  •  ${NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f كم", liveTrip.distanceKm), settings.numeralStyle)}"
                                    AppLanguage.FA -> "سفر  •  ${NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", liveTrip.distanceKm), settings.numeralStyle)}"
                                    AppLanguage.EN -> "TRIP  •  ${NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", liveTrip.distanceKm), settings.numeralStyle)}"
                                }
                                Text(
                                    text = tripText,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("screensaver_trip_summary")
                                )
                            }
                        }

                        if (showVehicle) {
                            ScreensaverVehiclePanel(
                                speedText = "$speedText $unitLabel",
                                gearText = gearText,
                                ambientText = ambientText,
                                weatherText = if (showWeather) weatherText else null,
                                strings = strings,
                                language = settings.language,
                                accent = accent,
                                compact = compact,
                                modifier = Modifier.weight(0.88f)
                            )
                        }
                    }
                }
            }

            if (showMedia) {
                ScreensaverMediaPanel(
                    mediaState = mediaState,
                    accent = accent,
                    language = settings.language,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ScreensaverHeader(
    tapLabel: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(31.dp)
                    .clip(ScreensaverChipShape)
                    .background(accent.copy(alpha = 0.15f))
                    .border(1.dp, accent.copy(alpha = 0.42f), ScreensaverChipShape)
                    .testTag("screensaver_brand_icon"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.DirectionsCar,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(17.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    "QUICK COCKPIT",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    letterSpacing = 1.6.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "AUTOMOTIVE DISPLAY",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.36f),
                    letterSpacing = 1.1.sp,
                    fontSize = 8.sp
                )
            }
        }

        Text(
            tapLabel,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.48f),
            letterSpacing = 0.3.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun ScreensaverClock(
    timeText: String,
    dateText: String,
    label: String?,
    accent: Color,
    clockSize: androidx.compose.ui.unit.TextUnit,
    horizontalAlignment: Alignment.Horizontal
) {
    Column(
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.54f),
                letterSpacing = 1.1.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = timeText,
            fontFamily = DigitalSpeedFontFamily,
            fontSize = clockSize,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.testTag("screensaver_clock")
        )
        Box(
            modifier = Modifier
                .width(55.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, accent.copy(alpha = 0.95f), Color.Transparent)
                    )
                )
        )
        Text(
            text = dateText,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("screensaver_date")
        )
    }
}

@Composable
private fun ScreensaverVehiclePanel(
    speedText: String,
    gearText: String,
    ambientText: String,
    weatherText: String?,
    strings: CockpitStrings,
    language: AppLanguage,
    accent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(ScreensaverPanelShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.085f),
                        accent.copy(alpha = 0.065f),
                        Color.White.copy(alpha = 0.035f)
                    )
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.36f), Color.White.copy(alpha = 0.09f))
                ),
                ScreensaverPanelShape
            )
            .padding(horizontal = if (compact) 13.dp else 17.dp, vertical = if (compact) 11.dp else 15.dp)
            .testTag("screensaver_vehicle_card"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = when (language) {
                    AppLanguage.AR -> "سرعة السيارة"
                    AppLanguage.FA -> "سرعت خودرو"
                    AppLanguage.EN -> "VEHICLE SPEED"
                },
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.56f),
                maxLines = 1
            )
            Text(
                gearText,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            speedText,
            fontFamily = DigitalSpeedFontFamily,
            fontSize = if (compact) 31.sp else 39.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            softWrap = false
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(Icons.Filled.Thermostat, null, tint = accent, modifier = Modifier.size(15.dp))
            Text(
                "${strings.ambientTemp}: $ambientText",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.64f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (weatherText != null) {
            Text(
                "${strings.weatherTemp}: $weatherText",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.56f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ScreensaverChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    accent: Color
) {
    Row(
        modifier = Modifier
            .clip(ScreensaverChipShape)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), ScreensaverChipShape)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(15.dp))
        Text(
            value,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ScreensaverMediaPanel(
    mediaState: MediaState,
    accent: Color,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(ScreensaverPanelShape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.075f),
                        accent.copy(alpha = 0.045f),
                        Color.White.copy(alpha = 0.035f)
                    )
                )
            )
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
                ),
                ScreensaverPanelShape
            )
            .padding(horizontal = 13.dp, vertical = 9.dp)
            .testTag("screensaver_media_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(31.dp)
                .clip(ScreensaverChipShape)
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.32f), ScreensaverChipShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.MusicNote, null, tint = accent, modifier = Modifier.size(17.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                mediaState.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (mediaState.artist.isNotBlank()) {
                Text(
                    mediaState.artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.54f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = when (language) {
                AppLanguage.AR -> if (mediaState.isPlaying) "يعمل" else "متوقف"
                AppLanguage.FA -> if (mediaState.isPlaying) "در حال پخش" else "متوقف"
                AppLanguage.EN -> if (mediaState.isPlaying) "PLAYING" else "PAUSED"
            },
            style = MaterialTheme.typography.labelSmall,
            color = accent.copy(alpha = 0.92f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
