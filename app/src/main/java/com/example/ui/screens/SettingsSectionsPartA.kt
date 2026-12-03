package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewCompact
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.alerts.ArabicAudioClip
import com.example.alerts.ArabicTtsStatus
import com.example.model.AlertVoicePersona
import com.example.model.AnimationIntensity
import com.example.model.AppLanguage
import com.example.model.AudioEqPreset
import com.example.model.BtControlRoute
import com.example.model.DashboardLayoutType
import com.example.model.DayNightMode
import com.example.model.GaugeStyle
import com.example.model.LauncherSettings
import com.example.model.McuAudioSettings
import com.example.model.MediaSourceType
import com.example.model.ThemePalette
import com.example.model.ScreensaverStyle
import com.example.ui.components.CockpitContrastOutlinedButton
import com.example.ui.components.CockpitModeTile
import com.example.ui.components.CockpitModernSlider
import com.example.ui.components.CockpitSwitchRow
import com.example.ui.components.SettingsItemDivider
import com.example.ui.components.SettingsSectionBlock
import com.example.ui.strings.CockpitStrings
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.LocalCockpitThemeSpec
import java.util.Locale

@Composable
internal fun DisplayAppearanceSection(
    settings: LauncherSettings,
    currentBrightness: Int,
    hasWriteSettingsPermission: Boolean,
    vehicleIlluminationOn: Boolean,
    hasLiveIlluminationSignal: Boolean,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onPreviewLayout: (DashboardLayoutType) -> Unit,
    onApplyLayout: (DashboardLayoutType) -> Unit,
    onLaunchScreensaver: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSetBrightness: (Int) -> Unit,
    onRequestWriteSettingsPermission: (Int?) -> Unit,
    onRestoreBrightness: () -> Unit,
    onScreenOff: () -> Unit
) {
    val lang = settings.language
    val primary = MaterialTheme.colorScheme.primary
    val themeSpec = LocalCockpitThemeSpec.current
    var brightSlider by remember(currentBrightness) {
        mutableFloatStateOf(currentBrightness.toFloat().coerceIn(20f, 255f))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Dashboard Layouts
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "تخطيط الشاشة الرئيسية"
                AppLanguage.EN -> "Dashboard Layouts"
                AppLanguage.FA -> "چیدمان صفحه اصلی"
            },
            subtitle = when (lang) {
                AppLanguage.AR -> "6 أنماط مع معاينة فورية قبل الاعتماد"
                AppLanguage.EN -> "6 distinct layouts with live preview"
                AppLanguage.FA -> "۶ طرح متفاوت با پیش‌نمایش زنده"
            },
            icon = Icons.Filled.Dashboard
        ) {
            DashboardLayoutType.entries.forEachIndexed { index, layout ->
                val isActive = settings.layout == layout
                val activeLabel = when (lang) {
                    AppLanguage.AR -> "مُفعّل"
                    AppLanguage.EN -> "Active"
                    AppLanguage.FA -> "فعال"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isActive) primary.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .border(
                            width = if (isActive) 1.5.dp else 1.dp,
                            color = if (isActive) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isActive) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = layoutLabel(layout, lang),
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = if (isActive) primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        CockpitContrastOutlinedButton(
                            text = strings.previewLayout,
                            onClick = { onPreviewLayout(layout) }
                        )
                        if (isActive) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(primary.copy(alpha = 0.22f))
                                    .border(1.dp, primary, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = activeLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = primary
                                )
                            }
                        } else {
                            Button(
                                onClick = { onApplyLayout(layout) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(strings.applyLayout, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                if (index < DashboardLayoutType.entries.lastIndex) {
                    Spacer(Modifier.size(1.dp))
                }
            }
        }

        // Automatic driving / stopped profiles
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "وضع القيادة والتوقف"
                AppLanguage.EN -> "Driving & Stopped Profiles"
                AppLanguage.FA -> "حالت رانندگی و توقف"
            },
            subtitle = when (lang) {
                AppLanguage.AR -> "يُفعّل تخطيط قيادة مبسط أثناء السير، ويعيد تخطيطك المفضل عند التوقف."
                AppLanguage.EN -> "Use a focused layout while driving and restore your chosen layout when parked."
                AppLanguage.FA -> "هنگام رانندگی چیدمان ساده و هنگام توقف چیدمان دلخواه بازمی‌گردد."
            },
            icon = Icons.Filled.DirectionsCar
        ) {
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "التبديل التلقائي بين القيادة والتوقف"
                    AppLanguage.EN -> "Automatically switch driving mode"
                    AppLanguage.FA -> "تغییر خودکار حالت رانندگی"
                },
                checked = settings.autoDriveModeEnabled,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoDriveModeEnabled = enabled) } }
            )
            if (settings.autoDriveModeEnabled) {
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "تخطيط الشاشة أثناء القيادة"
                        AppLanguage.EN -> "Dashboard while driving"
                        AppLanguage.FA -> "چیدمان هنگام رانندگی"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    DashboardLayoutType.entries.forEach { layout ->
                        CockpitModeTile(
                            title = layoutLabel(layout, lang),
                            selected = settings.driveModeLayout == layout,
                            onClick = { onUpdateSettings { it.copy(driveModeLayout = layout) } },
                            modifier = Modifier.width(128.dp)
                        )
                    }
                }
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "عند وضع الناقل على P أو N والتوقف، يعود اللانشر إلى تخطيطك الرئيسي المعتاد. لا يغيّر هذا الخيار تفضيلك المحفوظ."
                        AppLanguage.EN -> "When stopped in P or N, your normal dashboard layout is restored. Your saved preference is never overwritten."
                        AppLanguage.FA -> "با توقف در P یا N، چیدمان اصلی شما بازمی‌گردد و تنظیم ذخیره‌شده تغییر نمی‌کند."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Visual welcome screen (independent from the existing spoken greeting)
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "شاشة الترحيب عند تشغيل السيارة"
                AppLanguage.EN -> "Startup Welcome Screen"
                AppLanguage.FA -> "صفحه خوش‌آمدگویی هنگام روشن شدن"
            },
            icon = Icons.Filled.DirectionsCar
        ) {
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "عرض شاشة الترحيب المرئية"
                    AppLanguage.EN -> "Show visual welcome screen"
                    AppLanguage.FA -> "نمایش صفحه خوش‌آمدگویی"
                },
                subtitle = when (lang) {
                    AppLanguage.AR -> "تظهر مرة عند بدء تشغيل المحرك، ويمكن تجاوزها بلمسة."
                    AppLanguage.EN -> "Appears once when the engine starts and can be dismissed with a tap."
                    AppLanguage.FA -> "با روشن شدن موتور یک‌بار نمایش داده می‌شود و با لمس رد می‌شود."
                },
                checked = settings.startupWelcomeEnabled,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(startupWelcomeEnabled = enabled) } }
            )
            if (settings.startupWelcomeEnabled) {
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "مدة ظهور شاشة الترحيب"
                        AppLanguage.EN -> "Welcome screen duration"
                        AppLanguage.FA -> "مدت نمایش"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(3, 4, 6, 8).forEach { seconds ->
                        CockpitModeTile(
                            title = when (lang) {
                                AppLanguage.AR -> "${seconds} ث"
                                AppLanguage.EN -> "${seconds}s"
                                AppLanguage.FA -> "${seconds} ثانیه"
                            },
                            selected = settings.startupWelcomeDurationSec == seconds,
                            onClick = { onUpdateSettings { it.copy(startupWelcomeDurationSec = seconds) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Theme Palette & Custom Accent
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "سمة الألوان والمظهر"
                AppLanguage.EN -> "Theme Palette"
                AppLanguage.FA -> "پالت رنگ و پوسته"
            },
            badge = paletteLabel(settings.palette, lang),
            icon = Icons.Filled.Palette
        ) {
            ThemePalette.entries.chunked(4).forEach { rowPalettes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowPalettes.forEach { p ->
                        val selected = settings.palette == p
                        val swatch = paletteSwatchColor(p)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(
                                    if (selected) swatch.copy(alpha = 0.20f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) swatch else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .clickable { onUpdateSettings { it.copy(palette = p) } }
                                .padding(horizontal = 9.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                            )
                            Text(
                                text = paletteLabel(p, lang),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) swatch else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    repeat(4 - rowPalettes.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            if (settings.palette == ThemePalette.CUSTOM_ACCENT) {
                SettingsItemDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "اللون المخصص:"
                            AppLanguage.EN -> "Custom Accent:"
                            AppLanguage.FA -> "رنگ دلخواه:"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    listOf(0xFF38BDF8L, 0xFFEF4444L, 0xFF10B981L, 0xFFF59E0BL, 0xFFA855F7L, 0xFFEC4899L).forEach { hex ->
                        val active = settings.customAccentHex == hex
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { onUpdateSettings { it.copy(customAccentHex = hex) } }
                        )
                    }
                }
            }
        }

        // 3. Separated Day / Night Polarity Block
        val sStrings = remember(lang) { LocalizedStrings.settings(lang) }
        SettingsSectionBlock(
            title = sStrings.dayNightSectionTitle,
            subtitle = if (settings.dayNightMode == DayNightMode.AUTO) sStrings.autoViaClockLabel else null,
            badge = if (themeSpec.isDaylight) sStrings.daylightStatusBadge else sStrings.nightStatusBadge,
            icon = if (themeSpec.isDaylight) Icons.Filled.LightMode else Icons.Filled.DarkMode,
            accentColor = if (themeSpec.isDaylight) CockpitColors.StatusWarning else primary
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DayNightMode.entries.forEach { mode ->
                    val modeIcon = when (mode) {
                        DayNightMode.AUTO -> Icons.Filled.BrightnessMedium
                        DayNightMode.DAY -> Icons.Filled.LightMode
                        DayNightMode.NIGHT -> Icons.Filled.DarkMode
                    }
                    CockpitModeTile(
                        title = dayNightLabel(mode, lang),
                        selected = settings.dayNightMode == mode,
                        onClick = { onUpdateSettings { it.copy(dayNightMode = mode) } },
                        icon = modeIcon,
                        subtitle = if (mode == DayNightMode.AUTO) "06:00–19:00" else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("day_night_${mode.name}")
                    )
                }
            }
        }

        // 4. Separated Speedometer Gauge Style Block
        SettingsSectionBlock(
            title = sStrings.gaugeStyleSectionTitle,
            badge = gaugeStyleLabel(settings.gaugeStyle, lang),
            icon = Icons.Filled.Speed
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GaugeStyle.entries.forEach { style ->
                    CockpitModeTile(
                        title = gaugeStyleLabel(style, lang),
                        selected = settings.gaugeStyle == style,
                        onClick = { onUpdateSettings { it.copy(gaugeStyle = style) } },
                        icon = gaugeStyleIcon(style),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gauge_style_${style.name}")
                    )
                }
            }
        }

        // 5. Typography, Motion & Home Widgets
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "الخطوط والحركة وعناصر الرئيسية"
                AppLanguage.EN -> "Typography, Motion & Home Cards"
                AppLanguage.FA -> "قلم، انیمیشن و کارت‌های خانه"
            },
            icon = Icons.Filled.Tune
        ) {
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "مقياس حجم الخطوط"
                    AppLanguage.EN -> "Interface Font Scale"
                    AppLanguage.FA -> "اندازه قلم رابط کاربری"
                },
                valueText = String.format(Locale.US, "%.2fx", settings.fontScale),
                value = settings.fontScale,
                onValueChange = { v -> onUpdateSettings { it.copy(fontScale = v) } },
                valueRange = 0.85f..1.30f
            )

            SettingsItemDivider()
            Text(
                text = when (lang) {
                    AppLanguage.AR -> "شدة الحركة والأنيميشن"
                    AppLanguage.EN -> "Animation Intensity"
                    AppLanguage.FA -> "شدت انیمیشن"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimationIntensity.entries.forEach { anim ->
                    CockpitModeTile(
                        title = animationLabel(anim, lang),
                        selected = settings.animationIntensity == anim,
                        onClick = { onUpdateSettings { it.copy(animationIntensity = anim) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            SettingsItemDivider()
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "إظهار حرارة الطقس بالشريط العلوي"
                    AppLanguage.EN -> "Show Weather Temp in Top Bar"
                    AppLanguage.FA -> "نمایش دمای هوا در نوار بالا"
                },
                checked = settings.showWeatherCard,
                onCheckedChange = { v ->
                    onUpdateSettings { it.copy(showWeatherCard = v) }
                    if (v) onRefreshWeather()
                }
            )
        }

        // 6. Brightness & Screensaver (properly grouped under Display!)
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "سطوع الشاشة وساعة التوقف"
                AppLanguage.EN -> "Screen Brightness & Screensaver"
                AppLanguage.FA -> "روشنایی صفحه و محافظ نمایشگر"
            },
            badge = "${((brightSlider / 255f) * 100f).toInt()}%",
            icon = Icons.Filled.BrightnessHigh
        ) {
            if (!hasWriteSettingsPermission) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(CockpitColors.StatusWarning.copy(alpha = 0.16f))
                        .border(1.dp, CockpitColors.StatusWarning.copy(alpha = 0.55f), RoundedCornerShape(11.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.brightnessPermissionNeeded,
                        style = MaterialTheme.typography.bodySmall,
                        color = CockpitColors.StatusWarning,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onRequestWriteSettingsPermission(brightSlider.toInt()) },
                        modifier = Modifier.testTag("grant_write_settings_btn")
                    ) {
                        Text(strings.grantPermission)
                    }
                }
            }

            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "سطوع الشاشة"
                    AppLanguage.EN -> "Screen Brightness"
                    AppLanguage.FA -> "سطح روشنایی"
                },
                valueText = "${brightSlider.toInt()} / 255",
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

            CockpitSwitchRow(
                label = strings.preventAutoDimLabel,
                subtitle = strings.preventAutoDimHint,
                checked = settings.preventAutoBrightnessDim,
                onCheckedChange = { v -> onUpdateSettings { it.copy(preventAutoBrightnessDim = v) } }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CockpitContrastOutlinedButton(
                    text = when (lang) {
                        AppLanguage.AR -> "استعادة السطوع"
                        AppLanguage.EN -> "Restore Brightness"
                        AppLanguage.FA -> "بازگردانی روشنایی"
                    },
                    onClick = onRestoreBrightness,
                    modifier = Modifier.weight(1f)
                )
                CockpitContrastOutlinedButton(
                    text = strings.screenOff,
                    onClick = onScreenOff,
                    modifier = Modifier.weight(1f)
                )
            }

            SettingsItemDivider()
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تفعيل ساعة التوقف التلقائية عند الخمول"
                    AppLanguage.EN -> "Auto Idle Screensaver"
                    AppLanguage.FA -> "محافظ صفحه خودکار استندبای"
                },
                checked = settings.screensaverEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(screensaverEnabled = v) } },
                icon = Icons.Filled.Timer
            )
            CockpitSwitchRow(
                label = strings.screensaverDisableDrivingLabel,
                checked = settings.screensaverDisableWhileDriving,
                onCheckedChange = { v -> onUpdateSettings { it.copy(screensaverDisableWhileDriving = v) } }
            )

            Text(
                text = strings.screensaverTimeoutLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(30, 60, 120, 300, 600).forEach { sec ->
                    val txt = when (lang) {
                        AppLanguage.AR -> if (sec < 60) "$sec ث" else "${sec / 60} د"
                        AppLanguage.EN -> if (sec < 60) "${sec}s" else "${sec / 60}m"
                        AppLanguage.FA -> if (sec < 60) "$sec ث" else "${sec / 60} د"
                    }
                    CockpitModeTile(
                        title = txt,
                        selected = settings.screensaverIdleSeconds == sec,
                        onClick = { onUpdateSettings { it.copy(screensaverIdleSeconds = sec) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                text = when (lang) {
                    AppLanguage.AR -> "تصميم شاشة التوقف"
                    AppLanguage.EN -> "Screensaver design"
                    AppLanguage.FA -> "طرح محافظ صفحه"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ScreensaverStyle.entries.forEach { style ->
                    val title = when (lang) {
                        AppLanguage.AR -> when (style) {
                            ScreensaverStyle.LUXURY -> "فاخر"
                            ScreensaverStyle.DIGITAL -> "رقمي"
                            ScreensaverStyle.MINIMAL -> "هادئ"
                        }
                        AppLanguage.EN -> style.name.lowercase().replaceFirstChar { it.uppercase() }
                        AppLanguage.FA -> when (style) {
                            ScreensaverStyle.LUXURY -> "لوکس"
                            ScreensaverStyle.DIGITAL -> "دیجیتال"
                            ScreensaverStyle.MINIMAL -> "ساده"
                        }
                    }
                    CockpitModeTile(
                        title = title,
                        selected = settings.screensaverStyle == style,
                        onClick = { onUpdateSettings { it.copy(screensaverStyle = style) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            CockpitSwitchRow(
                label = when (lang) { AppLanguage.AR -> "إظهار بيانات السيارة"; AppLanguage.EN -> "Show vehicle data"; AppLanguage.FA -> "نمایش اطلاعات خودرو" },
                checked = settings.screensaverShowVehicleInfo,
                onCheckedChange = { v -> onUpdateSettings { it.copy(screensaverShowVehicleInfo = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) { AppLanguage.AR -> "إظهار معلومات الموسيقى"; AppLanguage.EN -> "Show media information"; AppLanguage.FA -> "نمایش اطلاعات موسیقی" },
                checked = settings.screensaverShowMediaInfo,
                onCheckedChange = { v -> onUpdateSettings { it.copy(screensaverShowMediaInfo = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) { AppLanguage.AR -> "إظهار الطقس"; AppLanguage.EN -> "Show weather"; AppLanguage.FA -> "نمایش آب‌وهوا" },
                checked = settings.screensaverShowWeatherInfo,
                onCheckedChange = { v -> onUpdateSettings { it.copy(screensaverShowWeatherInfo = v) } }
            )
            CockpitContrastOutlinedButton(
                text = strings.screensaver,
                onClick = onLaunchScreensaver,
                icon = Icons.Filled.Timer
            )
        }

        // 7. Top Status Bar Elements & Scale (2-column compact switch grid)
        SettingsSectionBlock(
            title = strings.topBarSectionTitle,
            badge = "${(settings.topBarElementScale * 100).toInt()}%",
            icon = Icons.Filled.ViewCompact
        ) {
            CockpitModernSlider(
                label = strings.topBarScaleLabel,
                valueText = "${(settings.topBarElementScale * 100).toInt()}%",
                value = settings.topBarElementScale,
                onValueChange = { v -> onUpdateSettings { it.copy(topBarElementScale = v.coerceIn(0.80f, 1.15f)) } },
                valueRange = 0.80f..1.15f,
                sliderTestTag = "topbar_scale_slider"
            )

            SettingsItemDivider()
            val topBarItems = listOf(
                TopBarToggleSpec(strings.topBarClockLabel, settings.topBarShowClock, "topbar_toggle_clock") { v ->
                    onUpdateSettings { it.copy(topBarShowClock = v) }
                },
                TopBarToggleSpec(strings.topBarMediaLabel, settings.topBarShowMediaPill, "topbar_toggle_media") { v ->
                    onUpdateSettings { it.copy(topBarShowMediaPill = v) }
                },
                TopBarToggleSpec(strings.topBarAmbientLabel, settings.topBarShowAmbientTemp, "topbar_toggle_ambient") { v ->
                    onUpdateSettings { it.copy(topBarShowAmbientTemp = v) }
                },
                TopBarToggleSpec(strings.topBarUsbLabel, settings.topBarShowUsb, "topbar_toggle_usb") { v ->
                    onUpdateSettings { it.copy(topBarShowUsb = v) }
                },
                TopBarToggleSpec(strings.topBarGpsLabel, settings.topBarShowGps, "topbar_toggle_gps") { v ->
                    onUpdateSettings { it.copy(topBarShowGps = v) }
                },
                TopBarToggleSpec(strings.topBarWifiLabel, settings.topBarShowWifi, "topbar_toggle_wifi") { v ->
                    onUpdateSettings { it.copy(topBarShowWifi = v) }
                },
                TopBarToggleSpec(strings.topBarBtLabel, settings.topBarShowBluetooth, "topbar_toggle_bt") { v ->
                    onUpdateSettings { it.copy(topBarShowBluetooth = v) }
                },
                TopBarToggleSpec(strings.topBarNavLabel, settings.topBarShowNav, "topbar_toggle_nav") { v ->
                    onUpdateSettings { it.copy(topBarShowNav = v) }
                },
                TopBarToggleSpec(strings.topBarDiagLabel, settings.topBarShowDiagnostics, "topbar_toggle_diag") { v ->
                    onUpdateSettings { it.copy(topBarShowDiagnostics = v) }
                },
                TopBarToggleSpec(strings.topBarSettingsLabel, settings.topBarShowSettings, "topbar_toggle_settings") { v ->
                    onUpdateSettings { it.copy(topBarShowSettings = v) }
                },
                TopBarToggleSpec(strings.topBarFactoryLabel, settings.topBarShowFactoryExit, "topbar_toggle_factory") { v ->
                    onUpdateSettings { it.copy(topBarShowFactoryExit = v) }
                }
            )
            topBarItems.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { item ->
                        CockpitSwitchRow(
                            label = item.label,
                            checked = item.checked,
                            onCheckedChange = item.onToggle,
                            switchTestTag = item.tag,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private data class TopBarToggleSpec(
    val label: String,
    val checked: Boolean,
    val tag: String,
    val onToggle: (Boolean) -> Unit
)

@Composable
internal fun AudioMediaSection(
    settings: LauncherSettings,
    mcuAudio: McuAudioSettings,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onSetMcuSoundKey: (String, Int) -> Unit,
    onApplyEqPreset: (AudioEqPreset) -> Unit,
    onRestoreMcuAudio: () -> Unit,
    onTriggerBeep: () -> Unit,
    onOpenFactorySound: () -> Unit,
    onOpenFactoryEq: () -> Unit,
    logicSourceId: Int = 4096,
    isBtRouteBAvailable: () -> Boolean = { false },
    onTestBtControlButton: (Int, BtControlRoute) -> Unit = { _, _ -> },
    onAdoptBtControlRoute: (Int, BtControlRoute) -> Unit = { _, _ -> }
) {
    val lang = settings.language
    var volSlider by remember(mcuAudio.volume) { mutableFloatStateOf(mcuAudio.volume.toFloat().coerceIn(0f, 40f)) }
    var bassSlider by remember(mcuAudio.bass) { mutableFloatStateOf(mcuAudio.bass.toFloat().coerceIn(0f, 14f)) }
    var midSlider by remember(mcuAudio.mid) { mutableFloatStateOf(mcuAudio.mid.toFloat().coerceIn(0f, 14f)) }
    var trebSlider by remember(mcuAudio.treble) { mutableFloatStateOf(mcuAudio.treble.toFloat().coerceIn(0f, 14f)) }
    var balSlider by remember(mcuAudio.balance) { mutableFloatStateOf(mcuAudio.balance.toFloat().coerceIn(0f, 14f)) }
    var fadeSlider by remember(mcuAudio.fade) { mutableFloatStateOf(mcuAudio.fade.toFloat().coerceIn(0f, 14f)) }

    val fmtSigned: (Int) -> String = { v -> if (v > 0) "+$v" else "$v" }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Media Source Preferences
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "مصدر الوسائط الافتراضي"
                AppLanguage.EN -> "Default Media Source"
                AppLanguage.FA -> "منبع پیش‌فرض رسانه"
            },
            badge = mediaSourceLabel(settings.preferredMediaSource, lang),
            icon = Icons.Filled.MusicNote
        ) {
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "اكتشاف مصدر الوسائط النشط تلقائياً"
                    AppLanguage.EN -> "Auto-Detect Active Media Source"
                    AppLanguage.FA -> "تشخیص خودکار منبع صدا"
                },
                checked = settings.autoDetectMediaSource,
                onCheckedChange = { v -> onUpdateSettings { it.copy(autoDetectMediaSource = v) } }
            )
            SettingsItemDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    MediaSourceType.RADIO,
                    MediaSourceType.USB_MUSIC,
                    MediaSourceType.BLUETOOTH_MUSIC,
                    MediaSourceType.AUX
                ).forEach { src ->
                    CockpitModeTile(
                        title = mediaSourceLabel(src, lang),
                        selected = settings.preferredMediaSource == src,
                        onClick = { onUpdateSettings { it.copy(preferredMediaSource = src) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 1b. Bluetooth Music Button Test & Route Adoption
        BluetoothControlTestBlock(
            settings = settings,
            logicSourceId = logicSourceId,
            isBtRouteBAvailable = isBtRouteBAvailable,
            onTestBtControlButton = onTestBtControlButton,
            onAdoptBtControlRoute = onAdoptBtControlRoute
        )

        // 2. System Volume & Equalizer Sliders
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "المعادل ومستويات الصوت"
                AppLanguage.EN -> "Equalizer & Master Volume"
                AppLanguage.FA -> "اکولایزر و سطح صدا"
            },
            badge = if (mcuAudio.isMcuReachable) strings.liveBadge else strings.unavailable,
            icon = Icons.Filled.Equalizer
        ) {
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "مستوى الصوت العام"
                    AppLanguage.EN -> "Master Volume"
                    AppLanguage.FA -> "ولوم اصلی"
                },
                valueText = "${volSlider.toInt()} / 40",
                value = volSlider,
                onValueChange = { volSlider = it },
                onValueChangeFinished = { onSetMcuSoundKey("SYS_VOL", volSlider.toInt()) },
                valueRange = 0f..40f
            )

            SettingsItemDivider()
            Text(
                text = strings.eqPresetSectionTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioEqPreset.entries.forEach { preset ->
                    CockpitModeTile(
                        title = eqPresetLabel(preset, lang),
                        selected = settings.audioEqPreset == preset,
                        onClick = { onApplyEqPreset(preset) }
                    )
                }
            }

            SettingsItemDivider()
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "الجهير العميق (Bass)"
                    AppLanguage.EN -> "Bass"
                    AppLanguage.FA -> "باس (Bass)"
                },
                valueText = fmtSigned(bassSlider.toInt() - 7),
                value = bassSlider,
                steps = 13,
                onValueChange = { bassSlider = it },
                onValueChangeFinished = { onSetMcuSoundKey("bass", bassSlider.toInt()) },
                valueRange = 0f..14f
            )
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "الترددات المتوسطة (Mid)"
                    AppLanguage.EN -> "Midrange"
                    AppLanguage.FA -> "میانی (Mid)"
                },
                valueText = fmtSigned(midSlider.toInt() - 7),
                value = midSlider,
                steps = 13,
                onValueChange = { midSlider = it },
                onValueChangeFinished = { onSetMcuSoundKey("SYS_MID", midSlider.toInt()) },
                valueRange = 0f..14f
            )
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "الترددات الحادة (Treble)"
                    AppLanguage.EN -> "Treble"
                    AppLanguage.FA -> "زیر (Treble)"
                },
                valueText = fmtSigned(trebSlider.toInt() - 7),
                value = trebSlider,
                steps = 13,
                onValueChange = { trebSlider = it },
                onValueChangeFinished = { onSetMcuSoundKey("treb", trebSlider.toInt()) },
                valueRange = 0f..14f
            )
            SettingsItemDivider()
            CockpitModernSlider(
                label = strings.audioBalanceLabel,
                valueText = fmtSigned(balSlider.toInt() - 7),
                value = balSlider,
                steps = 13,
                onValueChange = { balSlider = it },
                onValueChangeFinished = { onSetMcuSoundKey("audiobal", balSlider.toInt()) },
                valueRange = 0f..14f
            )
            CockpitModernSlider(
                label = strings.audioFadeLabel,
                valueText = fmtSigned(fadeSlider.toInt() - 7),
                value = fadeSlider,
                steps = 13,
                onValueChange = { fadeSlider = it },
                onValueChangeFinished = { onSetMcuSoundKey("audiofade", fadeSlider.toInt()) },
                valueRange = 0f..14f
            )
        }

        // 3. Hardware Audio Flags & Factory Links
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "خيارات معالج الصوت وأدوات المصنع"
                AppLanguage.EN -> "Hardware Audio & Factory DSP"
                AppLanguage.FA -> "تنظیمات سخت‌افزاری صدا و کارخانه"
            },
            icon = Icons.Filled.GraphicEq
        ) {
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "كتم الصوت بالكامل"
                    AppLanguage.EN -> "Mute Audio"
                    AppLanguage.FA -> "بی‌صدا کامل"
                },
                checked = mcuAudio.isMuted,
                onCheckedChange = { onSetMcuSoundKey("SYS_MUTE", if (it) 1 else 0) }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تعزيز الجهير والعمق الصوتي (Loudness)"
                    AppLanguage.EN -> "Loudness Boost"
                    AppLanguage.FA -> "تقویت بلندی و عمق صدا"
                },
                checked = mcuAudio.isLoudness,
                onCheckedChange = { onSetMcuSoundKey("SYS_LOUD", if (it) 1 else 0) }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "نغمة لمس الأزرار"
                    AppLanguage.EN -> "Touch Beep"
                    AppLanguage.FA -> "صدای لمس کلیدها"
                },
                checked = mcuAudio.isBeepEnabled,
                onCheckedChange = { onSetMcuSoundKey("SYS_BEEP", if (it) 1 else 0) }
            )
            SettingsItemDivider()
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onRestoreMcuAudio, shape = RoundedCornerShape(10.dp)) {
                    Text(strings.restoreAudio, fontWeight = FontWeight.SemiBold)
                }
                CockpitContrastOutlinedButton(
                    text = when (lang) {
                        AppLanguage.AR -> "نغمة اختبار"
                        AppLanguage.EN -> "Test Beep"
                        AppLanguage.FA -> "تست بوق"
                    },
                    onClick = onTriggerBeep
                )
                CockpitContrastOutlinedButton(text = strings.soundSettingsLabel, onClick = onOpenFactorySound)
                CockpitContrastOutlinedButton(text = strings.equalizerLabel, onClick = onOpenFactoryEq)
            }
        }
    }
}

@Composable
internal fun AlertsVoiceSection(
    settings: LauncherSettings,
    ttsStatus: ArabicTtsStatus,
    strings: CockpitStrings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onTestArabicClip: (ArabicAudioClip) -> Unit,
    onTestArabicToneOnly: (ArabicAudioClip) -> Unit
) {
    val lang = settings.language
    val ttsReady = ttsStatus == ArabicTtsStatus.READY_ARABIC
    var clipsExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Arabic Natural Voice Engine
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "محرك النطق العربي الطبيعي"
                AppLanguage.EN -> "Natural Arabic Voice Engine"
                AppLanguage.FA -> "موتور صدای طبیعی عربی"
            },
            badge = if (ttsReady) strings.statusEnabled else strings.statusOff,
            icon = Icons.Filled.RecordVoiceOver,
            accentColor = if (ttsReady) CockpitColors.StatusGood else CockpitColors.StatusWarning
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background((if (ttsReady) CockpitColors.StatusGood else CockpitColors.StatusWarning).copy(alpha = 0.14f))
                    .border(
                        1.dp,
                        (if (ttsReady) CockpitColors.StatusGood else CockpitColors.StatusWarning).copy(alpha = 0.45f),
                        RoundedCornerShape(11.dp)
                    )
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
                Spacer(Modifier.width(8.dp))
                CockpitContrastOutlinedButton(
                    text = strings.testChimeBtn,
                    onClick = { onTestArabicToneOnly(ArabicAudioClip.DOOR_FL) }
                )
            }

            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تفعيل التنبيهات الصوتية العربية"
                    AppLanguage.EN -> "Arabic Voice Alerts"
                    AppLanguage.FA -> "هشدارهای صوتی عربی"
                },
                checked = settings.voiceAlertsEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(voiceAlertsEnabled = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تحية بدء التشغيل"
                    AppLanguage.EN -> "Startup Greeting"
                    AppLanguage.FA -> "خوشامدگویی شروع"
                },
                checked = settings.startupGreetingEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(startupGreetingEnabled = v) } }
            )

            SettingsItemDivider()
            Text(
                text = strings.alertVoicePersonaLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CockpitModeTile(
                    title = strings.alertVoiceFemaleLabel,
                    selected = settings.alertVoicePersona == AlertVoicePersona.NEURAL_FEMALE,
                    onClick = { onUpdateSettings { it.copy(alertVoicePersona = AlertVoicePersona.NEURAL_FEMALE) } },
                    icon = Icons.Filled.RecordVoiceOver,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("alert_voice_female_chip")
                )
                CockpitModeTile(
                    title = strings.alertVoiceMaleLabel,
                    selected = settings.alertVoicePersona == AlertVoicePersona.NEURAL_MALE,
                    onClick = { onUpdateSettings { it.copy(alertVoicePersona = AlertVoicePersona.NEURAL_MALE) } },
                    icon = Icons.Filled.RecordVoiceOver,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("alert_voice_male_chip")
                )
            }

            CockpitModernSlider(
                label = strings.alertSpeechRateLabel,
                valueText = String.format(Locale.US, "%.2fx", settings.alertSpeechRate),
                value = settings.alertSpeechRate,
                onValueChange = { v -> onUpdateSettings { it.copy(alertSpeechRate = v.coerceIn(0.85f, 1.45f)) } },
                valueRange = 0.85f..1.45f,
                sliderTestTag = "alert_speech_rate_slider"
            )
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "مستوى صوت التنبيهات"
                    AppLanguage.EN -> "Voice Alert Volume"
                    AppLanguage.FA -> "بلندی صدای هشدار"
                },
                valueText = "${settings.alertVoiceVolumePercent}%",
                value = settings.alertVoiceVolumePercent.toFloat(),
                onValueChange = { v -> onUpdateSettings { it.copy(alertVoiceVolumePercent = v.toInt()) } },
                valueRange = 10f..100f
            )
        }

        // 2. Sensor & Overspeed Alerts
        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "تنبيهات الحساسات والسرعة"
                AppLanguage.EN -> "Sensor & Overspeed Alerts"
                AppLanguage.FA -> "هشدار سنسورها و سرعت"
            },
            icon = Icons.Filled.NotificationsActive
        ) {
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تنبيه فتح الأبواب"
                    AppLanguage.EN -> "Door Open Alerts"
                    AppLanguage.FA -> "هشدار باز بودن درب‌ها"
                },
                checked = settings.alertDoorEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(alertDoorEnabled = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تنبيه فتح الصندوق"
                    AppLanguage.EN -> "Trunk Open Alert"
                    AppLanguage.FA -> "هشدار باز بودن صندوق"
                },
                checked = settings.alertTrunkEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(alertTrunkEnabled = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تنبيه حزام أمان السائق"
                    AppLanguage.EN -> "Driver Seatbelt Alert"
                    AppLanguage.FA -> "هشدار کمربند راننده"
                },
                checked = settings.alertSeatbeltEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(alertSeatbeltEnabled = v) } }
            )
            CockpitSwitchRow(
                label = strings.seatbeltPolarityInvert,
                checked = settings.invertSeatbeltPolarity,
                onCheckedChange = { v -> onUpdateSettings { it.copy(invertSeatbeltPolarity = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تنبيه فرامل اليد أثناء السير"
                    AppLanguage.EN -> "Handbrake While Moving"
                    AppLanguage.FA -> "هشدار ترمز دستی در حرکت"
                },
                checked = settings.alertHandbrakeEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(alertHandbrakeEnabled = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تنبيهات ضغط وحساسات الإطارات"
                    AppLanguage.EN -> "TPMS Tire Alerts"
                    AppLanguage.FA -> "هشدار فشار تایرها"
                },
                checked = settings.alertTpmsEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(alertTpmsEnabled = v) } }
            )
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تنبيه بقاء الأنوار مضاءة"
                    AppLanguage.EN -> "Lights Left On Alert"
                    AppLanguage.FA -> "هشدار روشن ماندن چراغ‌ها"
                },
                checked = settings.alertLightsLeftOnEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(alertLightsLeftOnEnabled = v) } }
            )
            SettingsItemDivider()
            CockpitSwitchRow(
                label = strings.smartAlertFilteringLabel,
                checked = settings.smartAlertFilteringEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(smartAlertFilteringEnabled = v) } }
            )
            CockpitSwitchRow(
                label = "${when (lang) { AppLanguage.AR -> "ساعات الهدوء"; AppLanguage.EN -> "Quiet Hours"; AppLanguage.FA -> "ساعات سکوت" }} (${settings.quietStartHour}:00–${settings.quietEndHour}:00)",
                checked = settings.quietHoursEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(quietHoursEnabled = v) } }
            )
            SettingsItemDivider()
            CockpitSwitchRow(
                label = "${when (lang) { AppLanguage.AR -> "تنبيه تجاوز السرعة"; AppLanguage.EN -> "Overspeed Alert"; AppLanguage.FA -> "هشدار سرعت غیرمجاز" }} (${settings.overspeedThresholdKmh} ${strings.speedUnitKmh})",
                checked = settings.alertOverspeedEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(alertOverspeedEnabled = v) } }
            )
            CockpitSwitchRow(
                label = strings.overspeedVoiceLabel,
                checked = settings.alertOverspeedVoiceEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(alertOverspeedVoiceEnabled = v) } }
            )
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "حد تنبيه السرعة القصوى"
                    AppLanguage.EN -> "Overspeed Threshold"
                    AppLanguage.FA -> "حد هشدار سرعت"
                },
                valueText = "${settings.overspeedThresholdKmh} ${strings.speedUnitKmh}",
                value = settings.overspeedThresholdKmh.toFloat(),
                onValueChange = { v -> onUpdateSettings { it.copy(overspeedThresholdKmh = v.toInt()) } },
                valueRange = 80f..180f
            )
        }

        // 3. Hazardous Driving Monitor
        SettingsSectionBlock(
            title = strings.dangerAlertsTitle,
            subtitle = strings.dangerAlertsDesc,
            badge = if (settings.dangerAlertsEnabled) strings.statusEnabled else strings.statusOff,
            icon = Icons.Filled.Warning,
            accentColor = CockpitColors.StatusWarning
        ) {
            CockpitSwitchRow(
                label = strings.dangerAlertsTitle,
                checked = settings.dangerAlertsEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(dangerAlertsEnabled = v) } },
                accentColor = CockpitColors.StatusWarning
            )
            if (settings.dangerAlertsEnabled) {
                SettingsItemDivider()
                CockpitSwitchRow(
                    label = strings.dangerDoorMovingLabel,
                    checked = settings.dangerDoorWhileMovingEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(dangerDoorWhileMovingEnabled = v) } },
                    accentColor = CockpitColors.StatusWarning
                )
                CockpitSwitchRow(
                    label = strings.dangerSeatbeltMovingLabel,
                    checked = settings.dangerSeatbeltWhileMovingEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(dangerSeatbeltWhileMovingEnabled = v) } },
                    accentColor = CockpitColors.StatusWarning
                )
                CockpitSwitchRow(
                    label = strings.dangerHandbrakeMovingLabel,
                    checked = settings.dangerHandbrakeWhileMovingEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(dangerHandbrakeWhileMovingEnabled = v) } },
                    accentColor = CockpitColors.StatusWarning
                )
                CockpitModernSlider(
                    label = strings.dangerCooldownLabel,
                    valueText = "${settings.dangerRepeatCooldownSec}s",
                    value = settings.dangerRepeatCooldownSec.coerceIn(4, 60).toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(dangerRepeatCooldownSec = v.toInt().coerceIn(4, 60)) } },
                    valueRange = 4f..60f,
                    accentColor = CockpitColors.StatusWarning
                )
            }
        }

        // 4. Collapsible 2-Column Voice Audition Library
        val alertSettingsStrings = remember(lang) { LocalizedStrings.settings(lang) }
        SettingsSectionBlock(
            title = strings.testArabicVoiceBtn,
            badge = "${ArabicAudioClip.entries.size}",
            icon = Icons.AutoMirrored.Filled.VolumeUp,
            headerTrailing = {
                CockpitContrastOutlinedButton(
                    text = if (clipsExpanded) alertSettingsStrings.voiceClipsCollapseLabel else alertSettingsStrings.voiceClipsExpandLabel,
                    icon = if (clipsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    onClick = { clipsExpanded = !clipsExpanded },
                    modifier = Modifier.testTag("voice_clips_expand_toggle")
                )
            }
        ) {
            AnimatedVisibility(visible = clipsExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArabicAudioClip.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { clip ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.48f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onTestArabicClip(clip) }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = clip.labelAr,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = strings.testArabicVoiceBtn,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if (!clipsExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ArabicAudioClip.GREETING_ISMAIL,
                        ArabicAudioClip.DRIVER_SEATBELT,
                        ArabicAudioClip.DOOR_FL
                    ).forEach { clip ->
                        CockpitContrastOutlinedButton(
                            text = clip.labelAr,
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            onClick = { onTestArabicClip(clip) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

private fun gaugeStyleIcon(g: GaugeStyle): ImageVector = when (g) {
    GaugeStyle.CIRCULAR -> Icons.Filled.Speed
    GaugeStyle.SEGMENTED -> Icons.Filled.Equalizer
    GaugeStyle.DIGITAL -> Icons.Filled.Dashboard
    GaugeStyle.MINIMALIST -> Icons.Filled.ViewCompact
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
        ThemePalette.DAYLIGHT_SILVER -> "فضي مشرق"
        ThemePalette.EMERALD_DRIVE -> "زمردي"
        ThemePalette.CUSTOM_ACCENT -> "لون مخصص"
    }
    AppLanguage.EN -> when (p) {
        ThemePalette.MIDNIGHT_LUXURY -> "Midnight"
        ThemePalette.OBSIDIAN_SPORT -> "Obsidian"
        ThemePalette.ROYAL_SAPPHIRE -> "Sapphire"
        ThemePalette.CHAMPAGNE_TITANIUM -> "Titanium"
        ThemePalette.CARBON_AMBER -> "Carbon"
        ThemePalette.DAYLIGHT_SILVER -> "Silver"
        ThemePalette.EMERALD_DRIVE -> "Emerald"
        ThemePalette.CUSTOM_ACCENT -> "Custom"
    }
    AppLanguage.FA -> when (p) {
        ThemePalette.MIDNIGHT_LUXURY -> "سرمه‌ای شبانه"
        ThemePalette.OBSIDIAN_SPORT -> "قرمز اسپرت"
        ThemePalette.ROYAL_SAPPHIRE -> "یاقوتی سلطنتی"
        ThemePalette.CHAMPAGNE_TITANIUM -> "تیتانیوم طلایی"
        ThemePalette.CARBON_AMBER -> "کربن کهربایی"
        ThemePalette.DAYLIGHT_SILVER -> "نقره‌ای روشن"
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
        GaugeStyle.DIGITAL -> "رقمي HUD"
        GaugeStyle.SEGMENTED -> "شرائط متدرجة"
        GaugeStyle.CIRCULAR -> "دائري بإبرة"
        GaugeStyle.MINIMALIST -> "حلقي مبسّط"
    }
    AppLanguage.EN -> when (g) {
        GaugeStyle.DIGITAL -> "Digital HUD"
        GaugeStyle.SEGMENTED -> "Segmented"
        GaugeStyle.CIRCULAR -> "Circular"
        GaugeStyle.MINIMALIST -> "Minimalist"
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

private fun mediaSourceLabel(s: MediaSourceType, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (s) {
        MediaSourceType.RADIO -> "الراديو"
        MediaSourceType.USB_MUSIC -> "موسيقى USB"
        MediaSourceType.VIDEO -> "الفيديو"
        MediaSourceType.BLUETOOTH_MUSIC -> "البلوتوث"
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
        MediaSourceType.USB_MUSIC -> "USB"
        MediaSourceType.VIDEO -> "Video"
        MediaSourceType.BLUETOOTH_MUSIC -> "Bluetooth"
        MediaSourceType.AUX -> "AUX"
        MediaSourceType.PHONE_LINK -> "Phone Link"
        MediaSourceType.BT_CALL -> "BT Call"
        MediaSourceType.VOICE -> "Voice"
        MediaSourceType.THIRD_PARTY -> "External"
        MediaSourceType.NONE -> "None"
        MediaSourceType.UNKNOWN -> "Unknown"
    }
    AppLanguage.FA -> when (s) {
        MediaSourceType.RADIO -> "رادیو"
        MediaSourceType.USB_MUSIC -> "USB"
        MediaSourceType.VIDEO -> "ویدیو"
        MediaSourceType.BLUETOOTH_MUSIC -> "بلوتوث"
        MediaSourceType.AUX -> "AUX"
        MediaSourceType.PHONE_LINK -> "اتصال گوشی"
        MediaSourceType.BT_CALL -> "تماس"
        MediaSourceType.VOICE -> "صوتی"
        MediaSourceType.THIRD_PARTY -> "جانبی"
        MediaSourceType.NONE -> "بدون منبع"
        MediaSourceType.UNKNOWN -> "نامشخص"
    }
}

private fun eqPresetLabel(p: AudioEqPreset, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (p) {
        AudioEqPreset.STANDARD -> "متوازن"
        AudioEqPreset.BASS_BOOST -> "جهير عميق"
        AudioEqPreset.VOCAL_CLEAR -> "وضوح الصوت"
        AudioEqPreset.CRYSTAL_HIFI -> "نقاء فائق"
        AudioEqPreset.DYNAMIC_DRIVE -> "ديناميكي"
        AudioEqPreset.CUSTOM -> "مخصّص"
    }
    AppLanguage.EN -> when (p) {
        AudioEqPreset.STANDARD -> "Standard"
        AudioEqPreset.BASS_BOOST -> "Bass Boost"
        AudioEqPreset.VOCAL_CLEAR -> "Vocal Clear"
        AudioEqPreset.CRYSTAL_HIFI -> "Crystal Hi-Fi"
        AudioEqPreset.DYNAMIC_DRIVE -> "Dynamic"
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
