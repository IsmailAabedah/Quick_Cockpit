package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.alerts.ArabicAudioClip
import com.example.data.SteeringMappingEntity
import com.example.model.AnimationIntensity
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.CalendarType
import com.example.model.DashboardLayoutType
import com.example.model.DayNightMode
import com.example.model.GaugeStyle
import com.example.model.LauncherSettings
import com.example.model.McuAudioSettings
import com.example.model.MediaSourceType
import com.example.model.NumeralStyle
import com.example.model.OdometerPreference
import com.example.model.PressureUnit
import com.example.model.SpeedUnit
import com.example.model.SteeringButtonAction
import com.example.model.ThemePalette
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors

@Composable
fun SettingsScreen(
    settings: LauncherSettings,
    mcuAudio: McuAudioSettings,
    navApps: List<AppInfo>,
    steeringMappings: List<SteeringMappingEntity>,
    lastHardKeyCode: Int?,
    currentBrightness: Int,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onPreviewLayout: (DashboardLayoutType) -> Unit,
    onApplyLayout: (DashboardLayoutType) -> Unit,
    onLaunchScreensaver: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSetMcuSoundKey: (String, Int) -> Unit,
    onRestoreMcuAudio: () -> Unit,
    onSetBrightness: (Int) -> Unit,
    onRestoreBrightness: () -> Unit,
    onTriggerBeep: () -> Unit,
    onScreenOff: () -> Unit,
    onOpenFactorySound: () -> Unit,
    onOpenFactoryEq: () -> Unit,
    onTestArabicClip: (ArabicAudioClip) -> Unit,
    onSetFloatingReturn: (Boolean) -> Unit,
    onEmergencyExit: () -> Unit,
    onUpdateSteeringMapping: (Int, String, SteeringButtonAction) -> Unit,
    onResetSteeringMappings: () -> Unit,
    onClearTrips: () -> Unit,
    onClearAlerts: () -> Unit,
    onResetSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    val categories = listOf(
        strings.settingsAppearance,
        strings.settingsLanguage,
        strings.settingsMediaAudio,
        strings.settingsAlertsVoice,
        strings.settingsAppsNav,
        strings.settingsSteering,
        strings.settingsVehicleTrip
    )

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = {
                searchQuery = it
                if (it.isNotBlank()) {
                    val idx = categories.indexOfFirst { c -> c.contains(it, ignoreCase = true) }
                    if (idx >= 0) selectedCategory = idx
                }
            },
            placeholder = { Text("Search settings...") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_search_input")
        )

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Left Category Rail
            LazyColumn(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(categories.size) { idx ->
                    val active = selectedCategory == idx
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { selectedCategory = idx }
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = categories[idx],
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Right Settings Detail Pane
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedCategory) {
                    0 -> item {
                        AppearanceSection(
                            settings = settings,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onPreviewLayout = onPreviewLayout,
                            onApplyLayout = onApplyLayout,
                            onLaunchScreensaver = onLaunchScreensaver
                        )
                    }
                    1 -> item {
                        LanguageUnitsSection(
                            settings = settings,
                            onUpdateSettings = onUpdateSettings,
                            onRefreshWeather = onRefreshWeather
                        )
                    }
                    2 -> item {
                        MediaAudioDisplaySection(
                            settings = settings,
                            mcuAudio = mcuAudio,
                            currentBrightness = currentBrightness,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onSetMcuSoundKey = onSetMcuSoundKey,
                            onRestoreMcuAudio = onRestoreMcuAudio,
                            onSetBrightness = onSetBrightness,
                            onRestoreBrightness = onRestoreBrightness,
                            onTriggerBeep = onTriggerBeep,
                            onScreenOff = onScreenOff,
                            onOpenFactorySound = onOpenFactorySound,
                            onOpenFactoryEq = onOpenFactoryEq
                        )
                    }
                    3 -> item {
                        AlertsVoiceSection(
                            settings = settings,
                            onUpdateSettings = onUpdateSettings,
                            onTestArabicClip = onTestArabicClip
                        )
                    }
                    4 -> item {
                        AppsNavExitSection(
                            settings = settings,
                            navApps = navApps,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onSetFloatingReturn = onSetFloatingReturn,
                            onEmergencyExit = onEmergencyExit
                        )
                    }
                    5 -> item {
                        SteeringMappingSection(
                            mappings = steeringMappings,
                            lastHardKeyCode = lastHardKeyCode,
                            onUpdateMapping = onUpdateSteeringMapping,
                            onReset = onResetSteeringMappings
                        )
                    }
                    else -> item {
                        VehiclePrivacySection(
                            settings = settings,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onClearTrips = onClearTrips,
                            onClearAlerts = onClearAlerts,
                            onResetSettings = onResetSettings
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceSection(
    settings: LauncherSettings,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onPreviewLayout: (DashboardLayoutType) -> Unit,
    onApplyLayout: (DashboardLayoutType) -> Unit,
    onLaunchScreensaver: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Dashboard Layouts (6 Styles)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        DashboardLayoutType.entries.forEach { layout ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(layout.name.replace('_', ' '), fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onPreviewLayout(layout) }) { Text(strings.previewLayout) }
                    Button(
                        onClick = { onApplyLayout(layout) },
                        enabled = settings.layout != layout
                    ) { Text(if (settings.layout == layout) "Active" else strings.applyLayout) }
                }
            }
        }

        Text("Theme Palette", fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ThemePalette.entries.forEach { p ->
                FilterChip(
                    selected = settings.palette == p,
                    onClick = { onUpdateSettings { it.copy(palette = p) } },
                    label = { Text(p.name.replace('_', ' ')) }
                )
            }
        }

        if (settings.palette == ThemePalette.CUSTOM_ACCENT) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Accent:")
                listOf(0xFF38BDF8L, 0xFFEF4444L, 0xFF10B981L, 0xFFF59E0BL, 0xFFA855F7L).forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .clickable { onUpdateSettings { it.copy(customAccentHex = hex) } }
                    )
                }
            }
        }

        Text("Day / Night & Gauge Style", fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DayNightMode.entries.forEach { m ->
                FilterChip(selected = settings.dayNightMode == m, onClick = { onUpdateSettings { it.copy(dayNightMode = m) } }, label = { Text(m.name) })
            }
            GaugeStyle.entries.forEach { g ->
                FilterChip(selected = settings.gaugeStyle == g, onClick = { onUpdateSettings { it.copy(gaugeStyle = g) } }, label = { Text(g.name) })
            }
        }

        Text("Animation Intensity", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AnimationIntensity.entries.forEach { a ->
                FilterChip(selected = settings.animationIntensity == a, onClick = { onUpdateSettings { it.copy(animationIntensity = a) } }, label = { Text(a.name) })
            }
        }

        Text("Font Scale: ${String.format("%.2fx", settings.fontScale)}", fontWeight = FontWeight.Bold)
        Slider(
            value = settings.fontScale,
            onValueChange = { v -> onUpdateSettings { it.copy(fontScale = v) } },
            valueRange = 0.85f..1.30f
        )

        SettingSwitch("Show Quick Vehicle Graphic", settings.showVehicleGraphic) { v -> onUpdateSettings { it.copy(showVehicleGraphic = v) } }
        SettingSwitch("Show Weather Temp", settings.showWeatherCard) { v -> onUpdateSettings { it.copy(showWeatherCard = v) } }
        SettingSwitch("Show Media Card", settings.showMediaCard) { v -> onUpdateSettings { it.copy(showMediaCard = v) } }
        SettingSwitch("Idle Screensaver Enabled", settings.screensaverEnabled) { v -> onUpdateSettings { it.copy(screensaverEnabled = v) } }
        OutlinedButton(onClick = onLaunchScreensaver) { Text(strings.screensaver) }
    }
}

@Composable
private fun LanguageUnitsSection(
    settings: LauncherSettings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onRefreshWeather: () -> Unit
) {
    var city by remember(settings.weatherCityLabel) { mutableStateOf(settings.weatherCityLabel) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Language", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = settings.language == lang,
                    onClick = { onUpdateSettings { it.copy(language = lang) } },
                    label = { Text(lang.name) }
                )
            }
        }
        Text("Numerals & Calendar", fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NumeralStyle.entries.forEach { n ->
                FilterChip(selected = settings.numeralStyle == n, onClick = { onUpdateSettings { it.copy(numeralStyle = n) } }, label = { Text(n.name) })
            }
            CalendarType.entries.forEach { c ->
                FilterChip(selected = settings.calendarType == c, onClick = { onUpdateSettings { it.copy(calendarType = c) } }, label = { Text(c.name) })
            }
        }
        SettingSwitch("24-Hour Clock", settings.use24HourClock) { v -> onUpdateSettings { it.copy(use24HourClock = v) } }
        SettingSwitch("Use Fahrenheit (°F)", settings.useFahrenheit) { v -> onUpdateSettings { it.copy(useFahrenheit = v) } }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SpeedUnit.entries.forEach { u ->
                FilterChip(selected = settings.speedUnit == u, onClick = { onUpdateSettings { it.copy(speedUnit = u) } }, label = { Text(u.name) })
            }
            PressureUnit.entries.forEach { p ->
                FilterChip(selected = settings.pressureUnit == p, onClick = { onUpdateSettings { it.copy(pressureUnit = p) } }, label = { Text(p.name) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("Weather City") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = {
                onUpdateSettings { it.copy(weatherCityLabel = city.trim()) }
                onRefreshWeather()
            }) { Text("Update") }
        }
    }
}

@Composable
private fun MediaAudioDisplaySection(
    settings: LauncherSettings,
    mcuAudio: McuAudioSettings,
    currentBrightness: Int,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onSetMcuSoundKey: (String, Int) -> Unit,
    onRestoreMcuAudio: () -> Unit,
    onSetBrightness: (Int) -> Unit,
    onRestoreBrightness: () -> Unit,
    onTriggerBeep: () -> Unit,
    onScreenOff: () -> Unit,
    onOpenFactorySound: () -> Unit,
    onOpenFactoryEq: () -> Unit
) {
    var volSlider by remember(mcuAudio.volume) { mutableFloatStateOf(mcuAudio.volume.toFloat()) }
    var bassSlider by remember(mcuAudio.bass) { mutableFloatStateOf(mcuAudio.bass.toFloat()) }
    var midSlider by remember(mcuAudio.mid) { mutableFloatStateOf(mcuAudio.mid.toFloat()) }
    var trebSlider by remember(mcuAudio.treble) { mutableFloatStateOf(mcuAudio.treble.toFloat()) }
    var brightSlider by remember(currentBrightness) { mutableFloatStateOf(currentBrightness.toFloat()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingSwitch("Auto-Detect Active Media Source", settings.autoDetectMediaSource) { v ->
            onUpdateSettings { it.copy(autoDetectMediaSource = v) }
        }
        Text("Preferred Media Source", fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(MediaSourceType.RADIO, MediaSourceType.USB_MUSIC, MediaSourceType.BLUETOOTH_MUSIC, MediaSourceType.AUX).forEach { src ->
                FilterChip(selected = settings.preferredMediaSource == src, onClick = { onUpdateSettings { it.copy(preferredMediaSource = src) } }, label = { Text(src.name) })
            }
        }

        Text("MCU Sound (${if (mcuAudio.isMcuReachable) "Connected" else "Unavailable on non-ZhongHong device"})", fontWeight = FontWeight.Bold)
        Text("Master Volume (SYS_VOL): ${volSlider.toInt()}")
        Slider(value = volSlider, onValueChange = { volSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("SYS_VOL", volSlider.toInt()) }, valueRange = 0f..40f)
        Text("Bass / Mid / Treble: ${bassSlider.toInt()} / ${midSlider.toInt()} / ${trebSlider.toInt()}")
        Slider(value = bassSlider, onValueChange = { bassSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("bass", bassSlider.toInt()) }, valueRange = -10f..10f)
        Slider(value = midSlider, onValueChange = { midSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("SYS_MID", midSlider.toInt()) }, valueRange = -10f..10f)
        Slider(value = trebSlider, onValueChange = { trebSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("treb", trebSlider.toInt()) }, valueRange = -10f..10f)

        SettingSwitch("MCU Mute (SYS_MUTE)", mcuAudio.isMuted) { onSetMcuSoundKey("SYS_MUTE", if (it) 1 else 0) }
        SettingSwitch("Loudness (SYS_LOUD)", mcuAudio.isLoudness) { onSetMcuSoundKey("SYS_LOUD", if (it) 1 else 0) }
        SettingSwitch("Key Beep (SYS_BEEP)", mcuAudio.isBeepEnabled) { onSetMcuSoundKey("SYS_BEEP", if (it) 1 else 0) }

        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onRestoreMcuAudio) { Text(strings.restoreAudio) }
            OutlinedButton(onClick = onTriggerBeep) { Text("Test Beep") }
            OutlinedButton(onClick = onOpenFactorySound) { Text("Factory Sound") }
            OutlinedButton(onClick = onOpenFactoryEq) { Text("Factory EQ") }
        }

        Text("Screen Brightness: ${brightSlider.toInt()} (20..230)", fontWeight = FontWeight.Bold)
        Slider(value = brightSlider, onValueChange = { brightSlider = it }, onValueChangeFinished = { onSetBrightness(brightSlider.toInt()) }, valueRange = 20f..230f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRestoreBrightness) { Text("Restore Brightness") }
            OutlinedButton(onClick = onScreenOff) { Text(strings.screenOff) }
        }
    }
}

@Composable
private fun AlertsVoiceSection(
    settings: LauncherSettings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onTestArabicClip: (ArabicAudioClip) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingSwitch("Arabic Voice Alerts", settings.voiceAlertsEnabled) { v -> onUpdateSettings { it.copy(voiceAlertsEnabled = v) } }
        SettingSwitch("Startup Greeting (مرحباً إسماعيل)", settings.startupGreetingEnabled) { v -> onUpdateSettings { it.copy(startupGreetingEnabled = v) } }
        SettingSwitch("Door Open Alerts", settings.alertDoorEnabled) { v -> onUpdateSettings { it.copy(alertDoorEnabled = v) } }
        SettingSwitch("Trunk Open Alert", settings.alertTrunkEnabled) { v -> onUpdateSettings { it.copy(alertTrunkEnabled = v) } }
        SettingSwitch("Handbrake While Moving", settings.alertHandbrakeEnabled) { v -> onUpdateSettings { it.copy(alertHandbrakeEnabled = v) } }
        SettingSwitch("TPMS Pressure / Sensor Alerts", settings.alertTpmsEnabled) { v -> onUpdateSettings { it.copy(alertTpmsEnabled = v) } }
        SettingSwitch("Lights Left On Alert", settings.alertLightsLeftOnEnabled) { v -> onUpdateSettings { it.copy(alertLightsLeftOnEnabled = v) } }
        SettingSwitch("Overspeed Alert (${settings.overspeedThresholdKmh} km/h)", settings.alertOverspeedEnabled) { v -> onUpdateSettings { it.copy(alertOverspeedEnabled = v) } }
        Slider(
            value = settings.overspeedThresholdKmh.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(overspeedThresholdKmh = v.toInt()) } },
            valueRange = 80f..180f
        )
        Text("Voice Volume: ${settings.alertVoiceVolumePercent}%")
        Slider(
            value = settings.alertVoiceVolumePercent.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(alertVoiceVolumePercent = v.toInt()) } },
            valueRange = 10f..100f
        )
        SettingSwitch("Quiet Hours (${settings.quietStartHour}:00–${settings.quietEndHour}:00)", settings.quietHoursEnabled) { v ->
            onUpdateSettings { it.copy(quietHoursEnabled = v) }
        }
        SettingSwitch("Experimental Remote-Key Alert (Default Off)", settings.experimentalRemoteKeyAlertEnabled) { v ->
            onUpdateSettings { it.copy(experimentalRemoteKeyAlertEnabled = v) }
        }

        Text("Test Arabic Alert Audio Clips", fontWeight = FontWeight.Bold)
        ArabicAudioClip.entries.forEach { clip ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .clickable { onTestArabicClip(clip) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(clip.labelAr)
                Icon(Icons.Filled.VolumeUp, contentDescription = "Play", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun AppsNavExitSection(
    settings: LauncherSettings,
    navApps: List<AppInfo>,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onSetFloatingReturn: (Boolean) -> Unit,
    onEmergencyExit: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Preferred Navigation App", fontWeight = FontWeight.Bold)
        if (navApps.isEmpty()) {
            Text("No navigation app discovered; system geo intent will be used.", style = MaterialTheme.typography.bodyMedium)
        } else {
            navApps.forEach { app ->
                FilterChip(
                    selected = settings.preferredNavPackage == app.packageName,
                    onClick = { onUpdateSettings { it.copy(preferredNavPackage = app.packageName) } },
                    label = { Text("${app.label} (${app.packageName})") }
                )
            }
        }

        SettingSwitch("Floating Return Overlay (requires Overlay permission)", settings.floatingReturnEnabled) {
            onSetFloatingReturn(it)
        }
        Text("Experimental Integrations (Opt-In Only)", fontWeight = FontWeight.Bold)
        SettingSwitch("Experimental BT A2DP Acquire", settings.experimentalBtAcquireEnabled) { v ->
            onUpdateSettings { it.copy(experimentalBtAcquireEnabled = v) }
        }
        SettingSwitch("Experimental AM / Radio Scan", settings.experimentalAmRdsEnabled) { v ->
            onUpdateSettings { it.copy(experimentalAmRdsEnabled = v) }
        }
        SettingSwitch("Experimental BT Call Hook", settings.experimentalCallControlEnabled) { v ->
            onUpdateSettings { it.copy(experimentalCallControlEnabled = v) }
        }

        Text("Emergency Exit Hold Duration", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1000L, 2000L, 3000L).forEach { ms ->
                FilterChip(
                    selected = settings.emergencyExitHoldMs == ms,
                    onClick = { onUpdateSettings { it.copy(emergencyExitHoldMs = ms) } },
                    label = { Text("${ms / 1000}s") }
                )
            }
        }
        Button(
            onClick = onEmergencyExit,
            colors = ButtonDefaults.buttonColors(containerColor = CockpitColors.StatusWarning),
            modifier = Modifier.testTag("settings_emergency_exit_btn")
        ) {
            Text("${strings.emergencyExitTitle} — ${strings.emergencyExitDesc}")
        }
    }
}

@Composable
private fun SteeringMappingSection(
    mappings: List<SteeringMappingEntity>,
    lastHardKeyCode: Int?,
    onUpdateMapping: (Int, String, SteeringButtonAction) -> Unit,
    onReset: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Last MCU Key Code: ${lastHardKeyCode?.toString() ?: "None pressed"}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedButton(onClick = onReset) { Text("Reset Defaults") }
        }

        mappings.forEach { m ->
            var expanded by remember(m.mcuCode) { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(m.defaultName, fontWeight = FontWeight.Medium)
                Box {
                    OutlinedButton(onClick = { expanded = true }) { Text(m.actionName) }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        SteeringButtonAction.entries.forEach { action ->
                            DropdownMenuItem(
                                text = { Text(action.name) },
                                onClick = {
                                    onUpdateMapping(m.mcuCode, m.defaultName, action)
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VehiclePrivacySection(
    settings: LauncherSettings,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onClearTrips: () -> Unit,
    onClearAlerts: () -> Unit,
    onResetSettings: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Odometer Source Preference", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OdometerPreference.entries.forEach { pref ->
                FilterChip(
                    selected = settings.odometerPreference == pref,
                    onClick = { onUpdateSettings { it.copy(odometerPreference = pref) } },
                    label = { Text(pref.name) }
                )
            }
        }
        SettingSwitch("Save GPS Coordinates in Local Trips (Off by default)", settings.saveGpsTripLocations) { v ->
            onUpdateSettings { it.copy(saveGpsTripLocations = v) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onClearTrips) { Text("Clear Trips") }
            OutlinedButton(onClick = onClearAlerts) { Text("Clear Alerts") }
            Button(
                onClick = onResetSettings,
                colors = ButtonDefaults.buttonColors(containerColor = CockpitColors.StatusCritical)
            ) { Text(strings.resetSettings) }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
