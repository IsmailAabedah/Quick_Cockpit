package com.example.ui.screens

import com.example.ui.touch.rememberTouchFeedbackInteractionSource

import com.example.ui.touch.touchFeedbackClickable
import com.example.ui.components.CockpitIconContainer
import com.example.ui.components.CockpitMetricSurface

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import android.widget.Toast
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RadioFavoriteEntity
import com.example.media.RadioPresetNavigationPolicy
import com.example.model.AppLanguage
import com.example.model.AudioEqPreset
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.McuAudioSettings
import com.example.model.UsbTrackItem
import com.example.model.VehicleState
import com.example.ui.components.CockpitAnimatedContent
import com.example.ui.components.CockpitFilterChip
import com.example.ui.components.CockpitInlineDataRow
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSecondaryButton
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitSegmentedTab
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.MediaTransportDeck
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.theme.LocalCockpitThemeSpec

internal enum class UsbTrackTapAction {
    ACTIVATE_CURRENT,
    DIRECT_SELECTION_UNAVAILABLE
}

internal fun resolveUsbTrackTapAction(isCurrentTrack: Boolean): UsbTrackTapAction =
    if (isCurrentTrack) UsbTrackTapAction.ACTIVATE_CURRENT
    else UsbTrackTapAction.DIRECT_SELECTION_UNAVAILABLE

@Composable
fun MediaHubScreen(
    mediaState: MediaState,
    vehicleState: VehicleState,
    settings: LauncherSettings,
    radioFavorites: List<RadioFavoriteEntity>,
    strings: CockpitStrings,
    onSelectSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onRadioSeekNext: () -> Unit = onNext,
    onRadioSeekPrev: () -> Unit = onPrev,
    onSwitchRadioBand: (Boolean) -> Unit = {},
    onStartRadioAutoScan: () -> Unit = {},
    onStopRadioAutoScan: () -> Unit = {},
    onBtPlayPause: () -> Unit = onPlayPause,
    onBtStop: () -> Unit = {},
    onBtNext: () -> Unit = onNext,
    onBtPrev: () -> Unit = onPrev,
    onTuneFm: (Int) -> Unit,
    onTuneAm: (Int) -> Unit,
    onSaveRadioFavorite: (Int, Int, String) -> Unit,
    onDeleteRadioFavorite: (Long) -> Unit,
    onOpenFactoryRadio: () -> Unit,
    onOpenFactoryUsbMusic: () -> Unit,
    onSelectUsbTrack: (UsbTrackItem, List<UsbTrackItem>) -> Unit = { _, _ -> },
    onPlayUsbFolder: (String) -> Unit = {},
    onPlayUsbAll: () -> Unit = {},
    onOpenUsbPage: (String?) -> Unit = {},
    onRefreshUsbLibrary: () -> Unit = {},
    onUsbLocalPlayPause: () -> Unit = {},
    onUsbLocalNext: () -> Unit = {},
    onUsbLocalPrevious: () -> Unit = {},
    onCycleUsbQueueMode: () -> Unit = {},
    onSeekUsbPlayback: (Long) -> Unit = {},
    usbStoragePermissionGranted: Boolean = true,
    onRequestUsbStoragePermission: (String?) -> Unit = {},
    onSetUsbNavigationFolder: (String?) -> Unit,
    onClearUsbNavigationSession: () -> Unit,
    onOpenFactoryBtMusic: () -> Unit,
    onOpenFactoryVideo: () -> Unit,
    onOpenFactoryPicture: () -> Unit,
    onOpenFactoryAux: () -> Unit,
    mcuAudio: McuAudioSettings,
    onSetMcuSoundKey: (String, Int) -> Unit,
    onApplyEqPreset: (AudioEqPreset) -> Unit,
    onRestoreMcuAudio: () -> Unit,
    onTriggerBeep: () -> Unit,
    onOpenFactorySound: () -> Unit,
    onOpenFactoryEq: () -> Unit,
    modifier: Modifier = Modifier,
    forceUsbMediaTab: Boolean = false,
    onBtMuteToggle: () -> Unit = {},
    onSetStreamMusicVolume: (Int) -> Unit = {},
    onAdjustStreamMusicVolume: (Boolean) -> Unit = {},
    onSetLoudnessBassReduction: (Int) -> Unit = {}
) {
    val initialSource = resolveMediaHubEntrySource(
        autoDetectMediaSource = settings.autoDetectMediaSource,
        preferredMediaSource = settings.preferredMediaSource,
        activeSource = mediaState.activeSource,
        forceUsbMediaTab = forceUsbMediaTab
    )
    var selectedTab by remember(forceUsbMediaTab) {
        mutableIntStateOf(tabIndexForSource(initialSource) ?: 0)
    }
    // Keep an explicit user tab request visible while Logic/MediaState still reports the
    // previous source or an intermediate factory bridge during source acquisition.
    var pendingRequestedTab by remember(forceUsbMediaTab) { mutableStateOf<Int?>(null) }
    // Mirror the application-scoped folder choice; the local state keeps chip interaction immediate.
    var selectedUsbFolderPath by remember { mutableStateOf(mediaState.usbSelectedFolderPath) }
    LaunchedEffect(mediaState.usbSelectedFolderPath) {
        if (selectedUsbFolderPath != mediaState.usbSelectedFolderPath) {
            selectedUsbFolderPath = mediaState.usbSelectedFolderPath
        }
    }
    var entrySourceApplied by remember(forceUsbMediaTab) {
        mutableStateOf(false)
    }
    var audioPanelVisible by remember(forceUsbMediaTab) { mutableStateOf(false) }
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    // CockpitPageViewport scales descendant dp geometry in compressed layouts. Compensate here
    // so this safety-relevant navigation hit target remains 48 physical dp on the head unit.
    val audioToolbarTouchTarget = 48.dp / metrics.compactLayoutScale

    LaunchedEffect(
        settings.autoDetectMediaSource,
        settings.preferredMediaSource,
        mediaState.activeSource,
        mediaState.updatedAtMs,
        forceUsbMediaTab
    ) {
        val sourceSnapshotReady = forceUsbMediaTab ||
            !settings.autoDetectMediaSource || mediaState.updatedAtMs > 0L
        if (!entrySourceApplied && sourceSnapshotReady) {
            val entrySource = resolveMediaHubEntrySource(
                autoDetectMediaSource = settings.autoDetectMediaSource,
                preferredMediaSource = settings.preferredMediaSource,
                activeSource = mediaState.activeSource,
                forceUsbMediaTab = forceUsbMediaTab
            )
            val entryTab = tabIndexForSource(entrySource)
            selectedTab = entryTab ?: 0
            pendingRequestedTab = when (entrySource) {
                MediaSourceType.RADIO,
                MediaSourceType.USB_MUSIC,
                MediaSourceType.BLUETOOTH_MUSIC,
                MediaSourceType.AUX -> entryTab
                else -> null
            }
            when (entrySource) {
                MediaSourceType.RADIO,
                MediaSourceType.BLUETOOTH_MUSIC,
                MediaSourceType.AUX -> {
                    if (mediaState.activeSource != entrySource ||
                        entrySource == MediaSourceType.BLUETOOTH_MUSIC
                    ) onSelectSource(entrySource)
                }
                MediaSourceType.USB_MUSIC -> onOpenUsbPage(selectedUsbFolderPath)
                else -> Unit
            }
            entrySourceApplied = true
        }
    }

    // A user-selected tab wins over stale/intermediate source observations. Release the
    // request only after both Logic and the composed media owner confirm the destination.
    LaunchedEffect(
        mediaState.activeSource,
        mediaState.rawLogicSourceId,
        mediaState.usbLocalPlaybackActive,
        forceUsbMediaTab,
        pendingRequestedTab,
        entrySourceApplied
    ) {
        if (entrySourceApplied && !forceUsbMediaTab) {
            val selection = reconcileMediaHubTabSelection(
                currentSelectedTab = selectedTab,
                pendingRequestedTab = pendingRequestedTab,
                activeSource = mediaState.activeSource,
                rawLogicSourceId = mediaState.rawLogicSourceId,
                usbLocalPlaybackActive = mediaState.usbLocalPlaybackActive
            )
            selectedTab = selection.selectedTab
            pendingRequestedTab = selection.pendingRequestedTab
        }
    }

    val audioPageTitle = when (lang) {
        AppLanguage.AR -> "ضبط الصوت"
        AppLanguage.EN -> "AUDIO CONTROLS"
        AppLanguage.FA -> "تنظیم صدا"
    }
    val audioActionLabel = when (lang) {
        AppLanguage.AR -> "الصوت"
        AppLanguage.EN -> "Audio"
        AppLanguage.FA -> "صدا"
    }
    // The media toolbar is intentionally taller; the ultra-compact fallback protects the alert-reduced viewport.
    val toolbarHeight = when {
        metrics.isUltraCompactHeight -> 44.dp
        metrics.isCompactHeadUnit -> 64.dp
        else -> 72.dp
    }
    val radioTabLabel = strings.mediaRadio
    val usbTabLabel = strings.mediaUsb
    val bluetoothTabLabel = strings.mediaBt
    val auxTabLabel = strings.mediaAux
    val videoTabLabel = when (lang) {
        AppLanguage.AR -> "فيديو"
        AppLanguage.EN -> "VIDEO"
        AppLanguage.FA -> "ویدیو"
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(
            when {
                metrics.isUltraCompactHeight -> 4.dp
                metrics.heightDp >= 320f && metrics.heightDp < 350f -> 4.dp
                metrics.isCompactHeadUnit -> 6.dp
                else -> 10.dp
            }
        )
    ) {
        if (audioPanelVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .height(audioToolbarTouchTarget)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.34f),
                        MaterialTheme.shapes.medium
                    )
                    .padding(horizontal = 8.dp)
                    .testTag("media_audio_toolbar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = audioPageTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.3.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).testTag("media_audio_toolbar_title")
                )
                Box(
                    modifier = Modifier
                        .size(audioToolbarTouchTarget)
                        .touchFeedbackClickable(role = Role.Button) { audioPanelVisible = false }
                        .testTag("media_audio_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), MaterialTheme.shapes.small),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (lang == AppLanguage.AR) "العودة إلى الوسائط" else "Back to media",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (audioPanelVisible) {
            AudioControlScreen(
                settings = settings,
                mcuAudio = mcuAudio,
                onSetMcuSoundKey = onSetMcuSoundKey,
                onSetLoudnessBassReduction = onSetLoudnessBassReduction,
                onApplyEqPreset = onApplyEqPreset,
                onRestoreMcuAudio = onRestoreMcuAudio,
                onTriggerBeep = onTriggerBeep,
                onOpenFactorySound = onOpenFactorySound,
                onOpenFactoryEq = onOpenFactoryEq,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(toolbarHeight)
                .testTag("media_source_toolbar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (metrics.isCompactHeadUnit) 5.dp else 8.dp)
        ) {
            val ultraCompact = metrics.isUltraCompactHeight
            val compactWidth = metrics.isCompactWidth
            val tabGap = if (metrics.isCompactHeadUnit) 4.dp else 6.dp
            val verticalSourceTabs = !ultraCompact && compactWidth
            val tabIconSize = when {
                ultraCompact -> 18.dp
                compactWidth -> 22.dp
                else -> 24.dp
            }
            val tabTextStyle = when {
                ultraCompact -> MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp)
                compactWidth -> MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp)
                else -> MaterialTheme.typography.titleMedium
            }
            val tabHorizontalPadding = when {
                ultraCompact -> 8.dp
                compactWidth -> 4.dp
                else -> 16.dp
            }
            val tabSpacing = when {
                ultraCompact -> 4.dp
                compactWidth -> 3.dp
                else -> 8.dp
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val tabWidth = ((maxWidth - tabGap * 4) / 5f).coerceAtLeast(
                    when {
                        ultraCompact -> 68.dp
                        compactWidth -> 68.dp
                        else -> 108.dp
                    }
                )
                val tabModifier = Modifier.width(tabWidth)
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(rememberScrollState())
                        .testTag("media_source_tabs"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(tabGap)
                ) {
                    CockpitSegmentedTab(
                        label = radioTabLabel,
                        selected = selectedTab == 0,
                        onClick = {
                            selectedTab = 0
                            pendingRequestedTab = 0
                            onSelectSource(MediaSourceType.RADIO)
                        },
                        compact = metrics.isCompactHeadUnit,
                        expanded = true,
                        expandedHeight = toolbarHeight,
                        expandedHorizontalPadding = tabHorizontalPadding,
                        expandedSpacing = tabSpacing,
                        verticalLayout = verticalSourceTabs,
                        expandedTextStyle = tabTextStyle,
                        leadingIcon = { Icon(Icons.Filled.Radio, null, Modifier.size(tabIconSize)) },
                        modifier = tabModifier.testTag("media_tab_radio")
                    )
                    CockpitSegmentedTab(
                        label = usbTabLabel,
                        selected = selectedTab == 1,
                        onClick = {
                            // Opening USB starts the selected folder or All tracks, unless a
                            // previously suspended local session must be resumed first.
                            selectedTab = 1
                            pendingRequestedTab = 1
                            onOpenUsbPage(selectedUsbFolderPath)
                        },
                        compact = metrics.isCompactHeadUnit,
                        expanded = true,
                        expandedHeight = toolbarHeight,
                        expandedHorizontalPadding = tabHorizontalPadding,
                        expandedSpacing = tabSpacing,
                        verticalLayout = verticalSourceTabs,
                        expandedTextStyle = tabTextStyle,
                        leadingIcon = { Icon(Icons.Filled.Usb, null, Modifier.size(tabIconSize)) },
                        modifier = tabModifier.testTag("media_tab_usb")
                    )
                    CockpitSegmentedTab(
                        label = bluetoothTabLabel,
                        selected = selectedTab == 2,
                        onClick = {
                            selectedTab = 2
                            pendingRequestedTab = 2
                            onSelectSource(MediaSourceType.BLUETOOTH_MUSIC)
                        },
                        compact = metrics.isCompactHeadUnit,
                        expanded = true,
                        expandedHeight = toolbarHeight,
                        expandedHorizontalPadding = tabHorizontalPadding,
                        expandedSpacing = tabSpacing,
                        verticalLayout = verticalSourceTabs,
                        expandedTextStyle = tabTextStyle,
                        leadingIcon = { Icon(Icons.Filled.Bluetooth, null, Modifier.size(tabIconSize)) },
                        modifier = tabModifier.testTag("media_tab_bt")
                    )
                    CockpitSegmentedTab(
                        label = auxTabLabel,
                        selected = selectedTab == 3,
                        onClick = {
                            selectedTab = 3
                            pendingRequestedTab = 3
                            onSelectSource(MediaSourceType.AUX)
                        },
                        compact = metrics.isCompactHeadUnit,
                        expanded = true,
                        expandedHeight = toolbarHeight,
                        expandedHorizontalPadding = tabHorizontalPadding,
                        expandedSpacing = tabSpacing,
                        verticalLayout = verticalSourceTabs,
                        expandedTextStyle = tabTextStyle,
                        leadingIcon = { Icon(Icons.Filled.MusicNote, null, Modifier.size(tabIconSize)) },
                        modifier = tabModifier.testTag("media_tab_aux")
                    )
                    CockpitSegmentedTab(
                        label = videoTabLabel,
                        selected = selectedTab == 4,
                        onClick = { selectedTab = 4 },
                        compact = metrics.isCompactHeadUnit,
                        expanded = true,
                        expandedHeight = toolbarHeight,
                        expandedHorizontalPadding = tabHorizontalPadding,
                        expandedSpacing = tabSpacing,
                        verticalLayout = verticalSourceTabs,
                        expandedTextStyle = tabTextStyle,
                        leadingIcon = { Icon(Icons.Filled.PlayArrow, null, Modifier.size(tabIconSize)) },
                        modifier = tabModifier.testTag("media_tab_video")
                    )
                }
            }

            Row(
                modifier = Modifier.testTag("media_toolbar_actions"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CockpitSecondaryButton(
                    onClick = { audioPanelVisible = true },
                    modifier = Modifier.height(toolbarHeight).testTag("media_audio_open_button"),
                    contentPadding = PaddingValues(horizontal = if (compactWidth) 8.dp else 11.dp, vertical = 0.dp)
                ) {
                    Icon(
                        Icons.Filled.Equalizer,
                        contentDescription = if (lang == AppLanguage.AR) "ضبط الصوت" else "Audio controls",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(if (ultraCompact) 17.dp else 21.dp)
                    )
                    Text(
                        audioActionLabel,
                        fontSize = if (ultraCompact) 11.sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth().testTag("media_content_viewport")) {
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
                        onPlayPause = onPlayPause,
                        onTuneFm = onTuneFm,
                        onTuneAm = onTuneAm,
                        onSeekNext = onRadioSeekNext,
                        onSeekPrev = onRadioSeekPrev,
                        onSwitchBand = onSwitchRadioBand,
                        onStartApsScan = onStartRadioAutoScan,
                        onStopApsScan = onStopRadioAutoScan,
                        onSaveFav = onSaveRadioFavorite,
                        onDeleteFav = onDeleteRadioFavorite,
                        onOpenFactory = onOpenFactoryRadio
                    )
                    1 -> UsbTab(
                        mediaState = mediaState,
                        lang = lang,
                        strings = strings,
                        onOpenFactory = onOpenFactoryUsbMusic,
                        onSelectTrack = onSelectUsbTrack,
                        onPlayFolder = onPlayUsbFolder,
                        onPlayAll = onPlayUsbAll,
                        onRefreshLibrary = onRefreshUsbLibrary,
                        onLocalPlayPause = onUsbLocalPlayPause,
                        onLocalNext = onUsbLocalNext,
                        onLocalPrevious = onUsbLocalPrevious,
                        onCycleQueueMode = onCycleUsbQueueMode,
                        onSeekPlayback = onSeekUsbPlayback,
                        usbStoragePermissionGranted = usbStoragePermissionGranted,
                        onRequestStoragePermission = { onRequestUsbStoragePermission(selectedUsbFolderPath) },
                        selectedFolderPath = selectedUsbFolderPath,
                        onSelectedFolderPathChange = { selectedUsbFolderPath = it },
                        onSetNavigationFolder = onSetUsbNavigationFolder,
                        onClearNavigationSession = onClearUsbNavigationSession
                    )
                    2 -> BluetoothMusicTab(
                        mediaState = mediaState,
                        lang = lang,
                        strings = strings,
                        onPlayPause = onBtPlayPause,
                        onNext = onBtNext,
                        onPrev = onBtPrev,
                        onOpenFactoryBtMusic = onOpenFactoryBtMusic
                    )
                    3 -> AuxTab(
                        mediaState = mediaState,
                        lang = lang,
                        strings = strings,
                        onOpenFactoryAux = onOpenFactoryAux
                    )
                    else -> VideoTab(
                        vehicleState = vehicleState,
                        lang = lang,
                        strings = strings,
                        onOpenFactoryVideo = onOpenFactoryVideo,
                        onOpenFactoryPicture = onOpenFactoryPicture
                    )
                }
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
    onPlayPause: () -> Unit,
    onTuneFm: (Int) -> Unit,
    onTuneAm: (Int) -> Unit,
    onSeekNext: () -> Unit,
    onSeekPrev: () -> Unit,
    onSwitchBand: (Boolean) -> Unit,
    onStartApsScan: () -> Unit,
    onStopApsScan: () -> Unit,
    onSaveFav: (Int, Int, String) -> Unit,
    onDeleteFav: (Long) -> Unit,
    onOpenFactory: () -> Unit
) {
    val rad = mediaState.radio
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    val semantic = LocalCockpitSemanticColors.current
    val active = mediaState.activeSource == MediaSourceType.RADIO
    val mutedTick = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f)
    val isAm = rad.band == 3
    val frequencyMin = if (isAm) 522 else 8750
    val frequencyMax = if (isAm) 1620 else 10800
    val frequencyStep = if (isAm) 9 else 10
    var sliderFrequency by remember(rad.band, rad.frequencyRaw) {
        mutableFloatStateOf(
            rad.frequencyRaw.takeIf { it in frequencyMin..frequencyMax }?.toFloat()
                ?: if (isAm) 999f else 9800f
        )
    }
    val orderedFavorites = remember(favorites) {
        favorites.sortedWith(compareBy<RadioFavoriteEntity> { it.band }.thenBy { it.frequencyRaw })
    }

    val stationItems = listOf(rad.stationName, rad.radioText)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .ifEmpty {
            listOf(
                when (lang) {
                    AppLanguage.AR -> "اسم المحطة غير متاح"
                    AppLanguage.EN -> "STATION NAME UNAVAILABLE"
                    AppLanguage.FA -> "نام ایستگاه در دسترس نیست"
                }
            )
        }
    val signalLabel = when (lang) {
        AppLanguage.AR -> "قوة الإشارة"
        AppLanguage.EN -> "SIGNAL"
        AppLanguage.FA -> "قدرت سیگنال"
    }
    // Vendor signlevel units/range are undocumented; display the MCU value without normalization.
    val signalDisplay = if (rad.isAvailable && rad.frequencyRaw > 0 && rad.isSignalLevelAvailable) rad.signalLevel.toString() else "—"
    val signalTint = if (rad.hasSignal) semantic.good else semantic.muted
    val statusLabel = when (lang) {
        AppLanguage.AR -> if (active) "نشط" else "غير نشط"
        AppLanguage.EN -> if (active) "ACTIVE" else "INACTIVE"
        AppLanguage.FA -> if (active) "فعال" else "غیرفعال"
    }
    val tunerTitle = when (lang) {
        AppLanguage.AR -> if (isAm) "موالف AM" else "موالف FM"
        AppLanguage.EN -> if (isAm) "AM TUNER" else "FM TUNER"
        AppLanguage.FA -> if (isAm) "گیرنده AM" else "گیرنده FM"
    }
    val tuneHint = when (lang) {
        AppLanguage.AR -> "التردد"
        AppLanguage.EN -> "FREQUENCY"
        AppLanguage.FA -> "فرکانس"
    }
    val activateLabel = when (lang) {
        AppLanguage.AR -> "تفعيل الراديو"
        AppLanguage.EN -> "Activate radio"
        AppLanguage.FA -> "فعال‌سازی رادیو"
    }
    val playDescription = if (rad.isPlaying) {
        when (lang) {
            AppLanguage.AR -> "إيقاف مؤقت"
            AppLanguage.EN -> "Pause radio"
            AppLanguage.FA -> "توقف موقت"
        }
    } else {
        when (lang) {
            AppLanguage.AR -> "استئناف التشغيل"
            AppLanguage.EN -> "Resume radio"
            AppLanguage.FA -> "ادامه پخش"
        }
    }
    val prevLabel = when (lang) {
        AppLanguage.AR -> "بحث سابق"
        AppLanguage.EN -> "SEEK −"
        AppLanguage.FA -> "جستجوی قبلی"
    }
    val nextLabel = when (lang) {
        AppLanguage.AR -> "بحث تالٍ"
        AppLanguage.EN -> "SEEK +"
        AppLanguage.FA -> "جستجوی بعدی"
    }
    val saveLabel = when (lang) {
        AppLanguage.AR -> "حفظ المحطة الحالية"
        AppLanguage.EN -> "Save current station"
        AppLanguage.FA -> "ذخیره ایستگاه فعلی"
    }
    val scanText = when (lang) {
        AppLanguage.AR -> if (rad.isAutoScanning) "إيقاف البحث" else "بحث المحطات"
        AppLanguage.EN -> if (rad.isAutoScanning) "Stop search" else "Search stations"
        AppLanguage.FA -> if (rad.isAutoScanning) "توقف جستجو" else "جستجوی ایستگاه‌ها"
    }
    val favoritesTitle = when (lang) {
        AppLanguage.AR -> "المحطات المفضلة"
        AppLanguage.EN -> "FAVORITE STATIONS"
        AppLanguage.FA -> "ایستگاه‌های محبوب"
    }
    val emptyFavorites = when (lang) {
        AppLanguage.AR -> "لا توجد محطات محفوظة"
        AppLanguage.EN -> "No saved stations"
        AppLanguage.FA -> "ایستگاهی ذخیره نشده"
    }

    fun tuneBy(delta: Int) {
        val snapped = frequencyMin +
            (((sliderFrequency.toInt() - frequencyMin + frequencyStep / 2) / frequencyStep) * frequencyStep)
        val next = (snapped + delta).coerceIn(frequencyMin, frequencyMax)
        sliderFrequency = next.toFloat()
        if (isAm) onTuneAm(next) else onTuneFm(next)
    }

    fun saveCurrentFavorite() {
        val frequency = rad.frequencyRaw
        val label = if (isAm) "$frequency kHz AM"
            else String.format(java.util.Locale.US, "%.1f FM", frequency / 100.0)
        if (frequency > 0) onSaveFav(rad.band, frequency, label)
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        CockpitGlassCard(
            modifier = Modifier.weight(1.12f).fillMaxHeight().testTag("radio_tuner_panel"),
            accentColor = primary,
            highlighted = active,
            contentPadding = if (compact) 6.dp else 12.dp
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // In the short host-window case, the compact page toolbar and the tuner
                // card leave less room than the route-level "compact" class implies.
                // Base this second-stage layout on the card's measured interior height.
                val tightRadioLayout = maxHeight < 280.dp
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(
                        when {
                            metrics.isUltraCompactHeight -> 3.dp
                            tightRadioLayout -> 3.dp
                            compact -> 6.dp
                            else -> 8.dp
                        }
                    )
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CockpitIconContainer(
                        containerSize = if (compact) 29.dp else 38.dp,
                        highlighted = active,
                        contentPadding = if (compact) 5.dp else 7.dp
                    ) {
                        Icon(
                            Icons.Filled.Radio,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(if (compact) 16.dp else 21.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = tunerTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.35.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        CockpitStatusPill(
                            label = statusLabel,
                            color = if (active) semantic.good else semantic.muted
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(
                            onClick = { onSwitchBand(false) },
                            enabled = isAm && !rad.isAutoScanning,
                            modifier = Modifier.width(35.dp).height(if (compact) 25.dp else 29.dp)
                                .testTag("radio_band_fm_button"),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                        ) { Text("FM", fontSize = 10.sp, maxLines = 1) }
                        Button(
                            onClick = { onSwitchBand(true) },
                            enabled = !isAm && !rad.isAutoScanning,
                            modifier = Modifier.width(35.dp).height(if (compact) 25.dp else 29.dp)
                                .testTag("radio_band_am_button"),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                        ) { Text("AM", fontSize = 10.sp, maxLines = 1) }
                    }
                    IconButton(
                        onClick = onOpenFactory,
                        modifier = Modifier.size(if (compact) 30.dp else 38.dp).testTag("radio_factory_button"),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = strings.openFactoryApp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                CockpitMetricSurface(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = primary,
                    contentPadding = if (tightRadioLayout) 4.dp else if (compact) 6.dp else 9.dp
                ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Text(
                        text = rad.formattedFrequency,
                        fontFamily = DigitalSpeedFontFamily,
                        fontSize = if (tightRadioLayout) 28.sp else if (compact) 32.sp else 42.sp,
                        fontWeight = FontWeight.Bold,
                        color = primary,
                        letterSpacing = (-0.8).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.testTag("radio_frequency_display")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().testTag("radio_station_signal_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CockpitInlineDataRow(
                            items = stationItems,
                            modifier = Modifier.weight(1f),
                            semanticsTag = "radio_station_name",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            separatorHeight = 8.dp,
                            itemGap = 5.dp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Radio,
                                contentDescription = signalLabel,
                                tint = signalTint,
                                modifier = Modifier.size(if (compact) 13.dp else 15.dp)
                            )
                            Text(
                                text = signalLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = if (compact) 8.sp else 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = signalDisplay,
                                modifier = Modifier.testTag("radio_signal_level"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = signalTint,
                                maxLines = 1
                            )
                        }
                    }
                }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("radio_tuning_scroll_viewport")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        primary.copy(alpha = 0.075f),
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                primary.copy(alpha = 0.16f),
                                MaterialTheme.shapes.medium
                            )
                            .padding(
                                horizontal = if (compact) 7.dp else 9.dp,
                                vertical = if (tightRadioLayout) 1.dp else if (compact) 4.dp else 7.dp
                            )
                            .testTag("radio_tuning_controls"),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tuneHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
                        )
                        Text(
                            text = if (isAm) "9 kHz" else "0.1 MHz",
                            style = MaterialTheme.typography.labelSmall,
                            color = primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (tightRadioLayout) 3.dp else if (compact) 5.dp else 14.dp)
                            .padding(horizontal = 5.dp)
                    ) {
                        val ticks = 41
                        val step = size.width / (ticks - 1)
                        for (i in 0 until ticks) {
                            val major = i % 5 == 0
                            val x = i * step
                            drawLine(
                                color = if (major) primary.copy(alpha = 0.76f) else mutedTick,
                                start = Offset(x, if (major) 1f else size.height * 0.42f),
                                end = Offset(x, size.height - 1f),
                                strokeWidth = if (major) 1.8f else 1f
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RadioFineTuneButton(
                            label = if (isAm) "−9" else "−0.1",
                            compact = compact,
                            ultraCompact = metrics.isUltraCompactHeight,
                            tightCompactHeight = tightRadioLayout,
                            onClick = { tuneBy(-frequencyStep) },
                            buttonTag = "radio_tune_decrease_button",
                            labelTag = "radio_tune_decrease_label"
                        )
                        Slider(
                            value = sliderFrequency,
                            onValueChange = { sliderFrequency = it },
                            onValueChangeFinished = {
                                val stepped = frequencyMin +
                                    (((sliderFrequency.toInt() - frequencyMin + frequencyStep / 2) / frequencyStep) * frequencyStep)
                                if (isAm) onTuneAm(stepped) else onTuneFm(stepped)
                            },
                            valueRange = frequencyMin.toFloat()..frequencyMax.toFloat(),
                            steps = (((frequencyMax - frequencyMin) / frequencyStep) - 1).coerceAtLeast(0),
                            colors = SliderDefaults.colors(
                                thumbColor = primary,
                                activeTrackColor = primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.60f),
                                activeTickColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.68f),
                                inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
                            ),
                            modifier = Modifier.weight(1f)
                                .height(if (tightRadioLayout) 24.dp else if (compact) 26.dp else 31.dp)
                                .testTag("radio_tune_slider")
                        )
                        RadioFineTuneButton(
                            label = if (isAm) "+9" else "+0.1",
                            compact = compact,
                            ultraCompact = metrics.isUltraCompactHeight,
                            tightCompactHeight = tightRadioLayout,
                            onClick = { tuneBy(frequencyStep) },
                            buttonTag = "radio_tune_increase_button",
                            labelTag = "radio_tune_increase_label"
                        )
                    }
                    if (!compact) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isAm) "522" else "87.5",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isAm) "1620 kHz" else "108.0 MHz",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    }
                }

                RadioTransportDeck(
                    previousLabel = prevLabel,
                    playLabel = if (active) playDescription else activateLabel,
                    nextLabel = nextLabel,
                    saveLabel = saveLabel,
                    scanLabel = scanText,
                    scanEnabled = rad.isAutoScanning || (!rad.isSeeking && rad.frequencyRaw > 0),
                    isPlaying = rad.isPlaying,
                    isActive = active,
                    onPrevious = onSeekPrev,
                    onPlayPauseOrActivate = if (active) onPlayPause else onActivate,
                    onNext = onSeekNext,
                    onSaveFavorite = ::saveCurrentFavorite,
                    onScan = if (rad.isAutoScanning) onStopApsScan else onStartApsScan,
                    tightCompactHeight = tightRadioLayout
                )

                }
            }
        }

        CockpitGlassCard(
            modifier = Modifier.weight(0.84f).fillMaxHeight().testTag("radio_favorites_panel"),
            contentPadding = if (compact) 9.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                CockpitSectionHeader(
                    title = favoritesTitle,
                    badge = favorites.size.toString()
                )
                if (favorites.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                tint = primary.copy(alpha = 0.62f),
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = emptyFavorites,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(orderedFavorites, key = { it.id }) { favorite ->
                            val current = rad.frequencyRaw == favorite.frequencyRaw && rad.band == favorite.band
                            val frequencyLabel = if (favorite.band == 0) {
                                String.format(java.util.Locale.US, "%.1f FM", favorite.frequencyRaw / 100.0)
                            } else {
                                favorite.frequencyRaw.toString() + " kHz AM"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .background(
                                        if (current) primary.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                    )
                                    .border(
                                        1.dp,
                                        if (current) primary.copy(alpha = 0.62f)
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f),
                                        MaterialTheme.shapes.small
                                    )
                                    .touchFeedbackClickable {
                                        if (favorite.band == 0) onTuneFm(favorite.frequencyRaw)
                                        else onTuneAm(favorite.frequencyRaw)
                                    }
                                    .padding(start = 9.dp, end = 3.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 29.dp)
                                        .clip(MaterialTheme.shapes.extraSmall)
                                        .background(if (current) primary.copy(alpha = 0.20f) else primary.copy(alpha = 0.09f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = RadioPresetNavigationPolicy.bankLabel(orderedFavorites, favorite),
                                        color = primary,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = favorite.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = frequencyLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (current) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteFav(favorite.id) },
                                    modifier = Modifier.size(31.dp).testTag("radio_delete_favorite_" + favorite.id),
                                interactionSource = rememberTouchFeedbackInteractionSource()) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = strings.uninstallLabel,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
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
    onOpenFactory: () -> Unit,
    onSelectTrack: (UsbTrackItem, List<UsbTrackItem>) -> Unit,
    onPlayFolder: (String) -> Unit,
    onPlayAll: () -> Unit,
    onRefreshLibrary: () -> Unit,
    onLocalPlayPause: () -> Unit,
    onLocalNext: () -> Unit,
    onLocalPrevious: () -> Unit,
    onCycleQueueMode: () -> Unit,
    onSeekPlayback: (Long) -> Unit,
    usbStoragePermissionGranted: Boolean,
    onRequestStoragePermission: (String?) -> Unit,
    selectedFolderPath: String?,
    onSelectedFolderPathChange: (String?) -> Unit,
    onSetNavigationFolder: (String?) -> Unit,
    onClearNavigationSession: () -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val ultraCompact = metrics.isUltraCompactHeight || metrics.heightDp < 292f
    val primary = MaterialTheme.colorScheme.primary
    val semantic = LocalCockpitSemanticColors.current
    val contentDirection = LocalLayoutDirection.current
    // Selectable rows must come from the local filesystem index. OEM provider entries may enrich
    // their metadata, but a provider-only row is not proof that MediaPlayer can read that path.
    val browseTracks = if (mediaState.usbLocalLibraryReady) mediaState.usbLocalTracks else emptyList()
    var searchQuery by remember { mutableStateOf("") }
    var queueMenuExpanded by remember { mutableStateOf(false) }
    var seekDraft by remember(mediaState.usbLocalTrackPath) { mutableFloatStateOf(0f) }
    var isSeeking by remember(mediaState.usbLocalTrackPath) { mutableStateOf(false) }
    val filteredTracks = remember(browseTracks, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) browseTracks else browseTracks.filter { track ->
            track.title.contains(query, ignoreCase = true) ||
                track.name.contains(query, ignoreCase = true) ||
                track.artist.contains(query, ignoreCase = true) ||
                track.album.contains(query, ignoreCase = true) ||
                track.path.contains(query, ignoreCase = true)
        }
    }
    val folderPaths = remember(browseTracks) {
        buildUsbFolderOptions(browseTracks)
    }
    // The selected folder itself is app-scoped in MediaSourceCoordinator. This disposable
    // OEM navigation session only cancels any in-flight factory-list selection.
    DisposableEffect(Unit) {
        onDispose { onClearNavigationSession() }
    }

    fun selectFolder(folderPath: String?) {
        onSelectedFolderPathChange(folderPath)
        // Publish the queue scope immediately; dashboard transport shares this app-owned value.
        onSetNavigationFolder(folderPath)
    }

    LaunchedEffect(browseTracks, selectedFolderPath, mediaState.usbLocalLibraryReady) {
        if (!mediaState.usbLocalLibraryReady) {
            onSetNavigationFolder(selectedFolderPath)
            return@LaunchedEffect
        }
        val validFolderPath = selectedFolderPath?.takeIf { it in folderPaths }
        if (validFolderPath != selectedFolderPath) {
            onSelectedFolderPathChange(validFolderPath)
        }
        onSetNavigationFolder(validFolderPath)
    }

    val visibleTracks = remember(filteredTracks, selectedFolderPath) {
        filterUsbTracksByFolder(filteredTracks, selectedFolderPath)
    }
    val playerTitle = when (lang) {
        AppLanguage.AR -> "مشغّل USB"
        AppLanguage.EN -> "USB PLAYER"
        AppLanguage.FA -> "پخش‌کننده USB"
    }
    val filesTitle = when (lang) {
        AppLanguage.AR -> "ملفات الذاكرة"
        AppLanguage.EN -> "USB FILES"
        AppLanguage.FA -> "فایل‌های USB"
    }
    val allFilesLabel = when (lang) {
        AppLanguage.AR -> "كل الملفات"
        AppLanguage.EN -> "All files"
        AppLanguage.FA -> "همه فایل‌ها"
    }
    val rootFolderLabel = when (lang) {
        AppLanguage.AR -> "جذر USB"
        AppLanguage.EN -> "USB root"
        AppLanguage.FA -> "ریشه USB"
    }
    val chooseTrackLabel = when {
        mediaState.usbLocalLibraryScanning -> when (lang) {
            AppLanguage.AR -> "جارٍ تجهيز قائمة USB..."
            AppLanguage.EN -> "Preparing USB music..."
            AppLanguage.FA -> "در حال آماده‌سازی موسیقی USB..."
        }
        mediaState.usbLocalLibraryReady && mediaState.usbLocalTracks.isEmpty() -> when (lang) {
            AppLanguage.AR -> "لا توجد ملفات صوتية قابلة للتشغيل"
            AppLanguage.EN -> "No playable USB audio files found"
            AppLanguage.FA -> "فایل صوتی قابل پخشی در USB پیدا نشد"
        }
        else -> when (lang) {
            AppLanguage.AR -> "سيبدأ تشغيل الموسيقى تلقائياً"
            AppLanguage.EN -> "Music will start automatically"
            AppLanguage.FA -> "پخش موسیقی به‌صورت خودکار آغاز می‌شود"
        }
    }
    val playFolderLabel = when (lang) {
        AppLanguage.AR -> "تشغيل المجلد"
        AppLanguage.EN -> "Play folder"
        AppLanguage.FA -> "پخش پوشه"
    }
    val playAllLabel = when (lang) {
        AppLanguage.AR -> "تشغيل الكل"
        AppLanguage.EN -> "Play all"
        AppLanguage.FA -> "پخش همه"
    }
    val refreshLabel = when (lang) {
        AppLanguage.AR -> "تحديث المكتبة"
        AppLanguage.EN -> "Refresh library"
        AppLanguage.FA -> "به‌روزرسانی کتابخانه"
    }
    val queueLabel = when (lang) {
        AppLanguage.AR -> "قائمة التشغيل"
        AppLanguage.EN -> "Play queue"
        AppLanguage.FA -> "صف پخش"
    }
    val searchHint = when (lang) {
        AppLanguage.AR -> "ابحث بالاسم أو الفنان أو الألبوم..."
        AppLanguage.EN -> "Search title, artist or album..."
        AppLanguage.FA -> "جست‌وجوی نام، هنرمند یا آلبوم..."
    }
    val noMediaLabel = when {
        mediaState.usbLocalLibraryScanning -> when (lang) {
            AppLanguage.AR -> "جارٍ فحص ملفات USB..."
            AppLanguage.EN -> "Scanning USB files..."
            AppLanguage.FA -> "در حال بررسی فایل‌های USB..."
        }
        mediaState.usbMounted && !usbStoragePermissionGranted -> when (lang) {
            AppLanguage.AR -> "اسمح بالوصول إلى ملفات USB لعرض المكتبة وتشغيلها."
            AppLanguage.EN -> "Allow USB file access to browse and play your library."
            AppLanguage.FA -> "برای مشاهده و پخش کتابخانه، اجازه دسترسی USB را بدهید."
        }
        mediaState.usbMounted -> when (lang) {
            AppLanguage.AR -> "لا توجد ملفات صوتية على USB."
            AppLanguage.EN -> "No audio files found on USB."
            AppLanguage.FA -> "فایل صوتی در USB پیدا نشد."
        }
        else -> when (lang) {
            AppLanguage.AR -> "وصّل USB لعرض الملفات الصوتية."
            AppLanguage.EN -> "Connect USB to browse audio files."
            AppLanguage.FA -> "برای دیدن فایل‌های صوتی، USB را وصل کنید."
        }
    }
    val folderEmptyLabel = when (lang) {
        AppLanguage.AR -> "لا توجد أغانٍ في هذا المجلد."
        AppLanguage.EN -> "There are no songs in this folder."
        AppLanguage.FA -> "در این پوشه آهنگی وجود ندارد."
    }
    val mountedLabel = when (lang) {
        AppLanguage.AR -> "متصل"
        AppLanguage.EN -> "READY"
        AppLanguage.FA -> "متصل"
    }
    val noDriveLabel = when (lang) {
        AppLanguage.AR -> "غير متصل"
        AppLanguage.EN -> "NOT CONNECTED"
        AppLanguage.FA -> "متصل نیست"
    }
    val playingLabel = when (lang) {
        AppLanguage.AR -> "قيد التشغيل"
        AppLanguage.EN -> "NOW PLAYING"
        AppLanguage.FA -> "در حال پخش"
    }
    val pausedLabel = when (lang) {
        AppLanguage.AR -> "متوقف مؤقتاً"
        AppLanguage.EN -> "PAUSED"
        AppLanguage.FA -> "مکث"
    }
    val factoryPlayingLabel = when (lang) {
        AppLanguage.AR -> "مشغّل المصنع نشط"
        AppLanguage.EN -> "Factory player active"
        AppLanguage.FA -> "پخش‌کننده کارخانه فعال است"
    }
    val factoryPausedLabel = when (lang) {
        AppLanguage.AR -> "مشغّل المصنع متوقف مؤقتاً"
        AppLanguage.EN -> "Factory player paused"
        AppLanguage.FA -> "پخش‌کننده کارخانه مکث است"
    }
    val queueModeLabel = when (mediaState.usbLocalQueueMode) {
        "ORDER" -> when (lang) {
            AppLanguage.AR -> "ترتيب"
            AppLanguage.EN -> "IN ORDER"
            AppLanguage.FA -> "به‌ترتیب"
        }
        "REPEAT_ONE" -> when (lang) {
            AppLanguage.AR -> "تكرار المقطع"
            AppLanguage.EN -> "REPEAT ONE"
            AppLanguage.FA -> "تکرار آهنگ"
        }
        "SHUFFLE" -> when (lang) {
            AppLanguage.AR -> "عشوائي"
            AppLanguage.EN -> "SHUFFLE"
            AppLanguage.FA -> "تصادفی"
        }
        else -> when (lang) {
            AppLanguage.AR -> "تكرار الكل"
            AppLanguage.EN -> "REPEAT ALL"
            AppLanguage.FA -> "تکرار همه"
        }
    }
    val localCurrentTrack = mediaState.usbLocalQueueTracks.getOrNull(mediaState.usbLocalQueueIndex)
    val localSessionAvailable = mediaState.usbLocalTrackPath.isNotBlank() &&
        localCurrentTrack != null
    val localPlaybackActive = mediaState.usbLocalPlaybackActive && localSessionAvailable
    val factoryUsbActive = !localPlaybackActive && mediaState.activeSource == MediaSourceType.USB_MUSIC
    val localIsPlaying = localPlaybackActive && mediaState.isPlaying
    val factoryIsPlaying = factoryUsbActive && mediaState.isPlaying
    val currentTitle = when {
        localSessionAvailable -> localCurrentTrack?.title?.ifBlank { localCurrentTrack.name } ?: chooseTrackLabel
        factoryUsbActive -> mediaState.title.ifBlank { chooseTrackLabel }
        else -> chooseTrackLabel
    }
    val currentSubtitle = when {
        localSessionAvailable -> localCurrentTrack?.artist?.ifBlank { localCurrentTrack.album }.orEmpty()
        factoryUsbActive -> mediaState.artist.ifBlank { mediaState.album }
        else -> ""
    }
    val activeTrackPath = mediaState.usbLocalTrackPath
        .replace('\\', '/')
        .trimEnd('/')
        .takeIf { it.isNotBlank() }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides contentDirection) {
                CockpitGlassCard(
                    modifier = Modifier.weight(1.06f).fillMaxHeight().testTag("usb_file_browser_panel"),
                    contentPadding = when {
                        ultraCompact -> 5.dp
                        metrics.isCompactHeadUnit -> 7.dp
                        else -> 11.dp
                    }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(when {
                            ultraCompact -> 3.dp
                            metrics.isCompactHeadUnit -> 5.dp
                            else -> 7.dp
                        })
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = filesTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = visibleTracks.size.toString() + " / " + filteredTracks.size,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            CockpitStatusPill(
                                label = if (mediaState.usbMounted) mountedLabel else noDriveLabel,
                                color = if (mediaState.usbMounted) semantic.good else semantic.muted
                            )
                            IconButton(
                                onClick = onRefreshLibrary,
                                enabled = !mediaState.usbLocalLibraryScanning,
                                modifier = Modifier.size(32.dp).testTag("usb_refresh_library_button"),
                                interactionSource = rememberTouchFeedbackInteractionSource()
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = refreshLabel, modifier = Modifier.size(17.dp))
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (ultraCompact) 30.dp else 34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), CircleShape)
                                .padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(7.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isBlank()) {
                                    Text(
                                        text = searchHint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    modifier = Modifier.fillMaxWidth().testTag("usb_search_field"),
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                            if (searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(26.dp),
                                    interactionSource = rememberTouchFeedbackInteractionSource()
                                ) {
                                    Icon(Icons.Filled.Clear, contentDescription = when (lang) {
                                        AppLanguage.AR -> "مسح البحث"
                                        AppLanguage.EN -> "Clear search"
                                        AppLanguage.FA -> "پاک‌کردن جست‌وجو"
                                    }, modifier = Modifier.size(15.dp))
                                }
                            }
                        }

                        if (folderPaths.isNotEmpty()) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth().testTag("usb_folder_filters"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                item(key = "usb_folder_all") {
                                    CockpitFilterChip(
                                        label = allFilesLabel,
                                        selected = selectedFolderPath == null,
                                        onClick = { selectFolder(null) },
                                        compact = true,
                                        modifier = Modifier.testTag("usb_folder_all")
                                    )
                                }
                                itemsIndexed(
                                    items = folderPaths,
                                    key = { _, folderPath -> folderPath }
                                ) { index, folderPath ->
                                    val label = usbFolderChipLabel(folderPath, folderPaths, rootFolderLabel)
                                    CockpitFilterChip(
                                        label = label,
                                        selected = selectedFolderPath == folderPath,
                                        onClick = { selectFolder(folderPath) },
                                        compact = true,
                                        modifier = Modifier.testTag("usb_folder_" + index)
                                    )
                                }
                            }
                        }
                        if (browseTracks.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("usb_folder_actions"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectedFolderPath != null) {
                                    CockpitFilterChip(
                                        label = playFolderLabel,
                                        selected = false,
                                        onClick = { selectedFolderPath?.let(onPlayFolder) },
                                        compact = true,
                                        modifier = Modifier.testTag("usb_play_folder_button")
                                    )
                                }
                                CockpitFilterChip(
                                    label = playAllLabel,
                                    selected = false,
                                    onClick = onPlayAll,
                                    compact = true,
                                    modifier = Modifier.testTag("usb_play_all_button")
                                )
                            }
                        }

                        if (visibleTracks.isEmpty()) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (browseTracks.isEmpty()) noMediaLabel else folderEmptyLabel,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (searchQuery.isNotBlank() && filteredTracks.isEmpty()) {
                                        Button(
                                            onClick = { searchQuery = "" },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = when (lang) {
                                                    AppLanguage.AR -> "مسح البحث"
                                                    AppLanguage.EN -> "Clear search"
                                                    AppLanguage.FA -> "پاک‌کردن جست‌وجو"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    if (
                                        mediaState.usbMounted &&
                                        mediaState.usbLocalLibraryReady &&
                                        browseTracks.isEmpty() &&
                                        !usbStoragePermissionGranted
                                    ) {
                                        Button(
                                            onClick = { onRequestStoragePermission(selectedFolderPath) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = when (lang) {
                                                    AppLanguage.AR -> "السماح بقراءة ملفات USB"
                                                    AppLanguage.EN -> "Allow USB file access"
                                                    AppLanguage.FA -> "اجازه خواندن فایل‌های USB"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth().testTag("usb_track_list"),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(
                                    items = visibleTracks,
                                    key = { entry -> entry.track.id.toString() + "_" + entry.index }
                                ) { entry ->
                                    val track = entry.track
                                    val fileName = track.title.ifBlank {
                                        track.name.substringBeforeLast('.').ifBlank { track.name }
                                    }
                                    val isCurrent = localSessionAvailable &&
                                        activeTrackPath == track.path.replace('\\', '/').trimEnd('/')
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.small)
                                            .background(
                                                if (isCurrent) primary.copy(alpha = 0.16f)
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)
                                            )
                                            .border(
                                                width = if (isCurrent) 1.dp else 0.dp,
                                                color = if (isCurrent) primary.copy(alpha = 0.58f) else Color.Transparent,
                                                shape = MaterialTheme.shapes.small
                                            )
                                            .touchFeedbackClickable {
                                                onSelectTrack(track, visibleTracks.map { it.track })
                                            }
                                            .testTag("usb_track_item_" + entry.index)
                                            .padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MusicNote,
                                            contentDescription = null,
                                            tint = if (isCurrent) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fileName,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isCurrent) primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            val trackSubtitle = track.artist.ifBlank { track.album }
                                            if (trackSubtitle.isNotBlank()) {
                                                Text(
                                                    text = trackSubtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (isCurrent && localIsPlaying) {
                                            CockpitStatusPill(
                                                label = strings.liveBadge,
                                                color = semantic.good
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides contentDirection) {
                CockpitGlassCard(
                    modifier = Modifier.weight(0.94f).fillMaxHeight().testTag("usb_player_panel"),
                    accentColor = primary,
                    highlighted = localSessionAvailable || factoryUsbActive,
                    contentPadding = when {
                        ultraCompact -> 5.dp
                        metrics.isCompactHeadUnit -> 7.dp
                        else -> 12.dp
                    }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(when {
                            ultraCompact -> 3.dp
                            metrics.isCompactHeadUnit -> 6.dp
                            else -> 10.dp
                        })
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playerTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            CockpitStatusPill(
                                label = if (mediaState.usbMounted) mountedLabel else noDriveLabel,
                                color = if (mediaState.usbMounted) semantic.good else semantic.muted
                            )
                            IconButton(
                                onClick = onOpenFactory,
                                modifier = Modifier.size(34.dp).testTag("usb_open_factory_button"),
                            interactionSource = rememberTouchFeedbackInteractionSource()) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = strings.openFactoryApp,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (mediaState.usbLocalQueueTracks.isNotEmpty()) {
                                Box {
                                    IconButton(
                                        onClick = { queueMenuExpanded = true },
                                        modifier = Modifier.size(30.dp).testTag("usb_show_queue_button"),
                                        interactionSource = rememberTouchFeedbackInteractionSource()
                                    ) {
                                        Icon(Icons.Filled.QueueMusic, contentDescription = queueLabel, modifier = Modifier.size(18.dp))
                                    }
                                    DropdownMenu(
                                        expanded = queueMenuExpanded,
                                        onDismissRequest = { queueMenuExpanded = false },
                                        modifier = Modifier.heightIn(max = 300.dp)
                                    ) {
                                        mediaState.usbLocalQueueTracks.forEachIndexed { index, queuedTrack ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = (if (index == mediaState.usbLocalQueueIndex) "▶ " else "") +
                                                            queuedTrack.title.ifBlank { queuedTrack.name },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                onClick = {
                                                    queueMenuExpanded = false
                                                    onSelectTrack(queuedTrack, mediaState.usbLocalQueueTracks)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            CockpitFilterChip(
                                label = queueModeLabel,
                                selected = localSessionAvailable,
                                onClick = onCycleQueueMode,
                                compact = true,
                                modifier = Modifier.testTag("usb_queue_mode")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            primary.copy(alpha = 0.20f),
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f)
                                        )
                                    )
                                )
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.56f),
                                    MaterialTheme.shapes.large
                                )
                                .padding(if (metrics.isCompactHeadUnit) 9.dp else 12.dp)
                                .testTag("usb_track_summary"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(when {
                                        ultraCompact -> 48.dp
                                        metrics.isCompactHeadUnit -> 62.dp
                                        else -> 82.dp
                                    })
                                    .clip(MaterialTheme.shapes.large)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                primary.copy(alpha = 0.36f),
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.16f),
                                        MaterialTheme.shapes.large
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Usb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(when {
                                        ultraCompact -> 25.dp
                                        metrics.isCompactHeadUnit -> 31.dp
                                        else -> 42.dp
                                    })
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (localIsPlaying || factoryIsPlaying) semantic.good
                                            else MaterialTheme.colorScheme.outline
                                        )
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = currentTitle,
                                    fontSize = if (metrics.isCompactHeadUnit) 14.sp else 16.sp,
                                    lineHeight = if (metrics.isCompactHeadUnit) 17.sp else 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentSubtitle.isNotBlank()) {
                                    Text(
                                        text = currentSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = when {
                                        !localSessionAvailable && !factoryUsbActive -> chooseTrackLabel
                                        mediaState.usbLocalPlaybackPreparing -> when (lang) {
                                            AppLanguage.AR -> if (mediaState.usbLocalWantsPlayback) "جارٍ تجهيز الملف..." else "تجهيز الملف متوقف مؤقتاً"
                                            AppLanguage.EN -> if (mediaState.usbLocalWantsPlayback) "Preparing track..." else "Preparing · paused"
                                            AppLanguage.FA -> if (mediaState.usbLocalWantsPlayback) "در حال آماده‌سازی..." else "آماده‌سازی · مکث"
                                        }
                                        localIsPlaying -> playingLabel
                                        factoryIsPlaying -> factoryPlayingLabel
                                        factoryUsbActive -> factoryPausedLabel
                                        else -> pausedLabel
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (localIsPlaying || factoryIsPlaying || (mediaState.usbLocalPlaybackPreparing && mediaState.usbLocalWantsPlayback)) semantic.good else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }

                        if (localSessionAvailable && mediaState.usbLocalDurationMs > 0L) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val liveProgress = (
                                    mediaState.usbLocalPositionMs.toFloat() /
                                        mediaState.usbLocalDurationMs.toFloat()
                                    ).coerceIn(0f, 1f)
                                if (ultraCompact) {
                                    BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(if (isSeeking) seekDraft else liveProgress)
                                                .background(primary, CircleShape)
                                        )
                                    }
                                } else {
                                    Slider(
                                        value = if (isSeeking) seekDraft else liveProgress,
                                        onValueChange = {
                                            seekDraft = it
                                            isSeeking = true
                                        },
                                        onValueChangeFinished = {
                                            onSeekPlayback((seekDraft * mediaState.usbLocalDurationMs).toLong())
                                            isSeeking = false
                                        },
                                        enabled = mediaState.usbLocalPlaybackActive && !mediaState.usbLocalPlaybackPreparing,
                                        modifier = Modifier.fillMaxWidth().height(34.dp),
                                        colors = SliderDefaults.colors(
                                            thumbColor = primary,
                                            activeTrackColor = primary,
                                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = formatUsbPlaybackTime(
                                            if (isSeeking) (seekDraft * mediaState.usbLocalDurationMs).toLong()
                                            else mediaState.usbLocalPositionMs
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = mediaState.usbLocalQueueCount.toString() + " " + when (lang) {
                                            AppLanguage.AR -> "مقاطع"
                                            AppLanguage.EN -> "tracks"
                                            AppLanguage.FA -> "آهنگ"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = formatUsbPlaybackTime(mediaState.usbLocalDurationMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (mediaState.usbLocalPlaybackError.isNotBlank()) {
                            Text(
                                text = when (mediaState.usbLocalPlaybackError) {
                                    "permission_required" -> when (lang) {
                                        AppLanguage.AR -> "اسمح بالوصول إلى ملفات الصوت لتشغيل USB."
                                        AppLanguage.EN -> "Allow audio-file access to play USB music."
                                        AppLanguage.FA -> "برای پخش موسیقی USB، دسترسی فایل‌های صوتی را بدهید."
                                    }
                                    "track_skipped_unsupported" -> when (lang) {
                                        AppLanguage.AR -> "تعذّر تشغيل هذا الملف؛ انتقل المشغّل إلى المقطع التالي."
                                        AppLanguage.EN -> "This file could not be played; skipped to the next track."
                                        AppLanguage.FA -> "این فایل پخش نشد؛ به آهنگ بعدی رفتیم."
                                    }
                                    "no_playable_tracks" -> when (lang) {
                                        AppLanguage.AR -> "تعذّر تشغيل ملفات هذا الطابور. تحقق من صيغ الملفات."
                                        AppLanguage.EN -> "No track in this queue could be played. Check the file formats."
                                        AppLanguage.FA -> "هیچ‌یک از آهنگ‌های این صف پخش نشد؛ قالب فایل‌ها را بررسی کنید."
                                    }
                                    "playback_blocked_by_call_or_reverse" -> when (lang) {
                                        AppLanguage.AR -> "أُوقف التشغيل بسبب مكالمة أو تشغيل الكاميرا الخلفية."
                                        AppLanguage.EN -> "Playback is blocked during a call or while reversing."
                                        AppLanguage.FA -> "پخش هنگام تماس یا دنده عقب متوقف است."
                                    }
                                    "factory_service_unavailable" -> when (lang) {
                                        AppLanguage.AR -> "لم يكتمل الاتصال بخدمة USB في المصنع؛ انتظر لحظات ثم أعد المحاولة."
                                        AppLanguage.EN -> "The factory USB service is not ready yet. Wait briefly and retry."
                                        AppLanguage.FA -> "اتصال سرویس USB کارخانه هنوز آماده نیست؛ کمی صبر کنید و دوباره تلاش کنید."
                                    }
                                    "usb_volume_unavailable" -> when (lang) {
                                        AppLanguage.AR -> "الفلاشة غير مركّبة أو لم تعد ملفاتها متاحة."
                                        AppLanguage.EN -> "The USB drive is not mounted or its files are unavailable."
                                        AppLanguage.FA -> "فلش نصب نیست یا فایل‌های آن در دسترس نیستند."
                                    }
                                    "factory_player_not_safely_paused" -> when (lang) {
                                        AppLanguage.AR -> "لم يؤكد مشغّل المصنع التوقف؛ لم نبدأ الصوت المحلي منعاً لتداخل التشغيل."
                                        AppLanguage.EN -> "The factory player did not confirm Pause; local playback was blocked."
                                        AppLanguage.FA -> "توقف پخش‌کننده کارخانه تأیید نشد؛ پخش محلی آغاز نشد."
                                    }
                                    "selected_track_unavailable" -> when (lang) {
                                        AppLanguage.AR -> "تعذّر الوصول إلى ملف الأغنية على الفلاشة؛ حدّث مكتبة USB."
                                        AppLanguage.EN -> "The selected USB file is no longer readable. Refresh the library."
                                        AppLanguage.FA -> "فایل انتخاب‌شده USB قابل خواندن نیست؛ کتابخانه را تازه‌سازی کنید."
                                    }
                                    "logic_service_unavailable" -> when (lang) {
                                        AppLanguage.AR -> "خدمة إدارة مصادر الصوت في السيارة غير متاحة."
                                        AppLanguage.EN -> "The vehicle audio-source service is unavailable."
                                        AppLanguage.FA -> "سرویس مدیریت منبع صدای خودرو در دسترس نیست."
                                    }
                                    "logic_source_15_already_owned" -> when (lang) {
                                        AppLanguage.AR -> "مصدر الصوت المحلي محجوز من جلسة أخرى؛ لم نبدأ التشغيل."
                                        AppLanguage.EN -> "The local audio source is owned by another session; playback was not started."
                                        AppLanguage.FA -> "منبع صدای محلی در اختیار نشست دیگری است؛ پخش آغاز نشد."
                                    }
                                    "logic_ownership_not_confirmed" -> when (lang) {
                                        AppLanguage.AR -> "لم تؤكد وحدة السيارة منح مشغّل USB المحلي أولوية الصوت."
                                        AppLanguage.EN -> "The vehicle did not confirm audio ownership for the local USB player."
                                        AppLanguage.FA -> "مالکیت صدا برای پخش‌کننده محلی USB تأیید نشد."
                                    }
                                    "audio_focus_or_factory_conflict" -> when (lang) {
                                        AppLanguage.AR -> "تعذّر الحصول على التركيز الصوتي؛ لم نبدأ مشغّل USB المحلي."
                                        AppLanguage.EN -> "Audio focus could not be acquired; local USB playback was not started."
                                        AppLanguage.FA -> "تمرکز صدا دریافت نشد؛ پخش‌کننده محلی USB آغاز نشد."
                                    }
                                    "bluetooth_handoff_unconfirmed" -> when (lang) {
                                        AppLanguage.AR -> "لم نتأكد من توقف صوت البلوتوث؛ أوقفنا انتقال USB."
                                        AppLanguage.EN -> "Bluetooth playback could not be confirmed stopped; USB takeover was blocked."
                                        AppLanguage.FA -> "توقف صدای بلوتوث تأیید نشد؛ انتقال USB متوقف شد."
                                    }
                                    "radio_pause_unconfirmed" -> when (lang) {
                                        AppLanguage.AR -> "لم نتأكد من إيقاف الراديو؛ أوقفنا انتقال USB."
                                        AppLanguage.EN -> "Radio could not be confirmed paused; USB takeover was blocked."
                                        AppLanguage.FA -> "توقف رادیو تأیید نشد؛ انتقال USB متوقف شد."
                                    }
                                    "competing_audio_focus_unavailable" -> when (lang) {
                                        AppLanguage.AR -> "تطبيق آخر ما زال يستخدم الصوت؛ لم نبدأ مشغّل USB."
                                        AppLanguage.EN -> "Another app still owns audio; local USB playback was not started."
                                        AppLanguage.FA -> "برنامه دیگری هنوز از صدا استفاده می‌کند؛ پخش USB آغاز نشد."
                                    }
                                    "request_superseded" -> when (lang) {
                                        AppLanguage.AR -> "تغيّر مصدر الصوت أثناء الطلب؛ أعد اختيار الأغنية."
                                        AppLanguage.EN -> "The audio source changed during the request. Select the track again."
                                        AppLanguage.FA -> "منبع صدا هنگام درخواست تغییر کرد؛ آهنگ را دوباره انتخاب کنید."
                                    }
                                    "audio_ownership_lost" -> when (lang) {
                                        AppLanguage.AR -> "فُقدت ملكية مصدر الصوت؛ أوقفنا التشغيل المحلي."
                                        AppLanguage.EN -> "Audio ownership was lost; local playback was stopped."
                                        AppLanguage.FA -> "مالکیت صدا از دست رفت؛ پخش محلی متوقف شد."
                                    }
                                    "media_start_failed" -> when (lang) {
                                        AppLanguage.AR -> "تعذّر على مشغّل Android فك ترميز هذا الملف."
                                        AppLanguage.EN -> "Android could not decode or start this audio file."
                                        AppLanguage.FA -> "اندروید نتوانست این فایل صوتی را رمزگشایی یا اجرا کند."
                                    }
                                    "media_pause_failed" -> when (lang) {
                                        AppLanguage.AR -> "تعذّر إيقاف مشغّل USB المحلي؛ أُغلقت الجلسة لمنع تداخل الصوت."
                                        AppLanguage.EN -> "The local USB player could not pause; its session was closed to prevent overlapping audio."
                                        AppLanguage.FA -> "توقف پخش‌کننده محلی USB ناموفق بود؛ برای جلوگیری از هم‌پوشانی صدا، نشست بسته شد."
                                    }
                                    "media_prepare_cancelled" -> when (lang) {
                                        AppLanguage.AR -> "تغيّر طلب التشغيل قبل اكتمال تهيئة الأغنية؛ أُلغي الطلب."
                                        AppLanguage.EN -> "The playback request changed before track preparation finished; the request was cancelled."
                                        AppLanguage.FA -> "درخواست پخش پیش از آماده‌شدن آهنگ تغییر کرد؛ درخواست لغو شد."
                                    }
                                    "media_restart_failed" -> when (lang) {
                                        AppLanguage.AR -> "تعذّر استئناف الأغنية بعد انتهائها؛ أوقفنا المشغّل المحلي."
                                        AppLanguage.EN -> "The track could not restart after completion; the local player was stopped."
                                        AppLanguage.FA -> "شروع دوباره آهنگ پس از پایان ناموفق بود؛ پخش‌کننده محلی متوقف شد."
                                    }
                                    else -> when (lang) {
                                        AppLanguage.AR -> "تعذّر بدء التشغيل الآمن؛ لم نشغّل مشغّل المصنع."
                                        AppLanguage.EN -> "Safe playback could not start; the factory player was not started."
                                        AppLanguage.FA -> "پخش ایمن آغاز نشد؛ پخش‌کننده کارخانه اجرا نشد."
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 2
                            )
                        }

                        MediaTransportDeck(
                            isPlaying = localIsPlaying || factoryIsPlaying || (mediaState.usbLocalPlaybackPreparing && mediaState.usbLocalWantsPlayback),
                            strings = strings,
                            onPrev = onLocalPrevious,
                            onPlayPause = onLocalPlayPause,
                            onNext = onLocalNext,
                            compact = true,
                            tagPrefix = "usb",
                            controlsEnabled = localPlaybackActive,
                            modifier = Modifier.fillMaxWidth()
                        )

                    }
                }
            }
        }
    }
}

private fun formatUsbPlaybackTime(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0L) / 1_000L
    return (seconds / 60L).toString() + ":" + (seconds % 60L).toString().padStart(2, '0')
}

private fun usbFolderChipLabel(
    folderPath: String,
    allFolderPaths: List<String>,
    rootFolderLabel: String
): String {
    val segments = folderPath.trim('/').split('/').filter { it.isNotBlank() }
    val leaf = segments.lastOrNull().orEmpty()
    if (leaf.isBlank() || leaf.matches(Regex("udisk\\d+|usb(?:[\\w-]+)?|usbotg", RegexOption.IGNORE_CASE))) {
        return rootFolderLabel
    }
    val sameNameCount = allFolderPaths.count {
        it.trimEnd('/').substringAfterLast('/').equals(leaf, ignoreCase = true)
    }
    return if (sameNameCount > 1) {
        segments.takeLast(2).joinToString(" / ")
    } else {
        leaf
    }
}


@Composable
private fun BluetoothMusicTab(
    mediaState: MediaState,
    lang: AppLanguage,
    strings: CockpitStrings,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryBtMusic: () -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    val semantic = LocalCockpitSemanticColors.current
    val connected = mediaState.btConnectionStatus == com.example.model.BluetoothConnectionStatus.CONNECTED
    val statusLabel = when (mediaState.btConnectionStatus) {
        com.example.model.BluetoothConnectionStatus.CONNECTED -> when (lang) {
            AppLanguage.AR -> "متصل"
            AppLanguage.EN -> "CONNECTED"
            AppLanguage.FA -> "متصل"
        }
        com.example.model.BluetoothConnectionStatus.DISCONNECTED -> when (lang) {
            AppLanguage.AR -> "غير متصل"
            AppLanguage.EN -> "DISCONNECTED"
            AppLanguage.FA -> "قطع"
        }
        com.example.model.BluetoothConnectionStatus.UNKNOWN -> when (lang) {
            AppLanguage.AR -> "جارٍ التحقق"
            AppLanguage.EN -> "CHECKING"
            AppLanguage.FA -> "در حال بررسی"
        }
    }
    val statusColor = when (mediaState.btConnectionStatus) {
        com.example.model.BluetoothConnectionStatus.CONNECTED -> semantic.good
        com.example.model.BluetoothConnectionStatus.DISCONNECTED,
        com.example.model.BluetoothConnectionStatus.UNKNOWN -> semantic.muted
    }
    val connectionTitle = when (mediaState.btConnectionStatus) {
        com.example.model.BluetoothConnectionStatus.CONNECTED -> when (lang) {
            AppLanguage.AR -> "الهاتف متصل بالسيارة"
            AppLanguage.EN -> "Phone connected to the car"
            AppLanguage.FA -> "تلفن به خودرو متصل است"
        }
        com.example.model.BluetoothConnectionStatus.DISCONNECTED -> when (lang) {
            AppLanguage.AR -> "لا يوجد هاتف متصل"
            AppLanguage.EN -> "No phone connected"
            AppLanguage.FA -> "هیچ تلفنی متصل نیست"
        }
        com.example.model.BluetoothConnectionStatus.UNKNOWN -> when (lang) {
            AppLanguage.AR -> "حالة الاتصال غير مؤكدة"
            AppLanguage.EN -> "Connection status is unknown"
            AppLanguage.FA -> "وضعیت اتصال نامشخص است"
        }
    }
    val controlsEnabled = connected &&
        mediaState.btControlProbeComplete &&
        mediaState.btControlAvailable
    val controlsHint = when {
        mediaState.btConnectionStatus == com.example.model.BluetoothConnectionStatus.UNKNOWN -> when (lang) {
            AppLanguage.AR -> "تتوقف الأزرار حتى تأكيد الاتصال."
            AppLanguage.EN -> "Controls stay disabled until connected."
            AppLanguage.FA -> "کلیدها تا تأیید اتصال غیرفعال‌اند."
        }
        !connected -> when (lang) {
            AppLanguage.AR -> "تتوفر أزرار التشغيل عند اتصال الهاتف."
            AppLanguage.EN -> "Controls appear when the phone connects."
            AppLanguage.FA -> "با اتصال تلفن، کلیدهای پخش فعال می‌شوند."
        }
        !mediaState.btControlProbeComplete -> when (lang) {
            AppLanguage.AR -> "جارٍ فحص قناة التحكم."
            AppLanguage.EN -> "Checking controls…"
            AppLanguage.FA -> "در حال بررسی کنترل…"
        }
        !mediaState.btControlAvailable -> when (lang) {
            AppLanguage.AR -> "الهاتف متصل؛ التحكم المباشر غير متاح."
            AppLanguage.EN -> "Phone connected; direct controls unavailable."
            AppLanguage.FA -> "تلفن متصل است؛ کنترل مستقیم در دسترس نیست."
        }
        else -> null
    }

    CockpitGlassCard(
        modifier = Modifier.fillMaxSize(),
        accentColor = primary,
        highlighted = mediaState.activeSource == MediaSourceType.BLUETOOTH_MUSIC,
        contentPadding = if (compact) 11.dp else 16.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 13.dp)
        ) {
            CockpitSectionHeader(
                title = strings.mediaBt,
                badge = statusLabel,
                badgeColor = statusColor
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                primary.copy(alpha = 0.22f),
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f)
                            )
                        )
                    )
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        MaterialTheme.shapes.large
                    )
                    .padding(if (compact) 11.dp else 16.dp)
                    .testTag("bt_connection_hero"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 68.dp else 82.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(primary.copy(alpha = 0.17f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Bluetooth,
                        contentDescription = null,
                        tint = if (connected) semantic.good else primary,
                        modifier = Modifier.size(if (compact) 36.dp else 44.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = connectionTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("bt_connection_title")
                    )
                    controlsHint?.let { hint ->
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("bt_controls_hint")
                        )
                    }
                }
            }

            MediaTransportDeck(
                isPlaying = mediaState.isPlaying,
                neutralPlayPause = true,
                strings = strings,
                onPrev = onPrev,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onOpenFactory = onOpenFactoryBtMusic,
                compact = true,
                tagPrefix = "bt",
                controlsEnabled = controlsEnabled,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AuxTab(
    mediaState: MediaState,
    lang: AppLanguage,
    strings: CockpitStrings,
    onOpenFactoryAux: () -> Unit
) {
    val active = mediaState.activeSource == MediaSourceType.AUX
    val compact = LocalCockpitMetrics.current.isCompactHeadUnit
    val activeLabel = when (lang) {
        AppLanguage.AR -> "نشط"
        AppLanguage.EN -> "ACTIVE"
        AppLanguage.FA -> "فعال"
    }
    val inactiveLabel = when (lang) {
        AppLanguage.AR -> "غير نشط"
        AppLanguage.EN -> "INACTIVE"
        AppLanguage.FA -> "غیرفعال"
    }
    val inputDescription = when (lang) {
        AppLanguage.AR -> "مصدر صوت خارجي"
        AppLanguage.EN -> "EXTERNAL AUDIO INPUT"
        AppLanguage.FA -> "ورودی صدای خارجی"
    }
    val inputHint = when (lang) {
        AppLanguage.AR -> "شغّل الصوت من جهاز موصول بمدخل AUX."
        AppLanguage.EN -> "Play audio from a device connected to the AUX input."
        AppLanguage.FA -> "پخش صدا از دستگاه متصل به ورودی AUX."
    }
    val openAuxLabel = when (lang) {
        AppLanguage.AR -> "فتح واجهة AUX"
        AppLanguage.EN -> "Open AUX"
        AppLanguage.FA -> "باز کردن AUX"
    }
    val secondary = MaterialTheme.colorScheme.secondary
    val semantic = LocalCockpitSemanticColors.current

    CockpitGlassCard(
        modifier = Modifier.fillMaxSize().testTag("aux_source_panel"),
        accentColor = secondary,
        highlighted = active,
        contentPadding = if (compact) 12.dp else 18.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 11.dp)
        ) {
            CockpitSectionHeader(
                title = strings.mediaAux,
                badge = if (active) activeLabel else inactiveLabel,
                badgeColor = if (active) semantic.good else semantic.muted
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                secondary.copy(alpha = 0.19f),
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.46f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            )
                        )
                    )
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.56f),
                        MaterialTheme.shapes.large
                    )
                    .padding(if (compact) 12.dp else 17.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 20.dp)
            ) {
                CockpitIconContainer(
                    containerSize = if (compact) 70.dp else 84.dp,
                    highlighted = active,
                    contentPadding = 10.dp
                ) {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = strings.mediaAux,
                        tint = secondary,
                        modifier = Modifier.size(if (compact) 36.dp else 44.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = inputDescription,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = inputHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onOpenFactoryAux,
                modifier = Modifier.fillMaxWidth().height(if (compact) 42.dp else 46.dp)
                    .testTag("aux_open_factory_button"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
            interactionSource = rememberTouchFeedbackInteractionSource()) {
                Icon(Icons.Filled.MusicNote, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(openAuxLabel, maxLines = 1)
            }
        }
    }
}

@Composable
private fun RadioFineTuneButton(
    label: String,
    compact: Boolean,
    ultraCompact: Boolean,
    tightCompactHeight: Boolean,
    onClick: () -> Unit,
    buttonTag: String,
    labelTag: String
) {
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = Modifier
            .width(if (compact) 50.dp else 58.dp)
            .height(
                when {
                    ultraCompact -> 30.dp
                    tightCompactHeight -> 30.dp
                    compact -> 34.dp
                    else -> 40.dp
                }
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f), shape)
            .touchFeedbackClickable(onClick = onClick)
            .testTag(buttonTag),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium.copy(
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both
                    )
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag(labelTag)
            )
        }
    }
}

@Composable
private fun VideoSafetyStatusBadge(
    label: String,
    color: Color,
    isDaylight: Boolean,
    ultraCompact: Boolean,
    modifier: Modifier = Modifier,
    labelTestTag: String
) {
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = if (isDaylight) 0.12f else 0.16f))
            .border(1.dp, color.copy(alpha = if (isDaylight) 0.48f else 0.62f), shape)
            .padding(horizontal = 10.dp, vertical = if (ultraCompact) 3.dp else 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            modifier = Modifier.testTag(labelTestTag),
            style = MaterialTheme.typography.labelMedium.copy(
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            ),
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VideoTab(
    vehicleState: VehicleState,
    lang: AppLanguage,
    strings: CockpitStrings,
    onOpenFactoryVideo: () -> Unit,
    onOpenFactoryPicture: () -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val semantic = LocalCockpitSemanticColors.current
    val isDaylight = LocalCockpitThemeSpec.current.isDaylight
    val compact = metrics.isCompactHeadUnit
    val ultraCompact = metrics.isUltraCompactHeight
    val videoHeaderHeight = when {
        ultraCompact -> 46.dp
        compact -> 56.dp
        else -> 62.dp
    }
    val videoIconContainerSize = when {
        ultraCompact -> 40.dp
        compact -> 50.dp
        else -> 58.dp
    }
    val videoIconSize = when {
        ultraCompact -> 24.dp
        compact -> 30.dp
        else -> 35.dp
    }
    val videoStatusSlotHeight = if (ultraCompact) 24.dp else 30.dp
    val videoActionHeight = when {
        ultraCompact -> 40.dp
        compact -> 48.dp
        else -> 52.dp
    }
    val videoCardPadding = when {
        ultraCompact -> 7.dp
        compact -> 9.dp
        else -> 12.dp
    }
    val canPlay = canOpenMediaVideo(vehicleState)
    val warningText = when (lang) {
        AppLanguage.AR -> "للسلامة: يتاح الفيديو والصور بعد التوقف الكامل، مع وضع P وبيانات سرعة حية."
        AppLanguage.EN -> "Safety: media requires a full stop, Park (P), and live speed data."
        AppLanguage.FA -> "برای ایمنی: پخش پس از توقف کامل، دنده P و داده زنده سرعت فعال است."
    }
    val readyLabel = when (lang) {
        AppLanguage.AR -> "متاح والسيارة متوقفة"
        AppLanguage.EN -> "Available while parked"
        AppLanguage.FA -> "در حالت توقف در دسترس"
    }
    val lockedLabel = when (lang) {
        AppLanguage.AR -> "مقفل للسلامة"
        AppLanguage.EN -> "Safety locked"
        AppLanguage.FA -> "قفل ایمنی"
    }
    val openVideoLabel = when (lang) {
        AppLanguage.AR -> "فتح المشغّل"
        AppLanguage.EN -> "Open player"
        AppLanguage.FA -> "باز کردن پخش‌کننده"
    }
    val openPictureLabel = when (lang) {
        AppLanguage.AR -> "فتح المعرض"
        AppLanguage.EN -> "Open gallery"
        AppLanguage.FA -> "باز کردن گالری"
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (ultraCompact) 4.dp else 6.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (ultraCompact) 5.dp else 10.dp)
        ) {
            CockpitGlassCard(
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("video_player_panel"),
                accentColor = if (canPlay) MaterialTheme.colorScheme.primary else semantic.warning,
                highlighted = canPlay,
                contentPadding = videoCardPadding
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(videoHeaderHeight).testTag("video_player_header"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (ultraCompact) 7.dp else 9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(videoIconContainerSize)
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(videoIconSize)
                            )
                        }
                        Text(
                            text = strings.videoPlayerLabel,
                            style = if (ultraCompact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).testTag("video_player_title")
                        )
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth().height(videoStatusSlotHeight).testTag("video_player_status_slot"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        VideoSafetyStatusBadge(
                            label = if (canPlay) readyLabel else lockedLabel,
                            color = if (canPlay) semantic.good else semantic.warning,
                            isDaylight = isDaylight,
                            ultraCompact = ultraCompact,
                            modifier = Modifier.testTag("video_player_status_badge"),
                            labelTestTag = "video_player_status_label"
                        )
                    }
                    Button(
                        onClick = onOpenFactoryVideo,
                        enabled = canPlay,
                        modifier = Modifier.fillMaxWidth().height(videoActionHeight).testTag("video_factory_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(if (ultraCompact) 16.dp else 19.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(openVideoLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            CockpitGlassCard(
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("video_gallery_panel"),
                contentPadding = videoCardPadding
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(videoHeaderHeight).testTag("video_gallery_header"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (ultraCompact) 7.dp else 9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(videoIconContainerSize)
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(videoIconSize)
                            )
                        }
                        Text(
                            text = strings.pictureViewerLabel,
                            style = if (ultraCompact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).testTag("video_gallery_title")
                        )
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth().height(videoStatusSlotHeight).testTag("video_gallery_status_slot"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        VideoSafetyStatusBadge(
                            label = if (canPlay) readyLabel else lockedLabel,
                            color = if (canPlay) semantic.good else semantic.warning,
                            isDaylight = isDaylight,
                            ultraCompact = ultraCompact,
                            modifier = Modifier.testTag("video_gallery_status_badge"),
                            labelTestTag = "video_gallery_status_label"
                        )
                    }
                    Button(
                        onClick = onOpenFactoryPicture,
                        enabled = canPlay,
                        modifier = Modifier.fillMaxWidth().height(videoActionHeight).testTag("picture_factory_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
                        Icon(Icons.Filled.Image, null, modifier = Modifier.size(if (ultraCompact) 16.dp else 19.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(openPictureLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        if (!canPlay) {
            CockpitGlassCard(
                modifier = Modifier.fillMaxWidth().testTag("video_blocked_notice"),
                accentColor = semantic.warning,
                highlighted = true,
                contentPadding = 9.dp
            ) {
                Text(
                    text = warningText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = semantic.warning,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}


@Composable
private fun RadioTransportDeck(
    previousLabel: String,
    playLabel: String,
    nextLabel: String,
    saveLabel: String,
    scanLabel: String,
    scanEnabled: Boolean,
    isPlaying: Boolean,
    isActive: Boolean,
    onPrevious: () -> Unit,
    onPlayPauseOrActivate: () -> Unit,
    onNext: () -> Unit,
    onSaveFavorite: () -> Unit,
    onScan: () -> Unit,
    tightCompactHeight: Boolean = false
) {
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val ultraCompact = metrics.isUltraCompactHeight
    val primaryRowHeight = when {
        ultraCompact -> 36.dp
        compact -> 40.dp
        else -> 44.dp
    }
    val secondaryRowHeight = when {
        ultraCompact -> 34.dp
        tightCompactHeight -> 40.dp
        compact -> 38.dp
        else -> 42.dp
    }
    val rowGap = if (ultraCompact || tightCompactHeight) 2.dp else 3.dp
    val frameTopPadding = when {
        ultraCompact -> 5.dp
        compact -> 8.dp
        else -> 10.dp
    }
    val iconSize = if (ultraCompact) 12.dp else if (compact) 14.dp else 16.dp
    val labelSize = if (ultraCompact) 8.sp else if (compact) 9.sp else 10.sp
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier
                .padding(top = frameTopPadding)
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f), MaterialTheme.shapes.medium)
                .testTag("radio_transport_deck")
                .padding(2.dp),
            verticalArrangement = Arrangement.spacedBy(rowGap)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(primaryRowHeight)
                    .testTag("radio_transport_primary_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                RadioTransportAction(
                    label = previousLabel,
                    icon = Icons.Filled.SkipPrevious,
                    iconSize = iconSize,
                    labelSize = labelSize,
                    primary = false,
                    onClick = onPrevious,
                    testTagPrefix = "radio_transport_previous",
                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("radio_seek_previous_button")
                )
                RadioTransportAction(
                    label = playLabel,
                    icon = when {
                        !isActive -> Icons.Filled.Radio
                        isPlaying -> Icons.Filled.Pause
                        else -> Icons.Filled.PlayArrow
                    },
                    iconSize = iconSize,
                    labelSize = labelSize,
                    primary = true,
                    onClick = onPlayPauseOrActivate,
                    testTagPrefix = "radio_transport_play",
                    modifier = Modifier.weight(1.15f).fillMaxHeight()
                        .testTag(if (isActive) "radio_play_pause_button" else "radio_activate_button")
                )
                RadioTransportAction(
                    label = nextLabel,
                    icon = Icons.Filled.SkipNext,
                    iconSize = iconSize,
                    labelSize = labelSize,
                    primary = false,
                    onClick = onNext,
                    testTagPrefix = "radio_transport_next",
                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("radio_seek_next_button")
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(secondaryRowHeight)
                    .testTag("radio_transport_secondary_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                RadioTransportAction(
                    label = saveLabel,
                    icon = Icons.Filled.Star,
                    iconSize = iconSize,
                    labelSize = labelSize,
                    primary = false,
                    horizontal = true,
                    onClick = onSaveFavorite,
                    testTagPrefix = "radio_transport_save",
                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("radio_save_favorite_button")
                )
                RadioTransportAction(
                    label = scanLabel,
                    icon = Icons.Filled.Search,
                    iconSize = iconSize,
                    labelSize = labelSize,
                    primary = false,
                    enabled = scanEnabled,
                    horizontal = true,
                    onClick = onScan,
                    testTagPrefix = "radio_transport_scan",
                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("radio_aps_scan_button")
                )
            }
        }
    }
}

@Composable
private fun RadioTransportAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconSize: androidx.compose.ui.unit.Dp,
    labelSize: androidx.compose.ui.unit.TextUnit,
    primary: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
    horizontal: Boolean = false
) {
    val shape = MaterialTheme.shapes.small
    val primaryColor = MaterialTheme.colorScheme.primary
    val fill = if (primary) primaryColor.copy(alpha = 0.18f)
    else MaterialTheme.colorScheme.surface.copy(alpha = 0.52f)
    val borderColor = if (primary) primaryColor.copy(alpha = 0.72f)
    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.44f)
    Box(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .border(1.dp, borderColor, shape)
            .alpha(if (enabled) 1f else 0.42f)
            .touchFeedbackClickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = if (horizontal) 0.dp else 2.dp),
        contentAlignment = Alignment.Center
    ) {
        if (horizontal) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (primary) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(iconSize).testTag("${testTagPrefix}_icon")
                )
                Text(
                    text = label,
                    modifier = Modifier.weight(1f).testTag("${testTagPrefix}_label"),
                    fontSize = labelSize,
                    fontWeight = FontWeight.SemiBold,
                    color = if (primary) primaryColor else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (primary) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(iconSize).testTag("${testTagPrefix}_icon")
                )
                Text(
                    text = label,
                    modifier = Modifier.testTag("${testTagPrefix}_label"),
                    fontSize = labelSize,
                    fontWeight = FontWeight.SemiBold,
                    color = if (primary) primaryColor else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
