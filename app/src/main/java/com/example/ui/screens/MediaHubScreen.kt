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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RadioFavoriteEntity
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.MediaState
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
    onStop: () -> Unit = {},
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onBtPlayPause: () -> Unit = onPlayPause,
    onBtStop: () -> Unit = onStop,
    onBtNext: () -> Unit = onNext,
    onBtPrev: () -> Unit = onPrev,
    onTuneFm: (Int) -> Unit,
    onTuneAmExperimental: (Int) -> Unit,
    onToggleRadioScan: (Boolean) -> Unit,
    onSaveRadioFavorite: (Int, Int, String) -> Unit,
    onDeleteRadioFavorite: (Long) -> Unit,
    onOpenFactoryRadio: () -> Unit,
    onOpenFactoryUsbMusic: () -> Unit,
    onOpenFactoryUsbList: () -> Unit,
    onSelectUsbTrack: (Int, UsbTrackItem) -> Unit = { _, _ -> },
    onOpenFactoryBtMusic: () -> Unit,
    onOpenFactoryVideo: () -> Unit,
    onOpenFactoryPicture: () -> Unit,
    onOpenFactoryAux: () -> Unit,
    onLaunchEasyConnected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val initialSource = resolveMediaHubEntrySource(
        autoDetectMediaSource = settings.autoDetectMediaSource,
        preferredMediaSource = settings.preferredMediaSource,
        activeSource = mediaState.activeSource
    )
    var selectedTab by remember { mutableIntStateOf(tabIndexForSource(initialSource) ?: 0) }
    var entrySourceApplied by remember { mutableStateOf(false) }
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
        if (entrySourceApplied) {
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
                    text = hubTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.3.sp,
                    maxLines = 1
                )
                Text(
                    text = hubSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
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
                        onActivate = { onSelectSource(MediaSourceType.USB_MUSIC) },
                        onPlayPause = onPlayPause,
                        onStop = onStop,
                        onNext = onNext,
                        onPrev = onPrev,
                        onOpenFactory = onOpenFactoryUsbMusic,
                        onOpenTrackList = onOpenFactoryUsbList,
                        onSelectTrack = onSelectUsbTrack
                    )
                    2 -> BluetoothMusicTab(
                        mediaState = mediaState,
                        lang = lang,
                        strings = strings,
                        onActivateBt = { onSelectSource(MediaSourceType.BLUETOOTH_MUSIC) },
                        onPlayPause = onBtPlayPause,
                        onStop = onBtStop,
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

@Composable
private fun RadioTab(
    mediaState: MediaState,
    settings: LauncherSettings,
    favorites: List<RadioFavoriteEntity>,
    strings: CockpitStrings,
    onActivate: () -> Unit,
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
    var sliderFm by remember(rad.frequencyRaw) {
        mutableStateOf(
            if (rad.frequencyRaw in 8750..10800) rad.frequencyRaw.toFloat() else 9800f
        )
    }

    val activateText = when (lang) {
        AppLanguage.AR -> "تفعيل الراديو"
        AppLanguage.EN -> "Activate Radio"
        AppLanguage.FA -> "فعال‌سازی رادیو"
    }
    val seekPlusText = when (lang) {
        AppLanguage.AR -> "محطة تالية"
        AppLanguage.EN -> "Seek +"
        AppLanguage.FA -> "جستجوی بعدی"
    }
    val seekMinusText = when (lang) {
        AppLanguage.AR -> "سابقة"
        AppLanguage.EN -> "Seek -"
        AppLanguage.FA -> "قبلی"
    }
    val scanText = when (lang) {
        AppLanguage.AR -> if (rad.isScanning) "إيقاف المسح" else "مسح تلقائي"
        AppLanguage.EN -> if (rad.isScanning) "Stop Scan" else "Auto Scan"
        AppLanguage.FA -> if (rad.isScanning) "توقف اسکن" else "اسکن خودکار"
    }
    val favHeader = when (lang) {
        AppLanguage.AR -> "المحطات المفضلة (FM)"
        AppLanguage.EN -> "FM Favorites"
        AppLanguage.FA -> "ایستگاه‌های محبوب FM"
    }

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        CockpitGlassCard(
            modifier = Modifier.weight(1.12f).fillMaxHeight(),
            accentColor = primary,
            highlighted = mediaState.activeSource == MediaSourceType.RADIO,
            contentPadding = if (compact) 10.dp else 14.dp
        ) {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rad.formattedFrequency,
                            fontFamily = DigitalSpeedFontFamily,
                            fontSize = if (compact) 30.sp else 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary,
                            maxLines = 1
                        )
                        Text(
                            text = "${rad.stationName} ${rad.radioText}".trim().ifBlank { "FM Stereo Tuner" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(onClick = onActivate, modifier = Modifier.height(44.dp)) {
                        Text(activateText, maxLines = 1)
                    }
                }

                // Luxury FM Scale Ruler
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val norm = ((sliderFm - 8750f) / (10800f - 8750f)).coerceIn(0f, 1f)
                    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (compact) 28.dp else 36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    ) {
                        val ticks = 42
                        for (i in 0..ticks) {
                            val x = (size.width / ticks) * i
                            val major = i % 5 == 0
                            drawLine(
                                color = muted,
                                start = Offset(x, size.height * (if (major) 0.22f else 0.48f)),
                                end = Offset(x, size.height * 0.86f),
                                strokeWidth = if (major) 2.2f else 1.2f
                            )
                        }
                        val needleX = size.width * norm
                        drawLine(
                            color = primary,
                            start = Offset(needleX, 2f),
                            end = Offset(needleX, size.height - 2f),
                            strokeWidth = 4f
                        )
                    }
                    Slider(
                        value = sliderFm,
                        onValueChange = { sliderFm = it },
                        onValueChangeFinished = {
                            val stepped = ((sliderFm.toInt() + 5) / 10) * 10
                            onTuneFm(stepped)
                        },
                        valueRange = 8750f..10800f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (settings.experimentalAmRdsEnabled) {
                        OutlinedButton(onClick = onSeekPrev) { Text(seekMinusText) }
                    }
                    Button(onClick = onSeekNext) { Text(seekPlusText) }
                    OutlinedButton(onClick = {
                        val f = ((sliderFm.toInt() + 5) / 10) * 10
                        onSaveFav(0, f, String.format("%.1f FM", f / 100.0))
                    }) {
                        Icon(Icons.Filled.Star, contentDescription = strings.favorites, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.favorites, maxLines = 1)
                    }
                    OutlinedButton(onClick = onOpenFactory) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openFactoryApp, modifier = Modifier.size(16.dp))
                    }
                    if (settings.experimentalAmRdsEnabled) {
                        OutlinedButton(onClick = { onToggleScan(!rad.isScanning) }) { Text(scanText) }
                        OutlinedButton(onClick = { onTuneAmExperimental(900) }) { Text("AM 900") }
                    }
                }
            }
        }

        CockpitGlassCard(
            modifier = Modifier.weight(0.88f).fillMaxHeight(),
            contentPadding = if (compact) 10.dp else 12.dp
        ) {
            CockpitSectionHeader(title = favHeader, badge = "${favorites.size}")
            Spacer(Modifier.height(6.dp))
            if (favorites.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "اضغط النجمة لحفظ التردد الحالي كمفضلة"
                            AppLanguage.EN -> "Tap Star to bookmark your favorite FM station"
                            AppLanguage.FA -> "برای ذخیره فرکانس، دکمه ستاره را بزنید"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(favorites, key = { it.id }) { fav ->
                        val isCurrent = rad.frequencyRaw == fav.frequencyRaw
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (isCurrent) primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .border(
                                    1.dp,
                                    if (isCurrent) primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                    RoundedCornerShape(11.dp)
                                )
                                .clickable { onTuneFm(fav.frequencyRaw) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Radio, null, tint = primary, modifier = Modifier.size(16.dp))
                                Text(fav.label, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { onDeleteFav(fav.id) }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Filled.Delete, contentDescription = strings.uninstallLabel, modifier = Modifier.size(18.dp))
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
    onActivate: () -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactory: () -> Unit,
    onOpenTrackList: () -> Unit,
    onSelectTrack: (Int, UsbTrackItem) -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val primary = MaterialTheme.colorScheme.primary
    val listBtn = when (lang) {
        AppLanguage.AR -> "قائمة الملفات"
        AppLanguage.EN -> "Track library"
        AppLanguage.FA -> "فهرست آهنگ‌ها"
    }
    val emptyUsbMsg = when {
        mediaState.usbMounted -> when (lang) {
            AppLanguage.AR -> "ذاكرة USB متصلة. افتح قائمة الملفات لاختيار مقطع."
            AppLanguage.EN -> "USB is connected. Open the library to choose a track."
            AppLanguage.FA -> "حافظه USB متصل است؛ برای انتخاب فایل، فهرست را باز کنید."
        }
        else -> when (lang) {
            AppLanguage.AR -> "لا توجد وسائط USB متصلة حالياً"
            AppLanguage.EN -> "No USB media is currently connected"
            AppLanguage.FA -> "رسانه USB متصل نیست"
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth(),
            accentColor = primary,
            highlighted = mediaState.activeSource == MediaSourceType.USB_MUSIC,
            contentPadding = if (metrics.isCompactHeadUnit) 8.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (metrics.isCompactHeadUnit) 48.dp else 58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        primary.copy(alpha = 0.42f),
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Usb, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(25.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = mediaState.title.ifBlank { if (mediaState.usbMounted) strings.mediaUsb else strings.unavailable },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = mediaState.artist.ifBlank { mediaState.usbMountPath.ifBlank { strings.mediaUsb } },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        CockpitStatusPill(
                            label = if (mediaState.usbMounted) strings.liveBadge else strings.unavailable,
                            color = if (mediaState.usbMounted) CockpitColors.StatusGood else CockpitColors.StatusMuted
                        )
                    }
                    Text(
                        text = mediaState.usbTracks.size.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = primary
                    )
                }

                MediaTransportDeck(
                    isPlaying = mediaState.isPlaying,
                    strings = strings,
                    onPrev = onPrev,
                    onPlayPause = onPlayPause,
                    onStop = onStop,
                    onNext = onNext,
                    compact = true,
                    tagPrefix = "usb",
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Button(
                        onClick = onActivate,
                        modifier = Modifier.weight(1f).height(36.dp).testTag("usb_activate_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(strings.mediaUsb, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenTrackList,
                        modifier = Modifier.weight(1f).height(36.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(listBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(
                        onClick = onOpenFactory,
                        modifier = Modifier.size(36.dp).testTag("usb_open_factory_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openFactoryApp, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        CockpitGlassCard(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = metrics.cardPadding
        ) {
            CockpitSectionHeader(
                title = listBtn,
                badge = mediaState.usbTracks.size.toString(),
                badgeColor = if (mediaState.usbMounted) CockpitColors.StatusGood else CockpitColors.StatusMuted
            )
            Spacer(Modifier.height(5.dp))
            if (mediaState.usbTracks.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = emptyUsbMsg,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val activeTitle = mediaState.title.trim().lowercase()
                    itemsIndexed(mediaState.usbTracks, key = { _, tr -> tr.id }) { index, tr ->
                        val isCurrent = activeTitle.isNotEmpty() && (
                            tr.title.trim().lowercase() == activeTitle ||
                                tr.name.trim().lowercase().substringBeforeLast('.') == activeTitle.substringBeforeLast('.')
                            )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isCurrent) primary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
                                )
                                .border(
                                    width = if (isCurrent) 1.dp else 0.dp,
                                    color = if (isCurrent) primary.copy(alpha = 0.60f) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectTrack(index, tr) }
                                .testTag("usb_track_item_\${tr.id}")
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.MusicNote,
                                null,
                                tint = if (isCurrent) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr.title,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (tr.artist.isNotBlank()) {
                                    Text(
                                        text = tr.artist,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (isCurrent) {
                                CockpitStatusPill(label = strings.liveBadge, color = CockpitColors.StatusGood)
                            }
                        }
                    }
                }
            }
        }
    }
}



@Composable
private fun BluetoothMusicTab(
    mediaState: MediaState,
    lang: AppLanguage,
    strings: CockpitStrings,
    onActivateBt: () -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryBtMusic: () -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val primary = MaterialTheme.colorScheme.primary
    val compact = metrics.isCompactHeadUnit
    val connectedLabel = when (lang) {
        AppLanguage.AR -> if (mediaState.btConnected) "متصل" else "غير متصل"
        AppLanguage.EN -> if (mediaState.btConnected) "Connected" else "Not connected"
        AppLanguage.FA -> if (mediaState.btConnected) "متصل" else "قطع"
    }
    val deviceLabel = mediaState.btDeviceName.ifBlank {
        when (lang) {
            AppLanguage.AR -> "لا يوجد هاتف معروف"
            AppLanguage.EN -> "No known phone"
            AppLanguage.FA -> "تلفن شناخته‌شده‌ای نیست"
        }
    }
    val helperText = when (lang) {
        AppLanguage.AR -> "استخدم أزرار التحكم لإدارة الموسيقى على الهاتف المتصل"
        AppLanguage.EN -> "Use the transport controls to manage music on the connected phone"
        AppLanguage.FA -> "با کلیدهای کنترل، موسیقی تلفن متصل را مدیریت کنید"
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        CockpitGlassCard(
            modifier = Modifier.weight(1.35f).fillMaxHeight(),
            accentColor = primary,
            highlighted = mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC,
            contentPadding = if (compact) 10.dp else 14.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 11.dp)
            ) {
                CockpitSectionHeader(
                    title = strings.mediaBt,
                    badge = connectedLabel,
                    badgeColor = if (mediaState.btConnected) CockpitColors.StatusGood else CockpitColors.StatusMuted
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    primary.copy(alpha = 0.20f),
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f)
                                )
                            )
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .padding(if (compact) 10.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 58.dp else 72.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(primary.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Bluetooth, null, tint = primary, modifier = Modifier.size(if (compact) 30.dp else 36.dp))
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = deviceLabel,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("bt_device_name")
                        )
                        CockpitStatusPill(
                            label = connectedLabel,
                            color = if (mediaState.btConnected) CockpitColors.StatusGood else CockpitColors.StatusMuted
                        )
                        Text(
                            text = helperText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                MediaTransportDeck(
                    isPlaying = mediaState.isPlaying,
                    strings = strings,
                    onPrev = onPrev,
                    onPlayPause = onPlayPause,
                    onStop = onStop,
                    onNext = onNext,
                    compact = true,
                    tagPrefix = "bt",
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onActivateBt,
                        modifier = Modifier.weight(1f).height(38.dp).testTag("bt_activate_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Bluetooth, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "تفعيل البلوتوث"
                                AppLanguage.EN -> "Activate Bluetooth"
                                AppLanguage.FA -> "فعال‌سازی بلوتوث"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenFactoryBtMusic,
                        modifier = Modifier.height(38.dp).testTag("bt_open_factory_button"),
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openFactoryApp, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }

        CockpitGlassCard(
            modifier = Modifier.weight(0.72f).fillMaxHeight(),
            contentPadding = if (compact) 10.dp else 14.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CockpitSectionHeader(
                    title = when (lang) {
                        AppLanguage.AR -> "حالة الاتصال"
                        AppLanguage.EN -> "Connection"
                        AppLanguage.FA -> "وضعیت اتصال"
                    }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Icon(
                            Icons.Filled.Bluetooth,
                            contentDescription = null,
                            tint = if (mediaState.btConnected) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = connectedLabel,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (mediaState.btConnected) deviceLabel else when (lang) {
                                AppLanguage.AR -> "تحقق من اقتران الهاتف بالسيارة"
                                AppLanguage.EN -> "Check that the phone is paired with the car"
                                AppLanguage.FA -> "اتصال تلفن با خودرو را بررسی کنید"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "بيانات الأغاني غير معروضة لأن الجهاز لا يوفرها بصورة موثوقة."
                        AppLanguage.EN -> "Track details are hidden because the device does not provide them reliably."
                        AppLanguage.FA -> "اطلاعات آهنگ نمایش داده نمی‌شود؛ دستگاه آن را به‌طور قابل‌اعتماد ارائه نمی‌کند."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
