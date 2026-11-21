package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.ui.strings.CockpitStrings

@Composable
fun MediaCard(
    mediaState: MediaState,
    strings: CockpitStrings,
    onSelectSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Source selector chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val sources = listOf(
                MediaSourceType.RADIO to strings.mediaRadio,
                MediaSourceType.USB_MUSIC to strings.mediaUsb,
                MediaSourceType.BLUETOOTH_MUSIC to strings.mediaBt,
                MediaSourceType.AUX to strings.mediaAux
            )
            sources.forEach { (src, label) ->
                val selected = mediaState.activeSource == src
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        )
                        .clickable { onSelectSource(src) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Metadata + Controls row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val srcIcon = when (mediaState.activeSource) {
                    MediaSourceType.RADIO -> Icons.Filled.Radio
                    MediaSourceType.USB_MUSIC -> Icons.Filled.Usb
                    else -> Icons.Filled.BluetoothAudio
                }
                Icon(srcIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Column {
                    val primaryLine = mediaState.title.ifBlank {
                        when (mediaState.activeSource) {
                            MediaSourceType.RADIO -> mediaState.radio.formattedFrequency
                            MediaSourceType.BLUETOOTH_MUSIC -> if (mediaState.btConnected) "${strings.mediaBt} Connected" else strings.mediaBt
                            MediaSourceType.USB_MUSIC -> if (mediaState.usbMounted) strings.mediaUsb else strings.unavailable
                            MediaSourceType.NONE -> strings.mediaNoSource
                            else -> mediaState.activeSource.name
                        }
                    }
                    Text(
                        text = primaryLine,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (mediaState.artist.isNotBlank()) {
                        Text(
                            text = mediaState.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onPrev,
                    modifier = Modifier.size(48.dp).testTag("media_prev_button")
                ) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous")
                }
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.size(48.dp).testTag("media_play_pause_button")
                ) {
                    Icon(
                        if (mediaState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(48.dp).testTag("media_next_button")
                ) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Next")
                }
                IconButton(
                    onClick = onOpenFactory,
                    modifier = Modifier.size(48.dp).testTag("media_open_factory_button")
                ) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = strings.openFactoryApp)
                }
            }
        }
    }
}
