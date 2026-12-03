package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    modifier: Modifier = Modifier,
    onStop: (() -> Unit)? = null,
    showSourceSwitcher: Boolean = true,
    transportTagPrefix: String = "media"
) {
    val primary = MaterialTheme.colorScheme.primary
    val playing = mediaState.isPlaying
    val sourceItems = listOf(
        Triple(MediaSourceType.RADIO, strings.mediaRadio, Icons.Filled.Radio),
        Triple(MediaSourceType.USB_MUSIC, strings.mediaUsb, Icons.Filled.Usb),
        Triple(MediaSourceType.BLUETOOTH_MUSIC, strings.mediaBt, Icons.Filled.BluetoothAudio),
        Triple(MediaSourceType.AUX, strings.mediaAux, Icons.Filled.Cable),
        Triple(MediaSourceType.PHONE_LINK, strings.mediaPhoneLink, Icons.Filled.PhoneAndroid)
    )

    val sourceName = when (mediaState.activeSource) {
        MediaSourceType.RADIO -> strings.mediaRadio
        MediaSourceType.USB_MUSIC -> strings.mediaUsb
        MediaSourceType.BLUETOOTH_MUSIC -> strings.mediaBt
        MediaSourceType.AUX -> strings.mediaAux
        MediaSourceType.PHONE_LINK -> strings.mediaPhoneLink
        MediaSourceType.NONE, MediaSourceType.UNKNOWN -> strings.mediaNoSource
        else -> strings.mediaNoSource
    }
    val primaryLine = mediaState.title.ifBlank {
        when (mediaState.activeSource) {
            MediaSourceType.RADIO -> mediaState.radio.formattedFrequency
            MediaSourceType.BLUETOOTH_MUSIC -> mediaState.btDeviceName.ifBlank { strings.mediaBt }
            MediaSourceType.USB_MUSIC -> if (mediaState.usbMounted) strings.mediaUsb else strings.unavailable
            MediaSourceType.PHONE_LINK -> strings.mediaPhoneLink
            MediaSourceType.AUX -> strings.mediaAux
            MediaSourceType.NONE, MediaSourceType.UNKNOWN -> strings.mediaNoSource
            else -> strings.mediaNoSource
        }
    }
    val subtitle = mediaState.artist.ifBlank {
        when {
            mediaState.activeSource == MediaSourceType.RADIO && mediaState.radio.stationName.isNotBlank() ->
                mediaState.radio.stationName
            mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC && mediaState.btConnected ->
                mediaState.btDeviceName.ifBlank { if (playing) strings.liveBadge else strings.mediaNotPlaying }
            mediaState.activeSource == MediaSourceType.NONE -> ""
            playing -> strings.liveBadge
            else -> strings.mediaNotPlaying
        }
    }
    val canStop = onStop != null &&
        (mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC ||
            mediaState.activeSource == MediaSourceType.THIRD_PARTY)

    BoxWithConstraints(modifier = modifier.testTag("media_card")) {
        val boundedHeight = constraints.hasBoundedHeight
        val availableHeight = if (boundedHeight) maxHeight else 154.dp
        val ultraCompact = availableHeight < 118.dp
        val compact = availableHeight < 166.dp
        val inlineSourceSwitcher = showSourceSwitcher && availableHeight < 136.dp && maxWidth >= 250.dp
        val pad = if (ultraCompact) 5.dp else if (compact) 6.dp else 12.dp
        val avatarSize = if (ultraCompact) 24.dp else if (availableHeight < 150.dp) 30.dp else if (compact) 36.dp else 54.dp
        val controlSize = if (ultraCompact) 30.dp else if (compact) 34.dp else 44.dp
        val playSize = if (ultraCompact) 36.dp else if (compact) 40.dp else 50.dp
        val sourceButtonSize = if (ultraCompact) 20.dp else if (compact) 22.dp else 26.dp

        CockpitGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (boundedHeight) Modifier.fillMaxHeight() else Modifier.wrapContentHeight()),
            accentColor = if (playing) primary else null,
            highlighted = playing,
            contentPadding = pad
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (boundedHeight) Modifier.fillMaxHeight() else Modifier.wrapContentHeight()),
                verticalArrangement = if (boundedHeight) Arrangement.SpaceBetween else Arrangement.spacedBy(6.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(if (ultraCompact) 3.dp else 5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (playing) strings.liveBadge else sourceName,
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = if (ultraCompact) 9.sp else 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (playing) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (inlineSourceSwitcher) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                sourceItems.forEach { (source, label, icon) ->
                                    val selected = mediaState.activeSource == source
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (selected) primary.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                                            .border(1.dp, if (selected) primary.copy(alpha = 0.68f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                                            .clickable { onSelectSource(source) }
                                            .testTag("media_source_inline_${source.name}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            icon,
                                            contentDescription = label,
                                            tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .clickable(onClick = onOpenFactory),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = strings.openFactoryApp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    if (showSourceSwitcher && !inlineSourceSwitcher && availableHeight >= 136.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            sourceItems.forEach { (source, _, icon) ->
                                val selected = mediaState.activeSource == source
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(sourceButtonSize)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            if (selected) primary.copy(alpha = 0.18f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) primary.copy(alpha = 0.72f)
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                                            RoundedCornerShape(7.dp)
                                        )
                                        .clickable { onSelectSource(source) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = sourceItems.first { it.first == source }.second,
                                        tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(if (ultraCompact) 13.dp else 15.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(avatarSize)
                                .clip(RoundedCornerShape(if (ultraCompact) 9.dp else 13.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            primary.copy(alpha = 0.28f),
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
                                            primary.copy(alpha = 0.10f)
                                        )
                                    )
                                )
                                .border(1.dp, primary.copy(alpha = 0.32f), RoundedCornerShape(if (ultraCompact) 9.dp else 13.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(avatarSize * 0.70f)
                                    .clip(CircleShape)
                                    .border(1.dp, primary.copy(alpha = 0.42f), CircleShape)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.34f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    when (mediaState.activeSource) {
                                        MediaSourceType.RADIO -> Icons.Filled.Radio
                                        MediaSourceType.USB_MUSIC -> Icons.Filled.Usb
                                        MediaSourceType.BLUETOOTH_MUSIC -> Icons.Filled.BluetoothAudio
                                        MediaSourceType.AUX -> Icons.Filled.Cable
                                        MediaSourceType.PHONE_LINK -> Icons.Filled.PhoneAndroid
                                        else -> Icons.Filled.MusicNote
                                    },
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(if (ultraCompact) 15.dp else 22.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = primaryLine,
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = if (ultraCompact) 11.sp else if (compact) 13.sp else 15.sp,
                                lineHeight = if (ultraCompact) 13.sp else if (compact) 16.sp else 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (subtitle.isNotBlank() && !ultraCompact) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontSize = if (ultraCompact) 9.sp else 10.sp,
                                    color = if (playing) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (ultraCompact) 32.dp else if (compact) 36.dp else 48.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f), RoundedCornerShape(13.dp))
                            .padding(horizontal = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Box(
                            modifier = Modifier.size(controlSize).clip(CircleShape).clickable(onClick = onPrev).testTag("${transportTagPrefix}_prev_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = strings.mediaNoSource, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(playSize)
                                .clip(CircleShape)
                                .background(primary.copy(alpha = 0.20f))
                                .border(1.dp, primary.copy(alpha = 0.76f), CircleShape)
                                .clickable(onClick = onPlayPause)
                                .testTag("${transportTagPrefix}_play_pause_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (playing) strings.liveBadge else strings.mediaNotPlaying,
                                tint = primary,
                                modifier = Modifier.size(if (ultraCompact) 20.dp else 25.dp)
                            )
                        }
                        Box(
                            modifier = Modifier.size(controlSize).clip(CircleShape).clickable(onClick = onNext).testTag("${transportTagPrefix}_next_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = strings.mediaNoSource, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                        if (canStop) {
                            Box(
                                modifier = Modifier.size(controlSize).clip(CircleShape).clickable { onStop?.invoke() }.testTag("${transportTagPrefix}_stop_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = strings.mediaStopBtn, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
