package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.CockpitRoute
import com.example.model.ConnectivityState
import com.example.model.DataProviderMode
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.PowerMode
import com.example.model.VehicleState
import com.example.model.WeatherState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import kotlinx.coroutines.delay

@Composable
fun TopStatusStrip(
    currentRoute: CockpitRoute,
    vehicleState: VehicleState,
    connectivity: ConnectivityState,
    mediaState: MediaState,
    weather: WeatherState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onToggleWifi: () -> Unit,
    onOpenWifiSettings: () -> Unit = onToggleWifi,
    onToggleBt: () -> Unit,
    onOpenBtSettings: () -> Unit = onToggleBt,
    onOpenGpsSettings: () -> Unit,
    onOpenMedia: () -> Unit,
    onLaunchNav: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit,
    onEmergencyExitLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showFactoryExitConfirm by remember { mutableStateOf(false) }
    var showWifiMenu by remember { mutableStateOf(false) }
    var showBtMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Flexible Start + Center: ACC dot, Enlarged Clock, Date, Demo badge, Active Media
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val accColor = when (vehicleState.powerMode.value) {
                PowerMode.IGNITION_ON, PowerMode.CRANKING -> CockpitColors.StatusGood
                PowerMode.ACC -> CockpitColors.StatusWarning
                PowerMode.OFF -> CockpitColors.StatusCritical
                else -> CockpitColors.StatusMuted
            }
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(accColor)
            )
            Text(
                text = NumeralFormatter.formatTime(nowMs, settings.use24HourClock, settings.numeralStyle),
                fontFamily = DigitalSpeedFontFamily,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = NumeralFormatter.formatDate(nowMs, settings.calendarType, settings.language, settings.numeralStyle),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )

            if (vehicleState.providerMode == DataProviderMode.SIMULATION) {
                Box(
                    modifier = Modifier
                        .testTag("demo_banner")
                        .clip(RoundedCornerShape(8.dp))
                        .background(CockpitColors.StatusWarning.copy(alpha = 0.22f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = strings.demoBanner,
                        style = MaterialTheme.typography.labelMedium,
                        color = CockpitColors.StatusWarning,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val srcLabel = when (mediaState.activeSource) {
                MediaSourceType.RADIO -> strings.mediaRadio
                MediaSourceType.USB_MUSIC -> strings.mediaUsb
                MediaSourceType.BLUETOOTH_MUSIC -> strings.mediaBt
                MediaSourceType.PHONE_LINK -> strings.mediaPhoneLink
                MediaSourceType.AUX -> strings.mediaAux
                else -> strings.mediaNoSource
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .clickable(onClick = onOpenMedia)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Filled.MusicNote, contentDescription = srcLabel, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                Text(
                    text = srcLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Fixed End: Temps + Connectivity + Nav + Diagnostics + Settings + Labeled Factory Exit
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 2.dp)) {
                Icon(Icons.Filled.Thermostat, contentDescription = strings.ambientTemp, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                Text(
                    text = NumeralFormatter.formatTemp(vehicleState.ambientTempC.value, settings.useFahrenheit, settings.numeralStyle),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }

            if (settings.showWeatherCard && weather.temperatureC != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 2.dp)) {
                    Icon(Icons.Filled.WbSunny, contentDescription = strings.weatherTemp, tint = CockpitColors.StatusWarning, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(1.dp))
                    Text(
                        text = NumeralFormatter.formatTemp(weather.temperatureC, settings.useFahrenheit, settings.numeralStyle),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            if (connectivity.usbMounted || mediaState.usbMounted) {
                Icon(Icons.Filled.Usb, contentDescription = strings.mediaUsb, tint = CockpitColors.StatusGood, modifier = Modifier.size(15.dp))
            }

            IconButton(onClick = onOpenGpsSettings, modifier = Modifier.size(34.dp)) {
                Icon(
                    if (connectivity.gpsEnabled) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                    contentDescription = "GPS",
                    tint = if (connectivity.gpsHasFix) CockpitColors.StatusGood else if (connectivity.gpsEnabled) CockpitColors.StatusWarning else CockpitColors.StatusMuted,
                    modifier = Modifier.size(17.dp)
                )
            }

            Box {
                IconButton(onClick = { showWifiMenu = true }, modifier = Modifier.size(34.dp).testTag("top_wifi_button")) {
                    Icon(
                        if (connectivity.wifiEnabled) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                        contentDescription = strings.wifiSettingsLabel,
                        tint = if (connectivity.wifiConnected) CockpitColors.StatusGood else if (connectivity.wifiEnabled) MaterialTheme.colorScheme.primary else CockpitColors.StatusMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
                DropdownMenu(expanded = showWifiMenu, onDismissRequest = { showWifiMenu = false }) {
                    val wifiStatus = when {
                        connectivity.wifiConnected && connectivity.wifiSsid.isNotBlank() -> "${strings.statusConnected}: ${connectivity.wifiSsid}"
                        connectivity.wifiConnected -> strings.statusConnected
                        connectivity.wifiEnabled -> strings.statusEnabled
                        else -> strings.statusOff
                    }
                    DropdownMenuItem(
                        text = { Text(wifiStatus, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                        onClick = { showWifiMenu = false }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(strings.toggleActionLabel) },
                        onClick = {
                            showWifiMenu = false
                            onToggleWifi()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.wifiSettingsLabel) },
                        onClick = {
                            showWifiMenu = false
                            onOpenWifiSettings()
                        }
                    )
                }
            }

            Box {
                val btConnected = connectivity.bluetoothConnected || mediaState.btConnected
                val btEnabled = btConnected || connectivity.bluetoothEnabled
                val btIcon = when {
                    btConnected -> Icons.Filled.BluetoothConnected
                    btEnabled -> Icons.Filled.Bluetooth
                    else -> Icons.Filled.BluetoothDisabled
                }
                val btTint = when {
                    btConnected -> CockpitColors.StatusGood
                    btEnabled -> MaterialTheme.colorScheme.primary
                    else -> CockpitColors.StatusMuted
                }
                IconButton(onClick = { showBtMenu = true }, modifier = Modifier.size(34.dp).testTag("top_bt_button")) {
                    Icon(
                        btIcon,
                        contentDescription = strings.btSettingsBtn,
                        tint = btTint,
                        modifier = Modifier.size(17.dp)
                    )
                }
                DropdownMenu(expanded = showBtMenu, onDismissRequest = { showBtMenu = false }) {
                    val devName = connectivity.bluetoothDeviceName.ifBlank { mediaState.btDeviceName }
                    val btStatus = when {
                        btConnected && devName.isNotBlank() -> "${strings.statusConnected}: $devName"
                        btConnected -> strings.statusConnected
                        btEnabled -> strings.statusEnabled
                        else -> strings.statusOff
                    }
                    DropdownMenuItem(
                        text = { Text(btStatus, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                        onClick = { showBtMenu = false }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(strings.toggleActionLabel) },
                        onClick = {
                            showBtMenu = false
                            onToggleBt()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.btSettingsBtn) },
                        onClick = {
                            showBtMenu = false
                            onOpenBtSettings()
                        }
                    )
                }
            }

            IconButton(onClick = onLaunchNav, modifier = Modifier.size(34.dp).testTag("nav_launch_maps")) {
                Icon(Icons.Filled.Navigation, contentDescription = strings.navigateNow, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
            }

            IconButton(
                onClick = { onNavigate(CockpitRoute.DIAGNOSTICS) },
                modifier = Modifier.size(36.dp).testTag("nav_diagnostics")
            ) {
                Icon(
                    Icons.Filled.Build,
                    contentDescription = strings.navDiagnostics,
                    tint = if (currentRoute == CockpitRoute.DIAGNOSTICS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
            }

            IconButton(
                onClick = { onNavigate(CockpitRoute.SETTINGS) },
                modifier = Modifier.size(36.dp).testTag("nav_settings")
            ) {
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = strings.navSettings,
                    tint = if (currentRoute == CockpitRoute.SETTINGS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
            }

            // Clear Factory UI Exit Pill (tap = confirmation dialog, long-press = immediate)
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .testTag("emergency_exit_rail_button")
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { showFactoryExitConfirm = true },
                            onLongPress = { onEmergencyExitLongPress() }
                        )
                    }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = strings.emergencyExitHold,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = strings.factoryModeBtn,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }

    if (showFactoryExitConfirm) {
        AlertDialog(
            onDismissRequest = { showFactoryExitConfirm = false },
            title = { Text(strings.emergencyExitTitle, fontWeight = FontWeight.Bold) },
            text = { Text(strings.factoryExitConfirmBody) },
            confirmButton = {
                Button(onClick = {
                    showFactoryExitConfirm = false
                    onEmergencyExitLongPress()
                }) {
                    Text(strings.factoryExitConfirmOk)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFactoryExitConfirm = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
