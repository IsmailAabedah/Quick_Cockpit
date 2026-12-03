package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Headphones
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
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
    onStop: (() -> Unit)? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    val sources = listOf(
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
    val title = mediaState.title.trim().ifBlank {
        when (mediaState.activeSource) {
            MediaSourceType.RADIO -> mediaState.radio.formattedFrequency
            MediaSourceType.BLUETOOTH_MUSIC -> mediaState.btDeviceName.ifBlank { strings.mediaBt }
            MediaSourceType.USB_MUSIC -> if (mediaState.usbMounted) strings.mediaUsb else strings.unavailable
            MediaSourceType.PHONE_LINK -> strings.mediaPhoneLink
            MediaSourceType.AUX -> strings.mediaAux
            MediaSourceType.NONE -> strings.mediaNoSource
            else -> sourceName
        }
    }
    val subtitle = mediaState.artist.trim().ifBlank {
        when {
            mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC && mediaState.btConnected ->
                if (mediaState.isPlaying) strings.liveBadge else strings.mediaNotPlaying
            mediaState.activeSource == MediaSourceType.RADIO && mediaState.radio.stationName.isNotBlank() ->
                mediaState.radio.stationName
            mediaState.activeSource == MediaSourceType.USB_MUSIC && !mediaState.usbMounted -> strings.unavailable
            mediaState.isPlaying -> strings.liveBadge
            mediaState.activeSource == MediaSourceType.NONE -> ""
            else -> strings.mediaNotPlaying
        }
    }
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
        val compact = widthDp < 240f || heightDp < 165f
        val ultraCompact = widthDp < 190f || heightDp < 128f
        val padding = if (ultraCompact) 6.dp else if (compact) 7.dp else 10.dp
        val coverSize = when {
            ultraCompact -> 38.dp
            compact -> 48.dp
            widthDp < 320f -> 58.dp
            else -> 70.dp
        }
        val controlSize = when {
            ultraCompact -> 29.dp
            compact -> 32.dp
            else -> 37.dp
        }
        val titleSize = when {
            ultraCompact -> 11.sp
            compact -> 12.sp
            else -> 15.sp
        }
        val sourceChipSize = if (ultraCompact) 25.dp else 28.dp

        CockpitGlassCard(
            modifier = Modifier.fillMaxSize(),
            accentColor = if (mediaState.isPlaying) primary else MaterialTheme.colorScheme.secondary,
            highlighted = mediaState.isPlaying,
            contentPadding = padding
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(if (ultraCompact) 3.dp else 5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(sourceChipSize)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    sources.forEach { item ->
                        val source = item.first
                        val label = item.second
                        val icon = item.third
                        val selected = mediaState.activeSource == source
                        Box(
                            modifier = Modifier
                                .size(sourceChipSize)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) primary.copy(alpha = 0.19f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                )
                                .border(
                                    1.dp,
                                    if (selected) primary.copy(alpha = 0.78f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectSource(source) }
                                .testTag("media_source_" + source.name.lowercase()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(if (ultraCompact) 14.dp else 16.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .padding(start = 1.dp)
                            .clip(CircleShape)
                            .background(
                                if (mediaState.isPlaying) CockpitColors.StatusGood.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
                            )
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (mediaState.isPlaying) strings.liveBadge else sourceName,
                            color = if (mediaState.isPlaying) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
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
                        modifier = Modifier.weight(1f),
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
                            softWrap = true
                        )
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                fontSize = if (ultraCompact) 9.sp else if (compact) 10.sp else 12.sp,
                                lineHeight = 13.sp,
                                color = if (mediaState.isPlaying) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC && mediaState.btConnected && mediaState.title.isBlank() && mediaState.artist.isBlank()) {
                            Text(
                                text = mediaState.btDeviceName.ifBlank { strings.mediaBt },
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (ultraCompact) 31.dp else if (compact) 34.dp else 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        MediaTransportButton(
                            onClick = onPrev,
                            icon = Icons.Filled.SkipPrevious,
                            contentDescription = strings.mediaNoSource,
                            size = controlSize,
                            modifier = Modifier.testTag("media_prev_button")
                        )
                        MediaTransportButton(
                            onClick = onPlayPause,
                            icon = if (mediaState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = strings.liveBadge,
                            size = controlSize,
                            isPrimary = true,
                            modifier = Modifier.testTag("media_play_pause_button")
                        )
                        if (onStop != null && (mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC || mediaState.activeSource == MediaSourceType.THIRD_PARTY)) {
                            MediaTransportButton(
                                onClick = onStop,
                                icon = Icons.Filled.Stop,
                                contentDescription = strings.mediaStopBtn,
                                size = controlSize,
                                modifier = Modifier.testTag("media_stop_button")
                            )
                        }
                        MediaTransportButton(
                            onClick = onNext,
                            icon = Icons.Filled.SkipNext,
                            contentDescription = strings.mediaNoSource,
                            size = controlSize,
                            modifier = Modifier.testTag("media_next_button")
                        )
                        MediaTransportButton(
                            onClick = onOpenFactory,
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = strings.openFactoryApp,
                            size = controlSize,
                            modifier = Modifier.testTag("media_open_factory_button")
                        )
                    }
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
    modifier: Modifier = Modifier
) {
    val buttonSize = if (compact) 34.dp else 40.dp
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(if (compact) 36.dp else 42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f), RoundedCornerShape(13.dp))
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MediaTransportButton(
                onClick = onPrev,
                icon = Icons.Filled.SkipPrevious,
                contentDescription = strings.mediaNoSource,
                size = buttonSize,
                modifier = Modifier.testTag("media_prev_button")
            )
            MediaTransportButton(
                onClick = onPlayPause,
                icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = strings.liveBadge,
                size = buttonSize,
                isPrimary = true,
                modifier = Modifier.testTag("media_play_pause_button")
            )
            if (onStop != null) {
                MediaTransportButton(
                    onClick = onStop,
                    icon = Icons.Filled.Stop,
                    contentDescription = strings.mediaStopBtn,
                    size = buttonSize,
                    modifier = Modifier.testTag("media_stop_button")
                )
            }
            MediaTransportButton(
                onClick = onNext,
                icon = Icons.Filled.SkipNext,
                contentDescription = strings.mediaNoSource,
                size = buttonSize,
                modifier = Modifier.testTag("media_next_button")
            )
            if (onOpenFactory != null) {
                MediaTransportButton(
                    onClick = onOpenFactory,
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = strings.openFactoryApp,
                    size = buttonSize,
                    modifier = Modifier.testTag("media_open_factory_button")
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
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { rotationZ = if (isPlaying) rotation else 0f }
            .clip(RoundedCornerShape(15.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.48f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
                    )
                )
            )
            .drawBehind {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val radius = this.size.minDimension * 0.34f
                drawCircle(
                    color = Color.White.copy(alpha = 0.18f),
                    radius = radius,
                    center = center,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = this.size.minDimension * 0.018f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f),
                    radius = radius * 0.66f,
                    center = center,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = this.size.minDimension * 0.012f)
                )
            }
            .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(15.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            sourceIcon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.40f)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(if (isPlaying) CockpitColors.StatusGood else MaterialTheme.colorScheme.outline)
        )
    }
}

@Composable
private fun MediaTransportButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp,
    isPrimary: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f) else Color.Transparent)
            .border(
                if (isPrimary) 1.dp else 0.dp,
                if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.72f) else Color.Transparent,
                CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(if (isPrimary) 19.dp else 17.dp)
        )
    }
}
