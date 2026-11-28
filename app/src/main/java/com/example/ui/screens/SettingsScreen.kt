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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.alerts.ArabicAudioClip
import com.example.alerts.ArabicTtsStatus
import com.example.data.SteeringMappingEntity
import com.example.model.AlertVoicePersona
import com.example.model.AnimationIntensity
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.AudioEqPreset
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
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: LauncherSettings,
    mcuAudio: McuAudioSettings,
    navApps: List<AppInfo>,
    steeringMappings: List<SteeringMappingEntity>,
    lastHardKeyCode: Int?,
    currentBrightness: Int,
    hasWriteSettingsPermission: Boolean,
    hasOverlayPermission: Boolean,
    ttsStatus: ArabicTtsStatus,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onPreviewLayout: (DashboardLayoutType) -> Unit,
    onApplyLayout: (DashboardLayoutType) -> Unit,
    onLaunchScreensaver: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSetMcuSoundKey: (String, Int) -> Unit,
    onApplyEqPreset: (AudioEqPreset) -> Unit = {},
    onRestoreMcuAudio: () -> Unit,
    onSetBrightness: (Int) -> Unit,
    onRequestWriteSettingsPermission: (Int?) -> Unit,
    onRestoreBrightness: () -> Unit,
    onTriggerBeep: () -> Unit,
    onScreenOff: () -> Unit,
    onOpenFactorySound: () -> Unit,
    onOpenFactoryEq: () -> Unit,
    onTestArabicClip: (ArabicAudioClip) -> Unit,
    onTestArabicToneOnly: (ArabicAudioClip) -> Unit,
    onSetFloatingReturn: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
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
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary

    val categories = listOf(
        strings.settingsAppearance,
        strings.settingsLanguage,
        strings.settingsMediaAudio,
        strings.settingsAlertsVoice,
        strings.settingsAppsNav,
        strings.settingsSteering,
        strings.settingsVehicleTrip
    )
    val categoryKeywords = remember {
        listOf(
            "سمة ثيم لون تخطيط عداد سكون توقف شاشة theme layout gauge screensaver",
            "لغة أرقام تقويم سرعة ضغط طقس ميل هجري language numeral calendar unit weather",
            "صوت باس توازن توزيع سطوع خفوت معادل راديو بلوتوث شاشة audio eq bass treble brightness dim",
            "تنبيه صوت عربي حزام باب صندوق فرامل سرعة ذكي نطق نبرة speech rate persona alert voice seatbelt door tpms overspeed",
            "ملاحة خريطة زر عائم طوارئ مصنع تطبيقات navigation floating return exit",
            "مقود عجلة أزرار تحكم steering wheel key mode",
            "عداد مسافة خصوصية رحلة سجل تفريغ إعادة ضبط odometer trip privacy reset"
        )
    }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(13.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = strings.searchSettingsHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        if (it.isNotBlank()) {
                            val idx = categories.indexOfFirst { c -> c.contains(it, ignoreCase = true) }
                                .takeIf { found -> found >= 0 }
                                ?: categoryKeywords.indexOfFirst { kw -> kw.contains(it, ignoreCase = true) }
                            if (idx >= 0) selectedCategory = idx
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(primary),
                    modifier = Modifier.fillMaxWidth().testTag("settings_search_input")
                )
            }
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
            CockpitGlassCard(
                modifier = Modifier
                    .weight(if (compact) 0.44f else 0.40f)
                    .fillMaxHeight(),
                contentPadding = 6.dp
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(categories.size) { idx ->
                        val active = selectedCategory == idx
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) primary.copy(alpha = 0.18f) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (active) primary.copy(alpha = 0.55f) else Color.Transparent,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedCategory = idx }
                                .padding(horizontal = 10.dp, vertical = if (compact) 8.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (active) {
                                Box(modifier = Modifier.width(3.dp).height(14.dp).clip(RoundedCornerShape(2.dp)).background(primary))
                            }
                            Text(
                                text = categories[idx],
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            CockpitGlassCard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentPadding = metrics.cardPadding
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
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
                                onLaunchScreensaver = onLaunchScreensaver,
                                onRefreshWeather = onRefreshWeather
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
                                hasWriteSettingsPermission = hasWriteSettingsPermission,
                                strings = strings,
                                onUpdateSettings = onUpdateSettings,
                                onSetMcuSoundKey = onSetMcuSoundKey,
                                onApplyEqPreset = onApplyEqPreset,
                                onRestoreMcuAudio = onRestoreMcuAudio,
                                onSetBrightness = onSetBrightness,
                                onRequestWriteSettingsPermission = onRequestWriteSettingsPermission,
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
                                ttsStatus = ttsStatus,
                                strings = strings,
                                onUpdateSettings = onUpdateSettings,
                                onTestArabicClip = onTestArabicClip,
                                onTestArabicToneOnly = onTestArabicToneOnly
                            )
                        }
                        4 -> item {
                            AppsNavExitSection(
                                settings = settings,
                                navApps = navApps,
                                hasOverlayPermission = hasOverlayPermission,
                                strings = strings,
                                onUpdateSettings = onUpdateSettings,
                                onSetFloatingReturn = onSetFloatingReturn,
                                onRequestOverlayPermission = onRequestOverlayPermission,
                                onEmergencyExit = onEmergencyExit
                            )
                        }
                        5 -> item {
                            SteeringMappingSection(
                                lang = settings.language,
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
}

private fun layoutLabel(layout: DashboardLayoutType, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (layout) {
        DashboardLayoutType.LUXURY_COCKPIT -> "كوكبيت فاخرة (عداد بإبرة + سيارة 3D)"
        DashboardLayoutType.SPORT_DIGITAL -> "رياضية رقمية (عداد أشرطة عريض)"
        DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "كلاسيكية متناظرة (ثنائية الأبراج)"
        DashboardLayoutType.MINIMAL_DRIVE -> "قيادة هادئة (تركيز وساعة كبيرة)"
        DashboardLayoutType.INFORMATION_TRIP -> "شاشة المعلومات والرحلة والملاحة"
        DashboardLayoutType.WIDE_MEDIA -> "الوسائط والملاحة العريضة"
    }
    AppLanguage.EN -> when (layout) {
        DashboardLayoutType.LUXURY_COCKPIT -> "Luxury Cockpit (Needle + 3D Car)"
        DashboardLayoutType.SPORT_DIGITAL -> "Sport Digital Bars"
        DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "Classic Dual Cluster"
        DashboardLayoutType.MINIMAL_DRIVE -> "Minimal Night Drive"
        DashboardLayoutType.INFORMATION_TRIP -> "Trip & Navigation Matrix"
        DashboardLayoutType.WIDE_MEDIA -> "Wide Media & Navigation"
    }
    AppLanguage.FA -> when (layout) {
        DashboardLayoutType.LUXURY_COCKPIT -> "کاکپیت لوکس (عقربه‌ای + خودرو 3D)"
        DashboardLayoutType.SPORT_DIGITAL -> "اسپرت دیجیتال"
        DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "کلاسیک خودرویی"
        DashboardLayoutType.MINIMAL_DRIVE -> "رانندگی خلوت"
        DashboardLayoutType.INFORMATION_TRIP -> "اطلاعات سفر و مسیریابی"
        DashboardLayoutType.WIDE_MEDIA -> "رسانه و مسیریابی عریض"
    }
}

private fun paletteLabel(p: ThemePalette, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (p) {
        ThemePalette.MIDNIGHT_LUXURY -> "أزرق ليلي"
        ThemePalette.OBSIDIAN_SPORT -> "أحمر رياضي"
        ThemePalette.ROYAL_SAPPHIRE -> "ياقوت ملكي"
        ThemePalette.CHAMPAGNE_TITANIUM -> "تيتانيوم ذهبي"
        ThemePalette.CARBON_AMBER -> "كربون كهرماني"
        ThemePalette.DAYLIGHT_SILVER -> "فضي نهاري"
        ThemePalette.EMERALD_DRIVE -> "زمردي"
        ThemePalette.CUSTOM_ACCENT -> "لون مخصص"
    }
    AppLanguage.EN -> when (p) {
        ThemePalette.MIDNIGHT_LUXURY -> "Midnight Luxury"
        ThemePalette.OBSIDIAN_SPORT -> "Obsidian Sport"
        ThemePalette.ROYAL_SAPPHIRE -> "Royal Sapphire"
        ThemePalette.CHAMPAGNE_TITANIUM -> "Champagne Titanium"
        ThemePalette.CARBON_AMBER -> "Carbon Amber"
        ThemePalette.DAYLIGHT_SILVER -> "Daylight Silver"
        ThemePalette.EMERALD_DRIVE -> "Emerald Drive"
        ThemePalette.CUSTOM_ACCENT -> "Custom Accent"
    }
    AppLanguage.FA -> when (p) {
        ThemePalette.MIDNIGHT_LUXURY -> "سرمه‌ای شبانه"
        ThemePalette.OBSIDIAN_SPORT -> "قرمز اسپرت"
        ThemePalette.ROYAL_SAPPHIRE -> "یاقوتی سلطنتی"
        ThemePalette.CHAMPAGNE_TITANIUM -> "تیتانیوم طلایی"
        ThemePalette.CARBON_AMBER -> "کربن کهربایی"
        ThemePalette.DAYLIGHT_SILVER -> "نقره‌ای روز"
        ThemePalette.EMERALD_DRIVE -> "زمردی"
        ThemePalette.CUSTOM_ACCENT -> "رنگ دلخواه"
    }
}

private fun paletteSwatchColor(p: ThemePalette): Color = when (p) {
    ThemePalette.MIDNIGHT_LUXURY -> Color(0xFF38BDF8)
    ThemePalette.OBSIDIAN_SPORT -> Color(0xFFEF4444)
    ThemePalette.ROYAL_SAPPHIRE -> Color(0xFF60A5FA)
    ThemePalette.CHAMPAGNE_TITANIUM -> Color(0xFFD4AF37)
    ThemePalette.CARBON_AMBER -> Color(0xFFF59E0B)
    ThemePalette.DAYLIGHT_SILVER -> Color(0xFF0284C7)
    ThemePalette.EMERALD_DRIVE -> Color(0xFF10B981)
    ThemePalette.CUSTOM_ACCENT -> Color(0xFFA855F7)
}

private fun dayNightLabel(m: DayNightMode, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (m) {
        DayNightMode.AUTO -> "تلقائي"
        DayNightMode.DAY -> "نهاري"
        DayNightMode.NIGHT -> "ليلي"
    }
    AppLanguage.EN -> when (m) {
        DayNightMode.AUTO -> "Auto"
        DayNightMode.DAY -> "Day"
        DayNightMode.NIGHT -> "Night"
    }
    AppLanguage.FA -> when (m) {
        DayNightMode.AUTO -> "خودکار"
        DayNightMode.DAY -> "روز"
        DayNightMode.NIGHT -> "شب"
    }
}

private fun gaugeStyleLabel(g: GaugeStyle, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (g) {
        GaugeStyle.DIGITAL -> "رقمي"
        GaugeStyle.SEGMENTED -> "شرائط متدرجة"
        GaugeStyle.CIRCULAR -> "دائري بإبرة"
        GaugeStyle.MINIMALIST -> "مبسّط"
    }
    AppLanguage.EN -> when (g) {
        GaugeStyle.DIGITAL -> "Digital"
        GaugeStyle.SEGMENTED -> "Segmented"
        GaugeStyle.CIRCULAR -> "Circular"
        GaugeStyle.MINIMALIST -> "Minimal"
    }
    AppLanguage.FA -> when (g) {
        GaugeStyle.DIGITAL -> "دیجیتال"
        GaugeStyle.SEGMENTED -> "نوار قطعه‌ای"
        GaugeStyle.CIRCULAR -> "عقربه‌ای"
        GaugeStyle.MINIMALIST -> "ساده"
    }
}

private fun animationLabel(a: AnimationIntensity, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (a) {
        AnimationIntensity.OFF -> "إيقاف"
        AnimationIntensity.SUBTLE -> "هادئ"
        AnimationIntensity.NORMAL -> "كامل"
    }
    AppLanguage.EN -> when (a) {
        AnimationIntensity.OFF -> "Off"
        AnimationIntensity.SUBTLE -> "Subtle"
        AnimationIntensity.NORMAL -> "Normal"
    }
    AppLanguage.FA -> when (a) {
        AnimationIntensity.OFF -> "خاموش"
        AnimationIntensity.SUBTLE -> "ملایم"
        AnimationIntensity.NORMAL -> "کامل"
    }
}

private fun numeralStyleLabel(n: NumeralStyle, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (n) {
        NumeralStyle.WESTERN -> "أرقام غربية (123)"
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

private fun mediaSourceLabel(s: MediaSourceType, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (s) {
        MediaSourceType.RADIO -> "الراديو"
        MediaSourceType.USB_MUSIC -> "موسيقى USB"
        MediaSourceType.VIDEO -> "الفيديو"
        MediaSourceType.BLUETOOTH_MUSIC -> "موسيقى البلوتوث"
        MediaSourceType.AUX -> "مدخل AUX"
        MediaSourceType.PHONE_LINK -> "ربط الهاتف"
        MediaSourceType.BT_CALL -> "مكالمة بلوتوث"
        MediaSourceType.VOICE -> "الأوامر الصوتية"
        MediaSourceType.THIRD_PARTY -> "تطبيق خارجي"
        MediaSourceType.NONE -> "بدون مصدر"
        MediaSourceType.UNKNOWN -> "غير معروف"
    }
    AppLanguage.EN -> when (s) {
        MediaSourceType.RADIO -> "Radio"
        MediaSourceType.USB_MUSIC -> "USB Music"
        MediaSourceType.VIDEO -> "Video"
        MediaSourceType.BLUETOOTH_MUSIC -> "Bluetooth Audio"
        MediaSourceType.AUX -> "AUX"
        MediaSourceType.PHONE_LINK -> "Phone Link"
        MediaSourceType.BT_CALL -> "BT Call"
        MediaSourceType.VOICE -> "Voice"
        MediaSourceType.THIRD_PARTY -> "External App"
        MediaSourceType.NONE -> "None"
        MediaSourceType.UNKNOWN -> "Unknown"
    }
    AppLanguage.FA -> when (s) {
        MediaSourceType.RADIO -> "رادیو"
        MediaSourceType.USB_MUSIC -> "موزیک USB"
        MediaSourceType.VIDEO -> "ویدیو"
        MediaSourceType.BLUETOOTH_MUSIC -> "موزیک بلوتوث"
        MediaSourceType.AUX -> "ورودی AUX"
        MediaSourceType.PHONE_LINK -> "اتصال گوشی"
        MediaSourceType.BT_CALL -> "تماس بلوتوث"
        MediaSourceType.VOICE -> "دستور صوتی"
        MediaSourceType.THIRD_PARTY -> "برنامه جانبی"
        MediaSourceType.NONE -> "بدون منبع"
        MediaSourceType.UNKNOWN -> "نامشخص"
    }
}

private fun eqPresetLabel(p: AudioEqPreset, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (p) {
        AudioEqPreset.STANDARD -> "متوازن قياسي"
        AudioEqPreset.BASS_BOOST -> "جهير عميق"
        AudioEqPreset.VOCAL_CLEAR -> "وضوح الصوت"
        AudioEqPreset.CRYSTAL_HIFI -> "نقاء فائق"
        AudioEqPreset.DYNAMIC_DRIVE -> "ديناميكي للقيادة"
        AudioEqPreset.CUSTOM -> "مخصّص"
    }
    AppLanguage.EN -> when (p) {
        AudioEqPreset.STANDARD -> "Standard"
        AudioEqPreset.BASS_BOOST -> "Bass Boost"
        AudioEqPreset.VOCAL_CLEAR -> "Vocal Clear"
        AudioEqPreset.CRYSTAL_HIFI -> "Crystal Hi-Fi"
        AudioEqPreset.DYNAMIC_DRIVE -> "Dynamic Drive"
        AudioEqPreset.CUSTOM -> "Custom"
    }
    AppLanguage.FA -> when (p) {
        AudioEqPreset.STANDARD -> "استاندارد"
        AudioEqPreset.BASS_BOOST -> "تقویت بیس"
        AudioEqPreset.VOCAL_CLEAR -> "شفافیت صدا"
        AudioEqPreset.CRYSTAL_HIFI -> "کریستالی"
        AudioEqPreset.DYNAMIC_DRIVE -> "پویا"
        AudioEqPreset.CUSTOM -> "سفارشی"
    }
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

@Composable
private fun AppearanceSection(
    settings: LauncherSettings,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onPreviewLayout: (DashboardLayoutType) -> Unit,
    onApplyLayout: (DashboardLayoutType) -> Unit,
    onLaunchScreensaver: () -> Unit,
    onRefreshWeather: () -> Unit
) {
    val lang = settings.language
    val primary = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CockpitSectionHeader(
            title = when (lang) {
                AppLanguage.AR -> "السمات والتخطيطات الستة (6 أنماط متميزة)"
                AppLanguage.EN -> "Dashboard Layouts (6 Styles)"
                AppLanguage.FA -> "چیدمان‌های داشبورد (۶ طرح مجزا)"
            }
        )
        DashboardLayoutType.entries.forEach { layout ->
            val activeLabel = when (lang) { AppLanguage.AR -> "نشط"; AppLanguage.EN -> "Active"; AppLanguage.FA -> "فعال" }
            val isActive = settings.layout == layout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isActive) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                    .border(
                        1.dp,
                        if (isActive) primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    layoutLabel(layout, lang),
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (isActive) primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onPreviewLayout(layout) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(strings.previewLayout) }
                    Button(
                        onClick = { onApplyLayout(layout) },
                        enabled = !isActive,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) { Text(if (isActive) activeLabel else strings.applyLayout) }
                }
            }
        }

        Text(
            text = when (lang) { AppLanguage.AR -> "لوحة الألوان"; AppLanguage.EN -> "Theme Palette"; AppLanguage.FA -> "پالت رنگ" },
            fontWeight = FontWeight.Bold
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ThemePalette.entries.forEach { p ->
                FilterChip(
                    selected = settings.palette == p,
                    onClick = { onUpdateSettings { it.copy(palette = p) } },
                    leadingIcon = {
                        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(paletteSwatchColor(p)))
                    },
                    label = { Text(paletteLabel(p, lang)) }
                )
            }
        }

        if (settings.palette == ThemePalette.CUSTOM_ACCENT) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(when (lang) { AppLanguage.AR -> "اللون الرئيسي:"; AppLanguage.EN -> "Accent:"; AppLanguage.FA -> "رنگ اصلی:" })
                listOf(0xFF38BDF8L, 0xFFEF4444L, 0xFF10B981L, 0xFFF59E0BL, 0xFFA855F7L).forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                2.dp,
                                if (settings.customAccentHex == hex) Color.White else Color.Transparent,
                                CircleShape
                            )
                            .clickable { onUpdateSettings { it.copy(customAccentHex = hex) } }
                    )
                }
            }
        }

        Text(
            text = when (lang) { AppLanguage.AR -> "الوضع النهاري/الليلي ونمط العداد"; AppLanguage.EN -> "Day / Night & Gauge Style"; AppLanguage.FA -> "حالت روز/شب و سبک عقربه" },
            fontWeight = FontWeight.Bold
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DayNightMode.entries.forEach { m ->
                FilterChip(selected = settings.dayNightMode == m, onClick = { onUpdateSettings { it.copy(dayNightMode = m) } }, label = { Text(dayNightLabel(m, lang)) })
            }
            GaugeStyle.entries.forEach { g ->
                FilterChip(selected = settings.gaugeStyle == g, onClick = { onUpdateSettings { it.copy(gaugeStyle = g) } }, label = { Text(gaugeStyleLabel(g, lang)) })
            }
        }

        Text(
            text = when (lang) { AppLanguage.AR -> "شدة الحركة والأنيميشن"; AppLanguage.EN -> "Animation Intensity"; AppLanguage.FA -> "میزان انیمیشن" },
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AnimationIntensity.entries.forEach { a ->
                FilterChip(selected = settings.animationIntensity == a, onClick = { onUpdateSettings { it.copy(animationIntensity = a) } }, label = { Text(animationLabel(a, lang)) })
            }
        }

        Text(
            text = "${when (lang) { AppLanguage.AR -> "حجم الخط"; AppLanguage.EN -> "Font Scale"; AppLanguage.FA -> "اندازه قلم" }}: ${String.format("%.2fx", settings.fontScale)}",
            fontWeight = FontWeight.Bold
        )
        Slider(
            value = settings.fontScale,
            onValueChange = { v -> onUpdateSettings { it.copy(fontScale = v) } },
            valueRange = 0.85f..1.30f
        )

        SettingSwitch(
            when (lang) { AppLanguage.AR -> "إظهار مجسم السيارة 3D بالرئيسية"; AppLanguage.EN -> "Show Quick Vehicle Graphic"; AppLanguage.FA -> "نمایش گرافیک ۳بعدی خودرو" },
            settings.showVehicleGraphic
        ) { v -> onUpdateSettings { it.copy(showVehicleGraphic = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "إظهار حرارة الطقس بالشريط العلوي"; AppLanguage.EN -> "Show Weather Temp"; AppLanguage.FA -> "نمایش دمای هوا در نوار بالا" },
            settings.showWeatherCard
        ) { v ->
            onUpdateSettings { it.copy(showWeatherCard = v) }
            if (v) onRefreshWeather()
        }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "إظهار بطاقة الموسيقى بالرئيسية"; AppLanguage.EN -> "Show Media Card"; AppLanguage.FA -> "نمایش کارت پخش در خانه" },
            settings.showMediaCard
        ) { v -> onUpdateSettings { it.copy(showMediaCard = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تفعيل ساعة التوقف التلقائية عند الخمول"; AppLanguage.EN -> "Idle Screensaver Enabled"; AppLanguage.FA -> "محافظ صفحه ساعت استندبای" },
            settings.screensaverEnabled
        ) { v -> onUpdateSettings { it.copy(screensaverEnabled = v) } }
        SettingSwitch(
            strings.screensaverDisableDrivingLabel,
            settings.screensaverDisableWhileDriving
        ) { v -> onUpdateSettings { it.copy(screensaverDisableWhileDriving = v) } }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(strings.topBarSectionTitle, fontWeight = FontWeight.Bold, color = primary)
            Text(
                text = "${strings.topBarScaleLabel}: ${(settings.topBarElementScale * 100).toInt()}%",
                fontWeight = FontWeight.SemiBold
            )
            Slider(
                value = settings.topBarElementScale,
                onValueChange = { v -> onUpdateSettings { it.copy(topBarElementScale = v.coerceIn(0.80f, 1.15f)) } },
                valueRange = 0.80f..1.15f,
                modifier = Modifier.testTag("topbar_scale_slider")
            )
            SettingSwitchWithTag(strings.topBarClockLabel, settings.topBarShowClock, "topbar_toggle_clock") { v ->
                onUpdateSettings { it.copy(topBarShowClock = v) }
            }
            SettingSwitchWithTag(strings.topBarMediaLabel, settings.topBarShowMediaPill, "topbar_toggle_media") { v ->
                onUpdateSettings { it.copy(topBarShowMediaPill = v) }
            }
            SettingSwitchWithTag(strings.topBarAmbientLabel, settings.topBarShowAmbientTemp, "topbar_toggle_ambient") { v ->
                onUpdateSettings { it.copy(topBarShowAmbientTemp = v) }
            }
            SettingSwitchWithTag(strings.topBarUsbLabel, settings.topBarShowUsb, "topbar_toggle_usb") { v ->
                onUpdateSettings { it.copy(topBarShowUsb = v) }
            }
            SettingSwitchWithTag(strings.topBarGpsLabel, settings.topBarShowGps, "topbar_toggle_gps") { v ->
                onUpdateSettings { it.copy(topBarShowGps = v) }
            }
            SettingSwitchWithTag(strings.topBarWifiLabel, settings.topBarShowWifi, "topbar_toggle_wifi") { v ->
                onUpdateSettings { it.copy(topBarShowWifi = v) }
            }
            SettingSwitchWithTag(strings.topBarBtLabel, settings.topBarShowBluetooth, "topbar_toggle_bt") { v ->
                onUpdateSettings { it.copy(topBarShowBluetooth = v) }
            }
            SettingSwitchWithTag(strings.topBarNavLabel, settings.topBarShowNav, "topbar_toggle_nav") { v ->
                onUpdateSettings { it.copy(topBarShowNav = v) }
            }
            SettingSwitchWithTag(strings.topBarDiagLabel, settings.topBarShowDiagnostics, "topbar_toggle_diag") { v ->
                onUpdateSettings { it.copy(topBarShowDiagnostics = v) }
            }
            SettingSwitchWithTag(strings.topBarSettingsLabel, settings.topBarShowSettings, "topbar_toggle_settings") { v ->
                onUpdateSettings { it.copy(topBarShowSettings = v) }
            }
            SettingSwitchWithTag(strings.topBarFactoryLabel, settings.topBarShowFactoryExit, "topbar_toggle_factory") { v ->
                onUpdateSettings { it.copy(topBarShowFactoryExit = v) }
            }
        }

        Text(strings.screensaverTimeoutLabel, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(30, 60, 120, 300, 600).forEach { sec ->
                val txt = when (lang) {
                    AppLanguage.AR -> if (sec < 60) "$sec ثانية" else "${sec / 60} دقيقة"
                    AppLanguage.EN -> if (sec < 60) "${sec}s" else "${sec / 60}m"
                    AppLanguage.FA -> if (sec < 60) "$sec ثانیه" else "${sec / 60} دقیقه"
                }
                FilterChip(
                    selected = settings.screensaverIdleSeconds == sec,
                    onClick = { onUpdateSettings { it.copy(screensaverIdleSeconds = sec) } },
                    label = { Text(txt) }
                )
            }
        }
        OutlinedButton(onClick = onLaunchScreensaver) { Text(strings.screensaver) }
    }
}

@Composable
private fun LanguageUnitsSection(
    settings: LauncherSettings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onRefreshWeather: () -> Unit
) {
    val lang = settings.language
    var city by remember(settings.weatherCityLabel) { mutableStateOf(settings.weatherCityLabel) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(when (lang) { AppLanguage.AR -> "اللغة"; AppLanguage.EN -> "Language"; AppLanguage.FA -> "زبان" }, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppLanguage.entries.forEach { l ->
                FilterChip(
                    selected = settings.language == l,
                    onClick = { onUpdateSettings { it.copy(language = l) } },
                    label = {
                        Text(
                            when (l) {
                                AppLanguage.AR -> "العربية"
                                AppLanguage.EN -> "English"
                                AppLanguage.FA -> "فارسی"
                            }
                        )
                    }
                )
            }
        }
        Text(when (lang) { AppLanguage.AR -> "الأرقام والتقويم"; AppLanguage.EN -> "Numerals & Calendar"; AppLanguage.FA -> "اعداد و تقویم" }, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NumeralStyle.entries.forEach { n ->
                FilterChip(selected = settings.numeralStyle == n, onClick = { onUpdateSettings { it.copy(numeralStyle = n) } }, label = { Text(numeralStyleLabel(n, lang)) })
            }
            CalendarType.entries.forEach { c ->
                FilterChip(selected = settings.calendarType == c, onClick = { onUpdateSettings { it.copy(calendarType = c) } }, label = { Text(calendarLabel(c, lang)) })
            }
        }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "نظام 24 ساعة"; AppLanguage.EN -> "24-Hour Clock"; AppLanguage.FA -> "ساعت ۲۴ ساعته" },
            settings.use24HourClock
        ) { v -> onUpdateSettings { it.copy(use24HourClock = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "درجة الحرارة بالفهرنهايت (°F)"; AppLanguage.EN -> "Use Fahrenheit (°F)"; AppLanguage.FA -> "نمایش دما به فارنهایت" },
            settings.useFahrenheit
        ) { v -> onUpdateSettings { it.copy(useFahrenheit = v) } }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SpeedUnit.entries.forEach { u ->
                FilterChip(selected = settings.speedUnit == u, onClick = { onUpdateSettings { it.copy(speedUnit = u) } }, label = { Text(speedUnitLabel(u, lang)) })
            }
            PressureUnit.entries.forEach { p ->
                FilterChip(selected = settings.pressureUnit == p, onClick = { onUpdateSettings { it.copy(pressureUnit = p) } }, label = { Text(pressureUnitLabel(p, lang)) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = city,
                onValueChange = { city = it },
                label = { Text(when (lang) { AppLanguage.AR -> "مدينة الطقس"; AppLanguage.EN -> "Weather City"; AppLanguage.FA -> "شهر آب‌وهوا" }) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                onUpdateSettings { it.copy(weatherCityLabel = city.trim()) }
                onRefreshWeather()
            }) {
                Text(when (lang) { AppLanguage.AR -> "تحديث"; AppLanguage.EN -> "Update"; AppLanguage.FA -> "به‌روزرسانی" })
            }
        }
    }
}

@Composable
private fun MediaAudioDisplaySection(
    settings: LauncherSettings,
    mcuAudio: McuAudioSettings,
    currentBrightness: Int,
    hasWriteSettingsPermission: Boolean,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onSetMcuSoundKey: (String, Int) -> Unit,
    onApplyEqPreset: (AudioEqPreset) -> Unit,
    onRestoreMcuAudio: () -> Unit,
    onSetBrightness: (Int) -> Unit,
    onRequestWriteSettingsPermission: (Int?) -> Unit,
    onRestoreBrightness: () -> Unit,
    onTriggerBeep: () -> Unit,
    onScreenOff: () -> Unit,
    onOpenFactorySound: () -> Unit,
    onOpenFactoryEq: () -> Unit
) {
    val lang = settings.language
    var volSlider by remember(mcuAudio.volume) { mutableFloatStateOf(mcuAudio.volume.toFloat().coerceIn(0f, 40f)) }
    var bassSlider by remember(mcuAudio.bass) { mutableFloatStateOf(mcuAudio.bass.toFloat().coerceIn(0f, 14f)) }
    var midSlider by remember(mcuAudio.mid) { mutableFloatStateOf(mcuAudio.mid.toFloat().coerceIn(0f, 14f)) }
    var trebSlider by remember(mcuAudio.treble) { mutableFloatStateOf(mcuAudio.treble.toFloat().coerceIn(0f, 14f)) }
    var balSlider by remember(mcuAudio.balance) { mutableFloatStateOf(mcuAudio.balance.toFloat().coerceIn(0f, 14f)) }
    var fadeSlider by remember(mcuAudio.fade) { mutableFloatStateOf(mcuAudio.fade.toFloat().coerceIn(0f, 14f)) }
    var brightSlider by remember(currentBrightness) { mutableFloatStateOf(currentBrightness.toFloat().coerceIn(20f, 255f)) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "اكتشاف مصدر الوسائط النشط تلقائياً"; AppLanguage.EN -> "Auto-Detect Active Media Source"; AppLanguage.FA -> "تشخیص خودکار منبع صدا" },
            settings.autoDetectMediaSource
        ) { v -> onUpdateSettings { it.copy(autoDetectMediaSource = v) } }

        Text(when (lang) { AppLanguage.AR -> "المصدر المفضل"; AppLanguage.EN -> "Preferred Media Source"; AppLanguage.FA -> "منبع پیش‌فرض" }, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(MediaSourceType.RADIO, MediaSourceType.USB_MUSIC, MediaSourceType.BLUETOOTH_MUSIC, MediaSourceType.AUX).forEach { src ->
                FilterChip(selected = settings.preferredMediaSource == src, onClick = { onUpdateSettings { it.copy(preferredMediaSource = src) } }, label = { Text(mediaSourceLabel(src, lang)) })
            }
        }

        if (!hasWriteSettingsPermission) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CockpitColors.StatusWarning.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.brightnessPermissionNeeded,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CockpitColors.StatusWarning,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onRequestWriteSettingsPermission(brightSlider.toInt()) },
                    modifier = Modifier.testTag("grant_write_settings_btn")
                ) {
                    Text(strings.grantPermission)
                }
            }
        }

        SettingSwitch(strings.preventAutoDimLabel, settings.preventAutoBrightnessDim) { v ->
            onUpdateSettings { it.copy(preventAutoBrightnessDim = v) }
        }
        Text(strings.preventAutoDimHint, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Text(
            text = "${when (lang) { AppLanguage.AR -> "سطوع الشاشة"; AppLanguage.EN -> "Screen Brightness"; AppLanguage.FA -> "روشنایی صفحه" }}: ${brightSlider.toInt()} / 255",
            fontWeight = FontWeight.Bold
        )
        Slider(
            value = brightSlider,
            onValueChange = { brightSlider = it },
            onValueChangeFinished = {
                if (!hasWriteSettingsPermission) {
                    onRequestWriteSettingsPermission(brightSlider.toInt())
                } else {
                    onSetBrightness(brightSlider.toInt())
                }
            },
            valueRange = 20f..255f
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRestoreBrightness) {
                Text(when (lang) { AppLanguage.AR -> "استعادة السطوع"; AppLanguage.EN -> "Restore Brightness"; AppLanguage.FA -> "بازگردانی روشنایی" })
            }
            OutlinedButton(onClick = onScreenOff) { Text(strings.screenOff) }
        }

        Text(
            text = "${when (lang) { AppLanguage.AR -> "وحدة الصوت الرئيسية"; AppLanguage.EN -> "System Audio Unit"; AppLanguage.FA -> "واحد صدای خودرو" }} (${if (mcuAudio.isMcuReachable) strings.liveBadge else strings.unavailable})",
            fontWeight = FontWeight.Bold
        )

        Text(strings.eqPresetSectionTitle, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AudioEqPreset.entries.forEach { preset ->
                FilterChip(
                    selected = settings.audioEqPreset == preset,
                    onClick = { onApplyEqPreset(preset) },
                    label = { Text(eqPresetLabel(preset, lang)) }
                )
            }
        }

        val bassOff = bassSlider.toInt() - 7
        val midOff = midSlider.toInt() - 7
        val trebOff = trebSlider.toInt() - 7
        val fmtSigned: (Int) -> String = { v -> if (v > 0) "+$v" else "$v" }

        Text("${when (lang) { AppLanguage.AR -> "مستوى الصوت العام"; AppLanguage.EN -> "Master Volume"; AppLanguage.FA -> "ولوم اصلی" }}: ${volSlider.toInt()}")
        Slider(value = volSlider, onValueChange = { volSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("SYS_VOL", volSlider.toInt()) }, valueRange = 0f..40f)

        Text("${when (lang) { AppLanguage.AR -> "الباس / الميد / التريبل"; AppLanguage.EN -> "Bass / Mid / Treble"; AppLanguage.FA -> "بیس / میدرنج / تریبل" }}: ${fmtSigned(bassOff)} / ${fmtSigned(midOff)} / ${fmtSigned(trebOff)}")
        Slider(value = bassSlider, steps = 13, onValueChange = { bassSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("bass", bassSlider.toInt()) }, valueRange = 0f..14f)
        Slider(value = midSlider, steps = 13, onValueChange = { midSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("SYS_MID", midSlider.toInt()) }, valueRange = 0f..14f)
        Slider(value = trebSlider, steps = 13, onValueChange = { trebSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("treb", trebSlider.toInt()) }, valueRange = 0f..14f)

        Text("${strings.audioBalanceLabel}: ${fmtSigned(balSlider.toInt() - 7)}")
        Slider(value = balSlider, steps = 13, onValueChange = { balSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("audiobal", balSlider.toInt()) }, valueRange = 0f..14f)

        Text("${strings.audioFadeLabel}: ${fmtSigned(fadeSlider.toInt() - 7)}")
        Slider(value = fadeSlider, steps = 13, onValueChange = { fadeSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("audiofade", fadeSlider.toInt()) }, valueRange = 0f..14f)

        SettingSwitch(when (lang) { AppLanguage.AR -> "كتم الصوت بالكامل"; AppLanguage.EN -> "Mute Audio"; AppLanguage.FA -> "بی‌صدا" }, mcuAudio.isMuted) { onSetMcuSoundKey("SYS_MUTE", if (it) 1 else 0) }
        SettingSwitch(when (lang) { AppLanguage.AR -> "تعزيز الجهير والعمق الصوتي"; AppLanguage.EN -> "Loudness Boost"; AppLanguage.FA -> "تقویت بلندی صدا" }, mcuAudio.isLoudness) { onSetMcuSoundKey("SYS_LOUD", if (it) 1 else 0) }
        SettingSwitch(when (lang) { AppLanguage.AR -> "نغمة لمس الأزرار"; AppLanguage.EN -> "Touch Beep"; AppLanguage.FA -> "صدای لمس کلیدها" }, mcuAudio.isBeepEnabled) { onSetMcuSoundKey("SYS_BEEP", if (it) 1 else 0) }

        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onRestoreMcuAudio) { Text(strings.restoreAudio) }
            OutlinedButton(onClick = onTriggerBeep) {
                Text(when (lang) { AppLanguage.AR -> "نغمة اختبار"; AppLanguage.EN -> "Test Beep"; AppLanguage.FA -> "بوق آزمایش" })
            }
            OutlinedButton(onClick = onOpenFactorySound) { Text(strings.soundSettingsLabel) }
            OutlinedButton(onClick = onOpenFactoryEq) { Text(strings.equalizerLabel) }
        }
    }
}

@Composable
private fun AlertsVoiceSection(
    settings: LauncherSettings,
    ttsStatus: ArabicTtsStatus,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onTestArabicClip: (ArabicAudioClip) -> Unit,
    onTestArabicToneOnly: (ArabicAudioClip) -> Unit
) {
    val lang = settings.language
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val ttsReady = ttsStatus == ArabicTtsStatus.READY_ARABIC
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background((if (ttsReady) CockpitColors.StatusGood else CockpitColors.StatusWarning).copy(alpha = 0.16f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (ttsReady) strings.ttsReadyArabic else strings.ttsFallbackOnly,
                style = MaterialTheme.typography.bodyMedium,
                color = if (ttsReady) CockpitColors.StatusGood else CockpitColors.StatusWarning,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = { onTestArabicToneOnly(ArabicAudioClip.DOOR_FL) }) {
                Text(strings.testChimeBtn)
            }
        }

        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تفعيل التنبيهات الصوتية العربية"; AppLanguage.EN -> "Arabic Voice Alerts"; AppLanguage.FA -> "هشدارهای صوتی عربی" },
            settings.voiceAlertsEnabled
        ) { v -> onUpdateSettings { it.copy(voiceAlertsEnabled = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تحية بدء التشغيل"; AppLanguage.EN -> "Startup Greeting"; AppLanguage.FA -> "خوشامدگویی شروع" },
            settings.startupGreetingEnabled
        ) { v -> onUpdateSettings { it.copy(startupGreetingEnabled = v) } }
        Text(strings.alertVoicePersonaLabel, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = settings.alertVoicePersona == AlertVoicePersona.NEURAL_FEMALE,
                onClick = { onUpdateSettings { it.copy(alertVoicePersona = AlertVoicePersona.NEURAL_FEMALE) } },
                label = { Text(strings.alertVoiceFemaleLabel) },
                modifier = Modifier.testTag("alert_voice_female_chip")
            )
            FilterChip(
                selected = settings.alertVoicePersona == AlertVoicePersona.NEURAL_MALE,
                onClick = { onUpdateSettings { it.copy(alertVoicePersona = AlertVoicePersona.NEURAL_MALE) } },
                label = { Text(strings.alertVoiceMaleLabel) },
                modifier = Modifier.testTag("alert_voice_male_chip")
            )
        }
        Text("${strings.alertSpeechRateLabel}: ${String.format(Locale.US, "%.2fx", settings.alertSpeechRate)}")
        Slider(
            value = settings.alertSpeechRate,
            onValueChange = { v -> onUpdateSettings { it.copy(alertSpeechRate = v.coerceIn(0.85f, 1.45f)) } },
            valueRange = 0.85f..1.45f,
            modifier = Modifier.testTag("alert_speech_rate_slider")
        )
        Text("${when (lang) { AppLanguage.AR -> "مستوى صوت التنبيهات"; AppLanguage.EN -> "Voice Volume"; AppLanguage.FA -> "شدت صدای هشدار" }}: ${settings.alertVoiceVolumePercent}%")
        Slider(
            value = settings.alertVoiceVolumePercent.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(alertVoiceVolumePercent = v.toInt()) } },
            valueRange = 10f..100f
        )
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تنبيه فتح الأبواب"; AppLanguage.EN -> "Door Open Alerts"; AppLanguage.FA -> "هشدار باز بودن درب‌ها" },
            settings.alertDoorEnabled
        ) { v -> onUpdateSettings { it.copy(alertDoorEnabled = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تنبيه فتح الصندوق"; AppLanguage.EN -> "Trunk Open Alert"; AppLanguage.FA -> "هشدار باز بودن صندوق" },
            settings.alertTrunkEnabled
        ) { v -> onUpdateSettings { it.copy(alertTrunkEnabled = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تنبيه حزام أمان السائق"; AppLanguage.EN -> "Driver Seatbelt Alert"; AppLanguage.FA -> "هشدار کمربند راننده" },
            settings.alertSeatbeltEnabled
        ) { v -> onUpdateSettings { it.copy(alertSeatbeltEnabled = v) } }
        SettingSwitch(
            strings.seatbeltPolarityInvert,
            settings.invertSeatbeltPolarity
        ) { v -> onUpdateSettings { it.copy(invertSeatbeltPolarity = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تنبيه فرامل اليد أثناء السير"; AppLanguage.EN -> "Handbrake While Moving"; AppLanguage.FA -> "هشدار ترمز دستی در حرکت" },
            settings.alertHandbrakeEnabled
        ) { v -> onUpdateSettings { it.copy(alertHandbrakeEnabled = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تنبيهات ضغط وحساسات الإطارات"; AppLanguage.EN -> "TPMS Alerts"; AppLanguage.FA -> "هشدار فشار تایرها" },
            settings.alertTpmsEnabled
        ) { v -> onUpdateSettings { it.copy(alertTpmsEnabled = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تنبيه بقاء الأنوار مضاءة"; AppLanguage.EN -> "Lights Left On Alert"; AppLanguage.FA -> "هشدار روشن ماندن چراغ‌ها" },
            settings.alertLightsLeftOnEnabled
        ) { v -> onUpdateSettings { it.copy(alertLightsLeftOnEnabled = v) } }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(strings.dangerAlertsTitle, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(strings.dangerAlertsDesc, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SettingSwitch(strings.dangerAlertsTitle, settings.dangerAlertsEnabled) { v ->
                onUpdateSettings { it.copy(dangerAlertsEnabled = v) }
            }
            if (settings.dangerAlertsEnabled) {
                SettingSwitch(strings.dangerDoorMovingLabel, settings.dangerDoorWhileMovingEnabled) { v ->
                    onUpdateSettings { it.copy(dangerDoorWhileMovingEnabled = v) }
                }
                SettingSwitch(strings.dangerSeatbeltMovingLabel, settings.dangerSeatbeltWhileMovingEnabled) { v ->
                    onUpdateSettings { it.copy(dangerSeatbeltWhileMovingEnabled = v) }
                }
                SettingSwitch(strings.dangerHandbrakeMovingLabel, settings.dangerHandbrakeWhileMovingEnabled) { v ->
                    onUpdateSettings { it.copy(dangerHandbrakeWhileMovingEnabled = v) }
                }
                Text("${strings.dangerCooldownLabel}: ${settings.dangerRepeatCooldownSec}s")
                Slider(
                    value = settings.dangerRepeatCooldownSec.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(dangerRepeatCooldownSec = v.toInt()) } },
                    valueRange = 8f..60f
                )
            }
        }

        SettingSwitch(strings.smartAlertFilteringLabel, settings.smartAlertFilteringEnabled) { v ->
            onUpdateSettings { it.copy(smartAlertFilteringEnabled = v) }
        }
        SettingSwitch(
            "${when (lang) { AppLanguage.AR -> "تنبيه تجاوز السرعة"; AppLanguage.EN -> "Overspeed Alert"; AppLanguage.FA -> "هشدار سرعت غیرمجاز" }} (${settings.overspeedThresholdKmh} ${strings.speedUnitKmh})",
            settings.alertOverspeedEnabled
        ) { v -> onUpdateSettings { it.copy(alertOverspeedEnabled = v) } }
        SettingSwitch(strings.overspeedVoiceLabel, settings.alertOverspeedVoiceEnabled) { v ->
            onUpdateSettings { it.copy(alertOverspeedVoiceEnabled = v) }
        }
        Slider(
            value = settings.overspeedThresholdKmh.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(overspeedThresholdKmh = v.toInt()) } },
            valueRange = 80f..180f
        )
        SettingSwitch(
            "${when (lang) { AppLanguage.AR -> "ساعات الهدوء"; AppLanguage.EN -> "Quiet Hours"; AppLanguage.FA -> "ساعات سکوت" }} (${settings.quietStartHour}:00–${settings.quietEndHour}:00)",
            settings.quietHoursEnabled
        ) { v -> onUpdateSettings { it.copy(quietHoursEnabled = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تنبيه نسيان الريموت (تجريبي)"; AppLanguage.EN -> "Experimental Remote-Key Alert"; AppLanguage.FA -> "هشدار جا ماندن ریموت (آزمایشی)" },
            settings.experimentalRemoteKeyAlertEnabled
        ) { v -> onUpdateSettings { it.copy(experimentalRemoteKeyAlertEnabled = v) } }

        Text(strings.testArabicVoiceBtn, fontWeight = FontWeight.Bold)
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
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = strings.testArabicVoiceBtn, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun AppsNavExitSection(
    settings: LauncherSettings,
    navApps: List<AppInfo>,
    hasOverlayPermission: Boolean,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onSetFloatingReturn: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onEmergencyExit: () -> Unit
) {
    val lang = settings.language
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = when (lang) { AppLanguage.AR -> "تطبيق الملاحة المفضل"; AppLanguage.EN -> "Preferred Navigation App"; AppLanguage.FA -> "برنامه مسیریابی پیش‌فرض" },
            fontWeight = FontWeight.Bold
        )
        if (navApps.isEmpty()) {
            Text(strings.toastNoNavApp, style = MaterialTheme.typography.bodyMedium)
        } else {
            navApps.forEach { app ->
                FilterChip(
                    selected = settings.preferredNavPackage == app.packageName,
                    onClick = { onUpdateSettings { it.copy(preferredNavPackage = app.packageName) } },
                    label = { Text("${app.label} (${app.packageName})") }
                )
            }
        }

        SettingSwitch(strings.floatingReturnLabel, settings.floatingReturnEnabled) {
            onSetFloatingReturn(it)
        }
        Text(strings.floatingReturnHint, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!hasOverlayPermission) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CockpitColors.StatusWarning.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.overlayPermissionNeeded, style = MaterialTheme.typography.labelMedium, color = CockpitColors.StatusWarning, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = onRequestOverlayPermission) { Text(strings.grantPermission) }
            }
        }

        Text(
            text = when (lang) { AppLanguage.AR -> "التكاملات التجريبية (اختياري)"; AppLanguage.EN -> "Experimental Integrations"; AppLanguage.FA -> "قابلیت‌های آزمایشی" },
            fontWeight = FontWeight.Bold
        )
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "التحكم في صوت A2DP (تجريبي)"; AppLanguage.EN -> "Experimental BT A2DP Acquire"; AppLanguage.FA -> "اتصال آزمایشی A2DP" },
            settings.experimentalBtAcquireEnabled
        ) { v -> onUpdateSettings { it.copy(experimentalBtAcquireEnabled = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "موجة AM وبحث التردد (تجريبي)"; AppLanguage.EN -> "Experimental AM / Radio Scan"; AppLanguage.FA -> "رادیو AM و اسکن آزمایشی" },
            settings.experimentalAmRdsEnabled
        ) { v -> onUpdateSettings { it.copy(experimentalAmRdsEnabled = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "الرد والإنهاء التجريبي للمكالمات"; AppLanguage.EN -> "Experimental BT Call Hook"; AppLanguage.FA -> "پاسخ تماس آزمایشی" },
            settings.experimentalCallControlEnabled
        ) { v -> onUpdateSettings { it.copy(experimentalCallControlEnabled = v) } }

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
    lang: AppLanguage,
    mappings: List<SteeringMappingEntity>,
    lastHardKeyCode: Int?,
    onUpdateMapping: (Int, String, SteeringButtonAction) -> Unit,
    onReset: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when (lang) {
                    AppLanguage.AR -> "آخر زر مضغوط من المقود: ${lastHardKeyCode?.toString() ?: "لم يُضغط"}"
                    AppLanguage.EN -> "Last Steering Button Code: ${lastHardKeyCode?.toString() ?: "None"}"
                    AppLanguage.FA -> "آخرین کلید فشرده‌شده فرمان: ${lastHardKeyCode?.toString() ?: "نامشخص"}"
                },
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedButton(onClick = onReset) {
                Text(when (lang) { AppLanguage.AR -> "استعادة الافتراضي"; AppLanguage.EN -> "Reset Defaults"; AppLanguage.FA -> "پیش‌فرض" })
            }
        }

        if (lastHardKeyCode != null) {
            val existing = mappings.firstOrNull { it.mcuCode == lastHardKeyCode }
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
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
                    color = MaterialTheme.colorScheme.primary
                )
                Box {
                    Button(
                        onClick = { assignExpanded = true },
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
                                    onUpdateMapping(lastHardKeyCode, labelName, action)
                                    assignExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        mappings.forEach { m ->
            var expanded by remember(m.mcuCode) { mutableStateOf(false) }
            val currentAction = remember(m.actionName) {
                runCatching { SteeringButtonAction.valueOf(m.actionName) }.getOrDefault(SteeringButtonAction.NONE)
            }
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
                    OutlinedButton(onClick = { expanded = true }) { Text(steeringActionLabel(currentAction, lang)) }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        SteeringButtonAction.entries.forEach { action ->
                            DropdownMenuItem(
                                text = { Text(steeringActionLabel(action, lang)) },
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
    val lang = settings.language
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = when (lang) { AppLanguage.AR -> "مصدر قراءة عداد المسافات"; AppLanguage.EN -> "Odometer Source Preference"; AppLanguage.FA -> "منبع کیلومترشمار" },
            fontWeight = FontWeight.Bold
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OdometerPreference.entries.forEach { pref ->
                FilterChip(
                    selected = settings.odometerPreference == pref,
                    onClick = { onUpdateSettings { it.copy(odometerPreference = pref) } },
                    label = { Text(odometerPrefLabel(pref, lang)) }
                )
            }
        }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "حفظ إحداثيات GPS للرحلات محلياً"; AppLanguage.EN -> "Save GPS Coordinates in Local Trips"; AppLanguage.FA -> "ذخیره مختصات GPS در تاریخچه سفر" },
            settings.saveGpsTripLocations
        ) { v -> onUpdateSettings { it.copy(saveGpsTripLocations = v) } }

        SettingSwitch(strings.diagLoggingEnabled, settings.diagnosticFileLoggingEnabled) { v ->
            onUpdateSettings { it.copy(diagnosticFileLoggingEnabled = v) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onClearTrips) { Text(strings.clearHistoryBtn) }
            OutlinedButton(onClick = onClearAlerts) {
                Text(when (lang) { AppLanguage.AR -> "مسح التنبيهات"; AppLanguage.EN -> "Clear Alerts"; AppLanguage.FA -> "پاک‌کردن هشدارها" })
            }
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

@Composable
private fun SettingSwitchWithTag(
    label: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
