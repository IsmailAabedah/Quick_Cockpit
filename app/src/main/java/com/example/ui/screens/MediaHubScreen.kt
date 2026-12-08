package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RadioFavoriteEntity
import com.example.model.AppLanguage
import com.example.model.AudioEqPreset
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.McuAudioSettings
import com.example.model.UsbTrackItem
import com.example.model.VehicleState
import com.example.ui.components.CockpitAnimatedContent
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitSegmentedTab
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.MediaTransportDeck
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.DigitalSpeedFontFamily

private fun tabIndexForSource(source: MediaSourceType): Int? = when (source) {
    MediaSourceType.RADIO -> 0
    MediaSourceType.USB_MUSIC -> 1
    MediaSourceType.BLUETOOTH_MUSIC,
    MediaSourceType.PHONE_LINK,
    MediaSourceType.BT_CALL -> 2
    MediaSourceType.AUX -> 3
    MediaSourceType.VIDEO -> 4
    else -> null
}

@Composable
fun MediaHubScreen(
    mediaState: MediaState,
    vehicleState: VehicleState,
    settings: LauncherSettings,
    radioFavorites: List<RadioFavoriteEntity>,
    strings: CockpitStrings,
    onSelectSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onBtPlayPause: () -> Unit = onPlayPause,
    onBtStop: () -> Unit = {},
    onBtNext: () -> Unit = onNext,
    onBtPrev: () -> Unit = onPrev,
    onTuneFm: (Int) -> Unit,
    onTuneAmExperimental: (Int) -> Unit,
    onToggleRadioScan: (Boolean) -> Unit,
    onSaveRadioFavorite: (Int, Int, String) -> Unit,
    onDeleteRadioFavorite: (Long) -> Unit,
    onOpenFactoryRadio: () -> Unit,
    onOpenFactoryUsbMusic: () -> Unit,
    onSelectUsbTrack: (Int, UsbTrackItem) -> Unit = { _, _ -> },
    onSetUsbNavigationScope: (List<Int>?) -> Unit,
    onOpenFactoryBtMusic: () -> Unit,
    onOpenFactoryVideo: () -> Unit,
    onOpenFactoryPicture: () -> Unit,
    onOpenFactoryAux: () -> Unit,
    onLaunchEasyConnected: (Int) -> Unit,
    mcuAudio: McuAudioSettings,
    onSetMcuSoundKey: (String, Int) -> Unit,
    onApplyEqPreset: (AudioEqPreset) -> Unit,
    onRestoreMcuAudio: () -> Unit,
    onTriggerBeep: () -> Unit,
    onOpenFactorySound: () -> Unit,
    onOpenFactoryEq: () -> Unit,
    modifier: Modifier = Modifier,
    forceUsbMediaTab: Boolean = false,
    onBtMuteToggle: () -> Unit = {},
    onSetStreamMusicVolume: (Int) -> Unit = {},
    onAdjustStreamMusicVolume: (Boolean) -> Unit = {}
) {
    val initialSource = resolveMediaHubEntrySource(
        autoDetectMediaSource = settings.autoDetectMediaSource,
        preferredMediaSource = settings.preferredMediaSource,
        activeSource = mediaState.activeSource,
        forceUsbMediaTab = forceUsbMediaTab
    )
    var selectedTab by remember(forceUsbMediaTab) {
        mutableIntStateOf(tabIndexForSource(initialSource) ?: 0)
    }
    var entrySourceApplied by remember(forceUsbMediaTab) {
        mutableStateOf(forceUsbMediaTab)
    }
    var audioPanelVisible by remember(forceUsbMediaTab) { mutableStateOf(false) }
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    val linkActive = mediaState.easyConnLinkActive || mediaState.easyConnMirrorActive

    LaunchedEffect(settings.autoDetectMediaSource, settings.preferredMediaSource, mediaState.activeSource, mediaState.updatedAtMs) {
        val sourceSnapshotReady = !settings.autoDetectMediaSource || mediaState.updatedAtMs > 0L
        if (!entrySourceApplied && sourceSnapshotReady) {
            val entrySource = resolveMediaHubEntrySource(
                autoDetectMediaSource = settings.autoDetectMediaSource,
                preferredMediaSource = settings.preferredMediaSource,
                activeSource = mediaState.activeSource
            )
            selectedTab = tabIndexForSource(entrySource) ?: 0
            when (entrySource) {
                MediaSourceType.RADIO,
                MediaSourceType.USB_MUSIC,
                MediaSourceType.BLUETOOTH_MUSIC,
                MediaSourceType.AUX -> {
                    if (mediaState.activeSource != entrySource) onSelectSource(entrySource)
                }
                else -> Unit
            }
            entrySourceApplied = true
        }
    }

    LaunchedEffect(mediaState.activeSource, entrySourceApplied) {
        if (entrySourceApplied && !forceUsbMediaTab) {
            tabIndexForSource(mediaState.activeSource)?.let { selectedTab = it }
        }
    }

    val hubTitle = when (lang) {
        AppLanguage.AR -> "مركز الوسائط"
        AppLanguage.EN -> "MEDIA CENTER"
        AppLanguage.FA -> "مرکز رسانه"
    }
    val hubSubtitle = when (lang) {
        AppLanguage.AR -> "اختر المصدر وتحكم بالتشغيل"
        AppLanguage.EN -> "Choose a source and control playback"
        AppLanguage.FA -> "منبع را انتخاب و پخش را کنترل کنید"
    }
    val phoneLinkLabel = when (lang) {
        AppLanguage.AR -> "ربط الهاتف"
        AppLanguage.EN -> "Phone link"
        AppLanguage.FA -> "اتصال تلفن"
    }
    val audioPageTitle = when (lang) {
        AppLanguage.AR -> "ضبط الصوت"
        AppLanguage.EN -> "AUDIO CONTROLS"
        AppLanguage.FA -> "تنظیم صدا"
    }
    val audioPageSubtitle = when (lang) {
        AppLanguage.AR -> "تحكم متكامل بصوت السيارة"
        AppLanguage.EN -> "Vehicle sound and equalizer"
        AppLanguage.FA -> "کنترل کامل صدای خودرو"
    }
    val radioTabLabel = strings.mediaRadio
    val usbTabLabel = strings.mediaUsb
    val bluetoothTabLabel = strings.mediaBt
    val auxTabLabel = strings.mediaAux
    val videoTabLabel = when (lang) {
        AppLanguage.AR -> "فيديو"
        AppLanguage.EN -> "VIDEO"
        AppLanguage.FA -> "ویدیو"
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (metrics.isCompactHeadUnit) 7.dp else 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = if (audioPanelVisible) audioPageTitle else hubTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.3.sp,
                    maxLines = 1
                )
                Text(
                    text = if (audioPanelVisible) audioPageSubtitle else hubSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (audioPanelVisible) {
                IconButton(
                    onClick = { audioPanelVisible = false },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(11.dp))
                        .testTag("media_audio_back_button")
                ) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = if (lang == AppLanguage.AR) "العودة إلى الوسائط" else "Back to media", tint = MaterialTheme.colorScheme.primary)
                }
            } else {
                IconButton(
                    onClick = { audioPanelVisible = true },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.48f), RoundedCornerShape(11.dp))
                        .testTag("media_audio_open_button")
                ) {
                    Icon(Icons.Filled.Equalizer, contentDescription = if (lang == AppLanguage.AR) "ضبط الصوت" else "Audio controls", tint = MaterialTheme.colorScheme.primary)
                }
                OutlinedButton(
                    onClick = { onLaunchEasyConnected(7) },
                    modifier = Modifier.height(36.dp).testTag("media_phone_link_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(phoneLinkLabel, maxLines = 1)
                    Spacer(Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (linkActive) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                    )
                }
            }
        }

        if (audioPanelVisible) {
            AudioControlScreen(
                settings = settings,
                mcuAudio = mcuAudio,
                onSetMcuSoundKey = onSetMcuSoundKey,
                onApplyEqPreset = onApplyEqPreset,
                onRestoreMcuAudio = onRestoreMcuAudio,
                onTriggerBeep = onTriggerBeep,
                onOpenFactorySound = onOpenFactorySound,
                onOpenFactoryEq = onOpenFactoryEq,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CockpitSegmentedTab(
                label = radioTabLabel,
                selected = selectedTab == 0,
                onClick = {
                    selectedTab = 0
                    onSelectSource(MediaSourceType.RADIO)
                },
                leadingIcon = { Icon(Icons.Filled.Radio, null, Modifier.size(16.dp)) },
                modifier = Modifier.testTag("media_tab_radio")
            )
            CockpitSegmentedTab(
                label = usbTabLabel,
                selected = selectedTab == 1,
                onClick = {
                    selectedTab = 1
                    onSelectSource(MediaSourceType.USB_MUSIC)
                },
                leadingIcon = { Icon(Icons.Filled.Usb, null, Modifier.size(16.dp)) },
                modifier = Modifier.testTag("media_tab_usb")
            )
            CockpitSegmentedTab(
                label = bluetoothTabLabel,
                selected = selectedTab == 2,
                onClick = {
                    selectedTab = 2
                    onSelectSource(MediaSourceType.BLUETOOTH_MUSIC)
                },
                leadingIcon = { Icon(Icons.Filled.Bluetooth, null, Modifier.size(16.dp)) },
                modifier = Modifier.testTag("media_tab_bt")
            )
            CockpitSegmentedTab(
                label = auxTabLabel,
                selected = selectedTab == 3,
                onClick = {
                    selectedTab = 3
                    onSelectSource(MediaSourceType.AUX)
                },
                leadingIcon = { Icon(Icons.Filled.MusicNote, null, Modifier.size(16.dp)) },
                modifier = Modifier.testTag("media_tab_aux")
            )
            CockpitSegmentedTab(
                label = videoTabLabel,
                selected = selectedTab == 4,
                onClick = { selectedTab = 4 },
                leadingIcon = { Icon(Icons.Filled.PlayArrow, null, Modifier.size(16.dp)) },
                modifier = Modifier.testTag("media_tab_video")
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            CockpitAnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                when (tab) {
                    0 -> RadioTab(
                        mediaState = mediaState,
                        settings = settings,
                        favorites = radioFavorites,
                        strings = strings,
                        onActivate = { onSelectSource(MediaSourceType.RADIO) },
                        onPlayPause = onPlayPause,
                        onTuneFm = onTuneFm,
                        onTuneAmExperimental = onTuneAmExperimental,
                        onSeekNext = onNext,
                        onSeekPrev = onPrev,
                        onToggleScan = onToggleRadioScan,
                        onSaveFav = onSaveRadioFavorite,
                        onDeleteFav = onDeleteRadioFavorite,
                        onOpenFactory = onOpenFactoryRadio
                    )
                    1 -> UsbTab(
                        mediaState = mediaState,
                        lang = lang,
                        strings = strings,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrev = onPrev,
                        onOpenFactory = onOpenFactoryUsbMusic,
                        onSelectTrack = onSelectUsbTrack,
                        onSetNavigationScope = onSetUsbNavigationScope
                    )
                    2 -> BluetoothMusicTab(
                        mediaState = mediaState,
                        lang = lang,
                        strings = strings,
                        onPlayPause = onBtPlayPause,
                        onNext = onBtNext,
                        onPrev = onBtPrev,
                        onOpenFactoryBtMusic = onOpenFactoryBtMusic
                    )
                    3 -> AuxTab(
                        mediaState = mediaState,
                        lang = lang,
                        strings = strings,
                        onOpenFactoryAux = onOpenFactoryAux
                    )
                    else -> VideoTab(
                        vehicleState = vehicleState,
                        lang = lang,
                        strings = strings,
                        onOpenFactoryVideo = {
                            onSelectSource(MediaSourceType.VIDEO)
                            onOpenFactoryVideo()
                        },
                        onOpenFactoryPicture = onOpenFactoryPicture
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun RadioTab(
    mediaState: MediaState,
    settings: LauncherSettings,
    favorites: List<RadioFavoriteEntity>,
    strings: CockpitStrings,
    onActivate: () -> Unit,
    onPlayPause: () -> Unit,
    onTuneFm: (Int) -> Unit,
    onTuneAmExperimental: (Int) -> Unit,
    onSeekNext: () -> Unit,
    onSeekPrev: () -> Unit,
    onToggleScan: (Boolean) -> Unit,
    onSaveFav: (Int, Int, String) -> Unit,
    onDeleteFav: (Long) -> Unit,
    onOpenFactory: () -> Unit
) {
    val rad = mediaState.radio
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    val active = mediaState.activeSource == MediaSourceType.RADIO
    val mutedTick = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f)
    var sliderFm by remember(rad.frequencyRaw) {
        mutableStateOf(
            if (rad.frequencyRaw in 8750..10800) rad.frequencyRaw.toFloat() else 9800f
        )
    }

    val stationDetails = listOf(rad.stationName, rad.radioText)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString("  •  ")
    val statusLabel = when (lang) {
        AppLanguage.AR -> if (active) "نشط" else "غير نشط"
        AppLanguage.EN -> if (active) "ACTIVE" else "INACTIVE"
        AppLanguage.FA -> if (active) "فعال" else "غیرفعال"
    }
    val tunerTitle = when (lang) {
        AppLanguage.AR -> "موالف FM"
        AppLanguage.EN -> "FM TUNER"
        AppLanguage.FA -> "گیرنده FM"
    }
    val tuneHint = when (lang) {
        AppLanguage.AR -> "ضبط التردد"
        AppLanguage.EN -> "FREQUENCY TUNING"
        AppLanguage.FA -> "تنظیم فرکانس"
    }
    val activateLabel = when (lang) {
        AppLanguage.AR -> "تفعيل الراديو"
        AppLanguage.EN -> "Activate radio"
        AppLanguage.FA -> "فعال‌سازی رادیو"
    }
    val playDescription = if (rad.isPlaying) {
        when (lang) {
            AppLanguage.AR -> "إيقاف مؤقت"
            AppLanguage.EN -> "Pause radio"
            AppLanguage.FA -> "توقف موقت"
        }
    } else {
        when (lang) {
            AppLanguage.AR -> "استئناف التشغيل"
            AppLanguage.EN -> "Resume radio"
            AppLanguage.FA -> "ادامه پخش"
        }
    }
    val prevLabel = when (lang) {
        AppLanguage.AR -> "بحث سابق"
        AppLanguage.EN -> "SEEK −"
        AppLanguage.FA -> "جستجوی قبلی"
    }
    val nextLabel = when (lang) {
        AppLanguage.AR -> "بحث تالٍ"
        AppLanguage.EN -> "SEEK +"
        AppLanguage.FA -> "جستجوی بعدی"
    }
    val saveLabel = when (lang) {
        AppLanguage.AR -> "حفظ المحطة"
        AppLanguage.EN -> "Save station"
        AppLanguage.FA -> "ذخیره ایستگاه"
    }
    val scanText = when (lang) {
        AppLanguage.AR -> if (rad.isScanning) "إيقاف المسح" else "مسح تلقائي"
        AppLanguage.EN -> if (rad.isScanning) "Stop scan" else "Auto scan"
        AppLanguage.FA -> if (rad.isScanning) "توقف اسکن" else "اسکن خودکار"
    }
    val favoritesTitle = when (lang) {
        AppLanguage.AR -> "المحطات المفضلة"
        AppLanguage.EN -> "FAVORITE STATIONS"
        AppLanguage.FA -> "ایستگاه‌های محبوب"
    }
    val emptyFavorites = when (lang) {
        AppLanguage.AR -> "لم تحفظ محطات بعد.\nاضغط «حفظ المحطة» لإضافتها هنا."
        AppLanguage.EN -> "No saved stations yet.\nUse Save station to add one."
        AppLanguage.FA -> "هنوز ایستگاهی ذخیره نشده است.\nبرای افزودن، ذخیره را بزنید."
    }

    fun tuneBy(delta: Int) {
        val current = ((sliderFm.toInt() + 5) / 10) * 10
        val next = (current + delta).coerceIn(8750, 10800)
        sliderFm = next.toFloat()
        onTuneFm(next)
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        CockpitGlassCard(
            modifier = Modifier.weight(1.16f).fillMaxHeight(),
            accentColor = primary,
            highlighted = active,
            contentPadding = if (compact) 7.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 29.dp else 38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        primary.copy(alpha = 0.30f),
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.76f),
                                        primary.copy(alpha = 0.10f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Radio,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(if (compact) 16.dp else 21.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = tunerTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.35.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        CockpitStatusPill(
                            label = statusLabel,
                            color = if (active) CockpitColors.StatusGood else CockpitColors.StatusMuted
                        )
                    }
                    IconButton(
                        onClick = onOpenFactory,
                        modifier = Modifier.size(if (compact) 30.dp else 38.dp).testTag("radio_factory_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = strings.openFactoryApp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Text(
                        text = rad.formattedFrequency,
                        fontFamily = DigitalSpeedFontFamily,
                        fontSize = if (compact) 32.sp else 42.sp,
                        fontWeight = FontWeight.Bold,
                        color = primary,
                        letterSpacing = (-0.8).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.testTag("radio_frequency_display")
                    )
                    if (stationDetails.isNotBlank()) {
                        Text(
                            text = stationDetails,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    primary.copy(alpha = 0.075f),
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                                )
                            )
                        )
                        .border(
                            1.dp,
                            primary.copy(alpha = 0.16f),
                            RoundedCornerShape(13.dp)
                        )
                        .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = if (compact) 4.dp else 7.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tuneHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
                        )
                        Text(
                            text = "0.1 MHz",
                            style = MaterialTheme.typography.labelSmall,
                            color = primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (compact) 5.dp else 14.dp)
                            .padding(horizontal = 5.dp)
                    ) {
                        val ticks = 41
                        val step = size.width / (ticks - 1)
                        for (i in 0 until ticks) {
                            val major = i % 5 == 0
                            val x = i * step
                            drawLine(
                                color = if (major) primary.copy(alpha = 0.76f) else mutedTick,
                                start = Offset(x, if (major) 1f else size.height * 0.42f),
                                end = Offset(x, size.height - 1f),
                                strokeWidth = if (major) 1.8f else 1f
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "−0.1",
                            modifier = Modifier
                                .width(if (compact) 46.dp else 56.dp)
                                .height(if (compact) 32.dp else 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f), RoundedCornerShape(10.dp))
                                .clickable { tuneBy(-10) }
                                .testTag("radio_tune_decrease_button"),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                        Slider(
                            value = sliderFm,
                            onValueChange = { sliderFm = it },
                            onValueChangeFinished = {
                                val stepped = ((sliderFm.toInt() + 5) / 10) * 10
                                onTuneFm(stepped)
                            },
                            valueRange = 8750f..10800f,
                            steps = 204,
                            colors = SliderDefaults.colors(
                                thumbColor = primary,
                                activeTrackColor = primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.60f),
                                activeTickColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.68f),
                                inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
                            ),
                            modifier = Modifier.weight(1f).height(if (compact) 26.dp else 31.dp).testTag("radio_tune_slider")
                        )
                        Text(
                            text = "+0.1",
                            modifier = Modifier
                                .width(if (compact) 50.dp else 56.dp)
                                .height(if (compact) 32.dp else 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f), RoundedCornerShape(10.dp))
                                .clickable { tuneBy(10) }
                                .testTag("radio_tune_increase_button"),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                    if (!compact) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("87.5", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("108.0 MHz", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (settings.experimentalAmRdsEnabled) {
                        OutlinedButton(
                            onClick = onSeekPrev,
                            modifier = Modifier.weight(1f).height(if (compact) 32.dp else 39.dp).testTag("radio_seek_previous_button"),
                            contentPadding = PaddingValues(horizontal = 3.dp, vertical = 2.dp)
                        ) {
                            Text(prevLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (active) {
                        OutlinedButton(
                            onClick = onPlayPause,
                            modifier = Modifier.weight(1f).height(if (compact) 32.dp else 39.dp).testTag("radio_play_pause_button"),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                if (rad.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = playDescription,
                                modifier = Modifier.size(16.dp),
                                tint = primary
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                playDescription,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Button(
                            onClick = onActivate,
                            modifier = Modifier.weight(1.15f).height(if (compact) 32.dp else 39.dp).testTag("radio_activate_button"),
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.Radio, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(activateLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Button(
                        onClick = onSeekNext,
                        modifier = Modifier.weight(1f).height(if (compact) 32.dp else 39.dp).testTag("radio_seek_next_button"),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(nextLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

            }
        }

        CockpitGlassCard(
            modifier = Modifier.weight(0.84f).fillMaxHeight().testTag("radio_favorites_panel"),
            contentPadding = if (compact) 9.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                CockpitSectionHeader(
                    title = favoritesTitle,
                    badge = favorites.size.toString()
                )
                OutlinedButton(
                    onClick = {
                        val frequency = ((sliderFm.toInt() + 5) / 10) * 10
                        onSaveFav(0, frequency, String.format(java.util.Locale.US, "%.1f FM", frequency / 100.0))
                    },
                    modifier = Modifier.fillMaxWidth().height(if (compact) 31.dp else 35.dp).testTag("radio_save_favorite_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.Star, contentDescription = strings.favorites, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(saveLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                if (favorites.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                tint = primary.copy(alpha = 0.62f),
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = emptyFavorites,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(favorites, key = { it.id }) { favorite ->
                            val current = rad.frequencyRaw == favorite.frequencyRaw && rad.band == favorite.band
                            val frequencyLabel = if (favorite.band == 0) {
                                String.format(java.util.Locale.US, "%.1f FM", favorite.frequencyRaw / 100.0)
                            } else {
                                favorite.frequencyRaw.toString() + " kHz AM"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (current) primary.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                    )
                                    .border(
                                        1.dp,
                                        if (current) primary.copy(alpha = 0.62f)
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        if (favorite.band == 0) onTuneFm(favorite.frequencyRaw)
                                        else onTuneAmExperimental(favorite.frequencyRaw)
                                    }
                                    .padding(start = 9.dp, end = 3.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(29.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (current) primary.copy(alpha = 0.20f) else primary.copy(alpha = 0.09f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Radio, null, tint = primary, modifier = Modifier.size(16.dp))
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = favorite.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = frequencyLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (current) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteFav(favorite.id) },
                                    modifier = Modifier.size(31.dp).testTag("radio_delete_favorite_" + favorite.id)
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = strings.uninstallLabel,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsbTab(
    mediaState: MediaState,
    lang: AppLanguage,
    strings: CockpitStrings,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactory: () -> Unit,
    onSelectTrack: (Int, UsbTrackItem) -> Unit,
    onSetNavigationScope: (List<Int>?) -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val primary = MaterialTheme.colorScheme.primary
    val contentDirection = LocalLayoutDirection.current
    val folderPaths = remember(mediaState.usbTracks) {
        buildUsbFolderOptions(mediaState.usbTracks)
    }
    var selectedFolderPath by remember { mutableStateOf<String?>(null) }

    fun selectFolder(folderPath: String?) {
        selectedFolderPath = folderPath
        onSetNavigationScope(
            folderPath?.let { path ->
                filterUsbTracksByFolder(mediaState.usbTracks, path).map { it.index }
            }
        )
    }

    LaunchedEffect(mediaState.usbTracks, selectedFolderPath) {
        val validFolderPath = selectedFolderPath?.takeIf { it in folderPaths }
        if (validFolderPath != selectedFolderPath) {
            selectedFolderPath = validFolderPath
        }
        onSetNavigationScope(
            validFolderPath?.let { path ->
                filterUsbTracksByFolder(mediaState.usbTracks, path).map { it.index }
            }
        )
    }

    val visibleTracks = remember(mediaState.usbTracks, selectedFolderPath) {
        filterUsbTracksByFolder(mediaState.usbTracks, selectedFolderPath)
    }
    val playerTitle = when (lang) {
        AppLanguage.AR -> "مشغّل USB"
        AppLanguage.EN -> "USB PLAYER"
        AppLanguage.FA -> "پخش‌کننده USB"
    }
    val filesTitle = when (lang) {
        AppLanguage.AR -> "ملفات الذاكرة"
        AppLanguage.EN -> "USB FILES"
        AppLanguage.FA -> "فایل‌های USB"
    }
    val allFilesLabel = when (lang) {
        AppLanguage.AR -> "كل الملفات"
        AppLanguage.EN -> "All files"
        AppLanguage.FA -> "همه فایل‌ها"
    }
    val rootFolderLabel = when (lang) {
        AppLanguage.AR -> "جذر USB"
        AppLanguage.EN -> "USB root"
        AppLanguage.FA -> "ریشه USB"
    }
    val chooseTrackLabel = when (lang) {
        AppLanguage.AR -> "اختر أغنية من قائمة الملفات"
        AppLanguage.EN -> "Choose a song from the file list"
        AppLanguage.FA -> "یک آهنگ از فهرست فایل‌ها انتخاب کنید"
    }
    val noMediaLabel = when {
        mediaState.usbMounted -> when (lang) {
            AppLanguage.AR -> "الذاكرة متصلة، لكن لم تُكتشف ملفات صوتية."
            AppLanguage.EN -> "USB is connected, but no audio files were found."
            AppLanguage.FA -> "حافظه متصل است، اما فایل صوتی پیدا نشد."
        }
        else -> when (lang) {
            AppLanguage.AR -> "صل ذاكرة USB لعرض المجلدات والأغاني."
            AppLanguage.EN -> "Connect a USB drive to browse folders and songs."
            AppLanguage.FA -> "برای مشاهده پوشه‌ها و آهنگ‌ها، حافظه USB را وصل کنید."
        }
    }
    val folderEmptyLabel = when (lang) {
        AppLanguage.AR -> "لا توجد أغانٍ في هذا المجلد."
        AppLanguage.EN -> "There are no songs in this folder."
        AppLanguage.FA -> "در این پوشه آهنگی وجود ندارد."
    }
    val mountedLabel = when (lang) {
        AppLanguage.AR -> "متصل"
        AppLanguage.EN -> "READY"
        AppLanguage.FA -> "متصل"
    }
    val noDriveLabel = when (lang) {
        AppLanguage.AR -> "غير متصل"
        AppLanguage.EN -> "NOT CONNECTED"
        AppLanguage.FA -> "متصل نیست"
    }
    val playingLabel = when (lang) {
        AppLanguage.AR -> "قيد التشغيل"
        AppLanguage.EN -> "NOW PLAYING"
        AppLanguage.FA -> "در حال پخش"
    }
    val pausedLabel = when (lang) {
        AppLanguage.AR -> "متوقف مؤقتاً"
        AppLanguage.EN -> "PAUSED"
        AppLanguage.FA -> "مکث"
    }
    val currentTitle = mediaState.title.ifBlank { chooseTrackLabel }
    val currentSubtitle = mediaState.artist.ifBlank {
        mediaState.album.ifBlank { mediaState.usbMountPath }
    }
    val activeTitle = mediaState.title.trim().lowercase()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides contentDirection) {
                CockpitGlassCard(
                    modifier = Modifier.weight(1.12f).fillMaxHeight().testTag("usb_file_browser_panel"),
                    contentPadding = if (metrics.isCompactHeadUnit) 8.dp else 11.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = filesTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = visibleTracks.size.toString() + " / " + mediaState.usbTracks.size,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            CockpitStatusPill(
                                label = if (mediaState.usbMounted) mountedLabel else noDriveLabel,
                                color = if (mediaState.usbMounted) CockpitColors.StatusGood else CockpitColors.StatusMuted
                            )
                        }

                        if (folderPaths.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = selectedFolderPath == null,
                                    onClick = { selectFolder(null) },
                                    label = {
                                        Text(
                                            text = allFilesLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("usb_folder_all")
                                )
                                folderPaths.forEachIndexed { index, folderPath ->
                                    val label = usbFolderChipLabel(folderPath, folderPaths, rootFolderLabel)
                                    FilterChip(
                                        selected = selectedFolderPath == folderPath,
                                        onClick = { selectFolder(folderPath) },
                                        label = {
                                            Text(
                                                text = label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag("usb_folder_" + index)
                                    )
                                }
                            }
                        }

                        if (visibleTracks.isEmpty()) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (mediaState.usbTracks.isEmpty()) noMediaLabel else folderEmptyLabel,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth().testTag("usb_track_list"),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(
                                    items = visibleTracks,
                                    key = { entry -> entry.track.id.toString() + "_" + entry.index }
                                ) { entry ->
                                    val track = entry.track
                                    val fileName = track.title.ifBlank {
                                        track.name.substringBeforeLast('.').ifBlank { track.name }
                                    }
                                    val rawFileName = track.name.substringBeforeLast('.').ifBlank { track.name }
                                    val pathFileName = track.path.substringAfterLast('/').substringBeforeLast('.')
                                    val isCurrent = activeTitle.isNotEmpty() && (
                                        fileName.trim().lowercase() == activeTitle ||
                                            rawFileName.trim().lowercase() == activeTitle ||
                                            pathFileName.trim().lowercase() == activeTitle
                                        )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (isCurrent) primary.copy(alpha = 0.16f)
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)
                                            )
                                            .border(
                                                width = if (isCurrent) 1.dp else 0.dp,
                                                color = if (isCurrent) primary.copy(alpha = 0.58f) else Color.Transparent,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable { onSelectTrack(entry.index, track) }
                                            .testTag("usb_track_item_" + entry.index)
                                            .padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MusicNote,
                                            contentDescription = null,
                                            tint = if (isCurrent) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fileName,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isCurrent) primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            val trackSubtitle = track.artist.ifBlank { track.album }
                                            if (trackSubtitle.isNotBlank()) {
                                                Text(
                                                    text = trackSubtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (isCurrent && mediaState.isPlaying) {
                                            CockpitStatusPill(
                                                label = strings.liveBadge,
                                                color = CockpitColors.StatusGood
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides contentDirection) {
                CockpitGlassCard(
                    modifier = Modifier.weight(0.88f).fillMaxHeight().testTag("usb_player_panel"),
                    accentColor = primary,
                    highlighted = mediaState.activeSource == MediaSourceType.USB_MUSIC,
                    contentPadding = if (metrics.isCompactHeadUnit) 9.dp else 12.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(if (metrics.isCompactHeadUnit) 8.dp else 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playerTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "USB AUDIO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 1.sp,
                                    maxLines = 1
                                )
                            }
                            CockpitStatusPill(
                                label = if (mediaState.usbMounted) mountedLabel else noDriveLabel,
                                color = if (mediaState.usbMounted) CockpitColors.StatusGood else CockpitColors.StatusMuted
                            )
                            IconButton(
                                onClick = onOpenFactory,
                                modifier = Modifier.size(34.dp).testTag("usb_open_factory_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = strings.openFactoryApp,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            primary.copy(alpha = 0.20f),
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f)
                                        )
                                    )
                                )
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.56f),
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(if (metrics.isCompactHeadUnit) 9.dp else 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (metrics.isCompactHeadUnit) 64.dp else 76.dp)
                                    .clip(RoundedCornerShape(17.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                primary.copy(alpha = 0.36f),
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.16f),
                                        RoundedCornerShape(17.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Usb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(if (metrics.isCompactHeadUnit) 31.dp else 37.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (mediaState.isPlaying) CockpitColors.StatusGood
                                            else MaterialTheme.colorScheme.outline
                                        )
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = currentTitle,
                                    fontSize = if (metrics.isCompactHeadUnit) 14.sp else 16.sp,
                                    lineHeight = if (metrics.isCompactHeadUnit) 17.sp else 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentSubtitle.isNotBlank()) {
                                    Text(
                                        text = currentSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (mediaState.isPlaying) playingLabel else pausedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (mediaState.isPlaying) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }

                        MediaTransportDeck(
                            isPlaying = mediaState.isPlaying,
                            strings = strings,
                            onPrev = onPrev,
                            onPlayPause = onPlayPause,
                            onNext = onNext,
                            compact = true,
                            tagPrefix = "usb",
                            controlsEnabled = mediaState.usbMounted,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = mediaState.usbTracks.size.toString() + " " + when (lang) {
                                AppLanguage.AR -> "ملف صوتي"
                                AppLanguage.EN -> "audio files"
                                AppLanguage.FA -> "فایل صوتی"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = selectedFolderPath?.let {
                                val folderLabel = usbFolderChipLabel(it, folderPaths, rootFolderLabel)
                                when (lang) {
                                    AppLanguage.AR -> "التنقل ضمن: $folderLabel"
                                    AppLanguage.EN -> "Next / previous within: $folderLabel"
                                    AppLanguage.FA -> "پخش در پوشه: $folderLabel"
                                }
                            } ?: when (lang) {
                                AppLanguage.AR -> "التنقل ضمن جميع الملفات"
                                AppLanguage.EN -> "Next / previous across all files"
                                AppLanguage.FA -> "پخش میان همه فایل‌ها"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selectedFolderPath != null) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selectedFolderPath != null) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private fun usbFolderChipLabel(
    folderPath: String,
    allFolderPaths: List<String>,
    rootFolderLabel: String
): String {
    val segments = folderPath.trim('/').split('/').filter { it.isNotBlank() }
    val leaf = segments.lastOrNull().orEmpty()
    if (leaf.isBlank() || leaf.matches(Regex("udisk\\d+", RegexOption.IGNORE_CASE))) {
        return rootFolderLabel
    }
    val sameNameCount = allFolderPaths.count {
        it.trimEnd('/').substringAfterLast('/').equals(leaf, ignoreCase = true)
    }
    return if (sameNameCount > 1) {
        segments.takeLast(2).joinToString(" / ")
    } else {
        leaf
    }
}


@Composable
private fun BluetoothMusicTab(
    mediaState: MediaState,
    lang: AppLanguage,
    strings: CockpitStrings,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryBtMusic: () -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    val connected = mediaState.btConnectionStatus == com.example.model.BluetoothConnectionStatus.CONNECTED
    val statusLabel = when (mediaState.btConnectionStatus) {
        com.example.model.BluetoothConnectionStatus.CONNECTED -> when (lang) {
            AppLanguage.AR -> "متصل"
            AppLanguage.EN -> "CONNECTED"
            AppLanguage.FA -> "متصل"
        }
        com.example.model.BluetoothConnectionStatus.DISCONNECTED -> when (lang) {
            AppLanguage.AR -> "غير متصل"
            AppLanguage.EN -> "DISCONNECTED"
            AppLanguage.FA -> "قطع"
        }
        com.example.model.BluetoothConnectionStatus.UNKNOWN -> when (lang) {
            AppLanguage.AR -> "جارٍ التحقق"
            AppLanguage.EN -> "CHECKING"
            AppLanguage.FA -> "در حال بررسی"
        }
    }
    val statusColor = when (mediaState.btConnectionStatus) {
        com.example.model.BluetoothConnectionStatus.CONNECTED -> CockpitColors.StatusGood
        com.example.model.BluetoothConnectionStatus.DISCONNECTED,
        com.example.model.BluetoothConnectionStatus.UNKNOWN -> CockpitColors.StatusMuted
    }
    val connectionTitle = when (mediaState.btConnectionStatus) {
        com.example.model.BluetoothConnectionStatus.CONNECTED -> when (lang) {
            AppLanguage.AR -> "الهاتف متصل بالسيارة"
            AppLanguage.EN -> "Phone connected to the car"
            AppLanguage.FA -> "تلفن به خودرو متصل است"
        }
        com.example.model.BluetoothConnectionStatus.DISCONNECTED -> when (lang) {
            AppLanguage.AR -> "لا يوجد هاتف متصل"
            AppLanguage.EN -> "No phone connected"
            AppLanguage.FA -> "هیچ تلفنی متصل نیست"
        }
        com.example.model.BluetoothConnectionStatus.UNKNOWN -> when (lang) {
            AppLanguage.AR -> "حالة الاتصال غير مؤكدة"
            AppLanguage.EN -> "Connection status is unknown"
            AppLanguage.FA -> "وضعیت اتصال نامشخص است"
        }
    }
    val controlsEnabled = connected &&
        mediaState.btControlProbeComplete &&
        mediaState.btControlAvailable
    val controlsHint = when {
        mediaState.btConnectionStatus == com.example.model.BluetoothConnectionStatus.UNKNOWN -> when (lang) {
            AppLanguage.AR -> "تُعطّل الأزرار حتى تتأكد حالة الاتصال."
            AppLanguage.EN -> "Controls stay disabled until the connection is confirmed."
            AppLanguage.FA -> "تا زمان تأیید اتصال، کلیدها غیرفعال هستند."
        }
        !connected -> when (lang) {
            AppLanguage.AR -> "تظهر عناصر التحكم عند اتصال الهاتف."
            AppLanguage.EN -> "Playback controls become available when a phone connects."
            AppLanguage.FA -> "پس از اتصال تلفن، کلیدهای پخش فعال می‌شوند."
        }
        !mediaState.btControlProbeComplete -> when (lang) {
            AppLanguage.AR -> "جارٍ التحقق من قناة التحكم."
            AppLanguage.EN -> "Checking the control channel."
            AppLanguage.FA -> "در حال بررسی کانال کنترل."
        }
        !mediaState.btControlAvailable -> when (lang) {
            AppLanguage.AR -> "الهاتف متصل، لكن قناة التحكم المباشر غير متاحة حالياً."
            AppLanguage.EN -> "The phone is connected, but direct controls are currently unavailable."
            AppLanguage.FA -> "تلفن متصل است، اما کنترل مستقیم اکنون در دسترس نیست."
        }
        else -> when (lang) {
            AppLanguage.AR -> "يمكنك التحكم بالتشغيل من هنا أو فتح مشغل البلوتوث الأصلي."
            AppLanguage.EN -> "Control playback here or open the factory Bluetooth player."
            AppLanguage.FA -> "پخش را از اینجا کنترل کنید یا پخش‌کننده اصلی بلوتوث را باز کنید."
        }
    }

    CockpitGlassCard(
        modifier = Modifier.fillMaxSize(),
        accentColor = primary,
        highlighted = mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC,
        contentPadding = if (compact) 11.dp else 16.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 13.dp)
        ) {
            CockpitSectionHeader(
                title = strings.mediaBt,
                badge = statusLabel,
                badgeColor = statusColor
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                primary.copy(alpha = 0.22f),
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f)
                            )
                        )
                    )
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        RoundedCornerShape(18.dp)
                    )
                    .padding(if (compact) 11.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 58.dp else 72.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(primary.copy(alpha = 0.17f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Bluetooth,
                        contentDescription = null,
                        tint = if (connected) CockpitColors.StatusGood else primary,
                        modifier = Modifier.size(if (compact) 31.dp else 38.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = connectionTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("bt_connection_title")
                    )
                }
            }

            MediaTransportDeck(
                isPlaying = mediaState.isPlaying,
                neutralPlayPause = true,
                strings = strings,
                onPrev = onPrev,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onOpenFactory = onOpenFactoryBtMusic,
                compact = true,
                tagPrefix = "bt",
                controlsEnabled = controlsEnabled,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = controlsHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("bt_controls_hint")
            )
        }
    }
}

@Composable
private fun AuxTab(
    mediaState: MediaState,
    lang: AppLanguage,
    strings: CockpitStrings,
    onOpenFactoryAux: () -> Unit
) {
    val compact = LocalCockpitMetrics.current.isCompactHeadUnit
    val active = mediaState.activeSource == MediaSourceType.AUX
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CockpitGlassCard(
            modifier = Modifier.weight(1.25f).fillMaxHeight(),
            accentColor = MaterialTheme.colorScheme.secondary,
            highlighted = active,
            contentPadding = if (compact) 12.dp else 16.dp
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 66.dp else 82.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.MusicNote, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(38.dp))
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(strings.mediaAux, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "مصدر صوت خارجي عبر مدخل AUX في السيارة"
                            AppLanguage.EN -> "External audio source through the car's AUX input"
                            AppLanguage.FA -> "منبع صدای خارجی از ورودی AUX خودرو"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CockpitStatusPill(
                        label = if (active) {
                            when (lang) {
                                AppLanguage.AR -> "المصدر نشط"
                                AppLanguage.EN -> "Source active"
                                AppLanguage.FA -> "منبع فعال"
                            }
                        } else {
                            when (lang) {
                                AppLanguage.AR -> "غير نشط"
                                AppLanguage.EN -> "Inactive"
                                AppLanguage.FA -> "غیرفعال"
                            }
                        },
                        color = if (active) CockpitColors.StatusGood else CockpitColors.StatusMuted
                    )
                    Button(
                        onClick = onOpenFactoryAux,
                        modifier = Modifier.height(40.dp).testTag("aux_open_factory_button")
                    ) {
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "فتح واجهة AUX"
                                AppLanguage.EN -> "Open AUX"
                                AppLanguage.FA -> "باز کردن AUX"
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }

        CockpitGlassCard(
            modifier = Modifier.weight(0.75f).fillMaxHeight(),
            contentPadding = if (compact) 10.dp else 14.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CockpitSectionHeader(
                    title = when (lang) {
                        AppLanguage.AR -> "طريقة الاستخدام"
                        AppLanguage.EN -> "How to use"
                        AppLanguage.FA -> "روش استفاده"
                    }
                )
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "وصّل الهاتف أو مشغّل الصوت بمدخل AUX، ثم افتح واجهة المصنع للتحكم بمصدر الإدخال."
                        AppLanguage.EN -> "Connect a phone or audio player to AUX, then open the factory input screen."
                        AppLanguage.FA -> "تلفن یا پخش‌کننده را به AUX وصل کنید و سپس صفحه ورودی کارخانه را باز کنید."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun VideoTab(
    vehicleState: VehicleState,
    lang: AppLanguage,
    strings: CockpitStrings,
    onOpenFactoryVideo: () -> Unit,
    onOpenFactoryPicture: () -> Unit
) {
    val compact = LocalCockpitMetrics.current.isCompactHeadUnit
    val canPlay = canOpenMediaVideo(vehicleState)
    val warningText = when (lang) {
        AppLanguage.AR -> "مشغل الفيديو وعارض الصور متاحان فقط بعد التوقف الكامل، مع تأكيد وضع ناقل الحركة P ووجود بيانات سرعة حية."
        AppLanguage.EN -> "Video and pictures are available only when fully stopped, with Park selected and live speed data confirmed."
        AppLanguage.FA -> "پخش ویدیو و تصاویر فقط هنگام توقف کامل، قرار داشتن دنده در P و تأیید داده زنده سرعت در دسترس است."
    }
    val readyLabel = when (lang) {
        AppLanguage.AR -> "متاح والسيارة متوقفة"
        AppLanguage.EN -> "Available while parked"
        AppLanguage.FA -> "در حالت توقف در دسترس"
    }
    val lockedLabel = when (lang) {
        AppLanguage.AR -> "مقفل للسلامة"
        AppLanguage.EN -> "Safety locked"
        AppLanguage.FA -> "قفل ایمنی"
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CockpitGlassCard(
                modifier = Modifier.weight(1.15f).fillMaxHeight(),
            accentColor = if (canPlay) MaterialTheme.colorScheme.primary else CockpitColors.StatusWarning,
            highlighted = canPlay,
            contentPadding = if (compact) 10.dp else 14.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 44.dp else 54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.videoPlayerLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "تشغيل ملفات الفيديو عبر مشغّل السيارة"
                                AppLanguage.EN -> "Play video files with the car's media player"
                                AppLanguage.FA -> "پخش فایل‌های ویدیویی با پخش‌کننده خودرو"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                CockpitStatusPill(
                    label = if (canPlay) readyLabel else lockedLabel,
                    color = if (canPlay) CockpitColors.StatusGood else CockpitColors.StatusWarning
                )
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onOpenFactoryVideo,
                    enabled = canPlay,
                    modifier = Modifier.fillMaxWidth().height(42.dp).testTag("video_factory_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.videoPlayerLabel, maxLines = 1)
                }
            }
        }

        CockpitGlassCard(
            modifier = Modifier.weight(0.85f).fillMaxHeight(),
            contentPadding = if (compact) 10.dp else 14.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.MusicNote, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(30.dp))
                Text(strings.pictureViewerLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "استعراض الصور الموجودة على ذاكرة السيارة"
                        AppLanguage.EN -> "Browse pictures stored on connected media"
                        AppLanguage.FA -> "نمایش تصاویر موجود در حافظه خودرو"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onOpenFactoryPicture,
                    enabled = canPlay,
                    modifier = Modifier.fillMaxWidth().height(42.dp).testTag("picture_factory_button")
                ) {
                    Text(strings.pictureViewerLabel, maxLines = 1)
                }
            }
        }
        }

        if (!canPlay) {
            CockpitGlassCard(
                modifier = Modifier.fillMaxWidth().testTag("video_blocked_notice"),
                accentColor = CockpitColors.StatusWarning,
                highlighted = true,
                contentPadding = 9.dp
            ) {
                Text(
                    text = warningText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CockpitColors.StatusWarning,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
