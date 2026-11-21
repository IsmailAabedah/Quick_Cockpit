package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LauncherSettings
import com.example.model.SpeedUnit
import com.example.model.VehicleState
import com.example.model.WeatherState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import kotlinx.coroutines.delay

@Composable
fun ScreensaverOverlay(
    vehicleState: VehicleState,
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
            delay(5_000L)
        }
    }

    val unitLabel = if (settings.speedUnit == SpeedUnit.MPH) strings.speedUnitMph else strings.speedUnitKmh

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .testTag("screensaver_overlay")
            .clickable(onClick = onDismiss)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = NumeralFormatter.formatTime(nowMs, settings.use24HourClock, settings.numeralStyle),
                fontFamily = DigitalSpeedFontFamily,
                fontSize = 86.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = NumeralFormatter.formatDate(nowMs, settings.calendarType, settings.language, settings.numeralStyle),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White.copy(alpha = 0.85f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Text(
                    text = "${NumeralFormatter.formatSpeed(vehicleState.speedKmh.value, settings.speedUnit, settings.numeralStyle)} $unitLabel",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
                Text(
                    text = "${strings.ambientTemp}: ${NumeralFormatter.formatTemp(vehicleState.ambientTempC.value, settings.useFahrenheit, settings.numeralStyle)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
                weather.temperatureC?.let { wTemp ->
                    Text(
                        text = "${strings.weatherTemp}: ${NumeralFormatter.formatTemp(wTemp, settings.useFahrenheit, settings.numeralStyle)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}
