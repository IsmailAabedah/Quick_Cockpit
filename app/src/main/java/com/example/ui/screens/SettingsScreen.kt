package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.alerts.ArabicAudioClip
import com.example.alerts.ArabicTtsStatus
import com.example.data.SteeringMappingEntity
import com.example.model.AppInfo
import com.example.model.AudioEqPreset
import com.example.model.BtControlRoute
import com.example.model.DashboardLayoutType
import com.example.model.GaugeStyle
import com.example.model.LauncherSettings
import com.example.model.McuAudioSettings
import com.example.model.SteeringButtonAction
import com.example.model.ThemePalette
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.strings.CockpitStrings
import com.example.ui.strings.LocalizedStrings

private data class SettingsCategoryTab(
    val title: String,
    val icon: ImageVector,
    val keywords: String
)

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
    vehicleIlluminationOn: Boolean = false,
    hasLiveIlluminationSignal: Boolean = false,
    logicSourceId: Int = 4096,
    isBtRouteBAvailable: () -> Boolean = { false },
    onTestBtControlButton: (Int, BtControlRoute) -> Unit = { _, _ -> },
    onAdoptBtControlRoute: (Int, BtControlRoute) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.35f
    val sidebarScrollState = rememberScrollState()
    val contentScrollState = rememberScrollState()
    val sStrings = remember(settings.language) { LocalizedStrings.settings(settings.language) }

    val categories = remember(strings, sStrings) {
        listOf(
            SettingsCategoryTab(
                title = sStrings.settingsDisplayAppearance,
                icon = Icons.Filled.Palette,
                keywords = "سمة ثيم لون تخطيط عداد نهاري ليلي سكون توقف شاشة سطوع شريط علوي خط theme layout palette day night auto gauge screensaver brightness dim topbar font"
            ),
            SettingsCategoryTab(
                title = sStrings.settingsAudioMedia,
                icon = Icons.Filled.Equalizer,
                keywords = "صوت باس توازن توزيع معادل راديو وسائط بلوتوث اختبار أزرار موسيقى البلوتوث مسار كتم audio eq bass treble balance fade media volume mute loudness beep bluetooth button test a2dp"
            ),
            SettingsCategoryTab(
                title = strings.settingsAlertsVoice,
                icon = Icons.Filled.NotificationsActive,
                keywords = "تنبيه صوت عربي حزام باب صندوق فرامل سرعة ذكي نطق نبرة speech rate persona alert voice seatbelt door tpms overspeed quiet danger"
            ),
            SettingsCategoryTab(
                title = sStrings.settingsLanguageWeather,
                icon = Icons.Filled.Language,
                keywords = "لغة أرقام تقويم سرعة ضغط طقس ميل هجري فهرنهايت مدينة language numeral calendar unit weather speed pressure city"
            ),
            SettingsCategoryTab(
                title = sStrings.settingsNavSteering,
                icon = Icons.Filled.Navigation,
                keywords = "ملاحة خريطة زر عائم طوارئ مصنع تطبيقات مقود عجلة أزرار تحكم تجريبي navigation floating return exit steering wheel key mode"
            ),
            SettingsCategoryTab(
                title = sStrings.settingsVehicleSystem,
                icon = Icons.Filled.DirectionsCar,
                keywords = "عداد مسافة خصوصية رحلة سجل تفريغ إعادة ضبط تشخيص odometer trip privacy reset diagnostics logs"
            )
        )
    }

    LaunchedEffect(selectedCategory) {
        contentScrollState.scrollTo(0)
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        // Search Bar Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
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
                    onValueChange = { q ->
                        searchQuery = q
                        if (q.isNotBlank()) {
                            val idx = categories.indexOfFirst { it.title.contains(q, ignoreCase = true) }
                                .takeIf { it >= 0 }
                                ?: categories.indexOfFirst { it.keywords.contains(q, ignoreCase = true) }
                            if (idx >= 0) selectedCategory = idx
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_input")
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { searchQuery = "" },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = strings.cancel,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Split Pane: Category Rail + Redesigned Content Canvas
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            CockpitGlassCard(
                modifier = Modifier
                    .weight(if (compact) 0.42f else 0.36f)
                    .fillMaxHeight(),
                contentPadding = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(sidebarScrollState),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    categories.forEachIndexed { idx, cat ->
                        val active = selectedCategory == idx
                        val inactiveBg = if (isDark) Color(0xFF141E30) else Color(0xFFF1F5F9)
                        val inactiveBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (active) primary.copy(alpha = if (isDark) 0.20f else 0.14f) else inactiveBg)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) primary else inactiveBorder,
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .clickable { selectedCategory = idx }
                                .padding(horizontal = 10.dp, vertical = if (compact) 7.dp else 9.dp)
                                .testTag("settings_cat_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (active) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(18.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(primary)
                                )
                            }
                            Icon(
                                imageVector = cat.icon,
                                contentDescription = null,
                                tint = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = cat.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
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
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(contentScrollState),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (selectedCategory) {
                        0 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HomeCockpitCustomizationCard(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                            DisplayAppearanceSection(
                                settings = settings,
                                currentBrightness = currentBrightness,
                                hasWriteSettingsPermission = hasWriteSettingsPermission,
                                vehicleIlluminationOn = vehicleIlluminationOn,
                                hasLiveIlluminationSignal = hasLiveIlluminationSignal,
                                strings = strings,
                                onUpdateSettings = onUpdateSettings,
                                onPreviewLayout = onPreviewLayout,
                                onApplyLayout = onApplyLayout,
                                onLaunchScreensaver = onLaunchScreensaver,
                                onRefreshWeather = onRefreshWeather,
                                onSetBrightness = onSetBrightness,
                                onRequestWriteSettingsPermission = onRequestWriteSettingsPermission,
                                onRestoreBrightness = onRestoreBrightness,
                                onScreenOff = onScreenOff
                            )
                        }
                        1 -> AudioMediaSection(
                            settings = settings,
                            mcuAudio = mcuAudio,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onSetMcuSoundKey = onSetMcuSoundKey,
                            onApplyEqPreset = onApplyEqPreset,
                            onRestoreMcuAudio = onRestoreMcuAudio,
                            onTriggerBeep = onTriggerBeep,
                            onOpenFactorySound = onOpenFactorySound,
                            onOpenFactoryEq = onOpenFactoryEq,
                            logicSourceId = logicSourceId,
                            isBtRouteBAvailable = isBtRouteBAvailable,
                            onTestBtControlButton = onTestBtControlButton,
                            onAdoptBtControlRoute = onAdoptBtControlRoute
                        )
                        2 -> AlertsVoiceSection(
                            settings = settings,
                            ttsStatus = ttsStatus,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onTestArabicClip = onTestArabicClip,
                            onTestArabicToneOnly = onTestArabicToneOnly
                        )
                        3 -> LanguageWeatherSection(
                            settings = settings,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onRefreshWeather = onRefreshWeather
                        )
                        4 -> NavAppsSteeringSection(
                            settings = settings,
                            navApps = navApps,
                            steeringMappings = steeringMappings,
                            lastHardKeyCode = lastHardKeyCode,
                            hasOverlayPermission = hasOverlayPermission,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onSetFloatingReturn = onSetFloatingReturn,
                            onRequestOverlayPermission = onRequestOverlayPermission,
                            onEmergencyExit = onEmergencyExit,
                            onUpdateSteeringMapping = onUpdateSteeringMapping,
                            onResetSteeringMappings = onResetSteeringMappings
                        )
                        else -> VehicleSystemSection(
                            settings = settings,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onClearTrips = onClearTrips,
                            onClearAlerts = onClearAlerts,
                            onResetSettings = onResetSettings
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}


@Composable
private fun HomeCockpitCustomizationCard(
    settings: LauncherSettings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit
) {
    val compact = LocalCockpitMetrics.current.isCompactHeadUnit
    val swatches = listOf(
        0xFF45C7D8L,
        0xFFE3AE55L,
        0xFF88A9FFL,
        0xFFAC91F2L,
        0xFF42B98AL,
        0xFFE87979L
    )
    val title = when (settings.language) {
        com.example.model.AppLanguage.AR -> "مقصورة مخصصة"
        com.example.model.AppLanguage.FA -> "کاکپیت سفارشی"
        com.example.model.AppLanguage.EN -> "Custom cockpit"
    }
    val description = when (settings.language) {
        com.example.model.AppLanguage.AR -> "اختيار اللون يفعّل المقصورة الفاخرة بالعداد الرقمي، ثم حدّد العناصر التي تريد إبقاءها في الصفحة الرئيسية."
        com.example.model.AppLanguage.FA -> "رنگ نورپردازی و اجزای صفحه اصلی را انتخاب کنید."
        com.example.model.AppLanguage.EN -> "Choose the accent lighting and the modules shown on the home dashboard."
    }
    CockpitGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = Color(settings.customAccentHex),
        highlighted = settings.palette == ThemePalette.CUSTOM_ACCENT,
        contentPadding = if (compact) 9.dp else 12.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                swatches.forEach { hex ->
                    val selected = settings.palette == ThemePalette.CUSTOM_ACCENT && settings.customAccentHex == hex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .size(if (compact) 25.dp else 29.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                            .clickable {
                                onUpdateSettings {
                                    it.copy(
                                        layout = com.example.model.DashboardLayoutType.LUXURY_COCKPIT,
                                        gaugeStyle = GaugeStyle.DIGITAL,
                                        palette = ThemePalette.CUSTOM_ACCENT,
                                        customAccentHex = hex
                                    )
                                }
                            }
                    )
                }
            }
            HomeCockpitOption(
                label = when (settings.language) {
                    com.example.model.AppLanguage.AR -> "مجسم السيارة ثلاثي الأبعاد"
                    com.example.model.AppLanguage.FA -> "مدل سه‌بعدی خودرو"
                    com.example.model.AppLanguage.EN -> "3D vehicle model"
                },
                checked = settings.showVehicleGraphic,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(showVehicleGraphic = enabled) } }
            )
            HomeCockpitOption(
                label = when (settings.language) {
                    com.example.model.AppLanguage.AR -> "شريط الحساسات أسفل المجسم"
                    com.example.model.AppLanguage.FA -> "نوار حسگرهای خودرو"
                    com.example.model.AppLanguage.EN -> "Live vehicle sensor strip"
                },
                checked = settings.homeShowSensors,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(homeShowSensors = enabled) } }
            )
            HomeCockpitOption(
                label = when (settings.language) {
                    com.example.model.AppLanguage.AR -> "مشغل الموسيقى ومصادر الصوت"
                    com.example.model.AppLanguage.FA -> "پخش‌کننده و منابع صدا"
                    com.example.model.AppLanguage.EN -> "Media player and source selector"
                },
                checked = settings.showMediaCard,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(showMediaCard = enabled) } }
            )
            HomeCockpitOption(
                label = when (settings.language) {
                    com.example.model.AppLanguage.AR -> "تطبيق الملاحة المفضّل"
                    com.example.model.AppLanguage.FA -> "برنامه مسیریابی دلخواه"
                    com.example.model.AppLanguage.EN -> "Preferred navigation app"
                },
                checked = settings.homeShowNavShortcut,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(homeShowNavShortcut = enabled) } }
            )
            HomeCockpitOption(
                label = when (settings.language) {
                    com.example.model.AppLanguage.AR -> "ملخص الرحلة"
                    com.example.model.AppLanguage.FA -> "خلاصه سفر"
                    com.example.model.AppLanguage.EN -> "Trip summary"
                },
                checked = settings.showTripCard,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(showTripCard = enabled) } }
            )
            HomeCockpitOption(
                label = when (settings.language) {
                    com.example.model.AppLanguage.AR -> "اختصارات التطبيقات المثبّتة"
                    com.example.model.AppLanguage.FA -> "میانبر برنامه‌های سنجاق‌شده"
                    com.example.model.AppLanguage.EN -> "Pinned app shortcuts"
                },
                checked = settings.homeShowPinnedApps,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(homeShowPinnedApps = enabled) } }
            )
        }
    }
}

@Composable
private fun HomeCockpitOption(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

