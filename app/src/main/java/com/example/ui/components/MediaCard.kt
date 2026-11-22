package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors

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
    val spinDeg = if (mediaState.isPlaying) {
        val inf = rememberInfiniteTransition(label = "discSpin")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
            label = "discDeg"
        )
        v
    } else 0f

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                )
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Source selector pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val sources = listOf(
                MediaSourceType.RADIO to strings.mediaRadio,
                MediaSourceType.USB_MUSIC to strings.mediaUsb,
                MediaSourceType.BLUETOOTH_MUSIC to strings.mediaBt,
                MediaSourceType.AUX to strings.mediaAux,
                MediaSourceType.PHONE_LINK to strings.mediaPhoneLink
            )
            sources.forEach { (src, label) ->
                val selected = mediaState.activeSource == src
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                        )
                        .clickable { onSelectSource(src) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }

        // Metadata + Disc/Source badge + Transport Controls row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val srcIcon = when (mediaState.activeSource) {
                    MediaSourceType.RADIO -> Icons.Filled.Radio
                    MediaSourceType.USB_MUSIC -> Icons.Filled.Usb
                    MediaSourceType.AUX -> Icons.Filled.Cable
                    MediaSourceType.PHONE_LINK -> Icons.Filled.PhoneAndroid
                    MediaSourceType.NONE -> Icons.Filled.MusicNote
                    else -> Icons.Filled.BluetoothAudio
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer { rotationZ = spinDeg }
                        .clip(CircleShape)
                        .background(
                            if (mediaState.isPlaying) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        srcIcon,
                        contentDescription = null,
                        tint = if (mediaState.isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    val primaryLine = mediaState.title.ifBlank {
                        when (mediaState.activeSource) {
                            MediaSourceType.RADIO -> mediaState.radio.formattedFrequency
                            MediaSourceType.BLUETOOTH_MUSIC -> if (mediaState.btDeviceName.isNotBlank()) mediaState.btDeviceName else strings.mediaBt
                            MediaSourceType.USB_MUSIC -> if (mediaState.usbMounted) strings.mediaUsb else strings.unavailable
                            MediaSourceType.PHONE_LINK -> strings.mediaPhoneLink
                            MediaSourceType.AUX -> strings.mediaAux
                            MediaSourceType.NONE -> strings.mediaNoSource
                            else -> strings.mediaNoSource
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
                    val subtitle = mediaState.artist.ifBlank {
                        when {
                            mediaState.activeSource == MediaSourceType.NONE -> ""
                            mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC && mediaState.btConnected ->
                                if (mediaState.isPlaying) strings.liveBadge else strings.mediaNotPlaying
                            mediaState.activeSource == MediaSourceType.RADIO && mediaState.radio.stationName.isNotBlank() ->
                                mediaState.radio.stationName
                            else -> if (mediaState.isPlaying) strings.liveBadge else strings.mediaNotPlaying
                        }
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (mediaState.isPlaying) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onPrev,
                    modifier = Modifier.size(48.dp).testTag("media_prev_button")
                ) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = strings.mediaNoSource)
                }
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        .testTag("media_play_pause_button")
                ) {
                    Icon(
                        if (mediaState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = strings.liveBadge,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(48.dp).testTag("media_next_button")
                ) {
                    Icon(Icons.Filled.SkipNext, contentDescription = strings.mediaNoSource)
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
