package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = selectedTab == 0, onClick = { selectedTab = 0 }, label = { Text(strings.mediaRadio) })
            FilterChip(selected = selectedTab == 1, onClick = { selectedTab = 1 }, label = { Text(strings.mediaUsb) })
            FilterChip(selected = selectedTab == 2, onClick = { selectedTab = 2 }, label = { Text("${strings.mediaBt} / Link") })
            FilterChip(selected = selectedTab == 3, onClick = { selectedTab = 3 }, label = { Text("Video / AUX / IPTV") })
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
    var sliderFm by remember(rad.frequencyRaw) {
        mutableStateOf(
            if (rad.frequencyRaw in 8750..10800) rad.frequencyRaw.toFloat() else 9800f
        )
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
                Button(onClick = onActivate) { Text("Activate Radio") }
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
                    OutlinedButton(onClick = onSeekPrev) { Text("Seek - (Exp)") }
                }
                Button(onClick = onSeekNext) { Text("Seek +") }
                OutlinedButton(onClick = {
                    val f = ((sliderFm.toInt() + 5) / 10) * 10
                    onSaveFav(0, f, String.format("%.1f FM", f / 100.0))
                }) {
                    Icon(Icons.Filled.Star, null, Modifier.size(16.dp))
                }
                OutlinedButton(onClick = onOpenFactory) {
                    Icon(Icons.Filled.OpenInNew, null, Modifier.size(16.dp))
                }
            }
            if (settings.experimentalAmRdsEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onToggleScan(!rad.isScanning) }) {
                        Text(if (rad.isScanning) "Stop Scan (Exp)" else "Scan (Exp)")
                    }
                    OutlinedButton(onClick = { onTuneAmExperimental(900) }) { Text("AM 900 (Exp)") }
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
            item { Text("FM Favorites", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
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
                        Icon(Icons.Filled.Delete, contentDescription = "Delete")
                    }
                }
            }
        }
    }
}

@Composable
private fun UsbTab(
    mediaState: MediaState,
    strings: CockpitStrings,
    onActivate: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactory: () -> Unit,
    onOpenTrackList: () -> Unit
) {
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
            Row {
                IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.SkipPrevious, null) }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(48.dp)) {
                    Icon(if (mediaState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
                }
                IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.SkipNext, null) }
                Button(onClick = onActivate) { Text("USB") }
                OutlinedButton(onClick = onOpenTrackList) { Text("List") }
                IconButton(onClick = onOpenFactory, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.OpenInNew, null) }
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
                item {
                    Text(
                        text = if (mediaState.usbMounted) "USB mounted; open Factory List for direct file selection." else "No USB media library detected.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
    strings: CockpitStrings,
    onActivateBt: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryBtMusic: () -> Unit,
    onLaunchEasyConnected: (Int) -> Unit
) {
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
                text = if (mediaState.btConnected) "Connected (Metadata depends on EasyConnected/phone link)" else "Not connected",
                color = if (mediaState.btConnected) CockpitColors.StatusGood else CockpitColors.StatusMuted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onActivateBt) { Text("BT Audio") }
                IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.SkipPrevious, null) }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.PlayArrow, null) }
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
            Text(
                text = "Mirror: ${mediaState.easyConnMirrorActive} | Link: ${mediaState.easyConnLinkActive}",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onLaunchEasyConnected(7) }) { Text("Main") }
                OutlinedButton(onClick = { onLaunchEasyConnected(1) }) { Text("Nav") }
                OutlinedButton(onClick = { onLaunchEasyConnected(2) }) { Text("Music") }
            }
        }
    }
}

@Composable
private fun VideoAuxIptvTab(
    vehicleState: VehicleState,
    customStreams: List<CustomStreamEntity>,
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

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOpenFactoryVideo, enabled = !isMoving) { Text("USB Video") }
            OutlinedButton(onClick = onOpenFactoryPicture) { Text("Pictures") }
            OutlinedButton(onClick = onOpenFactoryAux) { Text(strings.mediaAux) }
        }
        if (isMoving) {
            Text(
                text = "Video/IPTV playback disabled while vehicle is moving.",
                color = CockpitColors.StatusWarning,
                fontWeight = FontWeight.Bold
            )
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(0.4f))
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Stream URL") }, singleLine = true, modifier = Modifier.weight(0.6f))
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
                    Icon(Icons.Filled.Add, contentDescription = "Add Stream")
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
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
                        }
                    }
                }
            }
        }
    }
}
