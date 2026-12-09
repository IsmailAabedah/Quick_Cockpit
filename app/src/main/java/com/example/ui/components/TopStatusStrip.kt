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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.CockpitRoute
import com.example.model.AppLanguage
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
    onOpenNotifications: () -> Unit = {},
    unreadNotificationCount: Int = 0,
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showFactoryExitConfirm by remember { mutableStateOf(false) }
    var showWifiMenu by remember { mutableStateOf(false) }
    var showBtMenu by remember { mutableStateOf(false) }

    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactWidth || metrics.isCompactHeight
    val elScale = settings.topBarElementScale.coerceIn(0.80f, 1.15f)
    val maxInnerDp = (metrics.topBarHeight.value - 6f).coerceAtLeast(28f)
    val iconBtnSize = ((if (compact) 30f else 34f) * elScale).coerceIn(24f, maxInnerDp).dp
    val iconSize = ((if (compact) 15.5f else 17f) * elScale).coerceIn(12f, 21f).dp
    val smallIconSize = (13.5f * elScale).coerceIn(10f, 18f).dp

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(metrics.topBarHeight)
            .testTag("top_status_strip")
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    )
                )
            )
            .drawBehind {
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.14f), Color.Transparent)
                    ),
                    start = Offset(20f, 1.5f),
                    end = Offset(size.width - 20f, 1.5f),
                    strokeWidth = 1.2f
                )
            }
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f), RoundedCornerShape(14.dp))
            .padding(horizontal = if (compact) 7.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
    ) {
        // Start + Center: ACC Status LED, Enlarged Clock, Date, Demo badge, Active Media
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
        ) {
            val accColor = when (vehicleState.powerMode.value) {
                PowerMode.IGNITION_ON, PowerMode.CRANKING -> CockpitColors.StatusGood
                PowerMode.ACC -> CockpitColors.StatusWarning
                PowerMode.OFF -> CockpitColors.StatusCritical
                else -> CockpitColors.StatusMuted
            }
            if (settings.topBarShowClock) {
                Row(
                    modifier = Modifier.testTag("top_clock_group"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size((8f * elScale).coerceIn(6f, 10f).dp)
                            .clip(CircleShape)
                            .background(accColor)
                    )
                    Text(
                        text = NumeralFormatter.formatTime(nowMs, settings.use24HourClock, settings.numeralStyle),
                        fontFamily = DigitalSpeedFontFamily,
                        fontSize = ((if (compact) 19f else 21f) * elScale).coerceIn(14f, 24f).sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = NumeralFormatter.formatDate(nowMs, settings.calendarType, settings.language, settings.numeralStyle),
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = ((if (compact) 11f else 12f) * elScale).coerceIn(9f, 14f).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 120.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size((8f * elScale).coerceIn(6f, 10f).dp)
                        .clip(CircleShape)
                        .background(accColor)
                )
            }

            if (vehicleState.providerMode == DataProviderMode.SIMULATION) {
                val demoTxt = if (compact) {
                    when (settings.language) {
                        AppLanguage.AR -> "محاكاة"
                        AppLanguage.EN -> "DEMO"
                        AppLanguage.FA -> "آزمایشی"
                    }
                } else strings.demoBanner
                Box(
                    modifier = Modifier
                        .testTag("demo_banner")
                        .clip(RoundedCornerShape(8.dp))
                        .background(CockpitColors.StatusWarning.copy(alpha = 0.20f))
                        .border(1.dp, CockpitColors.StatusWarning.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = demoTxt,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = ((if (compact) 10f else 11f) * elScale).coerceIn(8.5f, 13f).sp,
                        color = CockpitColors.StatusWarning,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (settings.topBarShowMediaPill) {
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
                        .widthIn(max = if (compact) 110.dp else 160.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                        .clickable(onClick = onOpenMedia)
                        .testTag("top_media_pill")
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = srcLabel, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(smallIconSize))
                    Text(
                        text = srcLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = ((if (compact) 10f else 11f) * elScale).coerceIn(8.5f, 13f).sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Fixed End: Temps + Connectivity + Nav + Diagnostics + Settings + Labeled Factory Exit
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)
        ) {
            if (settings.topBarShowAmbientTemp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 2.dp).testTag("top_ambient_temp")
                ) {
                    Icon(Icons.Filled.Thermostat, contentDescription = strings.ambientTemp, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(smallIconSize))
                    Text(
                        text = NumeralFormatter.formatTemp(vehicleState.ambientTempC.value, settings.useFahrenheit, settings.numeralStyle),
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = ((if (compact) 10f else 11f) * elScale).coerceIn(8.5f, 13f).sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (settings.showWeatherCard) {
                val weatherTempStr = if (weather.temperatureC != null) {
                    NumeralFormatter.formatTemp(weather.temperatureC, settings.useFahrenheit, settings.numeralStyle)
                } else {
                    "--°"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 2.dp).testTag("top_weather_chip")
                ) {
                    Icon(Icons.Filled.WbSunny, contentDescription = strings.weatherTemp, tint = CockpitColors.StatusWarning, modifier = Modifier.size(smallIconSize))
                    Spacer(Modifier.width(1.dp))
                    Text(
                        text = weatherTempStr,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = ((if (compact) 10f else 11f) * elScale).coerceIn(8.5f, 13f).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (settings.topBarShowUsb && (connectivity.usbMounted || mediaState.usbMounted)) {
                Icon(
                    Icons.Filled.Usb,
                    contentDescription = strings.mediaUsb,
                    tint = CockpitColors.StatusGood,
                    modifier = Modifier.size(smallIconSize).testTag("top_usb_icon")
                )
            }

            if (settings.topBarShowGps) {
                IconButton(onClick = onOpenGpsSettings, modifier = Modifier.size(iconBtnSize).testTag("top_gps_button")) {
                    Icon(
                        if (connectivity.gpsEnabled) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                        contentDescription = "GPS",
                        tint = if (connectivity.gpsHasFix) CockpitColors.StatusGood else if (connectivity.gpsEnabled) CockpitColors.StatusWarning else CockpitColors.StatusMuted,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }

            if (settings.topBarShowWifi) {
                Box {
                    IconButton(onClick = { showWifiMenu = true }, modifier = Modifier.size(iconBtnSize).testTag("top_wifi_button")) {
                        Icon(
                            if (connectivity.wifiEnabled) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                            contentDescription = strings.wifiSettingsLabel,
                            tint = if (connectivity.wifiConnected) CockpitColors.StatusGood else if (connectivity.wifiEnabled) MaterialTheme.colorScheme.primary else CockpitColors.StatusMuted,
                            modifier = Modifier.size(iconSize)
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
            }

            if (settings.topBarShowBluetooth) {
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
                    IconButton(onClick = { showBtMenu = true }, modifier = Modifier.size(iconBtnSize).testTag("top_bt_button")) {
                        Icon(
                            btIcon,
                            contentDescription = strings.btSettingsBtn,
                            tint = btTint,
                            modifier = Modifier.size(iconSize)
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
            }

            if (settings.topBarShowNav) {
                IconButton(onClick = onLaunchNav, modifier = Modifier.size(iconBtnSize).testTag("nav_launch_maps")) {
                    Icon(Icons.Filled.Navigation, contentDescription = strings.navigateNow, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(iconSize))
                }
            }

            if (settings.topBarShowDiagnostics) {
                IconButton(
                    onClick = { onNavigate(CockpitRoute.DIAGNOSTICS) },
                    modifier = Modifier.size(iconBtnSize).testTag("nav_diagnostics")
                ) {
                    Icon(
                        Icons.Filled.Build,
                        contentDescription = strings.navDiagnostics,
                        tint = if (currentRoute == CockpitRoute.DIAGNOSTICS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }

            if (settings.topBarShowSettings) {
                IconButton(
                    onClick = { onNavigate(CockpitRoute.SETTINGS) },
                    modifier = Modifier.size(iconBtnSize).zIndex(1f).testTag("nav_settings")
                ) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = strings.navSettings,
                        tint = if (currentRoute == CockpitRoute.SETTINGS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }

            // Clear Factory UI Exit Pill (tap = confirmation dialog, long-press = immediate)
            if (settings.topBarShowFactoryExit) {
                Row(
                    modifier = Modifier
                        .height(((if (compact) 28f else 32f) * elScale).coerceIn(24f, metrics.topBarHeight.value - 8f).dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                        .testTag("emergency_exit_rail_button")
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { showFactoryExitConfirm = true },
                                onLongPress = { onEmergencyExitLongPress() }
                            )
                        }
                        .padding(horizontal = if (compact) 6.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ExitToApp,
                        contentDescription = strings.emergencyExitHold,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(smallIconSize)
                    )
                    Text(
                        text = strings.factoryModeBtn,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = ((if (compact) 10f else 11f) * elScale).coerceIn(8.5f, 13f).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // The notification center is a route, not an overlay; all existing top-bar controls remain intact.
            Box(
                modifier = Modifier.size(iconBtnSize),
                contentAlignment = Alignment.TopEnd
            ) {
                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier.size(iconBtnSize).testTag("nav_notification_center")
                ) {
                    Icon(
                        Icons.Filled.Notifications,
                        contentDescription = when (settings.language) {
                            com.example.model.AppLanguage.AR -> "مركز الإشعارات"
                            com.example.model.AppLanguage.EN -> "Notification center"
                            com.example.model.AppLanguage.FA -> "مرکز اعلان‌ها"
                        },
                        tint = if (currentRoute == CockpitRoute.NOTIFICATION_CENTER) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(iconSize)
                    )
                }
                if (unreadNotificationCount > 0) {
                    Badge(
                        modifier = Modifier.align(Alignment.TopEnd),
                        containerColor = MaterialTheme.colorScheme.error
                    ) {
                        Text(
                            text = if (unreadNotificationCount > 99) "99+" else unreadNotificationCount.toString(),
                            fontSize = 8.sp,
                            lineHeight = 8.sp,
                            maxLines = 1
                        )
                    }
                }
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
