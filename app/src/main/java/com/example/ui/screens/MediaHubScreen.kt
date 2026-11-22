package com.example.ui.screens

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
import com.example.model.VehicleState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors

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
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onTuneFm: (Int) -> Unit,
    onTuneAmExperimental: (Int) -> Unit,
    onToggleRadioScan: (Boolean) -> Unit,
    onSaveRadioFavorite: (Int, Int, String) -> Unit,
    onDeleteRadioFavorite: (Long) -> Unit,
    onOpenFactoryRadio: () -> Unit,
    onOpenFactoryUsbMusic: () -> Unit,
    onOpenFactoryUsbList: () -> Unit,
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
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Radio, 1=USB, 2=BT/Link, 3=Video/AUX/IPTV
    val lang = settings.language

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
            FilterChip(selected = selectedTab == 0, onClick = { selectedTab = 0 }, label = { Text(strings.mediaRadio, maxLines = 1) })
            FilterChip(selected = selectedTab == 1, onClick = { selectedTab = 1 }, label = { Text(strings.mediaUsb, maxLines = 1) })
            FilterChip(selected = selectedTab == 2, onClick = { selectedTab = 2 }, label = { Text(btTabLabel, maxLines = 1) })
            FilterChip(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                label = { Text(iptvTabLabel, maxLines = 1) },
                modifier = Modifier.testTag("media_tab_iptv")
            )
        }

        when (selectedTab) {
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
                onNext = onNext,
                onPrev = onPrev,
                onOpenFactory = onOpenFactoryUsbMusic,
                onOpenTrackList = onOpenFactoryUsbList
            )
            2 -> BluetoothAndLinkTab(
                mediaState = mediaState,
                lang = lang,
                strings = strings,
                onActivateBt = { onSelectSource(MediaSourceType.BLUETOOTH_MUSIC) },
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrev = onPrev,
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
                onOpenFactoryAux = onOpenFactoryAux,
                onAddStream = onAddCustomStream,
                onDeleteStream = onDeleteCustomStream,
                onImportM3u = onImportM3u,
                onToggleFavorite = onToggleStreamFavorite,
                onMarkPlayed = onMarkStreamPlayed
            )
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
        AppLanguage.AR -> "سابقة (تجريبي)"
        AppLanguage.EN -> "Seek - (Exp)"
        AppLanguage.FA -> "قبلی (آزمایشی)"
    }
    val scanText = when (lang) {
        AppLanguage.AR -> if (rad.isScanning) "إيقاف المسح" else "مسح الترددات (تجريبي)"
        AppLanguage.EN -> if (rad.isScanning) "Stop Scan" else "Scan (Exp)"
        AppLanguage.FA -> if (rad.isScanning) "توقف اسکن" else "اسکن خودکار (آزمایشی)"
    }
    val favHeader = when (lang) {
        AppLanguage.AR -> "المحطات المفضلة (FM)"
        AppLanguage.EN -> "FM Favorites"
        AppLanguage.FA -> "ایستگاه‌های محبوب FM"
    }
    val cardShape = RoundedCornerShape(14.dp)

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight()
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), cardShape)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(rad.formattedFrequency, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                Button(onClick = onActivate) { Text(activateText) }
            }
            if (rad.stationName.isNotBlank() || rad.radioText.isNotBlank()) {
                Text("${rad.stationName} ${rad.radioText}", style = MaterialTheme.typography.bodyMedium)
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (settings.experimentalAmRdsEnabled) {
                    OutlinedButton(onClick = onSeekPrev) { Text(seekMinusText) }
                }
                Button(onClick = onSeekNext) { Text(seekPlusText) }
                OutlinedButton(onClick = {
                    val f = ((sliderFm.toInt() + 5) / 10) * 10
                    onSaveFav(0, f, String.format("%.1f FM", f / 100.0))
                }) {
                    Icon(Icons.Filled.Star, contentDescription = strings.favorites, modifier = Modifier.size(16.dp))
                }
                OutlinedButton(onClick = onOpenFactory) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openFactoryApp, modifier = Modifier.size(16.dp))
                }
            }
            if (settings.experimentalAmRdsEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onToggleScan(!rad.isScanning) }) {
                        Text(scanText)
                    }
                    OutlinedButton(onClick = { onTuneAmExperimental(900) }) { Text("AM 900") }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(0.9f)
                .fillMaxHeight()
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), cardShape)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item { Text(favHeader, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(favorites, key = { it.id }) { fav ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .clickable { onTuneFm(fav.frequencyRaw) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Radio, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(fav.label, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { onDeleteFav(fav.id) }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = strings.uninstallLabel)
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
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactory: () -> Unit,
    onOpenTrackList: () -> Unit
) {
    val listBtn = when (lang) {
        AppLanguage.AR -> "القائمة"
        AppLanguage.EN -> "List"
        AppLanguage.FA -> "فهرست"
    }
    val emptyUsbMsg = when {
        mediaState.usbMounted -> when (lang) {
            AppLanguage.AR -> "ذواكر USB متصلة؛ افتح القائمة لاختيار الملفات مباشرة"
            AppLanguage.EN -> "USB mounted; open List for direct file selection"
            AppLanguage.FA -> "حافظه USB متصل است؛ فهرست را برای انتخاب فایل باز کنید"
        }
        else -> when (lang) {
            AppLanguage.AR -> "لم يتم العثور على وسائط USB متصلة حالياً"
            AppLanguage.EN -> "No USB media library detected"
            AppLanguage.FA -> "کتابخانه صوتی USB شناسایی نشد"
        }
    }
    val cardShape = RoundedCornerShape(14.dp)

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), cardShape)
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mediaState.title.ifBlank { if (mediaState.usbMounted) strings.mediaUsb else strings.unavailable },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${mediaState.artist} ${mediaState.usbMountPath}".trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.SkipPrevious, null) }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(48.dp)) {
                    Icon(if (mediaState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
                }
                IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.SkipNext, null) }
                Button(onClick = onActivate) { Text(strings.mediaUsb) }
                OutlinedButton(onClick = onOpenTrackList) { Text(listBtn) }
                IconButton(onClick = onOpenFactory, modifier = Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openFactoryApp) }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), cardShape)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (mediaState.usbTracks.isEmpty()) {
                item { Text(text = emptyUsbMsg, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(mediaState.usbTracks, key = { it.id }) { tr ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenTrackList() }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(tr.title, fontWeight = FontWeight.Medium)
                        Text(tr.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryBtMusic: () -> Unit,
    onLaunchEasyConnected: (Int) -> Unit
) {
    val btStatus = when {
        mediaState.btConnected -> when (lang) {
            AppLanguage.AR -> "متصل ${mediaState.btDeviceName}".trim()
            AppLanguage.EN -> "Connected ${mediaState.btDeviceName}".trim()
            AppLanguage.FA -> "متصل ${mediaState.btDeviceName}".trim()
        }
        else -> when (lang) {
            AppLanguage.AR -> "غير متصل"
            AppLanguage.EN -> "Not connected"
            AppLanguage.FA -> "متصل نیست"
        }
    }
    val linkStatus = when (lang) {
        AppLanguage.AR -> "المرآة: ${if (mediaState.easyConnMirrorActive) "نشط" else "غير نشط"} • الربط: ${if (mediaState.easyConnLinkActive) "نشط" else "غير نشط"}"
        AppLanguage.EN -> "Mirror: ${mediaState.easyConnMirrorActive} | Link: ${mediaState.easyConnLinkActive}"
        AppLanguage.FA -> "آینه: ${if (mediaState.easyConnMirrorActive) "فعال" else "خاموش"} | اتصال: ${if (mediaState.easyConnLinkActive) "فعال" else "خاموش"}"
    }
    val cardShape = RoundedCornerShape(14.dp)

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), cardShape)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(strings.mediaBt, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = btStatus,
                color = if (mediaState.btConnected) CockpitColors.StatusGood else CockpitColors.StatusMuted
            )
            if (mediaState.title.isNotBlank() || mediaState.artist.isNotBlank()) {
                Text("${mediaState.title} — ${mediaState.artist}".trim(' ', '—'), style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onActivateBt) { Text(strings.mediaBt) }
                IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.SkipPrevious, null) }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(48.dp)) {
                    Icon(if (mediaState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
                }
                IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.SkipNext, null) }
                OutlinedButton(onClick = onOpenFactoryBtMusic) { Text(strings.openFactoryApp) }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), cardShape)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(strings.phoneLinkLaunch, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(text = linkStatus, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onLaunchEasyConnected(7) }) { Text(strings.navHome) }
                OutlinedButton(onClick = { onLaunchEasyConnected(1) }) { Text(strings.navigateNow) }
                OutlinedButton(onClick = { onLaunchEasyConnected(2) }) { Text(strings.navMedia) }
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
    val isMoving = (vehicleState.speedKmh.value ?: 0) > 0
    val cardShape = RoundedCornerShape(14.dp)

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("ALL") } // ALL, FAV, RECENTS, or group:<name>
    var showAddDialog by remember { mutableStateOf(false) }
    var showM3uDialog by remember { mutableStateOf(false) }
    var activeStream by remember { mutableStateOf<CustomStreamEntity?>(null) }
    var isPlayerExpanded by remember { mutableStateOf(false) }
    var playerErrorText by remember { mutableStateOf<String?>(null) }

    val exoPlayer = remember(ctx, activeStream != null && !isMoving) {
        if (activeStream != null && !isMoving) ExoPlayer.Builder(ctx).build() else null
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

    // Immediate driving safety cut-off for in-app IPTV video player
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

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Factory video/AUX + IPTV import actions row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val compactPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(CockpitColors.StatusWarning.copy(alpha = 0.14f))
                    .border(1.dp, CockpitColors.StatusWarning.copy(alpha = 0.65f), cardShape)
                    .padding(14.dp)
            ) {
                Text(
                    text = blockedMsg,
                    color = CockpitColors.StatusWarning,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!isPlayerExpanded || activeStream == null) {
                    Column(
                        modifier = Modifier
                            .weight(if (activeStream == null) 1f else 0.92f)
                            .fillMaxHeight()
                            .clip(cardShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), cardShape)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 9.dp),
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
                                                if (isPlayingThis) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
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
                                                modifier = Modifier.size(44.dp)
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
                                                modifier = Modifier.size(44.dp)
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

                // Integrated Media3 ExoPlayer Viewport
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
                                    modifier = Modifier.size(44.dp)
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
                                    modifier = Modifier.size(44.dp)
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
