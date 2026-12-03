package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SteeringMappingEntity
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.CalendarType
import com.example.model.LauncherSettings
import com.example.model.NumeralStyle
import com.example.model.OdometerPreference
import com.example.model.PressureUnit
import com.example.model.SpeedUnit
import com.example.model.SteeringButtonAction
import com.example.ui.components.CockpitContrastOutlinedButton
import com.example.ui.components.CockpitModeTile
import com.example.ui.components.CockpitSwitchRow
import com.example.ui.components.SettingsItemDivider
import com.example.ui.components.SettingsSectionBlock
import com.example.ui.strings.CockpitStrings
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.CockpitColors

@Composable
internal fun LanguageWeatherSection(
    settings: LauncherSettings,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onRefreshWeather: () -> Unit
) {
    val lang = settings.language
    var city by remember(settings.weatherCityLabel) { mutableStateOf(settings.weatherCityLabel) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Language
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "لغة النظام والواجهة"
                AppLanguage.EN -> "Interface Language"
                AppLanguage.FA -> "زبان رابط کاربری"
            },
            icon = Icons.Filled.Language
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { l ->
                    val title = when (l) {
                        AppLanguage.AR -> "العربية"
                        AppLanguage.EN -> "English"
                        AppLanguage.FA -> "فارسی"
                    }
                    CockpitModeTile(
                        title = title,
                        selected = settings.language == l,
                        onClick = { onUpdateSettings { it.copy(language = l) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2. Numerals, Calendar & Clock
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "الأرقام والتقويم والساعة"
                AppLanguage.EN -> "Numerals, Calendar & Clock"
                AppLanguage.FA -> "اعداد، تقویم و ساعت"
            },
            icon = Icons.Filled.CalendarMonth
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumeralStyle.entries.forEach { n ->
                    CockpitModeTile(
                        title = numeralStyleLabel(n, lang),
                        selected = settings.numeralStyle == n,
                        onClick = { onUpdateSettings { it.copy(numeralStyle = n) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            SettingsItemDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CalendarType.entries.forEach { c ->
                    CockpitModeTile(
                        title = calendarLabel(c, lang),
                        selected = settings.calendarType == c,
                        onClick = { onUpdateSettings { it.copy(calendarType = c) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            SettingsItemDivider()
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "توقيت 24 ساعة"
                    AppLanguage.EN -> "24-Hour Clock"
                    AppLanguage.FA -> "ساعت ۲۴ ساعته"
                },
                checked = settings.use24HourClock,
                onCheckedChange = { v -> onUpdateSettings { it.copy(use24HourClock = v) } }
            )
        }

        // 3. Measurement Units
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "وحدات القياس"
                AppLanguage.EN -> "Measurement Units"
                AppLanguage.FA -> "واحدهای اندازه‌گیری"
            },
            icon = Icons.Filled.Straighten
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeedUnit.entries.forEach { u ->
                    CockpitModeTile(
                        title = speedUnitLabel(u, lang),
                        selected = settings.speedUnit == u,
                        onClick = { onUpdateSettings { it.copy(speedUnit = u) } },
                        modifier = Modifier.weight(1f)
                    )
                }
                PressureUnit.entries.forEach { p ->
                    CockpitModeTile(
                        title = pressureUnitLabel(p, lang),
                        selected = settings.pressureUnit == p,
                        onClick = { onUpdateSettings { it.copy(pressureUnit = p) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            SettingsItemDivider()
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "درجة الحرارة بالفهرنهايت (°F)"
                    AppLanguage.EN -> "Use Fahrenheit (°F)"
                    AppLanguage.FA -> "نمایش دما به فارنهایت (°F)"
                },
                checked = settings.useFahrenheit,
                onCheckedChange = { v -> onUpdateSettings { it.copy(useFahrenheit = v) } }
            )
        }

        // 4. Weather City & Quick Presets
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "مدينة الطقس"
                AppLanguage.EN -> "Weather City"
                AppLanguage.FA -> "شهر آب‌وهوا"
            },
            badge = settings.weatherCityLabel.ifBlank { null },
            icon = Icons.Filled.Cloud
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = {
                        Text(
                            when (lang) {
                                AppLanguage.AR -> "اسم المدينة"
                                AppLanguage.EN -> "City Name"
                                AppLanguage.FA -> "نام شهر"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onUpdateSettings { it.copy(weatherCityLabel = city.trim()) }
                        onRefreshWeather()
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "تحديث"
                            AppLanguage.EN -> "Update"
                            AppLanguage.FA -> "به‌روزرسانی"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            SettingsItemDivider()
            val weatherStrings = remember(lang) { LocalizedStrings.settings(lang) }
            Text(
                text = weatherStrings.weatherQuickCitiesLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            val presetCities = listOf("Baghdad", "Riyadh", "Dubai", "Cairo", "Tehran", "Muscat")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presetCities.forEach { preset ->
                    CockpitModeTile(
                        title = preset,
                        selected = settings.weatherCityLabel.equals(preset, ignoreCase = true),
                        onClick = {
                            city = preset
                            onUpdateSettings { it.copy(weatherCityLabel = preset) }
                            onRefreshWeather()
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun NavAppsSteeringSection(
    settings: LauncherSettings,
    navApps: List<AppInfo>,
    steeringMappings: List<SteeringMappingEntity>,
    lastHardKeyCode: Int?,
    hasOverlayPermission: Boolean,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onSetFloatingReturn: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onEmergencyExit: () -> Unit,
    onUpdateSteeringMapping: (Int, String, SteeringButtonAction) -> Unit,
    onResetSteeringMappings: () -> Unit
) {
    val lang = settings.language
    val primary = MaterialTheme.colorScheme.primary

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Steering Wheel Key Capture & Mapping (top for instant pressed-key visibility)
        SettingsSectionBlock(
            title = strings.settingsSteering,
            badge = lastHardKeyCode?.let { "#$it" },
            icon = Icons.Filled.DirectionsCar,
            headerTrailing = {
                CockpitContrastOutlinedButton(
                    text = when (lang) {
                        AppLanguage.AR -> "استعادة الافتراضي"
                        AppLanguage.EN -> "Reset Defaults"
                        AppLanguage.FA -> "پیش‌فرض"
                    },
                    onClick = onResetSteeringMappings
                )
            }
        ) {
            Text(
                text = when (lang) {
                    AppLanguage.AR -> "آخر زر مضغوط من المقود: ${lastHardKeyCode?.toString() ?: "بانتظار الضغط"}"
                    AppLanguage.EN -> "Last Steering Button Code: ${lastHardKeyCode?.toString() ?: "Waiting press"}"
                    AppLanguage.FA -> "آخرین کد کلید فرمان: ${lastHardKeyCode?.toString() ?: "در انتظار لمس"}"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = primary
            )

            if (lastHardKeyCode != null) {
                val existing = steeringMappings.firstOrNull { it.mcuCode == lastHardKeyCode }
                val currentLastAction = remember(existing?.actionName) {
                    existing?.let { runCatching { SteeringButtonAction.valueOf(it.actionName) }.getOrNull() }
                        ?: SteeringButtonAction.NONE
                }
                val labelName = existing?.defaultName ?: when (lang) {
                    AppLanguage.AR -> "زر مقود مخصص ($lastHardKeyCode)"
                    AppLanguage.EN -> "Custom Key ($lastHardKeyCode)"
                    AppLanguage.FA -> "کلید سفارشی ($lastHardKeyCode)"
                }
                var assignExpanded by remember(lastHardKeyCode) { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(primary.copy(alpha = 0.16f))
                        .border(1.5.dp, primary.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "تخصيص الزر المضغوط (#$lastHardKeyCode)"
                            AppLanguage.EN -> "Assign Pressed Key (#$lastHardKeyCode)"
                            AppLanguage.FA -> "تخصیص کلید فشرده‌شده (#$lastHardKeyCode)"
                        },
                        fontWeight = FontWeight.Bold,
                        color = primary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box {
                        Button(
                            onClick = { assignExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("steering_assign_last_key_btn")
                        ) {
                            Text(steeringActionLabel(currentLastAction, lang))
                        }
                        DropdownMenu(expanded = assignExpanded, onDismissRequest = { assignExpanded = false }) {
                            SteeringButtonAction.entries.forEach { action ->
                                DropdownMenuItem(
                                    modifier = Modifier.testTag("steering_assign_action_${action.name}"),
                                    text = { Text(steeringActionLabel(action, lang)) },
                                    onClick = {
                                        onUpdateSteeringMapping(lastHardKeyCode, labelName, action)
                                        assignExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            steeringMappings.forEach { m ->
                var expanded by remember(m.mcuCode) { mutableStateOf(false) }
                val currentAction = remember(m.actionName) {
                    runCatching { SteeringButtonAction.valueOf(m.actionName) }.getOrDefault(SteeringButtonAction.NONE)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(11.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = m.defaultName,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box {
                        CockpitContrastOutlinedButton(
                            text = steeringActionLabel(currentAction, lang),
                            onClick = { expanded = true }
                        )
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            SteeringButtonAction.entries.forEach { action ->
                                DropdownMenuItem(
                                    text = { Text(steeringActionLabel(action, lang)) },
                                    onClick = {
                                        onUpdateSteeringMapping(m.mcuCode, m.defaultName, action)
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Preferred Navigation App
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "تطبيق الملاحة المعتمد"
                AppLanguage.EN -> "Preferred Navigation App"
                AppLanguage.FA -> "برنامه مسیریابی پیش‌فرض"
            },
            icon = Icons.Filled.Navigation
        ) {
            if (navApps.isEmpty()) {
                Text(
                    text = strings.toastNoNavApp,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                navApps.chunked(2).forEach { rowApps ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowApps.forEach { app ->
                            CockpitModeTile(
                                title = app.label,
                                subtitle = app.packageName,
                                selected = settings.preferredNavPackage == app.packageName,
                                onClick = { onUpdateSettings { it.copy(preferredNavPackage = app.packageName) } },
                                icon = Icons.Filled.Explore,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowApps.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // 3. Smart Floating Return & Overlay Permission
        SettingsSectionBlock(
            title = strings.floatingReturnLabel,
            badge = if (hasOverlayPermission) strings.permissionGranted else strings.permissionMissing,
            icon = Icons.Filled.Layers,
            accentColor = if (hasOverlayPermission) primary else CockpitColors.StatusWarning
        ) {
            CockpitSwitchRow(
                label = strings.floatingReturnLabel,
                subtitle = strings.floatingReturnHint,
                checked = settings.floatingReturnEnabled,
                onCheckedChange = onSetFloatingReturn
            )
            if (!hasOverlayPermission) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(CockpitColors.StatusWarning.copy(alpha = 0.16f))
                        .border(1.dp, CockpitColors.StatusWarning.copy(alpha = 0.5f), RoundedCornerShape(11.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.overlayPermissionNeeded,
                        style = MaterialTheme.typography.bodySmall,
                        color = CockpitColors.StatusWarning,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    CockpitContrastOutlinedButton(
                        text = strings.grantPermission,
                        onClick = onRequestOverlayPermission,
                        tintColor = CockpitColors.StatusWarning
                    )
                }
            }
        }

        // 4. Experimental Integrations & Factory UI Exit
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "تكاملات تجريبية وواجهة المصنع"
                AppLanguage.EN -> "Experimental Hooks & Factory UI"
                AppLanguage.FA -> "قابلیت‌های آزمایشی و رابط کارخانه"
            },
            icon = Icons.Filled.Build
        ) {
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "التحكم في صوت A2DP (تجريبي)"
                    AppLanguage.EN -> "Experimental BT A2DP Acquire"
                    AppLanguage.FA -> "اتصال آزمایشی A2DP"
                },
                checked = settings.experimentalBtAcquireEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(experimentalBtAcquireEnabled = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "موجة AM وبحث التردد (تجريبي)"
                    AppLanguage.EN -> "Experimental AM / Radio Scan"
                    AppLanguage.FA -> "رادیو AM و اسکن آزمایشی"
                },
                checked = settings.experimentalAmRdsEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(experimentalAmRdsEnabled = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "الرد والإنهاء التجريبي للمكالمات"
                    AppLanguage.EN -> "Experimental BT Call Hook"
                    AppLanguage.FA -> "پاسخ تماس آزمایشی"
                },
                checked = settings.experimentalCallControlEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(experimentalCallControlEnabled = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تنبيه نسيان الريموت (تجريبي)"
                    AppLanguage.EN -> "Experimental Remote-Key Alert"
                    AppLanguage.FA -> "هشدار جا ماندن ریموت (آزمایشی)"
                },
                checked = settings.experimentalRemoteKeyAlertEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(experimentalRemoteKeyAlertEnabled = v) } }
            )

            SettingsItemDivider()
            Button(
                onClick = onEmergencyExit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CockpitColors.StatusWarning,
                    contentColor = Color(0xFF1F1600)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_emergency_exit_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${strings.emergencyExitTitle} — ${strings.emergencyExitDesc}",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun VehicleSystemSection(
    settings: LauncherSettings,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onClearTrips: () -> Unit,
    onClearAlerts: () -> Unit,
    onResetSettings: () -> Unit,
    onExportSettingsBackup: () -> Unit,
    onImportSettingsBackup: () -> Unit
) {
    val lang = settings.language
    val resetStrings = remember(lang) { LocalizedStrings.settings(lang) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showImportConfirm by remember { mutableStateOf(false) }

    if (showImportConfirm) {
        AlertDialog(
            onDismissRequest = { showImportConfirm = false },
            title = {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "استعادة إعدادات اللانشر؟"
                        AppLanguage.EN -> "Restore launcher settings?"
                        AppLanguage.FA -> "بازیابی تنظیمات لانچر؟"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "سيتم استبدال إعدادات اللانشر الحالية بالإعدادات الموجودة في الملف. لن يتم حذف سجل الرحلات أو الوقود أو الصيانة."
                        AppLanguage.EN -> "Current launcher settings will be replaced. Trips, fuel logs and maintenance records will not be changed."
                        AppLanguage.FA -> "تنظیمات فعلی جایگزین می‌شود؛ سوابق سفر، سوخت و سرویس حذف نمی‌شوند."
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    showImportConfirm = false
                    onImportSettingsBackup()
                }) {
                    Text(strings.confirm)
                }
            },
            dismissButton = {
                CockpitContrastOutlinedButton(
                    text = strings.cancel,
                    onClick = { showImportConfirm = false }
                )
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(resetStrings.confirmResetTitle, fontWeight = FontWeight.Bold) },
            text = { Text(resetStrings.confirmResetBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetSettings()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CockpitColors.StatusCritical)
                ) {
                    Text(strings.confirm, color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                CockpitContrastOutlinedButton(
                    text = strings.cancel,
                    onClick = { showResetConfirm = false }
                )
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Odometer Source
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "مصدر قراءة عداد المسافات"
                AppLanguage.EN -> "Odometer Source Preference"
                AppLanguage.FA -> "منبع کیلومترشمار"
            },
            icon = Icons.Filled.Speed
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OdometerPreference.entries.forEach { pref ->
                    CockpitModeTile(
                        title = odometerPrefLabel(pref, lang),
                        selected = settings.odometerPreference == pref,
                        onClick = { onUpdateSettings { it.copy(odometerPreference = pref) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2. Privacy & Diagnostics
        SettingsSectionBlock(
            title = strings.settingsDiagnostics,
            icon = Icons.Filled.Security
        ) {
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "حفظ إحداثيات GPS للرحلات محلياً"
                    AppLanguage.EN -> "Save GPS Coordinates in Local Trips"
                    AppLanguage.FA -> "ذخیره مختصات GPS در تاریخچه سفر"
                },
                checked = settings.saveGpsTripLocations,
                onCheckedChange = { v -> onUpdateSettings { it.copy(saveGpsTripLocations = v) } }
            )
            CockpitSwitchRow(
                label = strings.diagLoggingEnabled,
                checked = settings.diagnosticFileLoggingEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(diagnosticFileLoggingEnabled = v) } }
            )
        }

        // 3. Settings backup and restore
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "النسخ الاحتياطي للإعدادات"
                AppLanguage.EN -> "Settings Backup"
                AppLanguage.FA -> "پشتیبان‌گیری تنظیمات"
            },
            subtitle = when (lang) {
                AppLanguage.AR -> "تصدير إعدادات المظهر واللوحة والتنبيهات والوسائط واستعادتها لاحقاً."
                AppLanguage.EN -> "Export and restore appearance, dashboard, alerts and media preferences."
                AppLanguage.FA -> "ذخیره و بازیابی تنظیمات ظاهر، داشبورد، هشدارها و رسانه."
            },
            icon = Icons.Filled.Cloud
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CockpitContrastOutlinedButton(
                    text = when (lang) {
                        AppLanguage.AR -> "تصدير نسخة"
                        AppLanguage.EN -> "Export backup"
                        AppLanguage.FA -> "خروجی پشتیبان"
                    },
                    icon = Icons.Filled.Cloud,
                    onClick = onExportSettingsBackup,
                    modifier = Modifier.weight(1f)
                )
                CockpitContrastOutlinedButton(
                    text = when (lang) {
                        AppLanguage.AR -> "استيراد نسخة"
                        AppLanguage.EN -> "Import backup"
                        AppLanguage.FA -> "بازیابی پشتیبان"
                    },
                    icon = Icons.Filled.Cloud,
                    onClick = { showImportConfirm = true },
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = when (lang) {
                    AppLanguage.AR -> "يُحفظ الملف بصيغة JSON ويمكن وضعه على USB أو الهاتف. النسخة تشمل الإعدادات فقط، ولا تتضمن بيانات الرحلات أو الوقود أو الصيانة."
                    AppLanguage.EN -> "A portable JSON file can be saved to USB or a phone. It contains settings only, not trip, fuel or maintenance records."
                    AppLanguage.FA -> "فایل JSON قابل ذخیره روی USB یا تلفن است و فقط تنظیمات را شامل می‌شود."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 4. Cleanup & Safe Reset
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "إدارة البيانات وإعادة الضبط"
                AppLanguage.EN -> "Data Cleanup & Reset"
                AppLanguage.FA -> "مدیریت داده‌ها و بازنشانی"
            },
            icon = Icons.Filled.RestartAlt,
            accentColor = CockpitColors.StatusCritical
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CockpitContrastOutlinedButton(
                    text = strings.clearHistoryBtn,
                    icon = Icons.Filled.DeleteOutline,
                    onClick = onClearTrips,
                    modifier = Modifier.weight(1f)
                )
                CockpitContrastOutlinedButton(
                    text = when (lang) {
                        AppLanguage.AR -> "مسح التنبيهات"
                        AppLanguage.EN -> "Clear Alerts"
                        AppLanguage.FA -> "پاک‌کردن هشدارها"
                    },
                    icon = Icons.Filled.DeleteOutline,
                    onClick = onClearAlerts,
                    modifier = Modifier.weight(1f)
                )
            }
            SettingsItemDivider()
            Button(
                onClick = { showResetConfirm = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CockpitColors.StatusCritical,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_reset_trigger_btn")
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.resetSettings, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun numeralStyleLabel(n: NumeralStyle, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (n) {
        NumeralStyle.WESTERN -> "أرقام إنجليزية (123)"
        NumeralStyle.ARABIC_INDIC -> "أرقام عربية (١٢٣)"
    }
    AppLanguage.EN -> when (n) {
        NumeralStyle.WESTERN -> "Western (123)"
        NumeralStyle.ARABIC_INDIC -> "Arabic Indic (١٢٣)"
    }
    AppLanguage.FA -> when (n) {
        NumeralStyle.WESTERN -> "اعداد غربی (123)"
        NumeralStyle.ARABIC_INDIC -> "اعداد فارسی/عربی"
    }
}

private fun calendarLabel(c: CalendarType, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (c) {
        CalendarType.GREGORIAN -> "ميلادي"
        CalendarType.SOLAR_HIJRI -> "هجري شمسي"
        CalendarType.HIJRI -> "هجري قمري"
    }
    AppLanguage.EN -> when (c) {
        CalendarType.GREGORIAN -> "Gregorian"
        CalendarType.SOLAR_HIJRI -> "Solar Hijri"
        CalendarType.HIJRI -> "Hijri"
    }
    AppLanguage.FA -> when (c) {
        CalendarType.GREGORIAN -> "میلادی"
        CalendarType.SOLAR_HIJRI -> "هجری شمسی"
        CalendarType.HIJRI -> "هجری قمری"
    }
}

private fun speedUnitLabel(u: SpeedUnit, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> if (u == SpeedUnit.KMH) "كم/س" else "ميل/س"
    AppLanguage.EN -> if (u == SpeedUnit.KMH) "km/h" else "mph"
    AppLanguage.FA -> if (u == SpeedUnit.KMH) "کم/س" else "مایل/س"
}

private fun pressureUnitLabel(p: PressureUnit, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> if (p == PressureUnit.BAR) "بار" else "رطل (PSI)"
    AppLanguage.EN -> if (p == PressureUnit.BAR) "Bar" else "PSI"
    AppLanguage.FA -> if (p == PressureUnit.BAR) "بار" else "PSI"
}

private fun steeringActionLabel(a: SteeringButtonAction, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (a) {
        SteeringButtonAction.NONE -> "دون إجراء"
        SteeringButtonAction.VOLUME_UP -> "رفع الصوت"
        SteeringButtonAction.VOLUME_DOWN -> "خفض الصوت"
        SteeringButtonAction.MUTE -> "كتم الصوت"
        SteeringButtonAction.MEDIA_NEXT -> "المقطع التالي"
        SteeringButtonAction.MEDIA_PREVIOUS -> "المقطع السابق"
        SteeringButtonAction.MEDIA_PLAY_PAUSE -> "تشغيل / إيقاف مؤقت"
        SteeringButtonAction.HOME -> "العودة للرئيسية"
        SteeringButtonAction.BACK -> "رجوع"
        SteeringButtonAction.OPEN_MUSIC -> "فتح الموسيقى"
        SteeringButtonAction.OPEN_RADIO -> "فتح الراديو"
        SteeringButtonAction.OPEN_NAVIGATION -> "فتح الملاحة"
        SteeringButtonAction.OPEN_APP_DRAWER -> "قائمة التطبيقات"
        SteeringButtonAction.SWITCH_LAYOUT -> "تبديل تخطيط الشاشة"
    }
    AppLanguage.EN -> a.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
    AppLanguage.FA -> when (a) {
        SteeringButtonAction.NONE -> "بدون عملکرد"
        SteeringButtonAction.VOLUME_UP -> "افزایش صدا"
        SteeringButtonAction.VOLUME_DOWN -> "کاهش صدا"
        SteeringButtonAction.MUTE -> "بی‌صدا"
        SteeringButtonAction.MEDIA_NEXT -> "آهنگ بعدی"
        SteeringButtonAction.MEDIA_PREVIOUS -> "آهنگ قبلی"
        SteeringButtonAction.MEDIA_PLAY_PAUSE -> "پخش / توقف"
        SteeringButtonAction.HOME -> "صفحه اصلی"
        SteeringButtonAction.BACK -> "بازگشت"
        SteeringButtonAction.OPEN_MUSIC -> "باز کردن موزیک"
        SteeringButtonAction.OPEN_RADIO -> "باز کردن رادیو"
        SteeringButtonAction.OPEN_NAVIGATION -> "باز کردن مسیریابی"
        SteeringButtonAction.OPEN_APP_DRAWER -> "لیست برنامه‌ها"
        SteeringButtonAction.SWITCH_LAYOUT -> "تغییر چیدمان"
    }
}

private fun odometerPrefLabel(p: OdometerPreference, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (p) {
        OdometerPreference.AUTO_ICM_FIRST -> "تلقائي (لوحة العدادات أولاً)"
        OdometerPreference.ICM_ONLY -> "لوحة العدادات فقط"
        OdometerPreference.BCM_ONLY -> "وحدة الهيكل فقط"
    }
    AppLanguage.EN -> when (p) {
        OdometerPreference.AUTO_ICM_FIRST -> "Auto (Cluster First)"
        OdometerPreference.ICM_ONLY -> "Cluster Only"
        OdometerPreference.BCM_ONLY -> "Body Module Only"
    }
    AppLanguage.FA -> when (p) {
        OdometerPreference.AUTO_ICM_FIRST -> "خودکار (کیلومتر اول)"
        OdometerPreference.ICM_ONLY -> "فقط پشت آمپر"
        OdometerPreference.BCM_ONLY -> "فقط واحد بدنه"
    }
}
