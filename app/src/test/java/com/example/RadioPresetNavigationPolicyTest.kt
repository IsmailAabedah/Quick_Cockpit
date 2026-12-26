package com.example

import com.example.data.RadioFavoriteEntity
import com.example.media.RadioPresetNavigationPolicy
import com.example.media.RadioRepository
import com.example.media.RadioSnapshotParser
import com.example.model.MediaSourceType
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RadioPresetNavigationPolicyTest {

    @Test
    fun presetNavigationStaysInsideCurrentBandAndWrapsAtBothEnds() {
        val favorites = listOf(
            RadioFavoriteEntity(band = RadioRepository.BAND_FM, frequencyRaw = 8810, label = "FM 88.1"),
            RadioFavoriteEntity(band = RadioRepository.BAND_AM, frequencyRaw = 999, label = "AM 999"),
            RadioFavoriteEntity(band = RadioRepository.BAND_FM, frequencyRaw = 9050, label = "FM 90.5"),
            RadioFavoriteEntity(band = RadioRepository.BAND_FM, frequencyRaw = 10120, label = "FM 101.2")
        )

        assertEquals(9050, RadioPresetNavigationPolicy.nextStation(
            favorites, RadioRepository.BAND_FM, 8810, true
        )?.frequencyRaw)
        assertEquals(8810, RadioPresetNavigationPolicy.nextStation(
            favorites, RadioRepository.BAND_FM, 9050, false
        )?.frequencyRaw)
        assertEquals(8810, RadioPresetNavigationPolicy.nextStation(
            favorites, RadioRepository.BAND_FM, 10800, true
        )?.frequencyRaw)
        assertEquals(10120, RadioPresetNavigationPolicy.nextStation(
            favorites, RadioRepository.BAND_FM, 8750, false
        )?.frequencyRaw)
        assertEquals(999, RadioPresetNavigationPolicy.nextStation(
            favorites, RadioRepository.BAND_AM, 0, true
        )?.frequencyRaw)
    }

    @Test
    fun steeringRoutingUsesLiveLogicWhenCombinedMediaStateLags() {
        assertTrue(
            RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
                logicSourceId = MediaSourceType.RADIO.logicSourceId,
                previousLogicSourceId = MediaSourceType.USB_MUSIC.logicSourceId,
                resolvedSource = MediaSourceType.USB_MUSIC,
                radioIsActive = false,
                optimisticSource = null,
                optimisticSourceAtMs = null,
                nowMs = 10_000L,
                callActive = false
            )
        )
        assertFalse(
            RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
                logicSourceId = MediaSourceType.USB_MUSIC.logicSourceId,
                previousLogicSourceId = MediaSourceType.RADIO.logicSourceId,
                resolvedSource = MediaSourceType.RADIO,
                radioIsActive = true,
                optimisticSource = null,
                optimisticSourceAtMs = null,
                nowMs = 10_000L,
                callActive = false
            )
        )
    }

    @Test
    fun recentOptimisticSelectionWinsUntilLogicConfirmsTheNewSource() {
        // While Logic is still on the source from which the user initiated the switch,
        // the fresh explicit Radio transition remains authoritative.
        assertTrue(
            RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
                logicSourceId = MediaSourceType.USB_MUSIC.logicSourceId,
                previousLogicSourceId = MediaSourceType.USB_MUSIC.logicSourceId,
                resolvedSource = MediaSourceType.USB_MUSIC,
                radioIsActive = false,
                optimisticSource = MediaSourceType.RADIO,
                optimisticSourceAtMs = 9_000L,
                nowMs = 10_000L,
                callActive = false
            )
        )
        // Once a later concrete Logic callback establishes another source, stale optimism loses.
        assertFalse(
            RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
                logicSourceId = MediaSourceType.USB_MUSIC.logicSourceId,
                previousLogicSourceId = MediaSourceType.RADIO.logicSourceId,
                resolvedSource = MediaSourceType.RADIO,
                radioIsActive = true,
                optimisticSource = MediaSourceType.RADIO,
                optimisticSourceAtMs = 9_000L,
                nowMs = 10_000L,
                callActive = false
            )
        )
        // A later concrete Radio source is trusted over an older USB selection request.
        assertTrue(
            RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
                logicSourceId = MediaSourceType.RADIO.logicSourceId,
                previousLogicSourceId = MediaSourceType.USB_MUSIC.logicSourceId,
                resolvedSource = MediaSourceType.RADIO,
                radioIsActive = true,
                optimisticSource = MediaSourceType.USB_MUSIC,
                optimisticSourceAtMs = 9_000L,
                nowMs = 10_000L,
                callActive = false
            )
        )
        assertFalse(
            RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
                logicSourceId = MediaSourceType.USB_MUSIC.logicSourceId,
                previousLogicSourceId = MediaSourceType.USB_MUSIC.logicSourceId,
                resolvedSource = MediaSourceType.RADIO,
                radioIsActive = true,
                optimisticSource = MediaSourceType.RADIO,
                optimisticSourceAtMs = 6_000L,
                nowMs = 10_000L,
                callActive = false
            )
        )
    }
    @Test
    fun unknownLogicSourceUsesRadioFallbackOnlyWhileTunerIsActive() {
        assertTrue(
            RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
                logicSourceId = MediaSourceType.NONE.logicSourceId,
                previousLogicSourceId = null,
                resolvedSource = MediaSourceType.RADIO,
                radioIsActive = true,
                optimisticSource = null,
                optimisticSourceAtMs = null,
                nowMs = 10_000L,
                callActive = false
            )
        )
        assertFalse(
            RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
                logicSourceId = MediaSourceType.NONE.logicSourceId,
                previousLogicSourceId = null,
                resolvedSource = MediaSourceType.RADIO,
                radioIsActive = false,
                optimisticSource = null,
                optimisticSourceAtMs = null,
                nowMs = 10_000L,
                callActive = false
            )
        )
    }

    @Test
    fun callOwnershipPreventsRadioSteeringInterception() {
        assertFalse(
            RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
                logicSourceId = MediaSourceType.RADIO.logicSourceId,
                previousLogicSourceId = MediaSourceType.USB_MUSIC.logicSourceId,
                resolvedSource = MediaSourceType.RADIO,
                radioIsActive = true,
                optimisticSource = MediaSourceType.RADIO,
                optimisticSourceAtMs = 9_900L,
                nowMs = 10_000L,
                callActive = true
            )
        )
    }

    @Test
    fun onlyResolvedRadioUsesSavedPresetNavigationForSteeringWheelKeys() {
        assertTrue(RadioPresetNavigationPolicy.usesSavedPresets(MediaSourceType.RADIO))
        listOf(
            MediaSourceType.USB_MUSIC,
            MediaSourceType.BLUETOOTH_MUSIC,
            MediaSourceType.PHONE_LINK,
            MediaSourceType.AUX,
            MediaSourceType.VIDEO,
            MediaSourceType.BT_CALL,
            MediaSourceType.VOICE,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.NONE,
            MediaSourceType.UNKNOWN
        ).forEach { source ->
            assertFalse("$source must retain the generic transport route", RadioPresetNavigationPolicy.usesSavedPresets(source))
        }
    }

    @Test
    fun noCurrentBandPresetReturnsNoTargetAndDoesNotBorrowOtherBandStations() {
        assertNull(
            RadioPresetNavigationPolicy.nextStation(
                favorites = listOf(
                    RadioFavoriteEntity(
                        band = RadioRepository.BAND_AM,
                        frequencyRaw = 999,
                        label = "AM 999"
                    )
                ),
                band = RadioRepository.BAND_FM,
                currentFrequency = 9800,
                forward = true
            )
        )
    }

    @Test
    fun staleRadioMediaStateDefersGenericNonRadioDispatch() {
        assertTrue(
            RadioPresetNavigationPolicy.shouldWaitForGenericSourceResolution(
                resolvedSource = MediaSourceType.RADIO,
                useRadioPresets = false
            )
        )
        assertFalse(
            RadioPresetNavigationPolicy.shouldWaitForGenericSourceResolution(
                resolvedSource = MediaSourceType.RADIO,
                useRadioPresets = true
            )
        )
        assertFalse(
            RadioPresetNavigationPolicy.shouldWaitForGenericSourceResolution(
                resolvedSource = MediaSourceType.USB_MUSIC,
                useRadioPresets = false
            )
        )
    }

    @Test
    fun singleCurrentPresetHasNoDifferentPresetTargetAndInvalidFrequenciesAreIgnored() {
        val onlyCurrent = RadioFavoriteEntity(
            band = RadioRepository.BAND_FM,
            frequencyRaw = 9800,
            label = "FM 98.0"
        )
        assertNull(
            RadioPresetNavigationPolicy.nextStation(
                favorites = listOf(onlyCurrent),
                band = RadioRepository.BAND_FM,
                currentFrequency = 9800,
                forward = true
            )
        )
        assertEquals(
            9050,
            RadioPresetNavigationPolicy.nextStation(
                favorites = listOf(
                    onlyCurrent,
                    RadioFavoriteEntity(
                        band = RadioRepository.BAND_FM,
                        frequencyRaw = 9050,
                        label = "FM 90.5"
                    ),
                    RadioFavoriteEntity(
                        band = RadioRepository.BAND_FM,
                        frequencyRaw = 12000,
                        label = "Invalid FM"
                    )
                ),
                band = RadioRepository.BAND_FM,
                currentFrequency = 9800,
                forward = false
            )?.frequencyRaw
        )
    }

    @Test
    fun bankTagsUseSixSlotsPerBandWhileFavoritesStayInOneList() {
        val fm = (0..12).map {
            RadioFavoriteEntity(
                band = RadioRepository.BAND_FM,
                frequencyRaw = 8750 + it * 10,
                label = "FM $it"
            )
        }
        val am = (0..6).map {
            RadioFavoriteEntity(
                band = RadioRepository.BAND_AM,
                frequencyRaw = 522 + it * 9,
                label = "AM $it"
            )
        }

        assertEquals("FM1", RadioPresetNavigationPolicy.bankLabel(fm, fm[0]))
        assertEquals("FM2", RadioPresetNavigationPolicy.bankLabel(fm, fm[6]))
        assertEquals("FM3", RadioPresetNavigationPolicy.bankLabel(fm, fm[12]))
        assertEquals("AM2", RadioPresetNavigationPolicy.bankLabel(am, am[6]))
    }

    @Test
    fun radioSnapshotSeparatesDirectionalSeekFromAutomaticBandScan() {
        val fm = RadioSnapshotParser.parse(
            JSONObject()
                .put("freq", 10510)
                .put("getfreq", 10510)
                .put("RADIO_SREACH_STATE", 1)
                .put("aps", 0)
                .put("scan", 0)
        )
        assertEquals(RadioRepository.BAND_FM, fm.band)
        assertTrue(fm.isSeeking)
        assertFalse(fm.isAutoScanning)
        assertTrue(fm.isScanning)
        val independentMcuScan = RadioSnapshotParser.parse(
            JSONObject()
                .put("freq", 10510)
                .put("getfreq", 10510)
                .put("aps", 0)
                .put("scan", 1)
        )
        assertFalse(independentMcuScan.isAutoScanning)

        val am = RadioSnapshotParser.parse(
            JSONObject()
                .put("freq", RadioRepository.encodeAmFrequency(999))
                .put("getfreq", 999)
                .put("RADIO_SREACH_STATE", 0)
                .put("aps", 1)
                .put("scan", 0)
                .put("HAVESIG", 1)
                .put("LAGEL_FREG", 999)
        )
        assertEquals(RadioRepository.BAND_AM, am.band)
        assertEquals(999, am.frequencyRaw)
        assertTrue(am.isAutoScanning)
        assertFalse(am.isSeeking)
        assertTrue(am.hasSignal)
        assertEquals(
            999,
            RadioSnapshotParser.legalFrequency(
                JSONObject().put("HAVESIG", 1).put("LAGEL_FREG", 999),
                RadioRepository.BAND_AM
            )
        )
    }

}
