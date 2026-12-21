package com.example.ui.components

import com.example.ui.touch.rememberTouchFeedbackInteractionSource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Usb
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
import com.example.CockpitRoute
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.DataProviderMode
import com.example.model.LauncherSettings
import com.example.model.MediaState
import com.example.model.NumeralStyle
import com.example.model.VehicleState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import com.example.ui.touch.LocalTouchFeedbackController
import kotlinx.coroutines.delay

@Composable
fun TopStatusStrip(
    currentRoute: CockpitRoute,
    vehicleState: VehicleState,
    connectivity: ConnectivityState,
    mediaState: MediaState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onToggleWifi: () -> Unit,
    onOpenWifiSettings: () -> Unit = onToggleWifi,
    onToggleBt: () -> Unit,
    onOpenBtSettings: () -> Unit = onToggleBt,
    onNavigate: (CockpitRoute) -> Unit,
    onEmergencyExitLongPress: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    pendingNotificationCount: Int = 0,
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showFactoryExitConfirm by remember { mutableStateOf(false) }
    var showWifiMenu by remember { mutableStateOf(false) }
    var showBtMenu by remember { mutableStateOf(false) }

    val touchFeedbackController = LocalTouchFeedbackController.current
    val metrics = LocalCockpitMetrics.current
    val semantic = LocalCockpitSemanticColors.current
    val themeSpec = LocalCockpitThemeSpec.current
    val profile = themeSpec.designProfile
    val stripShape = MaterialTheme.shapes.large
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val outlineColor = MaterialTheme.colorScheme.outline
    val outlineVariantColor = MaterialTheme.colorScheme.outlineVariant
    val compact = metrics.isCompactWidth || metrics.isCompactHeight
    val elScale = settings.topBarElementScale.coerceIn(0.80f, 1.15f)
    val maxInnerDp = (metrics.topBarHeight.value - 6f).coerceAtLeast(28f)
    val iconBtnSize = ((if (compact) 30f else 34f) * elScale).coerceIn(24f, maxInnerDp).dp
    val iconSize = ((if (compact) 15.5f else 17f) * elScale).coerceIn(12f, 21f).dp
    val smallIconSize = (13.5f * elScale).coerceIn(10f, 18f).dp
    // Give the clock priority without increasing the compact 44dp status-strip height.
    // The scale setting remains respected, while hard limits prevent clipping on head units.
    val clockFontSize = ((if (compact) 26f else 29f) * elScale)
        .coerceIn(if (compact) 20f else 23f, if (compact) 29f else 32f).sp
    val dateFontSize = ((if (compact) 15.5f else 16.5f) * elScale)
        .coerceIn(13f, 18f).sp
    val temperatureFontSize = ((if (compact) 16f else 17.5f) * elScale)
        .coerceIn(13f, 19f).sp
    // The clock keeps its established type size and foreground contrast. A restrained,
    // theme-coloured radial wash replaces the old outlined frame without changing layout.
    val clockGlowAlpha = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> if (themeSpec.isDaylight) 0.105f else 0.17f
        CockpitDesignProfile.OBSIDIAN_SPORT -> if (themeSpec.isDaylight) 0.095f else 0.15f
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> if (themeSpec.isDaylight) 0.09f else 0.15f
        CockpitDesignProfile.DAYLIGHT_SILVER -> if (themeSpec.isDaylight) 0.085f else 0.13f
    }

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
            .clip(stripShape)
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
                when (profile) {
                    CockpitDesignProfile.MIDNIGHT_LUXURY -> drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent)
                        ),
                        start = Offset(20f, 1.5f),
                        end = Offset(size.width - 20f, 1.5f),
                        strokeWidth = 1.2f
                    )
                    CockpitDesignProfile.OBSIDIAN_SPORT -> {
                        drawLine(
                            color = primaryColor.copy(alpha = 0.78f),
                            start = Offset(size.width * 0.08f, 1.5f),
                            end = Offset(size.width * 0.34f, 1.5f),
                            strokeWidth = 2.4f
                        )
                        drawLine(
                            color = secondaryColor.copy(alpha = 0.46f),
                            start = Offset(size.width * 0.72f, size.height - 1.5f),
                            end = Offset(size.width * 0.92f, size.height - 1.5f),
                            strokeWidth = 1.1f
                        )
                    }
                    CockpitDesignProfile.CHAMPAGNE_TITANIUM -> {
                        drawLine(
                            color = secondaryColor.copy(alpha = 0.34f),
                            start = Offset(16f, 1.5f),
                            end = Offset(size.width - 16f, 1.5f),
                            strokeWidth = 1.3f
                        )
                        drawLine(
                            color = outlineColor.copy(alpha = 0.22f),
                            start = Offset(16f, size.height - 1.5f),
                            end = Offset(size.width - 16f, size.height - 1.5f),
                            strokeWidth = 0.8f
                        )
                    }
                    CockpitDesignProfile.DAYLIGHT_SILVER -> drawLine(
                        color = outlineVariantColor.copy(alpha = 0.62f),
                        start = Offset(12f, size.height - 1f),
                        end = Offset(size.width - 12f, size.height - 1f),
                        strokeWidth = 0.9f
                    )
                }
            }
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f), stripShape)
            .padding(horizontal = if (compact) 7.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
    ) {
        // Right-side readouts: clock, date and ambient temperature share one visual baseline.
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
        ) {
            if (settings.topBarShowClock) {
                Row(
                    modifier = Modifier.testTag("top_clock_group"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .drawBehind {
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colorStops = arrayOf(
                                            0.0f to primaryColor.copy(alpha = clockGlowAlpha),
                                            0.48f to primaryColor.copy(alpha = clockGlowAlpha * 0.52f),
                                            1.0f to Color.Transparent
                                        ),
                                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                                        radius = maxOf(size.width * 0.80f, size.height * 1.35f)
                                    )
                                )
                            }
                            // Tag the full glow bounds before applying the preserved content inset.
                            .testTag("top_clock_glow_region")
                            // Keep the old frame's content inset so neighbouring strip elements
                            // retain their exact measured positions.
                            .padding(horizontal = if (compact) 5.dp else 6.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = NumeralFormatter.formatTime(nowMs, settings.use24HourClock, settings.numeralStyle),
                            fontFamily = DigitalSpeedFontFamily,
                            fontSize = clockFontSize,
                            lineHeight = (clockFontSize.value * 1.12f).sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("top_clock_time")
                        )
                    }
                    TopStatusVerticalDivider(
                        modifier = Modifier.testTag("top_clock_date_separator"),
                        compact = compact
                    )
                    Text(
                        text = NumeralFormatter.formatDate(nowMs, settings.calendarType, settings.language, NumeralStyle.WESTERN),
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = dateFontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = if (compact) 170.dp else 192.dp)
                            .testTag("top_clock_date")
                    )
                }
            }

            if (settings.topBarShowAmbientTemp) {
                if (settings.topBarShowClock) {
                    TopStatusVerticalDivider(
                        modifier = Modifier.testTag("top_date_temp_separator"),
                        compact = compact
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.testTag("top_ambient_temp")
                ) {
                    Icon(
                        Icons.Filled.Thermostat,
                        contentDescription = strings.ambientTemp,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(iconSize).testTag("top_ambient_temp_glyph")
                    )
                    Text(
                        text = NumeralFormatter.formatTemp(
                            vehicleState.ambientTempC.value,
                            settings.useFahrenheit,
                            settings.numeralStyle
                        ),
                        fontFamily = DigitalSpeedFontFamily,
                        fontSize = temperatureFontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("top_ambient_temp_value")
                    )
                }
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
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(semantic.warning.copy(alpha = 0.20f))
                        .border(1.dp, semantic.warning.copy(alpha = 0.45f), MaterialTheme.shapes.extraSmall)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = demoTxt,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = ((if (compact) 10f else 11f) * elScale).coerceIn(8.5f, 13f).sp,
                        color = semantic.warning,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

        }

        // RTL row order is declared right-to-left; the final control is the physical leftmost item.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)
        ) {
            if (settings.topBarShowUsb && (connectivity.usbMounted || mediaState.usbMounted)) {
                Icon(
                    Icons.Filled.Usb,
                    contentDescription = strings.mediaUsb,
                    tint = semantic.good,
                    modifier = Modifier.size(smallIconSize).testTag("top_usb_icon")
                )
            }

            if (settings.topBarShowWifi) {
                Box {
                    IconButton(onClick = { showWifiMenu = true }, modifier = Modifier.size(iconBtnSize).testTag("top_wifi_button"), interactionSource = rememberTouchFeedbackInteractionSource()) {
                        CockpitIconContainer(containerSize = iconBtnSize, contentPadding = 6.dp) {
                            Icon(
                                if (connectivity.wifiEnabled) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                                contentDescription = strings.wifiSettingsLabel,
                                tint = if (connectivity.wifiConnected) semantic.good else if (connectivity.wifiEnabled) MaterialTheme.colorScheme.primary else semantic.muted,
                                modifier = Modifier.size(iconSize).testTag("top_wifi_glyph")
                            )
                        }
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
                            onClick = { showWifiMenu = false },
                        interactionSource = rememberTouchFeedbackInteractionSource())
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(strings.toggleActionLabel) },
                            onClick = {
                                showWifiMenu = false
                                onToggleWifi()
                            },
                        interactionSource = rememberTouchFeedbackInteractionSource())
                        DropdownMenuItem(
                            text = { Text(strings.wifiSettingsLabel) },
                            onClick = {
                                showWifiMenu = false
                                onOpenWifiSettings()
                            },
                        interactionSource = rememberTouchFeedbackInteractionSource())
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
                        btConnected -> semantic.good
                        btEnabled -> MaterialTheme.colorScheme.primary
                        else -> semantic.muted
                    }
                    IconButton(onClick = { showBtMenu = true }, modifier = Modifier.size(iconBtnSize).testTag("top_bt_button"), interactionSource = rememberTouchFeedbackInteractionSource()) {
                        CockpitIconContainer(
                            containerSize = iconBtnSize,
                            highlighted = btConnected,
                            contentPadding = 6.dp
                        ) {
                            Icon(
                                btIcon,
                                contentDescription = strings.btSettingsBtn,
                                tint = btTint,
                                modifier = Modifier.size(iconSize).testTag("top_bt_glyph")
                            )
                        }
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
                            onClick = { showBtMenu = false },
                        interactionSource = rememberTouchFeedbackInteractionSource())
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(strings.toggleActionLabel) },
                            onClick = {
                                showBtMenu = false
                                onToggleBt()
                            },
                        interactionSource = rememberTouchFeedbackInteractionSource())
                        DropdownMenuItem(
                            text = { Text(strings.btSettingsBtn) },
                            onClick = {
                                showBtMenu = false
                                onOpenBtSettings()
                            },
                        interactionSource = rememberTouchFeedbackInteractionSource())
                    }
                }
            }

            if (settings.topBarShowDiagnostics) {
                IconButton(
                    onClick = { onNavigate(CockpitRoute.DIAGNOSTICS) },
                    modifier = Modifier.size(iconBtnSize).testTag("nav_diagnostics"),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    CockpitIconContainer(
                        containerSize = iconBtnSize,
                        highlighted = currentRoute == CockpitRoute.DIAGNOSTICS,
                        contentPadding = 6.dp
                    ) {
                        Icon(
                            Icons.Filled.Build,
                            contentDescription = strings.navDiagnostics,
                            tint = if (currentRoute == CockpitRoute.DIAGNOSTICS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(iconSize).testTag("nav_diagnostics_glyph")
                        )
                    }
                }
            }

            if (settings.topBarShowSettings) {
                IconButton(
                    onClick = { onNavigate(CockpitRoute.SETTINGS) },
                    modifier = Modifier.size(iconBtnSize).testTag("nav_settings"),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    CockpitIconContainer(
                        containerSize = iconBtnSize,
                        highlighted = currentRoute == CockpitRoute.SETTINGS,
                        contentPadding = 6.dp
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = strings.navSettings,
                            tint = if (currentRoute == CockpitRoute.SETTINGS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(iconSize).testTag("nav_settings_glyph")
                        )
                    }
                }
            }

            // The notification center is a route, not an overlay; all existing top-bar controls remain intact.
            Box(
                modifier = Modifier.size(iconBtnSize),
                contentAlignment = Alignment.TopEnd
            ) {
                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier.size(iconBtnSize).testTag("nav_notification_center"),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    CockpitIconContainer(
                        containerSize = iconBtnSize,
                        highlighted = currentRoute == CockpitRoute.NOTIFICATION_CENTER,
                        contentPadding = 6.dp
                    ) {
                        Icon(
                            Icons.Filled.Notifications,
                            contentDescription = when (settings.language) {
                            com.example.model.AppLanguage.AR -> "مركز الإشعارات"
                            com.example.model.AppLanguage.EN -> "Notification center"
                            com.example.model.AppLanguage.FA -> "مرکز اعلان‌ها"
                        },
                            tint = if (currentRoute == CockpitRoute.NOTIFICATION_CENTER) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(iconSize).testTag("nav_notification_glyph")
                        )
                    }
                }
                if (pendingNotificationCount > 0) {
                    Badge(
                        modifier = Modifier.align(Alignment.TopEnd),
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = semantic.onCritical
                    ) {
                        Text(
                            text = if (pendingNotificationCount > 99) "99+" else pendingNotificationCount.toString(),
                            fontSize = 9.sp,
                            lineHeight = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
            // The themed divider creates a clear, safe touch gap before the factory-exit target.
            if (settings.topBarShowFactoryExit) {
                TopStatusVerticalDivider(
                    modifier = Modifier.testTag("top_exit_separator"),
                    compact = compact
                )
                // Tap confirms the factory return; long-press keeps the immediate exit behavior.
                Box(
                    modifier = Modifier
                        .size(iconBtnSize)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), MaterialTheme.shapes.small)
                        .testTag("emergency_exit_rail_button")
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    touchFeedbackController?.playClick()
                                    showFactoryExitConfirm = true
                                },
                                onLongPress = { onEmergencyExitLongPress() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    CockpitIconContainer(
                        containerSize = iconBtnSize,
                        contentPadding = 6.dp
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = strings.emergencyExitHold,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(iconSize).testTag("emergency_exit_glyph")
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
                }, interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(strings.factoryExitConfirmOk)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFactoryExitConfirm = false }, interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun TopStatusVerticalDivider(
    modifier: Modifier = Modifier,
    compact: Boolean
) {
    Box(
        modifier = modifier
            .padding(horizontal = 3.dp)
            .width(1.5.dp)
            .height(if (compact) 15.dp else 18.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
    )
}
