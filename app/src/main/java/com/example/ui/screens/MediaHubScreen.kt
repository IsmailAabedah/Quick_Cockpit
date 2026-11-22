package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Radio, 1=USB, 2=BT/Link, 3=Video/AUX/IPTV
    val lang = settings.language

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = selectedTab == 0, onClick = { selectedTab = 0 }, label = { Text(strings.mediaRadio) })
            FilterChip(selected = selectedTab == 1, onClick = { selectedTab = 1 }, label = { Text(strings.mediaUsb) })
            FilterChip(selected = selectedTab == 2, onClick = { selectedTab = 2 }, label = { Text("${strings.mediaBt} / ${strings.mediaPhoneLink}") })
            FilterChip(selected = selectedTab == 3, onClick = { selectedTab = 3 }, label = { Text("${strings.videoPlayerLabel} / ${strings.mediaAux} / IPTV") })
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
                onDeleteStream = onDeleteCustomStream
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

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .weight(1.1f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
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
                    Icon(Icons.Filled.OpenInNew, contentDescription = strings.openFactoryApp, modifier = Modifier.size(16.dp))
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
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item { Text(favHeader, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(favorites, key = { it.id }) { fav ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable { onTuneFm(fav.frequencyRaw) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Radio, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(fav.label, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { onDeleteFav(fav.id) }, modifier = Modifier.size(40.dp)) {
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

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mediaState.title.ifBlank { if (mediaState.usbMounted) strings.mediaUsb else strings.unavailable },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${mediaState.artist} ${mediaState.usbMountPath}".trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                IconButton(onClick = onOpenFactory, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.OpenInNew, contentDescription = strings.openFactoryApp) }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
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

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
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
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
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
    onDeleteStream: (Long) -> Unit
) {
    val isMoving = (vehicleState.speedKmh.value ?: 0) > 0
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    val blockedMsg = when (lang) {
        AppLanguage.AR -> "تم إيقاف الفيديو والبث أثناء حركة السيارة حفاظاً على السلامة"
        AppLanguage.EN -> "Video/IPTV playback disabled while vehicle is moving."
        AppLanguage.FA -> "پخش ویدیو و IPTV در حال حرکت خودرو غیرفعال است."
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOpenFactoryVideo, enabled = !isMoving) { Text(strings.videoPlayerLabel) }
            OutlinedButton(onClick = onOpenFactoryPicture) { Text(strings.pictureViewerLabel) }
            OutlinedButton(onClick = onOpenFactoryAux) { Text(strings.mediaAux) }
        }
        if (isMoving) {
            Text(
                text = blockedMsg,
                color = CockpitColors.StatusWarning,
                fontWeight = FontWeight.Bold
            )
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.streamNameHint) }, singleLine = true, modifier = Modifier.weight(0.4f))
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text(strings.streamUrlHint) }, singleLine = true, modifier = Modifier.weight(0.6f))
                IconButton(
                    onClick = {
                        if (name.isNotBlank() && url.isNotBlank()) {
                            onAddStream(name.trim(), url.trim())
                            name = ""
                            url = ""
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = strings.addStreamBtn)
                }
            }
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(customStreams, key = { it.id }) { stream ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(stream.name, fontWeight = FontWeight.Bold)
                            Text(stream.url, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDeleteStream(stream.id) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Filled.Delete, contentDescription = strings.uninstallLabel)
                        }
                    }
                }
            }
        }
    }
}
