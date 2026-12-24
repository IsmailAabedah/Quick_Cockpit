package com.example.ui.screens

import com.example.ui.touch.rememberTouchFeedbackInteractionSource

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Apps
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
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import com.example.model.AppInfo
import com.example.model.AppDrawerStartTab
import com.example.model.AppLanguage
import com.example.model.CalendarType
import com.example.model.LauncherSettings
import com.example.model.NumeralStyle
import com.example.model.OdometerPreference
import com.example.model.PressureUnit
import com.example.model.SpeedUnit
import com.example.ui.components.CockpitContrastOutlinedButton
import com.example.ui.components.CockpitImeAwareDialog
import com.example.ui.components.CockpitModeTile
import com.example.ui.components.CockpitSwitchRow
import com.example.ui.components.SettingsItemDivider
import com.example.ui.components.SettingsSectionBlock
import com.example.ui.strings.CockpitStrings
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.LocalCockpitSemanticColors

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
    hasAccessibilityServiceConnected: Boolean,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onSetFloatingReturn: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
    val semantic = LocalCockpitSemanticColors.current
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

        // 2. Apps drawer default page
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "الصفحة الافتراضية للتطبيقات"
                AppLanguage.EN -> "Default Apps Page"
                AppLanguage.FA -> "صفحه پیش‌فرض برنامه‌ها"
            },
            subtitle = when (lang) {
                AppLanguage.AR -> "اختر ما يظهر عند فتح صفحة التطبيقات."
                AppLanguage.EN -> "Choose which view opens when you enter the apps page."
                AppLanguage.FA -> "مشخص کنید هنگام ورود به صفحه برنامه‌ها کدام نما باز شود."
            },
            icon = Icons.Filled.Apps,
            sectionKey = "apps-drawer"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppDrawerStartTab.entries.forEach { startTab ->
                    val title = when (startTab) {
                        AppDrawerStartTab.ALL -> when (lang) {
                            AppLanguage.AR -> "الكل"
                            AppLanguage.EN -> "All"
                            AppLanguage.FA -> "همه"
                        }
                        AppDrawerStartTab.FAVORITES -> when (lang) {
                            AppLanguage.AR -> "المفضلة"
                            AppLanguage.EN -> "Favorites"
                            AppLanguage.FA -> "علاقه‌مندی‌ها"
                        }
                    }
                    CockpitModeTile(
                        title = title,
                        selected = settings.appDrawerStartTab == startTab,
                        onClick = { onUpdateSettings { it.copy(appDrawerStartTab = startTab) } },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_app_drawer_default_${startTab.name.lowercase()}")
                    )
                }
            }
        }

        // 3. Smart Floating Return & Overlay Permission
        SettingsSectionBlock(
            title = strings.floatingReturnLabel,
            badge = if (hasOverlayPermission) strings.permissionGranted else strings.permissionMissing,
            icon = Icons.Filled.Layers,
            accentColor = if (hasOverlayPermission) primary else semantic.warning,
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
                        .clip(MaterialTheme.shapes.small)
                        .background(semantic.warning.copy(alpha = 0.16f))
                        .border(1.dp, semantic.warning.copy(alpha = 0.5f), MaterialTheme.shapes.small)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.overlayPermissionNeeded,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.warning,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    CockpitContrastOutlinedButton(
                        text = strings.grantPermission,
                        onClick = onRequestOverlayPermission,
                        tintColor = semantic.warning
                    )
                }
            }

            if (settings.floatingReturnEnabled) {
                SettingsItemDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(
                            (if (hasAccessibilityServiceConnected) semantic.good else semantic.warning)
                                .copy(alpha = 0.12f)
                        )
                        .border(
                            1.dp,
                            (if (hasAccessibilityServiceConnected) semantic.good else semantic.warning)
                                .copy(alpha = 0.42f),
                            MaterialTheme.shapes.small
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = if (hasAccessibilityServiceConnected) semantic.good else semantic.warning,
                        modifier = Modifier.size(19.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> if (hasAccessibilityServiceConnected) "خدمة الرجوع متصلة" else "خدمة الرجوع غير متصلة"
                                AppLanguage.EN -> if (hasAccessibilityServiceConnected) "Back service connected" else "Back service not connected"
                                AppLanguage.FA -> if (hasAccessibilityServiceConnected) "سرویس بازگشت متصل است" else "سرویس بازگشت متصل نیست"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasAccessibilityServiceConnected) semantic.good else semantic.warning
                        )
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "لن يعمل الرجوع إلا عندما تكون خدمة إمكانية الوصول متصلة فعليًا."
                                AppLanguage.EN -> "Back works only while the Accessibility service is actively connected."
                                AppLanguage.FA -> "بازگشت فقط هنگام اتصال فعال سرویس دسترس‌پذیری کار می‌کند."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!hasAccessibilityServiceConnected) {
                        CockpitContrastOutlinedButton(
                            text = when (lang) {
                                AppLanguage.AR -> "تفعيل"
                                AppLanguage.EN -> "Enable"
                                AppLanguage.FA -> "فعال‌سازی"
                            },
                            onClick = onOpenAccessibilitySettings,
                            tintColor = semantic.warning
                        )
                    }
                }
            }
        }

    }

}

internal enum class SettingsSystemConfirmation {
    RESET_SETTINGS,
    CLEAR_TRIP_HISTORY,
    CLEAR_ALERT_ARCHIVE
}

@Composable
private fun SettingsConfirmationActions(
    confirmText: String,
    cancelText: String,
    confirmTestTag: String,
    cancelTestTag: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    confirmButtonColors: ButtonColors = ButtonDefaults.buttonColors(),
    confirmFontWeight: FontWeight = FontWeight.SemiBold
) {
    // Keep both button surfaces in one row with a deliberate, measurable gap.
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onConfirm,
            modifier = Modifier.testTag(confirmTestTag),
            colors = confirmButtonColors,
            interactionSource = rememberTouchFeedbackInteractionSource()
        ) {
            Text(confirmText, fontWeight = confirmFontWeight)
        }
        CockpitContrastOutlinedButton(
            text = cancelText,
            onClick = onCancel,
            modifier = Modifier.testTag(cancelTestTag)
        )
    }
}

/**
 * A single confirmation host for the destructive Settings actions.
 *
 * This dialog is rendered by CockpitModalOverlayHost inside the Activity window rather than
 * opening a separate Android Dialog window. Its direction is explicitly tied to the selected
 * interface language, so the first rendered frame is RTL for Arabic/Persian and LTR for English.
 */
@Composable
internal fun SettingsSystemConfirmationDialog(
    confirmation: SettingsSystemConfirmation?,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onDismiss: () -> Unit,
    onConfirm: (SettingsSystemConfirmation) -> Unit
) {
    if (confirmation == null) return

    val semantic = LocalCockpitSemanticColors.current
    val lang = settings.language
    val resetStrings = remember(lang) { LocalizedStrings.settings(lang) }
    val dialogDirection = if (lang == AppLanguage.EN) LayoutDirection.Ltr else LayoutDirection.Rtl

    val titleText = when (confirmation) {
        SettingsSystemConfirmation.RESET_SETTINGS -> resetStrings.confirmResetTitle
        SettingsSystemConfirmation.CLEAR_TRIP_HISTORY -> when (lang) {
            AppLanguage.AR -> "مسح سجل الرحلات؟"
            AppLanguage.EN -> "Clear trip history?"
            AppLanguage.FA -> "پاک‌کردن سوابق سفر؟"
        }
        SettingsSystemConfirmation.CLEAR_ALERT_ARCHIVE -> when (lang) {
            AppLanguage.AR -> "مسح أرشيف التنبيهات؟"
            AppLanguage.EN -> "Clear alert archive?"
            AppLanguage.FA -> "پاک‌کردن بایگانی هشدارها؟"
        }
    }
    val bodyText = when (confirmation) {
        SettingsSystemConfirmation.RESET_SETTINGS -> resetStrings.confirmResetBody
        SettingsSystemConfirmation.CLEAR_TRIP_HISTORY -> when (lang) {
            AppLanguage.AR -> "سيُحذف سجل الرحلات المحفوظ وتُصفّر بيانات الرحلة الحالية. لن تُحذف سجلات الوقود أو الصيانة."
            AppLanguage.EN -> "Saved trip history will be deleted and the current trip will be reset. Fuel and maintenance records will remain."
            AppLanguage.FA -> "سوابق سفر ذخیره‌شده حذف و سفر جاری بازنشانی می‌شود؛ سوابق سوخت و سرویس حفظ می‌شوند."
        }
        SettingsSystemConfirmation.CLEAR_ALERT_ARCHIVE -> when (lang) {
            AppLanguage.AR -> "سيُحذف أرشيف التنبيهات السابقة فقط. ستبقى التنبيهات النشطة دون تغيير."
            AppLanguage.EN -> "Only the archived alert history will be deleted. Active alerts will remain unchanged."
            AppLanguage.FA -> "فقط بایگانی هشدارهای قبلی حذف می‌شود؛ هشدارهای فعال بدون تغییر می‌مانند."
        }
    }
    val confirmTag = when (confirmation) {
        SettingsSystemConfirmation.RESET_SETTINGS -> "settings_reset_confirm_action"
        SettingsSystemConfirmation.CLEAR_TRIP_HISTORY -> "settings_clear_trips_confirm_action"
        SettingsSystemConfirmation.CLEAR_ALERT_ARCHIVE -> "settings_clear_alerts_confirm_action"
    }
    val cancelTag = when (confirmation) {
        SettingsSystemConfirmation.RESET_SETTINGS -> "settings_reset_cancel_action"
        SettingsSystemConfirmation.CLEAR_TRIP_HISTORY -> "settings_clear_trips_cancel_action"
        SettingsSystemConfirmation.CLEAR_ALERT_ARCHIVE -> "settings_clear_alerts_cancel_action"
    }
    val confirmColors = if (confirmation == SettingsSystemConfirmation.RESET_SETTINGS) {
        ButtonDefaults.buttonColors(
            containerColor = semantic.critical,
            contentColor = semantic.onCritical
        )
    } else {
        ButtonDefaults.buttonColors()
    }

    CockpitImeAwareDialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides dialogDirection) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val dialogMaxHeight = (maxHeight - 20.dp)
                    .coerceAtLeast(190.dp)
                    .coerceAtMost(330.dp)

                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .widthIn(max = 560.dp)
                        .heightIn(max = dialogMaxHeight)
                        .testTag("settings_system_confirmation_dialog"),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 8.dp,
                    shadowElevation = 12.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = bodyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SettingsConfirmationActions(
                            confirmText = strings.confirm,
                            cancelText = strings.cancel,
                            confirmTestTag = confirmTag,
                            cancelTestTag = cancelTag,
                            onConfirm = { onConfirm(confirmation) },
                            onCancel = onDismiss,
                            confirmButtonColors = confirmColors,
                            confirmFontWeight = if (confirmation == SettingsSystemConfirmation.RESET_SETTINGS) {
                                FontWeight.Bold
                            } else {
                                FontWeight.SemiBold
                            }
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
    onRequestSystemConfirmation: (SettingsSystemConfirmation) -> Unit,
    onEmergencyExit: () -> Unit,
    onOpenBackupManager: () -> Unit
) {
    val semantic = LocalCockpitSemanticColors.current
    val lang = settings.language
    var showFactoryExitConfirm by remember { mutableStateOf(false) }

    if (showFactoryExitConfirm) {
        AlertDialog(
            onDismissRequest = { showFactoryExitConfirm = false },
            title = { Text(strings.emergencyExitTitle, fontWeight = FontWeight.Bold) },
            text = { Text(strings.factoryExitConfirmBody) },
            confirmButton = {
                Button(onClick = {
                    showFactoryExitConfirm = false
                    onEmergencyExit()
                }, interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.factoryExitConfirmOk) }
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

        // Central backup and restore manager
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "النسخ الاحتياطي والاستعادة"
                AppLanguage.EN -> "Backup and restore"
                AppLanguage.FA -> "پشتیبان‌گیری و بازیابی"
            },
            subtitle = when (lang) {
                AppLanguage.AR -> "أرشفة إعدادات التطبيق وسجلاته وبيانات المستخدم في ملف موحد."
                AppLanguage.EN -> "Archive app settings, records and user data in one file."
                AppLanguage.FA -> "ذخیره تنظیمات و سوابق برنامه در یک فایل واحد."
            },
            icon = Icons.Filled.Cloud,
            sectionKey = "vehicle-backup"
        ) {
            CockpitContrastOutlinedButton(
                text = when (lang) {
                    AppLanguage.AR -> "إدارة النسخ الاحتياطي"
                    AppLanguage.EN -> "Manage backups"
                    AppLanguage.FA -> "مدیریت نسخه‌های پشتیبان"
                },
                icon = Icons.Filled.Cloud,
                onClick = onOpenBackupManager,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = when (lang) {
                    AppLanguage.AR -> "يدعم النسخ الكامل والانتقائي، ومعاينة الاستعادة قبل تطبيقها."
                    AppLanguage.EN -> "Supports full or selective backups and restore preview."
                    AppLanguage.FA -> "از پشتیبان‌گیری کامل و انتخابی و پیش‌نمایش بازیابی پشتیبانی می‌کند."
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
            accentColor = semantic.critical,
            sectionKey = "vehicle-data"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CockpitContrastOutlinedButton(
                    text = strings.clearHistoryBtn,
                    icon = Icons.Filled.DeleteOutline,
                    onClick = { onRequestSystemConfirmation(SettingsSystemConfirmation.CLEAR_TRIP_HISTORY) },
                    modifier = Modifier.weight(1f).testTag("settings_clear_trips_btn")
                )
                CockpitContrastOutlinedButton(
                    text = when (lang) {
                        AppLanguage.AR -> "مسح التنبيهات"
                        AppLanguage.EN -> "Clear Alerts"
                        AppLanguage.FA -> "پاک‌کردن هشدارها"
                    },
                    icon = Icons.Filled.DeleteOutline,
                    onClick = { onRequestSystemConfirmation(SettingsSystemConfirmation.CLEAR_ALERT_ARCHIVE) },
                    modifier = Modifier.weight(1f).testTag("settings_clear_alerts_btn")
                )
            }
            SettingsItemDivider()
            Button(
                onClick = { onRequestSystemConfirmation(SettingsSystemConfirmation.RESET_SETTINGS) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = semantic.critical,
                    contentColor = semantic.onCritical
                ),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_reset_trigger_btn"),
            interactionSource = rememberTouchFeedbackInteractionSource()) {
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
            accentColor = semantic.warning,
            sectionKey = "vehicle-advanced"
        ) {
            Button(
                onClick = { showFactoryExitConfirm = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = semantic.warning,
                    contentColor = semantic.onWarning
                ),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_emergency_exit_btn"),
            interactionSource = rememberTouchFeedbackInteractionSource()) {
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
