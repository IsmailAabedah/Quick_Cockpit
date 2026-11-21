package com.example.media

import com.example.model.BtCallPhase
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.vehicle.LogicRepository
import com.example.vehicle.McuRepository
import com.example.vehicle.SystemStateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Coordinates actual active audio source from Logic, MCU cross-check, USB, Bluetooth, and Radio
 * without seizing audio focus on launcher resume.
 */
class MediaSourceCoordinator(
    private val logicRepository: LogicRepository,
    private val mcuRepository: McuRepository,
    private val systemStateRepository: SystemStateRepository,
    val usbMediaRepository: UsbMediaRepository,
    val bluetoothRepository: BluetoothRepository,
    val radioRepository: RadioRepository,
    private val scope: CoroutineScope
) {
    private val _mediaState = MutableStateFlow(MediaState())
    val mediaState: StateFlow<MediaState> = _mediaState.asStateFlow()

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
                combine(bluetoothRepository.state, radioRepository.state) { bt, rad -> bt to rad }
            ) { logic, mcuSrc, broker, usb, (bt, rad) ->
                val resolvedSource = resolveActiveSource(logic.sourceId, logic.thirdSourceId, broker.btCallPhase)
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
                        val t = if (bt.easyConnLinkActive && bt.easyConnTrackTitle.isNotBlank()) bt.easyConnTrackTitle else ""
                        val a = if (bt.easyConnLinkActive && bt.easyConnTrackArtist.isNotBlank()) bt.easyConnTrackArtist else bt.btDeviceName
                        Quad(t, a, "", false)
                    }
                    else -> Quad("", "", "", false)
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

    fun selectSource(target: MediaSourceType, experimentalBtAcquireEnabled: Boolean) {
        when (target) {
            MediaSourceType.RADIO -> radioRepository.activateRadioSource()
            MediaSourceType.USB_MUSIC -> usbMediaRepository.setMusicSource()
            MediaSourceType.BLUETOOTH_MUSIC -> {
                if (experimentalBtAcquireEnabled) {
                    bluetoothRepository.acquireExperimentalA2dp(true)
                } else {
                    logicRepository.setSourceId(3)
                }
            }
            MediaSourceType.AUX -> logicRepository.setSourceId(11)
            MediaSourceType.PHONE_LINK -> logicRepository.setSourceId(12)
            else -> {}
        }
    }

    fun playPauseCurrent() {
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.playPause()
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(!_mediaState.value.radio.isPlaying)
            MediaSourceType.BLUETOOTH_MUSIC, MediaSourceType.THIRD_PARTY -> bluetoothRepository.playPause()
            else -> bluetoothRepository.playPause()
        }
    }

    fun nextCurrent() {
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.next()
            MediaSourceType.RADIO -> radioRepository.seekNext()
            MediaSourceType.BLUETOOTH_MUSIC, MediaSourceType.THIRD_PARTY -> bluetoothRepository.next()
            else -> bluetoothRepository.next()
        }
    }

    fun prevCurrent() {
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.prev()
            MediaSourceType.RADIO -> radioRepository.seekPrevExperimental()
            MediaSourceType.BLUETOOTH_MUSIC, MediaSourceType.THIRD_PARTY -> bluetoothRepository.previous()
            else -> bluetoothRepository.previous()
        }
    }

    private fun resolveActiveSource(logicSourceId: Int, thirdSourceId: Int, callPhase: BtCallPhase): MediaSourceType {
        if (callPhase == BtCallPhase.OUTGOING_OR_ACTIVE || thirdSourceId == 13) {
            return MediaSourceType.BT_CALL
        }
        return MediaSourceType.fromLogicId(logicSourceId)
    }

    fun stop() {
        usbMediaRepository.stop()
        bluetoothRepository.stop()
    }

    private data class Quad(val a: String, val b: String, val c: String, val d: Boolean)
}
