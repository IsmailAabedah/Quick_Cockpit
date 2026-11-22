package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.alerts.ArabicAudioClip
import com.example.alerts.ArabicTtsStatus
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
        // Compact 42.dp Settings Search Bar (#5)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = strings.searchSettingsHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        if (it.isNotBlank()) {
                            val idx = categories.indexOfFirst { c -> c.contains(it, ignoreCase = true) }
                            if (idx >= 0) selectedCategory = idx
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().testTag("settings_search_input")
                )
            }
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            hasWriteSettingsPermission = hasWriteSettingsPermission,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onSetMcuSoundKey = onSetMcuSoundKey,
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

private fun layoutLabel(layout: DashboardLayoutType, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (layout) {
        DashboardLayoutType.LUXURY_COCKPIT -> "كوكبيت فاخرة (عداد بإبرة + سيارة 3D)"
        DashboardLayoutType.SPORT_DIGITAL -> "رياضية رقمية (عداد أشرطة عريض)"
        DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "كلاسيكية متناظرة (ثنائية الأبراج)"
        DashboardLayoutType.MINIMAL_DRIVE -> "قيادة هادئة (تركيز وساعة كبيرة)"
        DashboardLayoutType.INFORMATION_TRIP -> "شاشة المعلومات والرحلة والضغط"
        DashboardLayoutType.WIDE_MEDIA -> "الوسائط والملاحة العريضة"
    }
    AppLanguage.EN -> when (layout) {
        DashboardLayoutType.LUXURY_COCKPIT -> "Luxury Cockpit (Needle + 3D Car)"
        DashboardLayoutType.SPORT_DIGITAL -> "Sport Digital Bars"
        DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "Classic Dual Cluster"
        DashboardLayoutType.MINIMAL_DRIVE -> "Minimal Night Drive"
        DashboardLayoutType.INFORMATION_TRIP -> "Trip & TPMS Matrix"
        DashboardLayoutType.WIDE_MEDIA -> "Wide Media & Navigation"
    }
    AppLanguage.FA -> when (layout) {
        DashboardLayoutType.LUXURY_COCKPIT -> "کاکپیت لوکس (عقربه‌ای + خودرو 3D)"
        DashboardLayoutType.SPORT_DIGITAL -> "اسپرت دیجیتال"
        DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "کلاسیک خودرویی"
        DashboardLayoutType.MINIMAL_DRIVE -> "رانندگی خلوت"
        DashboardLayoutType.INFORMATION_TRIP -> "اطلاعات سفر و TPMS"
        DashboardLayoutType.WIDE_MEDIA -> "رسانه و مسیریابی عریض"
    }
}

private fun paletteLabel(p: ThemePalette, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (p) {
        ThemePalette.MIDNIGHT_LUXURY -> "أزرق ليلي"
        ThemePalette.OBSIDIAN_SPORT -> "أحمر رياضي"
        ThemePalette.DAYLIGHT_SILVER -> "فضي نهاري"
        ThemePalette.EMERALD_DRIVE -> "زمردي"
        ThemePalette.CUSTOM_ACCENT -> "لون مخصص"
    }
    AppLanguage.EN -> p.name.replace('_', ' ')
    AppLanguage.FA -> when (p) {
        ThemePalette.MIDNIGHT_LUXURY -> "سرمه‌ای شبانه"
        ThemePalette.OBSIDIAN_SPORT -> "قرمز اسپرت"
        ThemePalette.DAYLIGHT_SILVER -> "نقره‌ای روز"
        ThemePalette.EMERALD_DRIVE -> "زمردی"
        ThemePalette.CUSTOM_ACCENT -> "رنگ دلخواه"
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
    val lang = settings.language
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = when (lang) {
                AppLanguage.AR -> "السمات والتخطيطات الستة (6 أنماط متميزة)"
                AppLanguage.EN -> "Dashboard Layouts (6 Styles)"
                AppLanguage.FA -> "چیدمان‌های داشبورد (۶ طرح مجزا)"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        DashboardLayoutType.entries.forEach { layout ->
            val activeLabel = when (lang) { AppLanguage.AR -> "نشط"; AppLanguage.EN -> "Active"; AppLanguage.FA -> "فعال" }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(layoutLabel(layout, lang), fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onPreviewLayout(layout) }) { Text(strings.previewLayout) }
                    Button(
                        onClick = { onApplyLayout(layout) },
                        enabled = settings.layout != layout
                    ) { Text(if (settings.layout == layout) activeLabel else strings.applyLayout) }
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
                FilterChip(selected = settings.dayNightMode == m, onClick = { onUpdateSettings { it.copy(dayNightMode = m) } }, label = { Text(m.name) })
            }
            GaugeStyle.entries.forEach { g ->
                FilterChip(selected = settings.gaugeStyle == g, onClick = { onUpdateSettings { it.copy(gaugeStyle = g) } }, label = { Text(g.name) })
            }
        }

        Text(
            text = when (lang) { AppLanguage.AR -> "شدة الحركة والأنيميشن"; AppLanguage.EN -> "Animation Intensity"; AppLanguage.FA -> "میزان انیمیشن" },
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AnimationIntensity.entries.forEach { a ->
                FilterChip(selected = settings.animationIntensity == a, onClick = { onUpdateSettings { it.copy(animationIntensity = a) } }, label = { Text(a.name) })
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
        ) { v -> onUpdateSettings { it.copy(showWeatherCard = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "إظهار بطاقة الموسيقى بالرئيسية"; AppLanguage.EN -> "Show Media Card"; AppLanguage.FA -> "نمایش کارت پخش در خانه" },
            settings.showMediaCard
        ) { v -> onUpdateSettings { it.copy(showMediaCard = v) } }
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "تفعيل ساعة التوقف عند الخمول"; AppLanguage.EN -> "Idle Screensaver Enabled"; AppLanguage.FA -> "محافظ صفحه ساعت استندبای" },
            settings.screensaverEnabled
        ) { v -> onUpdateSettings { it.copy(screensaverEnabled = v) } }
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
                FilterChip(selected = settings.numeralStyle == n, onClick = { onUpdateSettings { it.copy(numeralStyle = n) } }, label = { Text(n.name) })
            }
            CalendarType.entries.forEach { c ->
                FilterChip(selected = settings.calendarType == c, onClick = { onUpdateSettings { it.copy(calendarType = c) } }, label = { Text(c.name) })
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
                FilterChip(selected = settings.speedUnit == u, onClick = { onUpdateSettings { it.copy(speedUnit = u) } }, label = { Text(u.name) })
            }
            PressureUnit.entries.forEach { p ->
                FilterChip(selected = settings.pressureUnit == p, onClick = { onUpdateSettings { it.copy(pressureUnit = p) } }, label = { Text(p.name) })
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
    var volSlider by remember(mcuAudio.volume) { mutableFloatStateOf(mcuAudio.volume.toFloat()) }
    var bassSlider by remember(mcuAudio.bass) { mutableFloatStateOf(mcuAudio.bass.toFloat()) }
    var midSlider by remember(mcuAudio.mid) { mutableFloatStateOf(mcuAudio.mid.toFloat()) }
    var trebSlider by remember(mcuAudio.treble) { mutableFloatStateOf(mcuAudio.treble.toFloat()) }
    var brightSlider by remember(currentBrightness) { mutableFloatStateOf(currentBrightness.toFloat()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingSwitch(
            when (lang) { AppLanguage.AR -> "اكتشاف مصدر الوسائط النشط تلقائياً"; AppLanguage.EN -> "Auto-Detect Active Media Source"; AppLanguage.FA -> "تشخیص خودکار منبع صدا" },
            settings.autoDetectMediaSource
        ) { v -> onUpdateSettings { it.copy(autoDetectMediaSource = v) } }

        Text(when (lang) { AppLanguage.AR -> "المصدر المفضل"; AppLanguage.EN -> "Preferred Media Source"; AppLanguage.FA -> "منبع پیش‌فرض" }, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(MediaSourceType.RADIO, MediaSourceType.USB_MUSIC, MediaSourceType.BLUETOOTH_MUSIC, MediaSourceType.AUX).forEach { src ->
                FilterChip(selected = settings.preferredMediaSource == src, onClick = { onUpdateSettings { it.copy(preferredMediaSource = src) } }, label = { Text(src.name) })
            }
        }

        // Brightness WRITE_SETTINGS permission card (#16)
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

        Text(
            text = "${when (lang) { AppLanguage.AR -> "سطوع الشاشة"; AppLanguage.EN -> "Screen Brightness"; AppLanguage.FA -> "روشنایی صفحه" }}: ${brightSlider.toInt()} (20..230)",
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
            valueRange = 20f..230f
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRestoreBrightness) {
                Text(when (lang) { AppLanguage.AR -> "استعادة السطوع"; AppLanguage.EN -> "Restore Brightness"; AppLanguage.FA -> "بازگردانی روشنایی" })
            }
            OutlinedButton(onClick = onScreenOff) { Text(strings.screenOff) }
        }

        Text(
            text = "MCU (${if (mcuAudio.isMcuReachable) strings.liveBadge else strings.unavailable})",
            fontWeight = FontWeight.Bold
        )
        Text("${when (lang) { AppLanguage.AR -> "مستوى الصوت"; AppLanguage.EN -> "Master Volume"; AppLanguage.FA -> "ولوم اصلی" }} (SYS_VOL): ${volSlider.toInt()}")
        Slider(value = volSlider, onValueChange = { volSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("SYS_VOL", volSlider.toInt()) }, valueRange = 0f..40f)
        Text("${when (lang) { AppLanguage.AR -> "باس / ميد / تريبل"; AppLanguage.EN -> "Bass / Mid / Treble"; AppLanguage.FA -> "بیس / میدرنج / تریبل" }}: ${bassSlider.toInt()} / ${midSlider.toInt()} / ${trebSlider.toInt()}")
        Slider(value = bassSlider, onValueChange = { bassSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("bass", bassSlider.toInt()) }, valueRange = -10f..10f)
        Slider(value = midSlider, onValueChange = { midSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("SYS_MID", midSlider.toInt()) }, valueRange = -10f..10f)
        Slider(value = trebSlider, onValueChange = { trebSlider = it }, onValueChangeFinished = { onSetMcuSoundKey("treb", trebSlider.toInt()) }, valueRange = -10f..10f)

        SettingSwitch(when (lang) { AppLanguage.AR -> "كتم الصوت (SYS_MUTE)"; AppLanguage.EN -> "MCU Mute"; AppLanguage.FA -> "بی‌صدا" }, mcuAudio.isMuted) { onSetMcuSoundKey("SYS_MUTE", if (it) 1 else 0) }
        SettingSwitch(when (lang) { AppLanguage.AR -> "تعزيز الجهير (Loudness)"; AppLanguage.EN -> "Loudness"; AppLanguage.FA -> "Loudness" }, mcuAudio.isLoudness) { onSetMcuSoundKey("SYS_LOUD", if (it) 1 else 0) }
        SettingSwitch(when (lang) { AppLanguage.AR -> "نغمة اللمس (SYS_BEEP)"; AppLanguage.EN -> "Key Beep"; AppLanguage.FA -> "صدای لمس" }, mcuAudio.isBeepEnabled) { onSetMcuSoundKey("SYS_BEEP", if (it) 1 else 0) }

        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onRestoreMcuAudio) { Text(strings.restoreAudio) }
            OutlinedButton(onClick = onTriggerBeep) { Text("Beep") }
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
        // Real Arabic TTS Engine status badge (#17, #18)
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

        // Hazardous Driving Monitor section (#23)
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

        SettingSwitch(
            "${when (lang) { AppLanguage.AR -> "تنبيه تجاوز السرعة"; AppLanguage.EN -> "Overspeed Alert"; AppLanguage.FA -> "هشدار سرعت غیرمجاز" }} (${settings.overspeedThresholdKmh} km/h)",
            settings.alertOverspeedEnabled
        ) { v -> onUpdateSettings { it.copy(alertOverspeedEnabled = v) } }
        Slider(
            value = settings.overspeedThresholdKmh.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(overspeedThresholdKmh = v.toInt()) } },
            valueRange = 80f..180f
        )
        Text("${when (lang) { AppLanguage.AR -> "مستوى صوت التنبيهات"; AppLanguage.EN -> "Voice Volume"; AppLanguage.FA -> "شدت صدای هشدار" }}: ${settings.alertVoiceVolumePercent}%")
        Slider(
            value = settings.alertVoiceVolumePercent.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(alertVoiceVolumePercent = v.toInt()) } },
            valueRange = 10f..100f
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
                Text(clip.spokenTextAr)
                Icon(Icons.Filled.VolumeUp, contentDescription = strings.testArabicVoiceBtn, tint = MaterialTheme.colorScheme.primary)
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

        // Smart Floating Return Overlay + Permission banner (#21)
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
                    AppLanguage.AR -> "آخر رمز زر من المقود (MCU): ${lastHardKeyCode?.toString() ?: "لم يُضغط"}"
                    AppLanguage.EN -> "Last MCU Key Code: ${lastHardKeyCode?.toString() ?: "None pressed"}"
                    AppLanguage.FA -> "آخرین کد کلید فرمان (MCU): ${lastHardKeyCode?.toString() ?: "نامشخص"}"
                },
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedButton(onClick = onReset) {
                Text(when (lang) { AppLanguage.AR -> "استعادة الافتراضي"; AppLanguage.EN -> "Reset Defaults"; AppLanguage.FA -> "پیش‌فرض" })
            }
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
    val lang = settings.language
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = when (lang) { AppLanguage.AR -> "مصدر قراءة عداد المسافات"; AppLanguage.EN -> "Odometer Source Preference"; AppLanguage.FA -> "منبع کیلومترشمار" },
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OdometerPreference.entries.forEach { pref ->
                FilterChip(
                    selected = settings.odometerPreference == pref,
                    onClick = { onUpdateSettings { it.copy(odometerPreference = pref) } },
                    label = { Text(pref.name) }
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
