package com.example.ui.screens

import com.example.ui.components.CockpitAnimatedContent
import androidx.annotation.OptIn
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.CustomStreamEntity
import com.example.data.RadioFavoriteEntity
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.UsbTrackItem
import com.example.model.VehicleState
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
    MediaSourceType.VIDEO,
    MediaSourceType.AUX -> 3
    else -> null
}

@Composable
fun MediaHubScreen(
    mediaState: MediaState,
    vehicleState: VehicleState,
    settings: LauncherSettings,
    radioFavorites: List<RadioFavoriteEntity>,
    customStreams: List<CustomStreamEntity>,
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
    onAddCustomStream: (String, String) -> Unit,
    onDeleteCustomStream: (Long) -> Unit,
    onImportM3u: (String) -> Unit = {},
    onToggleStreamFavorite: (Long, Boolean) -> Unit = { _, _ -> },
    onMarkStreamPlayed: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(tabIndexForSource(mediaState.activeSource) ?: 0) } // 0=Radio, 1=USB, 2=BT/Link, 3=Video/AUX/IPTV
    var lastObservedSource by remember { mutableStateOf(mediaState.activeSource) }
    LaunchedEffect(mediaState.activeSource) {
        if (mediaState.activeSource != lastObservedSource) {
            lastObservedSource = mediaState.activeSource
            tabIndexForSource(mediaState.activeSource)?.let { selectedTab = it }
        }
    }
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val btTabLabel = when (lang) {
                AppLanguage.AR -> "بلوتوث / ربط"
                AppLanguage.EN -> "BT / Link"
                AppLanguage.FA -> "بلوتوث / لینک"
            }
            val iptvTabLabel = when (lang) {
                AppLanguage.AR -> "فيديو / IPTV"
                AppLanguage.EN -> "Video / IPTV"
                AppLanguage.FA -> "ویدیو / IPTV"
            }
            CockpitSegmentedTab(
                label = strings.mediaRadio,
                selected = selectedTab == 0,
                onClick = {
                    selectedTab = 0
                    onSelectSource(MediaSourceType.RADIO)
                },
                leadingIcon = { Icon(Icons.Filled.Radio, null, Modifier.size(16.dp)) },
                modifier = Modifier.testTag("media_tab_radio")
            )
            CockpitSegmentedTab(
                label = strings.mediaUsb,
                selected = selectedTab == 1,
                onClick = {
                    selectedTab = 1
                    onSelectSource(MediaSourceType.USB_MUSIC)
                },
                leadingIcon = { Icon(Icons.Filled.Usb, null, Modifier.size(16.dp)) },
                modifier = Modifier.testTag("media_tab_usb")
            )
            CockpitSegmentedTab(
                label = btTabLabel,
                selected = selectedTab == 2,
                onClick = {
                    selectedTab = 2
                    onSelectSource(MediaSourceType.BLUETOOTH_MUSIC)
                },
                leadingIcon = { Icon(Icons.Filled.Bluetooth, null, Modifier.size(16.dp)) },
                modifier = Modifier.testTag("media_tab_bt")
            )
            CockpitSegmentedTab(
                label = iptvTabLabel,
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                leadingIcon = { Icon(Icons.Filled.LiveTv, null, Modifier.size(16.dp)) },
                modifier = Modifier.testTag("media_tab_iptv")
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
                2 -> BluetoothAndLinkTab(
                    mediaState = mediaState,
                    lang = lang,
                    strings = strings,
                    onActivateBt = { onSelectSource(MediaSourceType.BLUETOOTH_MUSIC) },
                    onPlayPause = onBtPlayPause,
                    onStop = onBtStop,
                    onNext = onBtNext,
                    onPrev = onBtPrev,
                    onOpenFactoryBtMusic = onOpenFactoryBtMusic,
                    onLaunchEasyConnected = onLaunchEasyConnected
                )
                else -> VideoAuxIptvTab(
                    vehicleState = vehicleState,
                    customStreams = customStreams,
                    lang = lang,
                    strings = strings,
                    onOpenFactoryVideo = onOpenFactoryVideo,
                    onOpenFactoryPicture = onOpenFactoryPicture,
                    onOpenFactoryAux = {
                        onSelectSource(MediaSourceType.AUX)
                        onOpenFactoryAux()
                    },
                    onAddStream = onAddCustomStream,
                    onDeleteStream = onDeleteCustomStream,
                    onImportM3u = onImportM3u,
                    onToggleFavorite = onToggleStreamFavorite,
                    onMarkPlayed = onMarkStreamPlayed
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
private fun BluetoothAndLinkTab(
    mediaState: MediaState,
    lang: AppLanguage,
    strings: CockpitStrings,
    onActivateBt: () -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryBtMusic: () -> Unit,
    onLaunchEasyConnected: (Int) -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val primary = MaterialTheme.colorScheme.primary
    val compact = metrics.isCompactHeadUnit
    val btStatus = when {
        mediaState.btConnected -> when (lang) {
            AppLanguage.AR -> "متصل \${mediaState.btDeviceName}".trim()
            AppLanguage.EN -> "Connected \${mediaState.btDeviceName}".trim()
            AppLanguage.FA -> "متصل \${mediaState.btDeviceName}".trim()
        }
        else -> when (lang) {
            AppLanguage.AR -> "غير متصل"
            AppLanguage.EN -> "Not connected"
            AppLanguage.FA -> "متصل نیست"
        }
    }
    val mirrorArabic = if (mediaState.easyConnMirrorActive) "نشط" else "غير نشط"
    val linkArabic = if (mediaState.easyConnLinkActive) "نشط" else "غير نشط"
    val mirrorPersian = if (mediaState.easyConnMirrorActive) "فعال" else "خاموش"
    val linkPersian = if (mediaState.easyConnLinkActive) "فعال" else "خاموش"
    val linkStatus = when (lang) {
        AppLanguage.AR -> "المرآة: " + mirrorArabic + " • الربط: " + linkArabic
        AppLanguage.EN -> "Mirror: " + mediaState.easyConnMirrorActive + " | Link: " + mediaState.easyConnLinkActive
        AppLanguage.FA -> "آینه: " + mirrorPersian + " | اتصال: " + linkPersian
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        CockpitGlassCard(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            accentColor = primary,
            highlighted = mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC,
            contentPadding = if (compact) 8.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                CockpitSectionHeader(
                    title = strings.mediaBt,
                    badge = if (mediaState.btConnected) strings.liveBadge else null,
                    badgeColor = if (mediaState.btConnected) CockpitColors.StatusGood else CockpitColors.StatusMuted
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    primary.copy(alpha = 0.17f),
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.09f)
                                )
                            )
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f), RoundedCornerShape(14.dp))
                        .padding(if (compact) 9.dp else 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 48.dp else 60.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(primary.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Bluetooth, null, tint = primary, modifier = Modifier.size(27.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = mediaState.title.ifBlank { strings.mediaBt },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = mediaState.artist.ifBlank { btStatus },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (mediaState.title.isBlank() && mediaState.artist.isBlank() && mediaState.btDeviceName.isNotBlank()) {
                            Text(
                                text = mediaState.btDeviceName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Button(
                        onClick = onActivateBt,
                        modifier = Modifier.weight(1f).height(36.dp).testTag("bt_activate_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(strings.mediaBt, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenFactoryBtMusic,
                        modifier = Modifier.height(36.dp),
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openFactoryApp, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }

        CockpitGlassCard(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = if (compact) 8.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                CockpitSectionHeader(
                    title = strings.phoneLinkLaunch,
                    badge = if (mediaState.easyConnLinkActive) strings.liveBadge else null,
                    badgeColor = CockpitColors.StatusGood
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    primary.copy(alpha = 0.15f),
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
                                )
                            )
                        )
                        .border(1.dp, primary.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                        .padding(if (compact) 9.dp else 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.PhoneAndroid, null, tint = primary, modifier = Modifier.size(22.dp))
                        Text(
                            text = linkStatus,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CockpitStatusPill(
                            label = if (mediaState.easyConnMirrorActive) "Mirror ON" else "Mirror OFF",
                            color = if (mediaState.easyConnMirrorActive) CockpitColors.StatusGood else CockpitColors.StatusMuted,
                            modifier = Modifier.weight(1f)
                        )
                        CockpitStatusPill(
                            label = if (mediaState.easyConnLinkActive) "Link ON" else "Link OFF",
                            color = if (mediaState.easyConnLinkActive) CockpitColors.StatusGood else CockpitColors.StatusMuted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Button(
                    onClick = { onLaunchEasyConnected(7) },
                    modifier = Modifier.fillMaxWidth().height(36.dp)
                ) {
                    Text(strings.navHome, maxLines = 1)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onLaunchEasyConnected(1) },
                        modifier = Modifier.weight(1f).height(34.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(strings.navigateNow, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp)
                    }
                    OutlinedButton(
                        onClick = { onLaunchEasyConnected(2) },
                        modifier = Modifier.weight(1f).height(34.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(strings.navMedia, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}



@OptIn(UnstableApi::class)
@Composable
private fun VideoAuxIptvTab(
    vehicleState: VehicleState,
    customStreams: List<CustomStreamEntity>,
    lang: AppLanguage,
    strings: CockpitStrings,
    onOpenFactoryVideo: () -> Unit,
    onOpenFactoryPicture: () -> Unit,
    onOpenFactoryAux: () -> Unit,
    onAddStream: (String, String) -> Unit,
    onDeleteStream: (Long) -> Unit,
    onImportM3u: (String) -> Unit,
    onToggleFavorite: (Long, Boolean) -> Unit,
    onMarkPlayed: (Long) -> Unit
) {
    val ctx = LocalContext.current
    val metrics = LocalCockpitMetrics.current
    val isMoving = (vehicleState.speedKmh.value ?: 0) > 0
    val cardShape = RoundedCornerShape(14.dp)

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showM3uDialog by remember { mutableStateOf(false) }
    var activeStream by remember { mutableStateOf<CustomStreamEntity?>(null) }
    var isPlayerExpanded by remember { mutableStateOf(false) }
    var playerErrorText by remember { mutableStateOf<String?>(null) }

    val exoPlayer = remember(ctx, activeStream != null && !isMoving) {
        if (activeStream != null && !isMoving) {
            ExoPlayer.Builder(ctx)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    true
                )
                .build()
        } else null
    }

    DisposableEffect(exoPlayer) {
        if (exoPlayer == null) {
            onDispose {}
        } else {
            val listener = object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    playerErrorText = when (lang) {
                        AppLanguage.AR -> "تعذر تشغيل البث (${error.errorCodeName})"
                        AppLanguage.EN -> "Stream playback error (${error.errorCodeName})"
                        AppLanguage.FA -> "خطا در پخش استریم (${error.errorCodeName})"
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        playerErrorText = null
                    }
                }
            }
            exoPlayer.addListener(listener)
            onDispose {
                exoPlayer.removeListener(listener)
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(isMoving) {
        if (isMoving) {
            activeStream = null
            isPlayerExpanded = false
        }
    }

    LaunchedEffect(exoPlayer, activeStream?.id, activeStream?.url, isMoving) {
        val stream = activeStream
        val player = exoPlayer
        if (player != null && stream != null && !isMoving) {
            playerErrorText = null
            player.setMediaItem(MediaItem.fromUri(stream.url))
            player.prepare()
            player.playWhenReady = true
            onMarkPlayed(stream.id)
        }
    }

    val groups = remember(customStreams) {
        customStreams.map { it.groupTitle.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    val filteredStreams = remember(customStreams, searchQuery, selectedFilter) {
        val base = when {
            selectedFilter == "FAV" -> customStreams.filter { it.isFavorite }
            selectedFilter == "RECENTS" -> customStreams.filter { it.lastPlayedMs > 0L }.sortedByDescending { it.lastPlayedMs }
            selectedFilter.startsWith("GRP:") -> {
                val grp = selectedFilter.removePrefix("GRP:")
                customStreams.filter { it.groupTitle.equals(grp, ignoreCase = true) }
            }
            else -> customStreams
        }
        if (searchQuery.isBlank()) base
        else base.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.groupTitle.contains(searchQuery, ignoreCase = true)
        }
    }

    val blockedMsg = when (lang) {
        AppLanguage.AR -> "تم إيقاف الفيديو والبث أثناء حركة السيارة حفاظاً على السلامة"
        AppLanguage.EN -> "Video/IPTV playback disabled while vehicle is moving."
        AppLanguage.FA -> "پخش ویدیو و IPTV در حال حرکت خودرو غیرفعال است."
    }
    val emptyChannelsMsg = when (lang) {
        AppLanguage.AR -> "لا توجد قنوات مضافة بعد. استورد ملف M3U / رابط M3U8 أو أضف بثاً يدوياً."
        AppLanguage.EN -> "No channels added yet. Import an M3U / M3U8 playlist or add a stream."
        AppLanguage.FA -> "هیچ کانالی اضافه نشده است. لیست M3U وارد کنید یا کانال بسازید."
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val compactPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            Button(
                onClick = onOpenFactoryVideo,
                enabled = !isMoving,
                contentPadding = compactPadding
            ) { Text(strings.videoPlayerLabel, maxLines = 1) }
            OutlinedButton(
                onClick = onOpenFactoryPicture,
                contentPadding = compactPadding
            ) { Text(strings.pictureViewerLabel, maxLines = 1) }
            OutlinedButton(
                onClick = onOpenFactoryAux,
                contentPadding = compactPadding
            ) { Text(strings.mediaAux, maxLines = 1) }
            if (!isMoving) {
                OutlinedButton(
                    onClick = { showAddDialog = true },
                    contentPadding = compactPadding,
                    modifier = Modifier.testTag("iptv_open_add_dialog")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(strings.addStreamBtn, maxLines = 1)
                }
                Button(
                    onClick = { showM3uDialog = true },
                    contentPadding = compactPadding,
                    modifier = Modifier.testTag("iptv_open_m3u_dialog")
                ) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(strings.importM3uBtn, maxLines = 1)
                }
            }
        }

        if (isMoving) {
            CockpitGlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = CockpitColors.StatusWarning,
                highlighted = true,
                contentPadding = 14.dp
            ) {
                Text(
                    text = blockedMsg,
                    color = CockpitColors.StatusWarning,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
                if (!isPlayerExpanded || activeStream == null) {
                    CockpitGlassCard(
                        modifier = Modifier
                            .weight(if (activeStream == null) 1f else 0.92f)
                            .fillMaxHeight(),
                        contentPadding = metrics.cardPadding
                    ) {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = strings.searchStreamsHint,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        modifier = Modifier.fillMaxWidth().testTag("iptv_search_input")
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(selected = selectedFilter == "ALL", onClick = { selectedFilter = "ALL" }, label = { Text(strings.allGroupsLabel) })
                                FilterChip(selected = selectedFilter == "FAV", onClick = { selectedFilter = "FAV" }, label = { Text(strings.favorites) })
                                FilterChip(selected = selectedFilter == "RECENTS", onClick = { selectedFilter = "RECENTS" }, label = { Text(strings.recentsLabel) })
                                groups.forEach { grp ->
                                    val key = "GRP:$grp"
                                    FilterChip(selected = selectedFilter == key, onClick = { selectedFilter = key }, label = { Text(grp) })
                                }
                            }

                            if (filteredStreams.isEmpty()) {
                                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(emptyChannelsMsg, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    items(filteredStreams, key = { it.id }) { stream ->
                                        val isPlayingThis = activeStream?.id == stream.id
                                        val rowShape = RoundedCornerShape(10.dp)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(rowShape)
                                                .background(
                                                    if (isPlayingThis) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                )
                                                .border(
                                                    1.dp,
                                                    if (isPlayingThis) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                                    rowShape
                                                )
                                                .clickable { activeStream = stream }
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.LiveTv,
                                                    contentDescription = null,
                                                    tint = if (isPlayingThis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(stream.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    if (stream.groupTitle.isNotBlank()) {
                                                        Text(stream.groupTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                                                    }
                                                }
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(
                                                    onClick = { onToggleFavorite(stream.id, stream.isFavorite) },
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Icon(
                                                        if (stream.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                                        contentDescription = strings.favorites,
                                                        tint = if (stream.isFavorite) CockpitColors.StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        if (activeStream?.id == stream.id) activeStream = null
                                                        onDeleteStream(stream.id)
                                                    },
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = strings.uninstallLabel)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                activeStream?.let { current ->
                    Column(
                        modifier = Modifier
                            .weight(if (isPlayerExpanded) 1f else 1.08f)
                            .fillMaxHeight()
                            .clip(cardShape)
                            .background(Color.Black)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f), cardShape)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = current.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (playerErrorText != null) {
                                    Text(
                                        text = playerErrorText!!,
                                        color = CockpitColors.StatusWarning,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            }
                            Row {
                                IconButton(
                                    onClick = { isPlayerExpanded = !isPlayerExpanded },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        if (isPlayerExpanded) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                        contentDescription = null,
                                        tint = Color.White
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        isPlayerExpanded = false
                                        activeStream = null
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = strings.cancel, tint = Color.White)
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp))) {
                            AndroidView(
                                factory = { context ->
                                    PlayerView(context).apply {
                                        useController = true
                                        player = exoPlayer
                                    }
                                },
                                update = { view ->
                                    if (view.player !== exoPlayer) {
                                        view.player = exoPlayer
                                    }
                                },
                                modifier = Modifier.fillMaxSize().testTag("iptv_player_view")
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(strings.addStreamBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.streamNameHint) }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text(strings.streamUrlHint) }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank() && url.isNotBlank()) {
                        onAddStream(name.trim(), url.trim())
                        showAddDialog = false
                    }
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showM3uDialog) {
        var m3uInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showM3uDialog = false },
            title = { Text(strings.m3uImportLabel) },
            text = {
                OutlinedTextField(
                    value = m3uInput,
                    onValueChange = { m3uInput = it },
                    label = { Text(strings.m3uInputHint) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("iptv_m3u_input")
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (m3uInput.isNotBlank()) {
                        onImportM3u(m3uInput.trim())
                        showM3uDialog = false
                    }
                }) { Text(strings.importM3uBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showM3uDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}
