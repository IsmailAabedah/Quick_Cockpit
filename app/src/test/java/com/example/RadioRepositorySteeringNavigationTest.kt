package com.example

import com.example.data.RadioFavoriteDao
import com.example.data.RadioFavoriteEntity
import com.example.media.RadioPresetStepResult
import com.example.media.RadioRepository
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.LogicRepository
import com.example.vehicle.McuRepository
import com.example.vehicle.RadioMcuPort
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RadioRepositorySteeringNavigationTest {

    @Test
    fun nextAndPreviousTuneSavedPresetsAndVerifyTunerReadback() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 8810)
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(
                favorite(RadioRepository.BAND_FM, 8810),
                favorite(RadioRepository.BAND_FM, 9050),
                favorite(RadioRepository.BAND_FM, 10120)
            ),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            RadioPresetStepResult.PRESET_CONFIRMED,
            repository.stepToSavedPresetNow(forward = true)
        )
        assertEquals(9050, mcu.currentFrequency)
        assertEquals(
            RadioPresetStepResult.PRESET_CONFIRMED,
            repository.stepToSavedPresetNow(forward = false)
        )
        assertEquals(8810, mcu.currentFrequency)

        val tuneCommands = mcu.commands.filter { it.first == McuRepository.DOMAIN_RADIO && it.second.has("freq") }
        assertEquals(2, tuneCommands.size)
        assertEquals(9050, tuneCommands.first().second.optInt("freq"))
        assertEquals(8810, tuneCommands.last().second.optInt("freq"))
    }

    @Test
    fun singleSavedStationAlreadyTunedFallsBackToOneDirectionalSeekWithoutAps() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 9800)
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(favorite(RadioRepository.BAND_FM, 9800)),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            RadioPresetStepResult.DIRECTIONAL_SEEK_CONFIRMED,
            repository.stepToSavedPresetNow(forward = true)
        )
        assertEquals(9810, mcu.currentFrequency)
        assertTrue(mcu.commands.any { it.first == McuRepository.DOMAIN_HARD_KEY && it.second.has("RADIO_SREACH_R") })
        assertFalse(mcu.commands.any { it.first == McuRepository.DOMAIN_RADIO && it.second.has("aps") })
    }

    @Test
    fun singleSavedStationNotCurrentlyTunedIsSelectedNormally() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 9800)
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(favorite(RadioRepository.BAND_FM, 10120)),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            RadioPresetStepResult.PRESET_CONFIRMED,
            repository.stepToSavedPresetNow(forward = false)
        )
        assertEquals(10120, mcu.currentFrequency)
        assertFalse(mcu.commands.any { it.first == McuRepository.DOMAIN_HARD_KEY })
    }

    @Test
    fun failedDirectionalSeekReturnsNoStationAndNeverStartsAps() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 9800).apply {
            directionalSeekFindsStation = false
        }
        val repository = createRepository(
            mcu = mcu,
            favorites = emptyList(),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler),
            clockMs = { testScheduler.currentTime }
        )

        assertEquals(
            RadioPresetStepResult.NO_STATION_FOUND,
            repository.stepToSavedPresetNow(forward = true)
        )
        assertFalse(mcu.commands.any { it.second.has("aps") })
    }

    @Test
    fun emptyCurrentBandUsesDirectionalSeekAndDoesNotStartFullBandAps() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 9800)
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(favorite(RadioRepository.BAND_AM, 999)),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            RadioPresetStepResult.DIRECTIONAL_SEEK_CONFIRMED,
            repository.stepToSavedPresetNow(forward = false)
        )
        assertEquals(9790, mcu.currentFrequency)
        assertTrue(mcu.commands.any { it.first == McuRepository.DOMAIN_HARD_KEY && it.second.has("RADIO_SREACH_L") })
        assertFalse(mcu.commands.any { it.second.has("aps") })
    }

    @Test
    fun dashboardEmptyPresetFallbackRetainsExplicitApsPopulationPath() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 9800)
        val repository = createRepository(
            mcu = mcu,
            favorites = emptyList(),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler),
            clockMs = { testScheduler.currentTime }
        )

        assertEquals(
            RadioPresetStepResult.APS_NOT_COMPLETED,
            repository.stepToSavedPresetNow(
                forward = true,
                allowApsWhenNoSavedStations = true
            )
        )
        assertTrue(mcu.commands.any { it.first == McuRepository.DOMAIN_RADIO && it.second.has("aps") })
        assertTrue(mcu.commands.any { it.first == McuRepository.DOMAIN_RADIO && it.second.has("stop_scan") })
    }

    @Test
    fun amPresetsKeepBandEncodingAndNeverBorrowFmStations() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_AM, 999)
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(
                favorite(RadioRepository.BAND_FM, 9050),
                favorite(RadioRepository.BAND_AM, 999),
                favorite(RadioRepository.BAND_AM, 1080)
            ),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            RadioPresetStepResult.PRESET_CONFIRMED,
            repository.stepToSavedPresetNow(forward = true)
        )
        assertEquals(RadioRepository.BAND_AM, mcu.currentBand)
        assertEquals(1080, mcu.currentFrequency)
        val tune = mcu.commands.last { it.first == McuRepository.DOMAIN_RADIO && it.second.has("freq") }
        assertEquals(RadioRepository.encodeAmFrequency(1080), tune.second.optInt("freq"))
    }

    @Test
    fun acceptedTuneWithStaleReadbackIsNotReportedAsSuccessful() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 8810).apply {
            applyTuneCommands = false
        }
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(
                favorite(RadioRepository.BAND_FM, 8810),
                favorite(RadioRepository.BAND_FM, 9050)
            ),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            RadioPresetStepResult.TUNE_NOT_CONFIRMED,
            repository.stepToSavedPresetNow(forward = true)
        )
        assertEquals(8810, mcu.currentFrequency)
        assertTrue(mcu.commands.any { it.first == McuRepository.DOMAIN_RADIO && it.second.has("freq") })
    }

    @Test
    fun unavailableFreshSnapshotDoesNotUseStaleStateOrSendCommands() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 8810).apply {
            snapshotAvailable = false
        }
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(
                favorite(RadioRepository.BAND_FM, 8810),
                favorite(RadioRepository.BAND_FM, 9050)
            ),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            RadioPresetStepResult.SNAPSHOT_UNAVAILABLE,
            repository.stepToSavedPresetNow(forward = true)
        )
        assertTrue(mcu.commands.isEmpty())
    }

    @Test
    fun rapidSteeringStepsAreSerializedAndEachUsesTheLatestConfirmedFrequency() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 8810)
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(
                favorite(RadioRepository.BAND_FM, 8810),
                favorite(RadioRepository.BAND_FM, 9050),
                favorite(RadioRepository.BAND_FM, 10120)
            ),
            scope = this,
            dispatcher = dispatcher
        )

        val first = repository.stepToSavedPreset(forward = true)
        val second = repository.stepToSavedPreset(forward = true)
        advanceUntilIdle()
        first.join()
        second.join()

        assertEquals(10120, mcu.currentFrequency)
        val targets = mcu.commands
            .filter { it.first == McuRepository.DOMAIN_RADIO && it.second.has("freq") }
            .map { it.second.optInt("freq") }
        assertEquals(listOf(9050, 10120), targets)
    }

    @Test
    fun activeApsScanPreventsPresetAndSeekCommands() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 9800).apply {
            setExternalApsActive(true)
        }
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(
                favorite(RadioRepository.BAND_FM, 9800),
                favorite(RadioRepository.BAND_FM, 10120)
            ),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            RadioPresetStepResult.RADIO_BUSY,
            repository.stepToSavedPresetNow(forward = true)
        )
        assertTrue(mcu.commands.isEmpty())
    }

    @Test
    fun activeDirectionalSeekPreventsOverlappingPresetCommands() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 9800).apply {
            setExternalSeekActive(true)
        }
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(
                favorite(RadioRepository.BAND_FM, 9800),
                favorite(RadioRepository.BAND_FM, 10120)
            ),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            RadioPresetStepResult.RADIO_BUSY,
            repository.stepToSavedPresetNow(forward = false)
        )
        assertTrue(mcu.commands.isEmpty())
    }

    @Test
    fun missingFavoritesDaoIsDatabaseUnavailableRatherThanEmptyBand() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 9800)
        val repository = createRepository(
            mcu = mcu,
            favorites = emptyList(),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler),
            withDao = false
        )

        assertEquals(
            RadioPresetStepResult.DATABASE_UNAVAILABLE,
            repository.stepToSavedPresetNow(forward = true)
        )
        assertTrue(mcu.commands.isEmpty())
    }

    @Test
    fun rejectedTuneCommandIsNotReportedAsConfirmed() = runTest {
        val mcu = FakeRadioMcuPort(RadioRepository.BAND_FM, 8810).apply {
            acceptCommands = false
        }
        val repository = createRepository(
            mcu = mcu,
            favorites = listOf(
                favorite(RadioRepository.BAND_FM, 8810),
                favorite(RadioRepository.BAND_FM, 9050)
            ),
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            RadioPresetStepResult.TUNE_NOT_CONFIRMED,
            repository.stepToSavedPresetNow(forward = true)
        )
        assertEquals(8810, mcu.currentFrequency)
    }

    private fun createRepository(
        mcu: FakeRadioMcuPort,
        favorites: List<RadioFavoriteEntity>,
        scope: CoroutineScope,
        dispatcher: CoroutineDispatcher,
        withDao: Boolean = true,
        clockMs: () -> Long = { android.os.SystemClock.elapsedRealtime() }
    ): RadioRepository {
        val diagnostics = DiagnosticCenter()
        val logic = LogicRepository(diagnostics, scope, dispatcher)
        return RadioRepository(
            mcuRepository = mcu,
            logicRepository = logic,
            diagnostics = diagnostics,
            scope = scope,
            ioDispatcher = dispatcher,
            radioFavoriteDao = if (withDao) FakeRadioFavoriteDao(favorites) else null,
            clockMs = clockMs
        )
    }

    private fun favorite(band: Int, frequency: Int) = RadioFavoriteEntity(
        band = band,
        frequencyRaw = frequency,
        label = if (band == RadioRepository.BAND_AM) "$frequency kHz AM" else "$frequency FM"
    )

    private class FakeRadioFavoriteDao(initial: List<RadioFavoriteEntity>) : RadioFavoriteDao {
        private val rows = MutableStateFlow(initial)

        override fun observeAll(): Flow<List<RadioFavoriteEntity>> = rows

        override suspend fun getForBand(band: Int): List<RadioFavoriteEntity> =
            rows.value.filter { it.band == band }.sortedBy { it.frequencyRaw }

        override suspend fun findByBandAndFrequency(band: Int, frequencyRaw: Int): RadioFavoriteEntity? =
            rows.value.firstOrNull { it.band == band && it.frequencyRaw == frequencyRaw }

        override suspend fun insert(fav: RadioFavoriteEntity): Long {
            val nextId = (rows.value.maxOfOrNull { it.id } ?: 0L) + 1L
            rows.value = rows.value.filterNot { it.band == fav.band && it.frequencyRaw == fav.frequencyRaw } + fav.copy(id = nextId)
            return nextId
        }

        override suspend fun insertIfAbsent(fav: RadioFavoriteEntity): Long {
            if (findByBandAndFrequency(fav.band, fav.frequencyRaw) != null) return -1L
            return insert(fav)
        }

        override suspend fun deleteById(id: Long): Int {
            val next = rows.value.filterNot { it.id == id }
            val deleted = rows.value.size - next.size
            rows.value = next
            return deleted
        }
    }

    private class FakeRadioMcuPort(
        initialBand: Int,
        initialFrequency: Int
    ) : RadioMcuPort {
        private val _radioJson = MutableStateFlow<JSONObject?>(snapshot(initialBand, initialFrequency))
        override val radioJson: StateFlow<JSONObject?> = _radioJson.asStateFlow()

        val commands = mutableListOf<Pair<Int, JSONObject>>()
        var currentBand: Int = initialBand
            private set
        var currentFrequency: Int = initialFrequency
            private set
        var snapshotAvailable = true
        var acceptCommands = true
        var applyTuneCommands = true
        var directionalSeekFindsStation = true
        private var externalApsActive = false
        private var externalSeekActive = false

        fun setExternalApsActive(active: Boolean) {
            externalApsActive = active
            _radioJson.value = snapshot(currentBand, currentFrequency)
        }

        fun setExternalSeekActive(active: Boolean) {
            externalSeekActive = active
            _radioJson.value = snapshot(currentBand, currentFrequency)
        }

        override suspend fun sendRadioCommand(domain: Int, payload: JSONObject): Boolean {
            commands += domain to JSONObject(payload.toString())
            if (!acceptCommands) return false

            if (domain == McuRepository.DOMAIN_RADIO && payload.has("freq")) {
                if (applyTuneCommands) {
                    val encoded = payload.optInt("freq")
                    val band = (encoded ushr 14) and 0x3
                    currentBand = if (band == RadioRepository.BAND_AM) RadioRepository.BAND_AM else RadioRepository.BAND_FM
                    currentFrequency = if (currentBand == RadioRepository.BAND_AM) encoded and 0x3fff else encoded
                    _radioJson.value = snapshot(currentBand, currentFrequency)
                }
            }

            if (domain == McuRepository.DOMAIN_HARD_KEY && directionalSeekFindsStation) {
                val direction = when {
                    payload.has("RADIO_SREACH_R") -> 1
                    payload.has("RADIO_SREACH_L") -> -1
                    else -> 0
                }
                if (direction != 0) {
                    val step = if (currentBand == RadioRepository.BAND_AM) RadioRepository.AM_STEP else RadioRepository.FM_STEP
                    val range = if (currentBand == RadioRepository.BAND_AM) {
                        RadioRepository.AM_MIN..RadioRepository.AM_MAX
                    } else {
                        RadioRepository.FM_MIN..RadioRepository.FM_MAX
                    }
                    currentFrequency = (currentFrequency + direction * step).let {
                        when {
                            it > range.last -> range.first
                            it < range.first -> range.last
                            else -> it
                        }
                    }
                    _radioJson.value = snapshot(currentBand, currentFrequency)
                }
            }
            return true
        }

        override fun readDomain1Radio(): JSONObject? {
            if (!snapshotAvailable) return null
            return _radioJson.value?.let { JSONObject(it.toString()) }
        }

        private fun snapshot(band: Int, frequency: Int): JSONObject {
            val encoded = if (band == RadioRepository.BAND_AM) {
                RadioRepository.encodeAmFrequency(frequency)
            } else {
                frequency
            }
            return JSONObject()
                .put("freq", encoded)
                .put("getfreq", frequency)
                .put("HAVESIG", 1)
                .put("LAGEL_FREG", frequency)
                .put("RADIO_SREACH_STATE", if (externalSeekActive) 1 else 0)
                .put("aps", if (externalApsActive) 1 else 0)
                .put("RADIO_PLAYSTATE", 0)
        }
    }
}
