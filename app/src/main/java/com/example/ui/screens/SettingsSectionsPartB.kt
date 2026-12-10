package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.CalendarType
import com.example.model.LauncherSettings
import com.example.model.NumeralStyle
import com.example.model.OdometerPreference
import com.example.model.PressureUnit
import com.example.model.SpeedUnit
import com.example.ui.components.CockpitContrastOutlinedButton
import com.example.ui.components.CockpitModeTile
import com.example.ui.components.CockpitSwitchRow
import com.example.ui.components.SettingsItemDivider
import com.example.ui.components.SettingsSectionBlock
import com.example.ui.strings.CockpitStrings
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.CockpitColors

@Composable
internal fun LanguageUnitsSection(
    settings: LauncherSettings,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit
) {
    val lang = settings.language

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Language
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "لغة النظام والواجهة"
                AppLanguage.EN -> "Interface Language"
                AppLanguage.FA -> "زبان رابط کاربری"
            },
            icon = Icons.Filled.Language,
            sectionKey = "language-interface",
            initiallyExpanded = true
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
            icon = Icons.Filled.CalendarMonth,
            sectionKey = "language-time"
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
            icon = Icons.Filled.Straighten,
            sectionKey = "language-units"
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


    }
}

@Composable
internal fun NavigationAppsSection(
    settings: LauncherSettings,
    navApps: List<AppInfo>,
    hasOverlayPermission: Boolean,
    hasAccessibilityServiceEnabled: Boolean,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onSetFloatingReturn: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
    val lang = settings.language
    val primary = MaterialTheme.colorScheme.primary

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Preferred Navigation App
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "تطبيق الملاحة المعتمد"
                AppLanguage.EN -> "Preferred Navigation App"
                AppLanguage.FA -> "برنامه مسیریابی پیش‌فرض"
            },
            icon = Icons.Filled.Navigation,
            sectionKey = "navigation-app",
            initiallyExpanded = true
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

        // 2. Smart Floating Return & Overlay Permission
        SettingsSectionBlock(
            title = strings.floatingReturnLabel,
            badge = if (hasOverlayPermission) strings.permissionGranted else strings.permissionMissing,
            icon = Icons.Filled.Layers,
            accentColor = if (hasOverlayPermission) primary else CockpitColors.StatusWarning,
            sectionKey = "navigation-floating-return"
        ) {
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تفعيل الزر"
                    AppLanguage.EN -> "Enable button"
                    AppLanguage.FA -> "فعال‌سازی دکمه"
                },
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

            if (settings.floatingReturnEnabled) {
                SettingsItemDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            (if (hasAccessibilityServiceEnabled) CockpitColors.StatusGood else CockpitColors.StatusWarning)
                                .copy(alpha = 0.12f)
                        )
                        .border(
                            1.dp,
                            (if (hasAccessibilityServiceEnabled) CockpitColors.StatusGood else CockpitColors.StatusWarning)
                                .copy(alpha = 0.42f),
                            RoundedCornerShape(11.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = if (hasAccessibilityServiceEnabled) CockpitColors.StatusGood else CockpitColors.StatusWarning,
                        modifier = Modifier.size(19.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> if (hasAccessibilityServiceEnabled) "خدمة الرجوع مفعّلة" else "يلزم تفعيل خدمة الرجوع"
                                AppLanguage.EN -> if (hasAccessibilityServiceEnabled) "Back service enabled" else "Back service required"
                                AppLanguage.FA -> if (hasAccessibilityServiceEnabled) "سرویس بازگشت فعال است" else "فعال‌سازی سرویس بازگشت لازم است"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasAccessibilityServiceEnabled) CockpitColors.StatusGood else CockpitColors.StatusWarning
                        )
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "تُستخدم خدمة إمكانية الوصول لتنفيذ الرجوع داخل التطبيقات."
                                AppLanguage.EN -> "Accessibility is used to send Back inside other apps."
                                AppLanguage.FA -> "برای اجرای بازگشت در برنامه‌های دیگر از دسترس‌پذیری استفاده می‌شود."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!hasAccessibilityServiceEnabled) {
                        CockpitContrastOutlinedButton(
                            text = when (lang) {
                                AppLanguage.AR -> "تفعيل"
                                AppLanguage.EN -> "Enable"
                                AppLanguage.FA -> "فعال‌سازی"
                            },
                            onClick = onOpenAccessibilitySettings,
                            tintColor = CockpitColors.StatusWarning
                        )
                    }
                }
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
    onEmergencyExit: () -> Unit,
    onExportSettingsBackup: () -> Unit,
    onImportSettingsBackup: () -> Unit
) {
    val lang = settings.language
    val resetStrings = remember(lang) { LocalizedStrings.settings(lang) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showImportConfirm by remember { mutableStateOf(false) }
    var showClearTripsConfirm by remember { mutableStateOf(false) }
    var showClearAlertsConfirm by remember { mutableStateOf(false) }
    var showFactoryExitConfirm by remember { mutableStateOf(false) }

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
                        AppLanguage.AR -> "ستُستبدل إعدادات اللانشر بمحتوى الملف. لن تُحذف سجلات الرحلات أو الوقود أو الصيانة."
                        AppLanguage.EN -> "Current settings will be replaced. Trip, fuel and maintenance records stay unchanged."
                        AppLanguage.FA -> "تنظیمات فعلی جایگزین می‌شود؛ سوابق سفر، سوخت و سرویس حفظ می‌شوند."
                    },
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
            text = {
                Text(
                    resetStrings.confirmResetBody
                )
            },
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

    if (showClearTripsConfirm) {
        AlertDialog(
            onDismissRequest = { showClearTripsConfirm = false },
            title = {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "مسح سجل الرحلات؟"
                        AppLanguage.EN -> "Clear trip history?"
                        AppLanguage.FA -> "پاک‌کردن سوابق سفر؟"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "سيُحذف سجل الرحلات المحفوظ وتُصفّر بيانات الرحلة الحالية. لن تُحذف سجلات الوقود أو الصيانة."
                        AppLanguage.EN -> "Saved trip history will be deleted and the current trip will be reset. Fuel and maintenance records will remain."
                        AppLanguage.FA -> "سوابق سفر ذخیره‌شده حذف و سفر جاری بازنشانی می‌شود؛ سوابق سوخت و سرویس حفظ می‌شوند."
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    showClearTripsConfirm = false
                    onClearTrips()
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                CockpitContrastOutlinedButton(text = strings.cancel, onClick = { showClearTripsConfirm = false })
            }
        )
    }

    if (showClearAlertsConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAlertsConfirm = false },
            title = {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "مسح أرشيف التنبيهات؟"
                        AppLanguage.EN -> "Clear alert archive?"
                        AppLanguage.FA -> "پاک‌کردن بایگانی هشدارها؟"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "سيُحذف أرشيف التنبيهات السابقة فقط. ستبقى التنبيهات النشطة دون تغيير."
                        AppLanguage.EN -> "Only the archived alert history will be deleted. Active alerts will remain unchanged."
                        AppLanguage.FA -> "فقط بایگانی هشدارهای قبلی حذف می‌شود؛ هشدارهای فعال بدون تغییر می‌مانند."
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    showClearAlertsConfirm = false
                    onClearAlerts()
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                CockpitContrastOutlinedButton(text = strings.cancel, onClick = { showClearAlertsConfirm = false })
            }
        )
    }

    if (showFactoryExitConfirm) {
        AlertDialog(
            onDismissRequest = { showFactoryExitConfirm = false },
            title = { Text(strings.emergencyExitTitle, fontWeight = FontWeight.Bold) },
            text = { Text(strings.factoryExitConfirmBody) },
            confirmButton = {
                Button(onClick = {
                    showFactoryExitConfirm = false
                    onEmergencyExit()
                }) { Text(strings.factoryExitConfirmOk) }
            },
            dismissButton = {
                CockpitContrastOutlinedButton(text = strings.cancel, onClick = { showFactoryExitConfirm = false })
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
            icon = Icons.Filled.Speed,
            sectionKey = "vehicle-odometer",
            initiallyExpanded = true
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

        // 2. Privacy & trip location retention
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "الخصوصية ومواقع الرحلات"
                AppLanguage.EN -> "Privacy & Trip Locations"
                AppLanguage.FA -> "حریم خصوصی و موقعیت سفر"
            },
            icon = Icons.Filled.LocationOn,
            sectionKey = "vehicle-privacy"
        ) {
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "حفظ مواقع الرحلات (GPS)"
                    AppLanguage.EN -> "Save trip GPS locations"
                    AppLanguage.FA -> "ذخیره موقعیت GPS سفر"
                },
                subtitle = when (lang) {
                    AppLanguage.AR -> "عطّل الخيار لمنع حفظ إحداثيات الرحلات."
                    AppLanguage.EN -> "Turn this off to prevent trip coordinates from being stored."
                    AppLanguage.FA -> "برای جلوگیری از ذخیره مختصات سفر، این گزینه را خاموش کنید."
                },
                checked = settings.saveGpsTripLocations,
                onCheckedChange = { v -> onUpdateSettings { it.copy(saveGpsTripLocations = v) } }
            )
        }

        // 3. Diagnostic log configuration
        SettingsSectionBlock(
            title = strings.settingsDiagnostics,
            icon = Icons.Filled.Security,
            sectionKey = "vehicle-diagnostics"
        ) {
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
                AppLanguage.AR -> "تصدير إعدادات المظهر واللوحة والتنبيهات والوسائط."
                AppLanguage.EN -> "Export appearance, dashboard, alert and media settings."
                AppLanguage.FA -> "ذخیره و بازیابی تنظیمات ظاهر، داشبورد و هشدارها."
            },
            icon = Icons.Filled.Cloud,
            sectionKey = "vehicle-backup"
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
                    AppLanguage.AR -> "ملف JSON للإعدادات فقط. احفظه على USB أو الهاتف؛ لا يشمل بيانات الرحلات أو الوقود أو الصيانة."
                    AppLanguage.EN -> "A JSON file for settings only. Save it to USB or a phone; it excludes trip, fuel and maintenance records."
                    AppLanguage.FA -> "فایل JSON فقط شامل تنظیمات است؛ آن را روی USB یا تلفن ذخیره کنید."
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
            accentColor = CockpitColors.StatusCritical,
            sectionKey = "vehicle-data"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CockpitContrastOutlinedButton(
                    text = strings.clearHistoryBtn,
                    icon = Icons.Filled.DeleteOutline,
                    onClick = { showClearTripsConfirm = true },
                    modifier = Modifier.weight(1f).testTag("settings_clear_trips_btn")
                )
                CockpitContrastOutlinedButton(
                    text = when (lang) {
                        AppLanguage.AR -> "مسح التنبيهات"
                        AppLanguage.EN -> "Clear Alerts"
                        AppLanguage.FA -> "پاک‌کردن هشدارها"
                    },
                    icon = Icons.Filled.DeleteOutline,
                    onClick = { showClearAlertsConfirm = true },
                    modifier = Modifier.weight(1f).testTag("settings_clear_alerts_btn")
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

        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "إجراءات النظام المتقدمة"
                AppLanguage.EN -> "Advanced System Actions"
                AppLanguage.FA -> "اقدامات پیشرفته سیستم"
            },
            icon = Icons.AutoMirrored.Filled.ExitToApp,
            accentColor = CockpitColors.StatusWarning,
            sectionKey = "vehicle-advanced"
        ) {
            Button(
                onClick = { showFactoryExitConfirm = true },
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
                Text(strings.emergencyExitTitle, fontWeight = FontWeight.Bold)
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
