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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary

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

    BoxWithConstraints(modifier = modifier.testTag("media_card")) {
        val availH = if (constraints.hasBoundedHeight) maxHeight else if (compact) 142.dp else 185.dp
        val ultraTight = availH < 134.dp
        val tight = availH < 156.dp

        val cardPadding = when {
            ultraTight -> 5.dp
            tight || compact -> 6.dp
            else -> 10.dp
        }
        val rowGap = when {
            ultraTight -> 3.dp
            tight || compact -> 4.dp
            else -> 7.dp
        }
        val chipVertPad = if (ultraTight) 2.dp else if (compact) 3.dp else 5.dp
        val chipHorizPad = if (ultraTight) 7.dp else if (compact) 8.dp else 10.dp
        val avatarSize = when {
            ultraTight -> 28.dp
            tight || compact -> 32.dp
            else -> 40.dp
        }
        val capsuleHeight = when {
            ultraTight -> 34.dp
            tight || compact -> 38.dp
            else -> 46.dp
        }
        val btnSize = when {
            ultraTight -> 32.dp
            tight || compact -> 36.dp
            else -> 44.dp
        }

        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth(),
            accentColor = if (mediaState.isPlaying) primary else null,
            highlighted = mediaState.isPlaying,
            contentPadding = cardPadding
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(rowGap)
            ) {
                // Source Switcher Pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                        val chipShape = RoundedCornerShape(9.dp)
                        Row(
                            modifier = Modifier
                                .clip(chipShape)
                                .background(
                                    if (selected) primary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) primary.copy(alpha = 0.78f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    shape = chipShape
                                )
                                .clickable { onSelectSource(src) }
                                .padding(horizontal = chipHorizPad, vertical = chipVertPad),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(primary)
                                )
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontSize = if (ultraTight) 9.5.sp else if (compact) 10.sp else 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Track Metadata Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            .size(avatarSize)
                            .graphicsLayer { rotationZ = spinDeg }
                            .clip(CircleShape)
                            .background(
                                if (mediaState.isPlaying) primary.copy(alpha = 0.20f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (mediaState.isPlaying) primary.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            srcIcon,
                            contentDescription = null,
                            tint = if (mediaState.isPlaying) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(if (ultraTight) 15.dp else if (compact) 17.dp else 20.dp)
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
                            fontSize = if (ultraTight) 12.sp else if (compact) 13.sp else 15.sp,
                            lineHeight = if (ultraTight) 14.sp else 17.sp,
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
                        if (subtitle.isNotBlank() && !ultraTight) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = if (compact) 10.5.sp else 12.sp,
                                lineHeight = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (mediaState.isPlaying) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Dedicated Full-Width Transport Deck Capsule kept strictly LTR so |◄ is Left and ►| is Right even in AR/FA RTL
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(capsuleHeight)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(
                            onClick = onPrev,
                            modifier = Modifier.size(btnSize).testTag("media_prev_button")
                        ) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = strings.mediaNoSource, modifier = Modifier.size(if (ultraTight) 18.dp else 20.dp))
                        }
                        IconButton(
                            onClick = onPlayPause,
                            modifier = Modifier
                                .size(btnSize)
                                .clip(CircleShape)
                                .background(primary.copy(alpha = 0.18f))
                                .border(1.dp, primary.copy(alpha = 0.72f), CircleShape)
                                .testTag("media_play_pause_button")
                        ) {
                            Icon(
                                if (mediaState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = strings.liveBadge,
                                tint = primary,
                                modifier = Modifier.size(if (ultraTight) 19.dp else 22.dp)
                            )
                        }
                        if (onStop != null && (mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC || mediaState.activeSource == MediaSourceType.THIRD_PARTY)) {
                            IconButton(
                                onClick = onStop,
                                modifier = Modifier.size(btnSize).testTag("media_stop_button")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = strings.mediaStopBtn, modifier = Modifier.size(if (ultraTight) 17.dp else 19.dp))
                            }
                        }
                        IconButton(
                            onClick = onNext,
                            modifier = Modifier.size(btnSize).testTag("media_next_button")
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = strings.mediaNoSource, modifier = Modifier.size(if (ultraTight) 18.dp else 20.dp))
                        }
                        IconButton(
                            onClick = onOpenFactory,
                            modifier = Modifier.size(btnSize).testTag("media_open_factory_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openFactoryApp, modifier = Modifier.size(if (ultraTight) 16.dp else 18.dp))
                        }
                    }
                }
            }
        }
    }
}
