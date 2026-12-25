package com.example.ui.components

import com.example.ui.touch.touchFeedbackClickable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.LocalCockpitSemanticColors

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
    onLaunchPhoneLink: (() -> Unit)? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    val semantic = LocalCockpitSemanticColors.current
    val sources = listOf(
        Triple(MediaSourceType.RADIO, strings.mediaRadio, Icons.Filled.Radio),
        Triple(MediaSourceType.USB_MUSIC, "USB", Icons.Filled.Usb),
        Triple(MediaSourceType.BLUETOOTH_MUSIC, strings.mediaBt, Icons.Filled.BluetoothAudio),
        Triple(MediaSourceType.AUX, strings.mediaAux, Icons.Filled.Cable),
        Triple(MediaSourceType.PHONE_LINK, strings.phoneLinkLaunch, Icons.Filled.PhoneAndroid)
    )
    val sourceName = when (mediaState.activeSource) {
        MediaSourceType.RADIO -> strings.mediaRadio
        MediaSourceType.USB_MUSIC -> "USB"
        MediaSourceType.BLUETOOTH_MUSIC -> strings.mediaBt
        MediaSourceType.AUX -> strings.mediaAux
        MediaSourceType.PHONE_LINK -> strings.mediaPhoneLink
        MediaSourceType.THIRD_PARTY -> "MEDIA"
        MediaSourceType.BT_CALL -> "CALL AUDIO"
        MediaSourceType.VIDEO -> "VIDEO"
        else -> strings.mediaNoSource
    }
    val sourceIcon = when (mediaState.activeSource) {
        MediaSourceType.RADIO -> Icons.Filled.Radio
        MediaSourceType.USB_MUSIC -> Icons.Filled.Usb
        MediaSourceType.BLUETOOTH_MUSIC -> Icons.Filled.BluetoothAudio
        MediaSourceType.AUX -> Icons.Filled.Cable
        MediaSourceType.PHONE_LINK -> Icons.Filled.PhoneAndroid
        MediaSourceType.THIRD_PARTY -> Icons.Filled.Headphones
        else -> Icons.Filled.MusicNote
    }
    val isBluetoothMusic = mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC
    val title = if (isBluetoothMusic) {
        mediaState.title.trim().ifBlank {
            mediaState.btDeviceName.ifBlank { strings.mediaBt }
        }
    } else if (mediaState.activeSource == MediaSourceType.PHONE_LINK) {
        mediaState.btDeviceName.ifBlank { strings.mediaPhoneLink }
    } else {
        mediaState.title.trim().ifBlank {
            when (mediaState.activeSource) {
                MediaSourceType.RADIO -> mediaState.radio.formattedFrequency
                MediaSourceType.USB_MUSIC -> if (mediaState.usbMounted) "USB" else strings.unavailable
                MediaSourceType.AUX -> strings.mediaAux
                MediaSourceType.NONE -> strings.mediaNoSource
                else -> sourceName
            }
        }
    }
    val subtitle = if (isBluetoothMusic) {
        mediaState.artist.trim().ifBlank {
            when {
                !mediaState.btConnected -> strings.unavailable
                mediaState.isPlaying -> strings.liveBadge
                mediaState.btPlaybackStateKnown -> strings.mediaNotPlaying
                else -> strings.mediaBt
            }
        }
    } else if (mediaState.activeSource == MediaSourceType.PHONE_LINK) {
        when {
            !mediaState.btConnected -> strings.unavailable
            mediaState.isPlaying -> strings.liveBadge
            else -> strings.mediaNotPlaying
        }
    } else {
        mediaState.artist.trim().ifBlank {
            when {
                mediaState.activeSource == MediaSourceType.RADIO && mediaState.radio.stationName.isNotBlank() ->
                    mediaState.radio.stationName
                mediaState.activeSource == MediaSourceType.USB_MUSIC && !mediaState.usbMounted -> strings.unavailable
                mediaState.isPlaying -> strings.liveBadge
                mediaState.activeSource == MediaSourceType.NONE -> ""
                else -> strings.mediaNotPlaying
            }
        }
    }
    // The home USB card reserves its second metadata row for playback state.
    // Artist ID3 metadata remains available to other consumers but is not rendered here.
    val usbStatus = if (mediaState.activeSource == MediaSourceType.USB_MUSIC) {
        resolveUsbMediaCardStatus(
            isMounted = mediaState.usbMounted,
            isPlaying = mediaState.isPlaying,
            liveBadge = strings.liveBadge,
            notPlayingLabel = strings.mediaNotPlaying,
            unavailableLabel = strings.unavailable
        )
    } else {
        null
    }
    val displaySubtitle = if (usbStatus == null) subtitle else ""
    val showPlaybackBadge = usbStatus == null &&
        mediaState.isPlaying && subtitle != strings.liveBadge
    val spin by rememberInfiniteTransition(label = "media_cover_motion").animateFloat(
        initialValue = 0f,
        targetValue = if (mediaState.isPlaying) 360f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "media_cover_rotation"
    )

    BoxWithConstraints(modifier = modifier.testTag("media_card")) {
        val widthDp = maxWidth.value
        val heightDp = maxHeight.value
        val sourceChipShape = MaterialTheme.shapes.small
        val compact = widthDp < 240f || heightDp < 165f
        val ultraCompact = widthDp < 190f || heightDp < 140f
        val padding = when {
            ultraCompact -> 5.dp
            compact -> 6.dp
            heightDp < 185f -> 7.dp
            else -> 9.dp
        }
        val coverSize = when {
            ultraCompact -> 32.dp
            heightDp < 150f -> 36.dp
            heightDp < 185f -> 42.dp
            compact -> 48.dp
            widthDp < 320f -> 58.dp
            else -> 70.dp
        }
        val titleSize = when {
            ultraCompact -> 11.sp
            compact -> 12.sp
            else -> 15.sp
        }
        val sourceChipHeight = when {
            ultraCompact -> 36.dp
            compact -> 44.dp
            else -> 50.dp
        }
        val sourceChipWidth = when {
            widthDp >= 280f && !ultraCompact -> 50.dp
            widthDp >= 250f && !ultraCompact -> 44.dp
            widthDp < 250f -> ((widthDp - padding.value * 2f - 12f) / 5f)
                .coerceIn(24f, 32f).dp
            else -> sourceChipHeight
        }

        CockpitGlassCard(
            modifier = Modifier.fillMaxSize(),
            accentColor = if (mediaState.isPlaying) primary else MaterialTheme.colorScheme.secondary,
            highlighted = mediaState.isPlaying,
            contentPadding = padding
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(if (ultraCompact) 3.dp else if (compact) 4.dp else 5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(sourceChipHeight)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    sources.forEach { item ->
                        val source = item.first
                        val label = item.second
                        val icon = item.third
                        val selected = mediaState.activeSource == source
                        // The localized screen-mirroring label is longer than the old Phone Link caption.
                        val chipWidth = if (source == MediaSourceType.PHONE_LINK && widthDp >= 250f && !ultraCompact) {
                            66.dp
                        } else {
                            sourceChipWidth
                        }
                        Box(
                            modifier = Modifier
                                .width(chipWidth)
                                .height(sourceChipHeight)
                                .clip(sourceChipShape)
                                .background(
                                    brush = if (selected) {
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                primary.copy(alpha = 0.30f),
                                                primary.copy(alpha = 0.12f)
                                            )
                                        )
                                    } else {
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                                            )
                                        )
                                    }
                                )
                                .border(
                                    if (selected) 1.25.dp else 0.75.dp,
                                    if (selected) primary.copy(alpha = 0.92f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                                    sourceChipShape
                                )
                                .touchFeedbackClickable {
                                    if (source == MediaSourceType.PHONE_LINK && onLaunchPhoneLink != null) {
                                        onLaunchPhoneLink()
                                    } else {
                                        onSelectSource(source)
                                    }
                                }
                                .testTag("media_source_" + source.name.lowercase()),
                            contentAlignment = Alignment.Center
                        ) {
                            if (widthDp >= 250f && !ultraCompact) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(if (selected) 19.dp else 17.dp)
                                    )
                                    Text(
                                        text = label,
                                        color = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 10.sp,
                                        letterSpacing = 0.15.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(if (ultraCompact) 14.dp else if (selected) 19.dp else 17.dp)
                                )
                            }
                            if (selected && widthDp >= 250f && !ultraCompact) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(primary)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (ultraCompact) 7.dp else 9.dp)
                ) {
                    MediaArtworkGlyph(
                        sourceIcon = sourceIcon,
                        isPlaying = mediaState.isPlaying,
                        rotation = spin,
                        size = coverSize
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("media_card_metadata"),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = title,
                            fontSize = titleSize,
                            lineHeight = (titleSize.value * 1.16f).sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (ultraCompact) 1 else 2,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = true,
                            modifier = Modifier.testTag("media_card_title")
                        )
                        if (usbStatus != null) {
                            Text(
                                text = usbStatus,
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                color = if (mediaState.usbMounted && mediaState.isPlaying) {
                                    semantic.good
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("media_usb_status")
                            )
                        } else {
                            if (displaySubtitle.isNotBlank()) {
                                Text(
                                    text = displaySubtitle,
                                    fontSize = if (ultraCompact) 9.sp else if (compact) 10.sp else 12.sp,
                                    lineHeight = 13.sp,
                                    color = if (mediaState.isPlaying) semantic.good else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (showPlaybackBadge || (isBluetoothMusic && mediaState.btPlaybackStateAssumed)) {
                                val statusLabel = if (isBluetoothMusic && mediaState.btPlaybackStateAssumed) {
                                    "≈ " + if (mediaState.isPlaying) strings.liveBadge else strings.mediaNotPlaying
                                } else {
                                    strings.liveBadge
                                }
                                Text(
                                    text = statusLabel,
                                    fontSize = 9.sp,
                                    lineHeight = 11.sp,
                                    color = if (isBluetoothMusic && mediaState.btPlaybackStateAssumed) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        semantic.good
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                MediaTransportDeck(
                    isPlaying = mediaState.isPlaying,
                    neutralPlayPause = isBluetoothMusic,
                    strings = strings,
                    onPrev = onPrev,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onStop = if (onStop != null && mediaState.activeSource == MediaSourceType.THIRD_PARTY) onStop else null,
                    onOpenFactory = onOpenFactory,
                    compact = compact,
                    controlsEnabled = !isBluetoothMusic || (mediaState.btConnected && mediaState.btControlAvailable),
                    modifier = Modifier.fillMaxWidth()
                )
                if (isBluetoothMusic && mediaState.btControlProbeComplete && !mediaState.btControlAvailable) {
                    Text(
                        text = "التحكم المباشر غير متاح",
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun MediaTransportDeck(
    isPlaying: Boolean,
    strings: CockpitStrings,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onStop: (() -> Unit)? = null,
    onOpenFactory: (() -> Unit)? = null,
    compact: Boolean = false,
    tagPrefix: String = "media",
    modifier: Modifier = Modifier,
    controlsEnabled: Boolean = true,
    onMuteToggle: (() -> Unit)? = null,
    isMuted: Boolean? = null,
    neutralPlayPause: Boolean = false
) {
    val buttonSize = if (compact) 40.dp else 48.dp
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .testTag("${tagPrefix}_transport_deck")
                .fillMaxWidth()
                .height(if (compact) 44.dp else 52.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f), MaterialTheme.shapes.medium)
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MediaTransportButton(
                onClick = onPrev,
                icon = Icons.Filled.SkipPrevious,
                contentDescription = strings.mediaNoSource,
                size = buttonSize,
                enabled = controlsEnabled,
                modifier = Modifier.testTag("${tagPrefix}_prev_button")
            )
            val playPauseVisual = resolvePlayPauseButtonVisual(
                isPlaying = isPlaying,
                neutralForSource = neutralPlayPause
            )
            MediaTransportButton(
                onClick = onPlayPause,
                icon = when (playPauseVisual) {
                    PlayPauseButtonVisual.PAUSE -> Icons.Filled.Pause
                    PlayPauseButtonVisual.PLAY,
                    PlayPauseButtonVisual.NEUTRAL -> Icons.Filled.PlayArrow
                },
                neutralGlyph = if (playPauseVisual == PlayPauseButtonVisual.NEUTRAL) "⏯" else null,
                contentDescription = if (playPauseVisual == PlayPauseButtonVisual.NEUTRAL) strings.mediaPlayPause else strings.liveBadge,
                size = buttonSize,
                isPrimary = true,
                enabled = controlsEnabled,
                modifier = Modifier.testTag("${tagPrefix}_play_pause_button")
            )
            if (onStop != null) {
                MediaTransportButton(
                    onClick = onStop,
                    icon = Icons.Filled.Stop,
                    contentDescription = strings.mediaStopBtn,
                    size = buttonSize,
                    enabled = controlsEnabled,
                    modifier = Modifier.testTag("${tagPrefix}_stop_button")
                )
            }
            MediaTransportButton(
                onClick = onNext,
                icon = Icons.Filled.SkipNext,
                contentDescription = strings.mediaNoSource,
                size = buttonSize,
                enabled = controlsEnabled,
                modifier = Modifier.testTag("${tagPrefix}_next_button")
            )
            if (onOpenFactory != null) {
                MediaTransportButton(
                    onClick = onOpenFactory,
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = strings.openFactoryApp,
                    size = buttonSize,
                    enabled = true,
                    modifier = Modifier.testTag("${tagPrefix}_open_factory_button")
                )
            }
            if (onMuteToggle != null) {
                MediaTransportButton(
                    onClick = onMuteToggle,
                    icon = if (isMuted == true) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                    contentDescription = "Mute / unmute Bluetooth music",
                    size = buttonSize,
                    enabled = controlsEnabled,
                    modifier = Modifier.testTag("${tagPrefix}_mute_button")
                )
            }
        }
    }
}

@Composable
private fun MediaArtworkGlyph(
    sourceIcon: androidx.compose.ui.graphics.vector.ImageVector,
    isPlaying: Boolean,
    rotation: Float,
    size: androidx.compose.ui.unit.Dp
) {
    val primary = MaterialTheme.colorScheme.primary
    val semantic = LocalCockpitSemanticColors.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(MaterialTheme.shapes.large)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.42f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.24f), MaterialTheme.shapes.large),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.76f)
                .graphicsLayer { rotationZ = if (isPlaying) rotation else 0f }
                .clip(CircleShape)
                .background(Color(0xFF0B111A).copy(alpha = 0.64f))
                .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                .drawBehind {
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)
                    val radius = this.size.minDimension * 0.38f
                    drawCircle(
                        color = Color.White.copy(alpha = 0.21f),
                        radius = radius,
                        center = center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = this.size.minDimension * 0.035f)
                    )
                    drawCircle(
                        color = primary.copy(alpha = 0.32f),
                        radius = radius * 0.67f,
                        center = center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = this.size.minDimension * 0.025f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.12f),
                        radius = radius * 0.38f,
                        center = center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = this.size.minDimension * 0.018f)
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(size * 0.19f)
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.25f))
                    .border(1.dp, primary.copy(alpha = 0.65f), CircleShape)
            )
        }
        Icon(
            sourceIcon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.30f)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(if (isPlaying) semantic.good else MaterialTheme.colorScheme.outline)
        )
    }
}

@Composable
private fun MediaTransportButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    neutralGlyph: String? = null,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp,
    isPrimary: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (isPrimary && enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                else Color.Transparent
            )
            .border(
                if (isPrimary && enabled) 1.dp else 0.dp,
                if (isPrimary && enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.72f) else Color.Transparent,
                CircleShape
            )
            .touchFeedbackClickable(enabled = enabled, onClick = onClick)
            .then(if (enabled) Modifier else Modifier.alpha(0.38f)),
        contentAlignment = Alignment.Center
    ) {
        if (neutralGlyph != null) {
            Text(
                text = neutralGlyph,
                fontSize = 23.sp,
                fontWeight = FontWeight.Medium,
                color = if (isPrimary && enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.semantics {
                    this.contentDescription = contentDescription
                }
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isPrimary && enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (isPrimary) 22.dp else 20.dp)
            )
        }
    }
}
