package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import com.example.model.BtCallPhase
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.vehicle.LogicRepository
import com.example.vehicle.McuRepository
import com.example.vehicle.SystemStateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Coordinates actual active audio source from Logic, MCU cross-check, USB, Bluetooth, and Radio
 * without seizing audio focus on launcher resume, while genuinely switching sources and silencing
 * competing external audio apps when the user switches inside MediaHub or MediaCard.
 */
class MediaSourceCoordinator(
    private val logicRepository: LogicRepository,
    private val mcuRepository: McuRepository,
    private val systemStateRepository: SystemStateRepository,
    val usbMediaRepository: UsbMediaRepository,
    val bluetoothRepository: BluetoothRepository,
    val radioRepository: RadioRepository,
    private val scope: CoroutineScope,
    private val context: Context? = null
) {
    private val _mediaState = MutableStateFlow(MediaState())
    val mediaState: StateFlow<MediaState> = _mediaState.asStateFlow()

    private val _optimisticSource = MutableStateFlow<Pair<MediaSourceType, Long>?>(null)
    private var optimisticTimeoutJob: Job? = null
    private var lastObservedLogicSourceId: Int? = null

    private val audioManager: AudioManager? by lazy {
        context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    fun start() {
        usbMediaRepository.start()
        bluetoothRepository.start()
        radioRepository.start()

        scope.launch {
            combine(
                logicRepository.state,
                mcuRepository.mcuSourceId,
                systemStateRepository.state,
                usbMediaRepository.state,
                combine(bluetoothRepository.state, radioRepository.state, _optimisticSource) { bt, rad, opt ->
                    Triple(bt, rad, opt)
                }
            ) { logic, mcuSrc, broker, usb, (bt, rad, opt) ->
                if (lastObservedLogicSourceId != null && lastObservedLogicSourceId != logic.sourceId && opt != null) {
                    val expected = sourceTypeMatchesLogic(opt.first, logic.sourceId)
                    if (expected) {
                        _optimisticSource.value = null
                    }
                }
                lastObservedLogicSourceId = logic.sourceId

                val activeOpt = opt?.takeIf { (System.currentTimeMillis() - it.second) < 2_500L }?.first
                val resolvedSource = activeOpt ?: resolveActiveSource(logic.sourceId, logic.thirdSourceId, broker.btCallPhase)
                val (title, artist, album, playing) = when (resolvedSource) {
                    MediaSourceType.USB_MUSIC -> Quad(
                        usb.title.ifBlank { "" },
                        usb.artist,
                        usb.album,
                        usb.isPlaying
                    )
                    MediaSourceType.RADIO -> Quad(
                        rad.stationName.ifBlank { rad.formattedFrequency },
                        rad.radioText,
                        "",
                        rad.isPlaying
                    )
                    MediaSourceType.BLUETOOTH_MUSIC, MediaSourceType.PHONE_LINK -> {
                        val t = when {
                            bt.easyConnLinkActive && bt.easyConnTrackTitle.isNotBlank() -> bt.easyConnTrackTitle
                            bt.btTrackTitle.isNotBlank() -> bt.btTrackTitle
                            else -> ""
                        }
                        val a = when {
                            bt.easyConnLinkActive && bt.easyConnTrackArtist.isNotBlank() -> bt.easyConnTrackArtist
                            bt.btTrackArtist.isNotBlank() -> bt.btTrackArtist
                            else -> bt.btDeviceName
                        }
                        Quad(t, a, bt.btTrackAlbum, bt.isPlaying || bt.audioManagerMusicActive)
                    }
                    MediaSourceType.THIRD_PARTY -> Quad(
                        bt.btTrackTitle,
                        bt.btTrackArtist,
                        bt.btTrackAlbum,
                        bt.audioManagerMusicActive || bt.isPlaying
                    )
                    else -> Quad("", "", "", bt.audioManagerMusicActive)
                }

                MediaState(
                    activeSource = resolvedSource,
                    rawLogicSourceId = logic.sourceId,
                    rawThirdSourceId = logic.thirdSourceId,
                    mcuSourceId = mcuSrc,
                    hasAudioFocus = logic.focusState > 0,
                    isPlaying = playing,
                    title = title,
                    artist = artist,
                    album = album,
                    usbMounted = usb.usbMounted,
                    usbMountPath = usb.mountPaths.firstOrNull() ?: "",
                    usbTracks = usb.tracks,
                    btConnected = (broker.btConnected ?: false) || bt.btConnected,
                    btDeviceName = bt.btDeviceName,
                    btCallPhase = broker.btCallPhase,
                    btExperimentalAcquireActive = bt.experimentalAcquireActive,
                    easyConnMirrorActive = bt.easyConnMirrorActive,
                    easyConnLinkActive = bt.easyConnLinkActive,
                    radio = rad,
                    updatedAtMs = System.currentTimeMillis()
                )
            }.collect {
                _mediaState.value = it
            }
        }
    }

    fun refreshOnResume() {
        logicRepository.refreshSnapshot()
        usbMediaRepository.queryCurrentSnapshot()
        usbMediaRepository.refreshMountAndLibrary()
        bluetoothRepository.refreshCoarseState()
        systemStateRepository.readSysBtCallProperty()
    }

    fun onLogicMediaButton(event: LogicRepository.LogicMediaButtonEvent) {
        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT, 87, 90 -> nextCurrent()
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88, 89 -> prevCurrent()
            KeyEvent.KEYCODE_MEDIA_STOP, 86 -> stopCurrent()
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_HEADSETHOOK,
            85, 79, 126, 127 -> playPauseCurrent()
        }
    }

    fun selectSource(target: MediaSourceType, experimentalBtAcquireEnabled: Boolean = false) {
        val prev = _mediaState.value.activeSource
        _optimisticSource.value = target to System.currentTimeMillis()
        optimisticTimeoutJob?.cancel()
        optimisticTimeoutJob = scope.launch(Dispatchers.IO) {
            delay(2_500L)
            _optimisticSource.value = null
        }

        // Pause competing internal or external Android playback so source switches genuinely take over
        if (target != MediaSourceType.USB_MUSIC && (prev == MediaSourceType.USB_MUSIC || usbMediaRepository.state.value.isPlaying)) {
            usbMediaRepository.pause()
        }
        if (target != MediaSourceType.RADIO && (prev == MediaSourceType.RADIO || radioRepository.state.value.isPlaying)) {
            radioRepository.togglePlayPause(false)
        }
        if (target == MediaSourceType.RADIO || target == MediaSourceType.USB_MUSIC ||
            target == MediaSourceType.BLUETOOTH_MUSIC || target == MediaSourceType.AUX
        ) {
            if (prev == MediaSourceType.THIRD_PARTY || prev == MediaSourceType.VIDEO ||
                runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)
            ) {
                silenceCompetingAndroidApps(sendPauseKey = target != MediaSourceType.BLUETOOTH_MUSIC)
            }
        }

        when (target) {
            MediaSourceType.RADIO -> {
                logicRepository.setSourceId(0)
                radioRepository.activateRadioSource()
                radioRepository.togglePlayPause(true)
            }
            MediaSourceType.USB_MUSIC -> {
                logicRepository.setSourceId(1)
                usbMediaRepository.setMusicSource()
                usbMediaRepository.play()
            }
            MediaSourceType.BLUETOOTH_MUSIC -> {
                if (experimentalBtAcquireEnabled) {
                    bluetoothRepository.acquireExperimentalA2dp(true)
                }
                bluetoothRepository.acquireA2dpSource()
            }
            MediaSourceType.AUX -> logicRepository.setSourceId(11)
            MediaSourceType.PHONE_LINK -> logicRepository.setSourceId(12)
            MediaSourceType.VIDEO -> logicRepository.setSourceId(2)
            else -> {}
        }

        scope.launch(Dispatchers.IO) {
            delay(250L)
            logicRepository.refreshSnapshot()
            mcuRepository.readDomain3System()
            delay(450L)
            logicRepository.refreshSnapshot()
        }
    }

    private fun silenceCompetingAndroidApps(sendPauseKey: Boolean) {
        val am = audioManager ?: return
        scope.launch(Dispatchers.IO) {
            try {
                if (sendPauseKey) {
                    val t = SystemClock.uptimeMillis()
                    am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
                    delay(40L)
                    am.dispatchMediaKeyEvent(KeyEvent(t, t + 40L, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
                }
                val listener = AudioManager.OnAudioFocusChangeListener { }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        .setOnAudioFocusChangeListener(listener)
                        .build()
                    am.requestAudioFocus(req)
                    delay(120L)
                    am.abandonAudioFocusRequest(req)
                } else {
                    @Suppress("DEPRECATION")
                    am.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                    delay(120L)
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus(listener)
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun playPauseCurrent() {
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.playPause()
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(!_mediaState.value.radio.isPlaying)
            MediaSourceType.BLUETOOTH_MUSIC,
            MediaSourceType.PHONE_LINK,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.NONE,
            MediaSourceType.UNKNOWN -> bluetoothRepository.playPause()
            else -> bluetoothRepository.playPause()
        }
    }

    fun stopCurrent() {
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.pause()
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(false)
            else -> bluetoothRepository.stopPlayback()
        }
    }

    fun nextCurrent() {
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.next()
            MediaSourceType.RADIO -> radioRepository.seekNext()
            MediaSourceType.BLUETOOTH_MUSIC,
            MediaSourceType.PHONE_LINK,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.NONE,
            MediaSourceType.UNKNOWN -> bluetoothRepository.next()
            else -> bluetoothRepository.next()
        }
    }

    fun prevCurrent() {
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.prev()
            MediaSourceType.RADIO -> radioRepository.seekPrevExperimental()
            MediaSourceType.BLUETOOTH_MUSIC,
            MediaSourceType.PHONE_LINK,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.NONE,
            MediaSourceType.UNKNOWN -> bluetoothRepository.previous()
            else -> bluetoothRepository.previous()
        }
    }

    fun btPlayPause(experimentalBtAcquireEnabled: Boolean = false) {
        if (_mediaState.value.activeSource != MediaSourceType.BLUETOOTH_MUSIC) {
            selectSource(MediaSourceType.BLUETOOTH_MUSIC, experimentalBtAcquireEnabled)
        }
        bluetoothRepository.playPause()
    }

    fun btStop(experimentalBtAcquireEnabled: Boolean = false) {
        if (_mediaState.value.activeSource != MediaSourceType.BLUETOOTH_MUSIC) {
            selectSource(MediaSourceType.BLUETOOTH_MUSIC, experimentalBtAcquireEnabled)
        }
        bluetoothRepository.stopPlayback()
    }

    fun btNext(experimentalBtAcquireEnabled: Boolean = false) {
        if (_mediaState.value.activeSource != MediaSourceType.BLUETOOTH_MUSIC) {
            selectSource(MediaSourceType.BLUETOOTH_MUSIC, experimentalBtAcquireEnabled)
        }
        bluetoothRepository.next()
    }

    fun btPrev(experimentalBtAcquireEnabled: Boolean = false) {
        if (_mediaState.value.activeSource != MediaSourceType.BLUETOOTH_MUSIC) {
            selectSource(MediaSourceType.BLUETOOTH_MUSIC, experimentalBtAcquireEnabled)
        }
        bluetoothRepository.previous()
    }

    private fun sourceTypeMatchesLogic(source: MediaSourceType, logicId: Int): Boolean = when (source) {
        MediaSourceType.RADIO -> logicId == 0
        MediaSourceType.USB_MUSIC -> logicId == 1
        MediaSourceType.VIDEO -> logicId == 2
        MediaSourceType.BLUETOOTH_MUSIC -> logicId == 3
        MediaSourceType.AUX -> logicId == 11
        MediaSourceType.PHONE_LINK -> logicId == 12
        else -> false
    }

    private fun resolveActiveSource(logicSourceId: Int, thirdSourceId: Int, callPhase: BtCallPhase): MediaSourceType {
        if (callPhase == BtCallPhase.OUTGOING_OR_ACTIVE || thirdSourceId == 13) {
            return MediaSourceType.BT_CALL
        }
        return MediaSourceType.fromLogicId(logicSourceId)
    }

    fun stop() {
        optimisticTimeoutJob?.cancel()
        usbMediaRepository.stop()
        bluetoothRepository.stop()
    }

    private data class Quad(val a: String, val b: String, val c: String, val d: Boolean)
}
