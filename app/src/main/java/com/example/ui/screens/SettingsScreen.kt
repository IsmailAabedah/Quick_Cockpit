package com.example.ui.screens

import android.os.Build
import com.example.ui.theme.NumeralFormatter

import com.example.ui.touch.touchFeedbackClickable

import com.example.ui.touch.rememberTouchFeedbackInteractionSource
import com.example.ui.touch.rememberTouchFeedbackCheckedChange

import com.example.ui.components.CockpitIconContainer

import com.example.data.backup.BackupUiState
import com.example.data.backup.BackupFileBrowserMode
import com.example.data.backup.BackupLocation
import com.example.ui.components.CockpitAnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.DashboardLayoutType
import com.example.model.GaugeStyle
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSecondaryButton
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.LocalSettingsAccordionController
import com.example.ui.components.SettingsAccordionController
import com.example.ui.components.SettingsSectionBlock
import com.example.ui.strings.CockpitStrings
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.LocalCockpitDesignTokens
import java.io.File

private data class SettingsSearchTarget(
    val title: String,
    val category: Int,
    val sectionKey: String,
    val keywords: String
)

private data class SettingsCategoryTab(
    val title: String,
    val icon: ImageVector,
    val keywords: String
)

@Composable
fun SettingsScreen(
    settings: LauncherSettings,
    navApps: List<AppInfo>,
    currentBrightness: Int,
    hasWriteSettingsPermission: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityServiceConnected: Boolean,
    ttsStatus: ArabicTtsStatus,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onPreviewLayout: (DashboardLayoutType) -> Unit,
    onApplyLayout: (DashboardLayoutType) -> Unit,
    onLaunchScreensaver: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSetWeatherUseVehicleLocation: (Boolean) -> Unit,
    onSelectWeatherCity: (String, Double, Double) -> Unit,
    onSetBrightness: (Int) -> Unit,
    onRequestWriteSettingsPermission: (Int?) -> Unit,
    onRestoreBrightness: () -> Unit,
    onScreenOff: () -> Unit,
    onTestArabicClip: (ArabicAudioClip) -> Unit,
    onTestArabicToneOnly: (ArabicAudioClip) -> Unit,
    onSetFloatingReturn: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onEmergencyExit: () -> Unit,
    onClearTrips: () -> Unit,
    onClearAlerts: () -> Unit,
    onResetSettings: () -> Unit,
    backupUiState: BackupUiState,
    onCreateCentralBackup: (Set<String>) -> Unit,
    onChooseCentralRestore: () -> Unit,
    onConfirmCentralRestore: (Set<String>) -> Unit,
    onDismissCentralRestorePreview: () -> Unit,
    onChooseCentralBackupFolder: () -> Unit,
    onToggleCentralAutoBackup: (Boolean) -> Unit,
    onSetCentralBackupRetention: (Int) -> Unit,
    onDismissCentralBackupMessage: () -> Unit,
    onRefreshCentralBackupStatus: () -> Unit,
    onCreateCentralBackupFile: (File, Set<String>) -> Unit,
    onPreviewCentralRestoreFile: (File) -> Unit,
    onChooseCentralBackupLocation: (BackupLocation) -> Unit,
    vehicleIlluminationOn: Boolean = false,
    hasLiveIlluminationSignal: Boolean = false,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showBackupManager by remember { mutableStateOf(false) }
    var backupBrowserMode by remember { mutableStateOf<BackupFileBrowserMode?>(null) }
    var pendingFileBackupModules by remember { mutableStateOf(emptySet<String>()) }
    val usesDirectBackupBrowser = Build.VERSION.SDK_INT <= 28
    val metrics = LocalCockpitMetrics.current
    val tokens = LocalCockpitDesignTokens.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    val controlShape = androidx.compose.foundation.shape.RoundedCornerShape(tokens.controlCornerRadius)
    val sidebarScrollState = rememberScrollState()
    val contentScrollState = rememberScrollState()
    val sStrings = remember(settings.language) { LocalizedStrings.settings(settings.language) }

    val categories = remember(strings, sStrings) {
        listOf(
            SettingsCategoryTab(
                title = sStrings.settingsDisplayAppearance,
                icon = Icons.Filled.Palette,
                keywords = "سمة ثيم لون تخطيط عداد نهاري ليلي سكون توقف شاشة سطوع شريط علوي خط ترحيب قيادة وضع القيادة لمس ضغط نقرة صوت النقر touch feedback click sound volume welcome startup drive driving mode theme layout palette day night auto gauge screensaver brightness dim topbar font"
            ),
            SettingsCategoryTab(
                title = when (settings.language) {
                    AppLanguage.AR -> "إعدادات الوسائط"
                    AppLanguage.EN -> "MEDIA PREFERENCES"
                    AppLanguage.FA -> "تنظیمات رسانه"
                },
                icon = Icons.Filled.MusicNote,
                keywords = "مصدر الوسائط الافتراضي راديو USB بلوتوث AUX اكتشاف تلقائي preferred source radio bluetooth usb aux media"
            ),
            SettingsCategoryTab(
                title = strings.settingsAlertsVoice,
                icon = Icons.Filled.NotificationsActive,
                keywords = "تنبيه صوت عربي حزام باب صندوق فرامل سرعة ذكي نطق نبرة speech rate persona alert voice seatbelt door tpms overspeed quiet danger"
            ),
            SettingsCategoryTab(
                title = when (settings.language) {
                    AppLanguage.AR -> "اللغة والوحدات"
                    AppLanguage.EN -> "LANGUAGE & UNITS"
                    AppLanguage.FA -> "زبان و واحدها"
                },
                icon = Icons.Filled.Language,
                keywords = "لغة أرقام تقويم ساعة ميل هجري فهرنهايت قياس وحدات language numeral calendar measurement units speed pressure"
            ),
            SettingsCategoryTab(
                title = sStrings.settingsNavigationApps,
                icon = Icons.Filled.Navigation,
                keywords = "ملاحة خريطة زر عائم طوارئ مصنع تطبيقات تجريبي navigation floating return exit factory apps"
            ),
            SettingsCategoryTab(
                title = sStrings.settingsVehicleSystem,
                icon = Icons.Filled.DirectionsCar,
                keywords = "عداد مسافة خصوصية رحلة سجل تفريغ إعادة ضبط تشخيص نسخ احتياطي استعادة إعدادات backup restore settings odometer trip privacy reset diagnostics logs"
            )
        )
    }

    val searchTargets = remember(settings.language) {
        fun label(ar: String, en: String, fa: String): String = when (settings.language) {
            AppLanguage.AR -> ar
            AppLanguage.EN -> en
            AppLanguage.FA -> fa
        }
        listOf(
            SettingsSearchTarget(label("محرر الشاشة الرئيسية", "Home screen editor", "ویرایش صفحه اصلی"), 0, "display-home-editor", "تخصيص الرئيسية ترتيب العناصر إظهار إخفاء home modules order custom dashboard"),
            SettingsSearchTarget(label("تخطيط الشاشة الرئيسية", "Dashboard layouts", "چیدمان داشبورد"), 0, "display-dashboard-layout", "أنماط الشاشة معاينة تطبيق التخطيط layout preview apply"),
            SettingsSearchTarget(label("الألوان والمظهر", "Theme and appearance", "پوسته و ظاهر"), 0, "display-palette", "الألوان اللون المخصص palette accent"),
            SettingsSearchTarget(label("الوضع النهاري والليلي", "Day and night mode", "حالت روز و شب"), 0, "display-day-night", "تلقائي نهاري ليلي auto day night"),
            SettingsSearchTarget(label("نمط عداد السرعة", "Speedometer style", "سبک سرعت‌سنج"), 0, "display-gauge-style", "عداد السرعة gauge digital circular"),
            SettingsSearchTarget(label("الخط والحركة", "Typography and motion", "فونت و حرکت"), 0, "display-typography", "حجم الخط الحركة الانيميشن font scale animation"),
            SettingsSearchTarget(label("سطوع الشاشة", "Screen brightness", "روشنایی صفحه"), 0, "display-brightness", "السطوع التعتيم استعادة الشاشة screen dim brightness"),
            SettingsSearchTarget(label("ساعة التوقف", "Screensaver", "محافظ صفحه"), 0, "display-screensaver", "شاشة التوقف الخمول مدة التصميم ساعة idle clock"),
            SettingsSearchTarget(label("الشريط العلوي", "Top status bar", "نوار وضعیت بالا"), 0, "display-topbar", "الساعة واي فاي بلوتوث USB عناصر الشريط status bar"),
            SettingsSearchTarget(label("استجابة اللمس", "Touch feedback", "بازخورد لمس"), 0, "touch-feedback", "صوت النقر الضغط اللمس تفاعل الأزرار touch click sound volume"),
            SettingsSearchTarget(label("الطقس والمدينة", "Weather and city", "آب‌وهوا و شهر"), 0, "display-weather", "الطقس المدينة تحديث الطقس موقع السيارة GPS مدينة ثابتة بغداد الرياض دبي القاهرة طهران مسقط weather city temperature vehicle GPS fixed city coordinates"),
            SettingsSearchTarget(label("مصدر الوسائط", "Media source", "منبع رسانه"), 1, "media-source", "راديو USB بلوتوث AUX الافتراضي active source"),
            SettingsSearchTarget(label("الصوت والنطق العربي", "Arabic voice engine", "صدای عربی"), 2, "alert-voice-engine", "النطق الصوت سرعة الصوت مستوى الصوت تحية بدء التشغيل voice tts volume"),
            SettingsSearchTarget(label("تنبيهات السيارة والحساسات", "Vehicle and sensor alerts", "هشدار خودرو و حسگرها"), 2, "alert-sensors", "الأبواب الصندوق الحزام فرامل اليد ضغط الإطارات الأنوار seatbelt door tpms lights"),
            SettingsSearchTarget(label("تنبيهات السرعة", "Speed alerts", "هشدار سرعت"), 2, "alert-speed", "السرعة الحد الأقصى overspeed threshold"),
            SettingsSearchTarget(label("تصفية التنبيهات وفترة الهدوء", "Alert filtering and quiet hours", "فیلتر هشدار و ساعات سکوت"), 2, "alert-quiet-hours", "هدوء وقت الهدوء بداية الهدوء نهاية الهدوء تصفية ذكية quiet hours quiet start quiet end"),
            SettingsSearchTarget(label("مراقبة القيادة الخطرة", "Hazardous driving monitor", "پایش رانندگی پرخطر"), 2, "alert-danger-monitor", "مراقبة القيادة فرامل حزام الباب التكرار cooldown"),
            SettingsSearchTarget(label("تذكير الريموت", "Remote key reminder", "یادآوری ریموت"), 2, "alert-remote-key", "المفتاح الريموت تجريبي مدة التحقق حساسية remote key confirmation duration sensitivity"),
            SettingsSearchTarget(label("اختبار المقاطع الصوتية", "Voice clip testing", "آزمایش فایل‌های صوتی"), 2, "alert-voice-clips", "اختبار الصوت ملفات صوتية مقاطع voice clips"),
            SettingsSearchTarget(label("لغة الواجهة", "Interface language", "زبان رابط"), 3, "language-interface", "العربية الانجليزية الفارسية language"),
            SettingsSearchTarget(label("الأرقام والتقويم والساعة", "Numerals, calendar and clock", "اعداد، تقویم و ساعت"), 3, "language-time", "أرقام عربية تقويم هجري ميلادي 24 ساعة clock calendar"),
            SettingsSearchTarget(label("وحدات القياس", "Measurement units", "واحدهای اندازه‌گیری"), 3, "language-units", "كم ميل BAR PSI فهرنهايت حرارة units"),
            SettingsSearchTarget(label("تطبيق الملاحة", "Navigation app", "برنامه مسیریابی"), 4, "navigation-app", "خرائط ملاحة نيشان تطبيق navigation maps"),
            SettingsSearchTarget(label("الصفحة الافتراضية للتطبيقات", "Default apps page", "صفحه پیش‌فرض برنامه‌ها"), 4, "apps-drawer", "التطبيقات درج التطبيقات الكل المفضلة الصفحة الافتراضية app drawer all favorites default page"),
            SettingsSearchTarget(label("زر العودة العائم", "Floating navigation button", "دکمه شناور ناوبری"), 4, "navigation-floating-return", "زر عائم نقرة رجوع ضغط مطول الرئيسية إمكانية الوصول صلاحية الظهور فوق التطبيقات overlay accessibility back home long press"),
            SettingsSearchTarget(label("مصدر عداد المسافات", "Odometer source", "منبع کیلومترشمار"), 5, "vehicle-odometer", "عداد المسافات ICM BCM"),
            SettingsSearchTarget(label("الخصوصية ومواقع الرحلات", "Privacy and trip locations", "حریم خصوصی و موقعیت سفر"), 5, "vehicle-privacy", "GPS مواقع الرحلات حفظ الخصوصية"),
            SettingsSearchTarget(label("سجلات التشخيص", "Diagnostic logs", "گزارش تشخیص"), 5, "vehicle-diagnostics", "تسجيل التشخيص logs diagnostics"),
            SettingsSearchTarget(label("النسخ الاحتياطي والاستعادة", "Backup and restore", "پشتیبان‌گیری و بازیابی"), 5, "vehicle-backup", "JSON export import backup"),
            SettingsSearchTarget(label("إدارة البيانات وإعادة الضبط", "Data cleanup and reset", "مدیریت داده و بازنشانی"), 5, "vehicle-data", "مسح الرحلات التنبيهات إعادة ضبط reset clear history"),
            SettingsSearchTarget(label("إجراءات النظام المتقدمة", "Advanced system actions", "اقدامات پیشرفته سیستم"), 5, "vehicle-advanced", "واجهة المصنع خروج طوارئ factory exit")
        )
    }
    val normalizedSearchQuery = searchQuery.trim()
    val searchResults = remember(normalizedSearchQuery, searchTargets) {
        if (normalizedSearchQuery.isBlank()) emptyList()
        else searchTargets.filter { target ->
            target.title.contains(normalizedSearchQuery, ignoreCase = true) ||
                target.keywords.contains(normalizedSearchQuery, ignoreCase = true)
        }.take(7)
    }
    val expandedSectionsByCategory = remember { mutableStateMapOf<Int, String>() }
    val defaultSectionKeys = listOf(
        "display-home-editor",
        "media-source",
        "alert-voice-engine",
        "language-interface",
        "navigation-app",
        "vehicle-odometer"
    )
    // Keep the active key as an observable Compose state. Every SettingsSectionBlock
    // reads this same state directly, so a header tap immediately changes composition
    // even while the category content is hosted by AnimatedContent.
    val expandedSectionKeyState = remember(selectedCategory) {
        mutableStateOf(
            expandedSectionsByCategory[selectedCategory] ?: defaultSectionKeys[selectedCategory]
        )
    }
    val accordionController = remember(selectedCategory, expandedSectionKeyState) {
        SettingsAccordionController(expandedSectionKeyState) { key ->
            val nextExpandedKey = if (expandedSectionKeyState.value == key) "" else key
            expandedSectionKeyState.value = nextExpandedKey
            expandedSectionsByCategory[selectedCategory] = nextExpandedKey
        }
    }
    var settingsNavigationRevision by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedCategory, settingsNavigationRevision) {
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
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), MaterialTheme.shapes.medium)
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
                    onValueChange = NumeralFormatter.normalizedInputCallback { q -> searchQuery = q },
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
                    modifier = Modifier.size(28.dp),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = strings.cancel,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (searchQuery.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 132.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), MaterialTheme.shapes.small)
                    .verticalScroll(rememberScrollState())
                    .padding(5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (searchResults.isEmpty()) {
                    Text(
                        text = when (settings.language) {
                            AppLanguage.AR -> "لا توجد إعدادات مطابقة"
                            AppLanguage.EN -> "No matching settings"
                            AppLanguage.FA -> "تنظیمی پیدا نشد"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(8.dp)
                    )
                } else {
                    searchResults.forEach { target ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.extraSmall)
                                .touchFeedbackClickable {
                                    expandedSectionsByCategory[target.category] = target.sectionKey
                                    if (target.category == selectedCategory) {
                                        expandedSectionKeyState.value = target.sectionKey
                                    }
                                    selectedCategory = target.category
                                    settingsNavigationRevision += 1
                                    searchQuery = ""
                                }
                                .padding(horizontal = 9.dp, vertical = 7.dp)
                                .testTag("settings_search_result_${target.sectionKey}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(target.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    categories[target.category].title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        if (compact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                categories.forEachIndexed { idx, cat ->
                    val active = selectedCategory == idx
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(controlShape)
                            .background(
                                if (active) primary.copy(alpha = tokens.controlSelectedFillAlpha)
                                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tokens.controlIdleFillAlpha)
                            )
                            .border(
                                if (active) 1.25.dp else tokens.cardBorderWidth,
                                if (active) primary.copy(alpha = tokens.controlSelectedBorderAlpha)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.controlIdleBorderAlpha),
                                controlShape
                            )
                            .touchFeedbackClickable { selectedCategory = idx; searchQuery = "" }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("settings_cat_$idx"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CockpitIconContainer(
                            containerSize = 24.dp,
                            highlighted = active,
                            contentPadding = 3.dp
                        ) {
                            Icon(
                                cat.icon,
                                contentDescription = null,
                                tint = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            cat.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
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
            if (!compact) {
                CockpitGlassCard(
                    modifier = Modifier
                        .weight(0.36f)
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
                        val inactiveBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tokens.controlIdleFillAlpha)
                        val inactiveBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.controlIdleBorderAlpha)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(controlShape)
                                .background(if (active) primary.copy(alpha = tokens.controlSelectedFillAlpha) else inactiveBg)
                                .border(
                                    width = if (active) 1.25.dp else tokens.cardBorderWidth,
                                    color = if (active) primary.copy(alpha = tokens.controlSelectedBorderAlpha) else inactiveBorder,
                                    shape = controlShape
                                )
                                .touchFeedbackClickable { selectedCategory = idx; searchQuery = "" }
                                .padding(horizontal = 8.dp, vertical = if (compact) 6.dp else 8.dp)
                                .testTag("settings_cat_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (active) {
                                Box(
                                    modifier = Modifier
                                        .width(tokens.sectionMarkerWidth)
                                        .height(18.dp)
                                        .clip(CircleShape)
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
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (active) primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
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
                    CompositionLocalProvider(LocalSettingsAccordionController provides accordionController) {
                        CockpitAnimatedContent(
                            targetState = selectedCategory,
                            modifier = Modifier.fillMaxWidth()
                        ) { category ->
                        when (category) {
                        0 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingsSectionBlock(
                                title = when (settings.language) {
                                    AppLanguage.AR -> "محرر الشاشة الرئيسية"
                                    AppLanguage.EN -> "Home screen editor"
                                    AppLanguage.FA -> "ویرایش صفحه اصلی"
                                },
                                icon = Icons.Filled.Dashboard,
                                sectionKey = "display-home-editor"
                            ) {
                                HomeCockpitCustomizationCard(
                                    settings = settings,
                                    onUpdateSettings = onUpdateSettings
                                )
                            }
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
                                onSetWeatherUseVehicleLocation = onSetWeatherUseVehicleLocation,
                                onSelectWeatherCity = onSelectWeatherCity,
                                onSetBrightness = onSetBrightness,
                                onRequestWriteSettingsPermission = onRequestWriteSettingsPermission,
                                onRestoreBrightness = onRestoreBrightness,
                                onScreenOff = onScreenOff
                            )
                            SettingsSectionBlock(
                                title = when (settings.language) {
                                    AppLanguage.AR -> "استجابة اللمس"
                                    AppLanguage.EN -> "Touch feedback"
                                    AppLanguage.FA -> "بازخورد لمس"
                                },
                                icon = Icons.Filled.TouchApp,
                                sectionKey = "touch-feedback"
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                when (settings.language) {
                                                    AppLanguage.AR -> "صوت النقر"
                                                    AppLanguage.EN -> "Button click sound"
                                                    AppLanguage.FA -> "صدای کلیک دکمه"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                when (settings.language) {
                                                    AppLanguage.AR -> "تأكيد صوتي خافت عند اكتمال الضغط"
                                                    AppLanguage.EN -> "A soft sound when a button press is completed"
                                                    AppLanguage.FA -> "صدای ملایم هنگام تکمیل لمس دکمه"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = settings.touchFeedbackEnabled,
                                            onCheckedChange = rememberTouchFeedbackCheckedChange { enabled ->
                                                onUpdateSettings { it.copy(touchFeedbackEnabled = enabled) }
                                            },
                                            modifier = Modifier.testTag("touch_feedback_enabled")
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            when (settings.language) {
                                                AppLanguage.AR -> "مستوى الصوت"
                                                AppLanguage.EN -> "Sound level"
                                                AppLanguage.FA -> "میزان صدا"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        CockpitSecondaryButton(
                                            onClick = {
                                                onUpdateSettings {
                                                    it.copy(touchFeedbackVolumePercent = (it.touchFeedbackVolumePercent - 5).coerceAtLeast(0))
                                                }
                                            },
                                            enabled = settings.touchFeedbackEnabled && settings.touchFeedbackVolumePercent > 0,
                                            modifier = Modifier.size(34.dp).testTag("touch_feedback_volume_down")
                                        ) {
                                            Text("−", style = MaterialTheme.typography.titleMedium)
                                        }
                                        Text(
                                            "${settings.touchFeedbackVolumePercent}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.width(42.dp),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                        CockpitSecondaryButton(
                                            onClick = {
                                                onUpdateSettings {
                                                    it.copy(touchFeedbackVolumePercent = (it.touchFeedbackVolumePercent + 5).coerceAtMost(100))
                                                }
                                            },
                                            enabled = settings.touchFeedbackEnabled && settings.touchFeedbackVolumePercent < 100,
                                            modifier = Modifier.size(34.dp).testTag("touch_feedback_volume_up")
                                        ) {
                                            Text("+", style = MaterialTheme.typography.titleMedium)
                                        }
                                    }
                                    CockpitSecondaryButton(
                                        onClick = {},
                                        enabled = settings.touchFeedbackEnabled && settings.touchFeedbackVolumePercent > 0,
                                        modifier = Modifier.fillMaxWidth().height(36.dp).testTag("touch_feedback_test")
                                    ) {
                                        Icon(Icons.Filled.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(
                                            when (settings.language) {
                                                AppLanguage.AR -> "اختبار صوت النقر"
                                                AppLanguage.EN -> "Test click sound"
                                                AppLanguage.FA -> "آزمایش صدای کلیک"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                        1 -> MediaPreferencesSection(
                            settings = settings,
                            onUpdateSettings = onUpdateSettings
                        )
                        2 -> AlertsVoiceSection(
                            settings = settings,
                            ttsStatus = ttsStatus,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onTestArabicClip = onTestArabicClip,
                            onTestArabicToneOnly = onTestArabicToneOnly
                        )
                        3 -> LanguageUnitsSection(
                            settings = settings,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings
                        )
                        4 -> NavigationAppsSection(
                            settings = settings,
                            navApps = navApps,
                            hasOverlayPermission = hasOverlayPermission,
                            hasAccessibilityServiceConnected = hasAccessibilityServiceConnected,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onSetFloatingReturn = onSetFloatingReturn,
                            onRequestOverlayPermission = onRequestOverlayPermission,
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings
                        )
                        else -> VehicleSystemSection(
                            settings = settings,
                            strings = strings,
                            onUpdateSettings = onUpdateSettings,
                            onClearTrips = onClearTrips,
                            onClearAlerts = onClearAlerts,
                            onResetSettings = onResetSettings,
                            onEmergencyExit = onEmergencyExit,
                            onOpenBackupManager = {
                                onRefreshCentralBackupStatus()
                                showBackupManager = true
                            }
                        )
                        }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
    if (showBackupManager) {
        BackupManagerDialog(
            settings = settings,
            state = backupUiState,
            onDismiss = {
                showBackupManager = false
                onDismissCentralRestorePreview()
            },
            onCreateBackup = { moduleIds ->
                if (usesDirectBackupBrowser) {
                    pendingFileBackupModules = moduleIds
                    backupBrowserMode = BackupFileBrowserMode.SAVE_FILE
                } else {
                    onCreateCentralBackup(moduleIds)
                }
            },
            onChooseRestore = {
                if (usesDirectBackupBrowser) {
                    backupBrowserMode = BackupFileBrowserMode.RESTORE_FILE
                } else {
                    onChooseCentralRestore()
                }
            },
            onConfirmRestore = onConfirmCentralRestore,
            onCancelRestorePreview = onDismissCentralRestorePreview,
            onChooseFolder = {
                if (usesDirectBackupBrowser) {
                    backupBrowserMode = BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER
                } else {
                    onChooseCentralBackupFolder()
                }
            },
            onToggleAutoBackup = onToggleCentralAutoBackup,
            onSetRetention = onSetCentralBackupRetention,
            onDismissMessage = onDismissCentralBackupMessage
        )
    }
    backupBrowserMode?.let { mode ->
        BackupFileBrowserDialog(
            mode = mode,
            settings = settings,
            onDismissRequest = { backupBrowserMode = null },
            onFileSelected = { file ->
                when (mode) {
                    BackupFileBrowserMode.SAVE_FILE ->
                        onCreateCentralBackupFile(file, pendingFileBackupModules)
                    BackupFileBrowserMode.RESTORE_FILE ->
                        onPreviewCentralRestoreFile(file)
                    BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER -> Unit
                }
                backupBrowserMode = null
            },
            onFolderSelected = { location ->
                onChooseCentralBackupLocation(location)
                backupBrowserMode = null
            }
        )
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
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
    ) {
            HomeCockpitOption(
                label = when (lang) {
                    com.example.model.AppLanguage.AR -> "تفعيل التخطيط المخصص"
                    com.example.model.AppLanguage.FA -> "فعال‌سازی چیدمان سفارشی"
                    com.example.model.AppLanguage.EN -> "Use custom layout"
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
                        .clip(MaterialTheme.shapes.small)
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
                        modifier = Modifier.size(28.dp),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                        modifier = Modifier.size(28.dp),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
                        Text(
                            text = "↓",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enabled,
                        enabled = key != "speed",
                        onCheckedChange = rememberTouchFeedbackCheckedChange { checked ->
                            val mutable = activeOrder.toMutableList()
                            if (checked && key !in mutable) mutable.add(key)
                            if (!checked) mutable.remove(key)
                            onUpdateSettings { it.copy(homeModuleOrder = mutable.joinToString(",")) }
                        },
                        modifier = Modifier.size(44.dp, 30.dp)
                    )
                }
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
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = rememberTouchFeedbackCheckedChange(onCheckedChange))
    }
}

