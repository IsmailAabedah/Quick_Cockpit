package com.example.ui.screens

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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.ui.components.CockpitInlineDataRow
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.theme.NumeralFormatter
import kotlinx.coroutines.delay
import java.util.Locale

private val ScreensaverPanelShape = RoundedCornerShape(13.dp)
private val ScreensaverChipShape = RoundedCornerShape(9.dp)

internal data class ScreensaverBackdropPalette(
    val backgroundStops: List<Color>,
    val panelStops: List<Color>,
    val accent: Color,
    val edgeLight: Color
)

/**
 * Each screensaver gets a fully opaque, low-luminance background. The central
 * field stays deliberately quiet behind the clock; the edge rails add profile
 * character without crossing the primary reading area.
 */
internal fun screensaverBackdropPalette(profile: CockpitDesignProfile): ScreensaverBackdropPalette =
    when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> ScreensaverBackdropPalette(
            backgroundStops = listOf(
                Color(0xFF122337),
                Color(0xFF0B1928),
                Color(0xFF07121F),
                Color(0xFF030912)
            ),
            panelStops = listOf(
                Color(0xFF1B2B3C),
                Color(0xFF111D2A),
                Color(0xFF0C1520)
            ),
            accent = Color(0xFFF0D39A),
            edgeLight = Color(0xFF7EA5C2)
        )
        CockpitDesignProfile.OBSIDIAN_SPORT -> ScreensaverBackdropPalette(
            backgroundStops = listOf(
                Color(0xFF1B2028),
                Color(0xFF11161E),
                Color(0xFF090D13),
                Color(0xFF040609)
            ),
            panelStops = listOf(
                Color(0xFF252C35),
                Color(0xFF171E27),
                Color(0xFF0C1118)
            ),
            accent = Color(0xFFFF746A),
            edgeLight = Color(0xFFB94B48)
        )
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> ScreensaverBackdropPalette(
            backgroundStops = listOf(
                Color(0xFF282118),
                Color(0xFF19150F),
                Color(0xFF0D0B09),
                Color(0xFF050505)
            ),
            panelStops = listOf(
                Color(0xFF30271D),
                Color(0xFF201A13),
                Color(0xFF110F0C)
            ),
            accent = Color(0xFFEACD98),
            edgeLight = Color(0xFFB18B53)
        )
        CockpitDesignProfile.DAYLIGHT_SILVER -> ScreensaverBackdropPalette(
            backgroundStops = listOf(
                Color(0xFF1E303C),
                Color(0xFF142530),
                Color(0xFF0A1720),
                Color(0xFF050B10)
            ),
            panelStops = listOf(
                Color(0xFF293D49),
                Color(0xFF182B36),
                Color(0xFF0D1A23)
            ),
            accent = Color(0xFFB8D6E2),
            edgeLight = Color(0xFF8BAFC0)
        )
    }

internal fun screensaverBackdropBrush(profile: CockpitDesignProfile): Brush =
    Brush.verticalGradient(colors = screensaverBackdropPalette(profile).backgroundStops)

internal fun screensaverPanelBrush(profile: CockpitDesignProfile): Brush =
    Brush.verticalGradient(colors = screensaverBackdropPalette(profile).panelStops)

private fun DrawScope.drawScreensaverBackdropArtwork(palette: ScreensaverBackdropPalette) {
    val width = size.width
    val height = size.height
    val thinStroke = 1.dp.toPx()
    val edge = palette.edgeLight
    val accent = palette.accent

    // A broad, extremely subdued titanium sweep stays near the upper-right edge.
    val upperRail = Path().apply {
        moveTo(width * 0.66f, -height * 0.08f)
        cubicTo(
            width * 0.78f, height * 0.06f,
            width * 0.88f, height * 0.11f,
            width * 1.06f, height * 0.29f
        )
    }
    drawPath(
        upperRail,
        color = edge.copy(alpha = 0.075f),
        style = Stroke(width = 22.dp.toPx(), cap = StrokeCap.Round)
    )
    drawPath(
        upperRail,
        color = edge.copy(alpha = 0.24f),
        style = Stroke(width = thinStroke, cap = StrokeCap.Round)
    )

    // The lower contour gives the composition depth while opaque information
    // panels keep the music and trip details cleanly separated from the artwork.
    val lowerRail = Path().apply {
        moveTo(-width * 0.08f, height * 0.86f)
        cubicTo(
            width * 0.12f, height * 0.69f,
            width * 0.25f, height * 0.72f,
            width * 0.43f, height * 0.84f
        )
        cubicTo(
            width * 0.64f, height * 0.98f,
            width * 0.84f, height * 0.89f,
            width * 1.08f, height * 0.70f
        )
    }
    drawPath(
        lowerRail,
        color = edge.copy(alpha = 0.07f),
        style = Stroke(width = 20.dp.toPx(), cap = StrokeCap.Round)
    )
    drawPath(
        lowerRail,
        color = accent.copy(alpha = 0.17f),
        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
    )

    // Fine edge detailing: the broad middle remains intentionally free of texture.
    drawLine(
        color = edge.copy(alpha = 0.18f),
        start = Offset(width * 0.07f, height * 0.135f),
        end = Offset(width * 0.93f, height * 0.135f),
        strokeWidth = thinStroke
    )
    drawLine(
        color = edge.copy(alpha = 0.16f),
        start = Offset(width * 0.11f, height * 0.875f),
        end = Offset(width * 0.89f, height * 0.875f),
        strokeWidth = thinStroke
    )

    for (index in 0..7) {
        val offset = index * 5.dp.toPx()
        drawLine(
            color = edge.copy(alpha = 0.045f),
            start = Offset(width * 0.015f + offset, height * 0.27f),
            end = Offset(width * 0.075f + offset, height * 0.20f),
            strokeWidth = 0.7.dp.toPx()
        )
        drawLine(
            color = edge.copy(alpha = 0.045f),
            start = Offset(width * 0.925f - offset, height * 0.63f),
            end = Offset(width * 0.985f - offset, height * 0.56f),
            strokeWidth = 0.7.dp.toPx()
        )
    }
}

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

    val profile = LocalCockpitThemeSpec.current.designProfile
    val backdropPalette = remember(profile) { screensaverBackdropPalette(profile) }
    val accent = backdropPalette.accent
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
            .background(screensaverBackdropBrush(profile))
            .drawBehind { drawScreensaverBackdropArtwork(backdropPalette) }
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
                profile = profile,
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
                                ScreensaverChip(Icons.Filled.Speed, "$speedText $unitLabel", accent, profile)
                                ScreensaverChip(Icons.Filled.DirectionsCar, gearText, accent, profile)
                                ScreensaverChip(Icons.Filled.Thermostat, ambientText, accent, profile)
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
                                CockpitInlineDataRow(
                                    items = listOf(
                                        when (settings.language) {
                                            AppLanguage.AR -> "الرحلة"
                                            AppLanguage.FA -> "سفر"
                                            AppLanguage.EN -> "TRIP"
                                        },
                                        when (settings.language) {
                                            AppLanguage.AR -> NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f كم", liveTrip.distanceKm), settings.numeralStyle)
                                            AppLanguage.FA, AppLanguage.EN -> NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", liveTrip.distanceKm), settings.numeralStyle)
                                        }
                                    ),
                                    modifier = Modifier.testTag("screensaver_trip_summary"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.68f),
                                    separatorHeight = 10.dp,
                                    itemGap = 5.dp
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
                                profile = profile,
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
                    profile = profile,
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
    profile: CockpitDesignProfile,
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
                    .background(screensaverBackdropPalette(profile).panelStops.first())
                    .border(1.dp, accent.copy(alpha = 0.55f), ScreensaverChipShape)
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
    profile: CockpitDesignProfile,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(ScreensaverPanelShape)
            .background(screensaverPanelBrush(profile))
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
    accent: Color,
    profile: CockpitDesignProfile
) {
    Row(
        modifier = Modifier
            .clip(ScreensaverChipShape)
            .background(screensaverBackdropPalette(profile).panelStops[1])
            .border(1.dp, accent.copy(alpha = 0.34f), ScreensaverChipShape)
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
    profile: CockpitDesignProfile,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(ScreensaverPanelShape)
            .background(screensaverPanelBrush(profile))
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
                .background(screensaverBackdropPalette(profile).panelStops.first())
                .border(1.dp, accent.copy(alpha = 0.48f), ScreensaverChipShape),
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
