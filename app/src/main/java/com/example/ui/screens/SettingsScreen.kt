package com.example.ui.screens

import com.example.ui.components.CockpitAnimatedContent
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
    onExportSettingsBackup: () -> Unit,
    onImportSettingsBackup: () -> Unit,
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
                keywords = "سمة ثيم لون تخطيط عداد نهاري ليلي سكون توقف شاشة سطوع شريط علوي خط ترحيب قيادة وضع القيادة welcome startup drive driving mode theme layout palette day night auto gauge screensaver brightness dim topbar font"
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
                keywords = "عداد مسافة خصوصية رحلة سجل تفريغ إعادة ضبط تشخيص نسخ احتياطي استعادة إعدادات backup restore settings odometer trip privacy reset diagnostics logs"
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
                    CockpitAnimatedContent(
                        targetState = selectedCategory,
                        modifier = Modifier.fillMaxWidth()
                    ) { category ->
                        when (category) {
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
                                onApplyLayout = { layout ->
                                    onUpdateSettings { it.copy(homeCustomLayoutEnabled = false) }
                                    onApplyLayout(layout)
                                },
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
                            onResetSettings = onResetSettings,
                            onExportSettingsBackup = onExportSettingsBackup,
                            onImportSettingsBackup = onImportSettingsBackup
                        )
                        }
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
    val lang = settings.language
    val allModules = listOf(
        "speed" to when (lang) {
            com.example.model.AppLanguage.AR -> "عداد السرعة"
            com.example.model.AppLanguage.FA -> "سرعت‌سنج"
            com.example.model.AppLanguage.EN -> "Speedometer"
        },
        "vehicle" to when (lang) {
            com.example.model.AppLanguage.AR -> "مجسم السيارة التفاعلي"
            com.example.model.AppLanguage.FA -> "مدل تعاملی خودرو"
            com.example.model.AppLanguage.EN -> "Interactive vehicle model"
        },
        "media" to when (lang) {
            com.example.model.AppLanguage.AR -> "مشغل الموسيقى"
            com.example.model.AppLanguage.FA -> "پخش‌کننده موسیقی"
            com.example.model.AppLanguage.EN -> "Media player"
        },
        "navigation" to when (lang) {
            com.example.model.AppLanguage.AR -> "اختصار الملاحة"
            com.example.model.AppLanguage.FA -> "میانبر مسیریابی"
            com.example.model.AppLanguage.EN -> "Navigation shortcut"
        },
        "sensors" to when (lang) {
            com.example.model.AppLanguage.AR -> "حالة الحساسات"
            com.example.model.AppLanguage.FA -> "وضعیت حسگرها"
            com.example.model.AppLanguage.EN -> "Live sensors"
        },
        "trip" to when (lang) {
            com.example.model.AppLanguage.AR -> "بيانات الرحلة"
            com.example.model.AppLanguage.FA -> "اطلاعات سفر"
            com.example.model.AppLanguage.EN -> "Trip information"
        }
    )
    val activeOrder = remember(settings.homeModuleOrder) {
        settings.homeModuleOrder.split(",").map { it.trim() }.filter { key -> allModules.any { it.first == key } }.distinct()
    }
    val title = when (lang) {
        com.example.model.AppLanguage.AR -> "محرر الشاشة الرئيسية"
        com.example.model.AppLanguage.FA -> "ویرایشگر صفحه اصلی"
        com.example.model.AppLanguage.EN -> "Home screen editor"
    }
    val description = when (lang) {
        com.example.model.AppLanguage.AR -> "أنشئ تخطيطك الخاص بعيداً عن القوالب الجاهزة. اختر العناصر ورتّب ظهورها، وسيتكيّف حجمها مع مساحة الشاشة المتاحة."
        com.example.model.AppLanguage.FA -> "چیدمان دلخواه خود را بسازید؛ اجزا را انتخاب و مرتب کنید تا با اندازه نمایشگر سازگار شوند."
        com.example.model.AppLanguage.EN -> "Build your own layout instead of using a preset. Choose and reorder modules; their size adapts to the available display area."
    }
    CockpitGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = MaterialTheme.colorScheme.primary,
        highlighted = settings.homeCustomLayoutEnabled,
        contentPadding = if (compact) 9.dp else 12.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)) {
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
            HomeCockpitOption(
                label = when (lang) {
                    com.example.model.AppLanguage.AR -> "استخدام تخطيطي المخصص بدلاً من الثيم الجاهز"
                    com.example.model.AppLanguage.FA -> "استفاده از چیدمان سفارشی به‌جای قالب آماده"
                    com.example.model.AppLanguage.EN -> "Use my custom layout instead of a preset"
                },
                checked = settings.homeCustomLayoutEnabled,
                onCheckedChange = { enabled ->
                    onUpdateSettings {
                        it.copy(
                            homeCustomLayoutEnabled = enabled,
                            layout = if (enabled) DashboardLayoutType.LUXURY_COCKPIT else it.layout
                        )
                    }
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            )
            Text(
                text = when (lang) {
                    com.example.model.AppLanguage.AR -> "العناصر وترتيبها"
                    com.example.model.AppLanguage.FA -> "اجزا و ترتیب نمایش"
                    com.example.model.AppLanguage.EN -> "Modules and order"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            allModules.forEach { (key, label) ->
                val index = activeOrder.indexOf(key)
                val enabled = index >= 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.30f else 0.15f))
                        .padding(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val mutable = activeOrder.toMutableList()
                            if (index > 0) {
                                val previous = mutable[index - 1]
                                mutable[index - 1] = key
                                mutable[index] = previous
                                onUpdateSettings { it.copy(homeModuleOrder = mutable.joinToString(",")) }
                            }
                        },
                        enabled = key != "speed" && enabled && index > 0,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Text(
                            text = "↑",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            val mutable = activeOrder.toMutableList()
                            if (index >= 0 && index < mutable.lastIndex) {
                                val next = mutable[index + 1]
                                mutable[index + 1] = key
                                mutable[index] = next
                                onUpdateSettings { it.copy(homeModuleOrder = mutable.joinToString(",")) }
                            }
                        },
                        enabled = key != "speed" && enabled && index >= 0 && index < activeOrder.lastIndex,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Text(
                            text = "↓",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enabled,
                        enabled = key != "speed",
                        onCheckedChange = { checked ->
                            val mutable = activeOrder.toMutableList()
                            if (checked && key !in mutable) mutable.add(key)
                            if (!checked) mutable.remove(key)
                            onUpdateSettings { it.copy(homeModuleOrder = mutable.joinToString(",")) }
                        },
                        modifier = Modifier.size(44.dp, 30.dp)
                    )
                }
            }
            HomeCockpitOption(
                label = when (lang) {
                    com.example.model.AppLanguage.AR -> "إظهار اختصارات التطبيقات المثبّتة أسفل الرئيسية"
                    com.example.model.AppLanguage.FA -> "نمایش میانبر برنامه‌های سنجاق‌شده"
                    com.example.model.AppLanguage.EN -> "Show pinned app shortcuts along the bottom"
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

