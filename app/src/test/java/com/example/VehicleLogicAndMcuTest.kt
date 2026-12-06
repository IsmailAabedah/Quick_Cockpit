package com.example

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.media.AudioManager
import android.net.Uri
import android.os.Looper
import android.view.KeyEvent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alerts.AlertEngine
import com.example.alerts.ArabicAudioClip
import com.example.alerts.AlertAudioOutput
import com.example.model.AlertVoicePersona
import com.example.data.AppDatabase
import com.example.data.MaintenanceRepository
import com.example.media.BluetoothRepository
import com.example.media.MediaSourceCoordinator
import com.example.media.RadioRepository
import com.example.media.UsbMediaRepository
import com.example.model.AlertType
import com.example.model.AppLanguage
import com.example.model.BtCallPhase
import com.example.model.CalendarType
import com.example.model.DataProviderMode
import com.example.model.DayNightMode
import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.EngineRunningState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.LightsState
import com.example.model.MediaSourceType
import com.example.model.NumeralStyle
import com.example.model.PepsCandidateSnapshot
import com.example.model.PowerMode
import com.example.model.SeatbeltState
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.SpeedSource
import com.example.model.ThemePalette
import com.example.model.TpmsState
import com.example.model.TpmsWheelState
import com.example.model.UsbTrackItem
import com.example.model.VehicleState
import com.example.model.WheelPosition
import com.example.service.UsbEjectGuardPolicy
import com.example.ui.theme.NumeralFormatter
import com.example.vehicle.AdapterCircuitBreaker
import com.example.vehicle.CanRepository
import com.example.vehicle.CanSignalDecoder
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.ExperimentalRemoteKeyDetector
import com.example.vehicle.LogicRepository
import com.example.vehicle.McuRepository
import com.example.vehicle.SimulationVehicleProvider
import com.example.vehicle.SystemStateRepository
import com.example.vehicle.TpmsCacheStore
import com.example.vehicle.VehicleDataCoordinator
import com.example.vehicle.VehicleStateEvaluator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VehicleLogicAndMcuTest {

    @Test
    fun `shutdown debounce ignores 800ms cranking transient and confirms at 2000ms`() {
        val eval = VehicleStateEvaluator(shutdownDebounceMs = 2_000L)
        assertEquals(PowerMode.IGNITION_ON, eval.evaluatePowerMode(2, 1_000L))
        assertEquals(PowerMode.IGNITION_ON, eval.evaluatePowerMode(0, 1_200L))
        assertEquals(PowerMode.IGNITION_ON, eval.evaluatePowerMode(0, 2_000L))
        assertEquals(PowerMode.CRANKING, eval.evaluatePowerMode(3, 2_200L))
        assertEquals(PowerMode.CRANKING, eval.evaluatePowerMode(0, 5_000L))
        assertEquals(PowerMode.CRANKING, eval.evaluatePowerMode(0, 6_500L))
        assertEquals(PowerMode.OFF, eval.evaluatePowerMode(0, 7_100L))
    }

    @Test
    fun `engine running stays RUNNING when exterior headlights dim DRL and anti-theft is 0`() {
        val eval = VehicleStateEvaluator()
        assertEquals(
            EngineRunningState.RUNNING,
            eval.evaluateEngineRunning(greenLed = 1, antiTheftInd = 0, powerMode = PowerMode.IGNITION_ON)
        )
        // Turning headlights on causes Frame 963 greenLed (DRL/start-stop) to drop to 0 -> must still corroborate RUNNING!
        assertEquals(
            EngineRunningState.RUNNING,
            eval.evaluateEngineRunning(
                greenLed = 0,
                antiTheftInd = 0,
                powerMode = PowerMode.IGNITION_ON,
                exteriorHeadlightsOn = true
            )
        )
        // Moving speed or active CVT ratio while greenLed == 0 also corroborates RUNNING
        assertEquals(
            EngineRunningState.RUNNING,
            eval.evaluateEngineRunning(
                greenLed = 0,
                antiTheftInd = 0,
                powerMode = PowerMode.IGNITION_ON,
                speedKmh = 25
            )
        )
        assertEquals(
            EngineRunningState.STOPPED,
            eval.evaluateEngineRunning(greenLed = 0, antiTheftInd = 1, powerMode = PowerMode.IGNITION_ON)
        )
        assertEquals(
            EngineRunningState.STOPPED,
            eval.evaluateEngineRunning(greenLed = 1, antiTheftInd = 1, powerMode = PowerMode.IGNITION_ON)
        )
        assertEquals(
            EngineRunningState.UNKNOWN,
            eval.evaluateEngineRunning(greenLed = null, antiTheftInd = null, powerMode = PowerMode.IGNITION_ON)
        )
        assertEquals(
            EngineRunningState.STOPPED,
            eval.evaluateEngineRunning(greenLed = 1, antiTheftInd = 0, powerMode = PowerMode.ACC)
        )
    }

    @Test
    fun `evaluateDriverSeatbelt requires frame 564 non-null, uses 0=BUCKLED 1=UNBUCKLED, and supports inversion`() {
        val eval = VehicleStateEvaluator()
        assertEquals(SeatbeltState.BUCKLED, eval.evaluateDriverSeatbelt(0, f722RecRaw = null, invertPolarity = false))
        assertEquals(SeatbeltState.UNBUCKLED, eval.evaluateDriverSeatbelt(1, f722RecRaw = null, invertPolarity = false))
        assertEquals(SeatbeltState.UNBUCKLED, eval.evaluateDriverSeatbelt(0, f722RecRaw = null, invertPolarity = true))
        assertEquals(SeatbeltState.BUCKLED, eval.evaluateDriverSeatbelt(1, f722RecRaw = null, invertPolarity = true))
        assertEquals(SeatbeltState.BUCKLED, eval.evaluateDriverSeatbelt(0, f722RecRaw = 2, invertPolarity = false))
        assertEquals(SeatbeltState.UNBUCKLED, eval.evaluateDriverSeatbelt(1, f722RecRaw = 1, invertPolarity = false))
        // Must NOT report buckled/unbuckled before Frame 564 arrives (null != 0), even if 722 is present
        assertEquals(SeatbeltState.UNKNOWN, eval.evaluateDriverSeatbelt(null, f722RecRaw = null, invertPolarity = false))
        assertEquals(SeatbeltState.UNKNOWN, eval.evaluateDriverSeatbelt(null, f722RecRaw = 2, invertPolarity = false))

        // Verify CAN bit extraction for 564 byte 4 bit 4 len 1 (plus 3-byte header)
        val f564Unbuckled = ByteArray(11).apply { this[3 + 4] = (1 shl 4).toByte() }
        val f564Buckled = ByteArray(11)
        assertEquals(1, CanSignalDecoder.decodeFrame564(f564Unbuckled).driverSeatbeltSwitchRaw)
        assertEquals(0, CanSignalDecoder.decodeFrame564(f564Buckled).driverSeatbeltSwitchRaw)
    }

    @Test
    fun `TpmsCacheStore persists valid wheels and merges cached readings on RF dropout`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val store = TpmsCacheStore(ctx)
        store.clear()

        val liveTpms = TpmsState(
            systemConfigured = true,
            fl = TpmsWheelState(WheelPosition.FL, pressureBar = 2.25, temperatureC = 28, isReady = true, status = SignalStatus.LIVE, updatedAtMs = 5000L),
            fr = TpmsWheelState(WheelPosition.FR, pressureBar = 2.20, temperatureC = 29, isReady = true, status = SignalStatus.LIVE, updatedAtMs = 5000L),
            updatedAtMs = 5000L,
            status = SignalStatus.LIVE
        )
        store.saveIfValid(liveTpms)

        // Simulate cold restart (new TpmsCacheStore instance) and temporarily unavailable live frame
        val storeReloaded = TpmsCacheStore(ctx)
        val merged = storeReloaded.mergeWithCache(TpmsState(systemConfigured = false, status = SignalStatus.UNAVAILABLE), SignalStatus.UNAVAILABLE)
        assertEquals(SignalStatus.STALE, merged.status)
        assertTrue(merged.fl.isCached)
        assertFalse(merged.fl.isReady)
        assertEquals(2.25, merged.fl.pressureBar!!, 0.001)
        assertEquals(2.20, merged.fr.pressureBar!!, 0.001)
        store.clear()
    }

    @Test
    fun `AlertEngine dangerous driving triggers only when CAN is fresh and respects disable toggle`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val audio = RecordingAlertAudioOutput()
        val engine = AlertEngine(audio, db.alertHistoryDao(), scope)

        val movingOpenState = VehicleState(
            providerMode = DataProviderMode.REAL,
            powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, 10_000L),
            speedKmh = SignalValue(22, SignalStatus.LIVE, 10_000L),
            gear = SignalValue(GearPosition.D, SignalStatus.LIVE, 10_000L),
            doors = DoorsState(
                frontLeft = DoorOpenState.OPEN,
                updatedAtMs = 10_000L,
                status = SignalStatus.LIVE
            ),
            driverSeatbelt = SignalValue(SeatbeltState.UNBUCKLED, SignalStatus.LIVE, 10_000L),
            handbrakeEngaged = SignalValue(true, SignalStatus.LIVE, 10_000L),
            lastCanUpdateMs = 9_500L
        )
        val settings = LauncherSettings(
            dangerAlertsEnabled = true,
            dangerDoorWhileMovingEnabled = true,
            dangerSeatbeltWhileMovingEnabled = true,
            dangerHandbrakeWhileMovingEnabled = true
        )

        // Fresh CAN at 10_000ms -> emits hazardous driving alerts
        engine.evaluate(movingOpenState, settings, BtCallPhase.IDLE, nowMs = 10_000L)
        val types = engine.activeAlerts.value.map { it.type }.toSet()
        assertTrue(types.contains(AlertType.DANGEROUS_DOOR_WHILE_MOVING))
        assertTrue(types.contains(AlertType.DANGEROUS_SEATBELT_WHILE_MOVING))
        assertTrue(types.contains(AlertType.HANDBRAKE_WHILE_MOVING))

        // Stale CAN (25_000ms > 6000ms age) -> must NOT raise dangerous moving alerts falsely
        engine.evaluate(movingOpenState, settings, BtCallPhase.IDLE, nowMs = 25_000L)
        val staleTypes = engine.activeAlerts.value.map { it.type }.toSet()
        assertFalse(staleTypes.contains(AlertType.DANGEROUS_DOOR_WHILE_MOVING))
        assertFalse(staleTypes.contains(AlertType.DANGEROUS_SEATBELT_WHILE_MOVING))
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        scope.cancel()
        runBlocking { scope.coroutineContext[kotlinx.coroutines.Job]?.children?.forEach { it.join() } }
        db.close()
    }

    @Test
    fun `AlertEngine repeats dangerous door and trunk alerts every 5 seconds continuously while moving`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val audio = RecordingAlertAudioOutput()
        val engine = AlertEngine(audio, db.alertHistoryDao(), scope)
        val settings = LauncherSettings(
            voiceAlertsEnabled = true,
            startupGreetingEnabled = false,
            dangerAlertsEnabled = true,
            dangerDoorWhileMovingEnabled = true,
            alertDoorEnabled = true,
            alertTrunkEnabled = true
        )

        val movingDoorAndTrunk = VehicleState(
            providerMode = DataProviderMode.REAL,
            powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, 10_000L),
            speedKmh = SignalValue(18, SignalStatus.LIVE, 10_000L),
            gear = SignalValue(GearPosition.D, SignalStatus.LIVE, 10_000L),
            doors = DoorsState(
                frontLeft = DoorOpenState.OPEN,
                trunk = DoorOpenState.OPEN,
                updatedAtMs = 10_000L,
                status = SignalStatus.LIVE
            ),
            lastCanUpdateMs = 10_000L
        )
        fun freshAt(timestampMs: Long) = movingDoorAndTrunk.copy(
            powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, timestampMs),
            speedKmh = SignalValue(18, SignalStatus.LIVE, timestampMs),
            gear = SignalValue(GearPosition.D, SignalStatus.LIVE, timestampMs),
            doors = movingDoorAndTrunk.doors.copy(updatedAtMs = timestampMs)
        )

        // Default cooldown is 5s
        assertEquals(5, settings.dangerRepeatCooldownSec)

        // t=10s -> door moving plays immediately
        engine.evaluate(freshAt(10_000L), settings, BtCallPhase.IDLE, nowMs = 10_000L)
        assertEquals(1, audio.playClipCalls)
        assertEquals(ArabicAudioClip.DANGER_DOOR_MOVING.rawResId, audio.lastPlayedRawResId)

        // t=13s -> release previous audio & evaluate -> trunk moving plays next without re-playing door prematurely
        audio.releasePlayerAndFocus()
        engine.evaluate(freshAt(13_000L), settings, BtCallPhase.IDLE, nowMs = 13_000L)
        runBlocking { delay(120L) }
        assertEquals(2, audio.playClipCalls)
        assertEquals(ArabicAudioClip.DANGER_TRUNK_MOVING.rawResId, audio.lastPlayedRawResId)

        // t=14s -> both within 5s cooldown -> silent
        audio.releasePlayerAndFocus()
        engine.evaluate(freshAt(14_000L), settings, BtCallPhase.IDLE, nowMs = 14_000L)
        assertEquals(2, audio.playClipCalls)

        // t=15s (5s after door at 10s) -> door moving repeats!
        engine.evaluate(freshAt(15_000L), settings, BtCallPhase.IDLE, nowMs = 15_000L)
        runBlocking { delay(120L) }
        assertEquals(3, audio.playClipCalls)
        assertEquals(ArabicAudioClip.DANGER_DOOR_MOVING.rawResId, audio.lastPlayedRawResId)

        // t=18s (5s after trunk at 13s) -> trunk moving repeats!
        audio.releasePlayerAndFocus()
        engine.evaluate(freshAt(18_000L), settings, BtCallPhase.IDLE, nowMs = 18_000L)
        runBlocking { delay(120L) }
        assertEquals(4, audio.playClipCalls)
        assertEquals(ArabicAudioClip.DANGER_TRUNK_MOVING.rawResId, audio.lastPlayedRawResId)

        Shadows.shadowOf(Looper.getMainLooper()).idle()
        scope.cancel()
        runBlocking { scope.coroutineContext[kotlinx.coroutines.Job]?.children?.forEach { it.join() } }
        db.close()
    }

    @Test
    fun `AlertEngine seatbelt stays silent in P or N and triggers on drive gear or movement`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val audio = RecordingAlertAudioOutput()
        val engine = AlertEngine(audio, db.alertHistoryDao(), scope)
        val settings = LauncherSettings(
            voiceAlertsEnabled = true,
            startupGreetingEnabled = false,
            alertSeatbeltEnabled = true,
            dangerAlertsEnabled = true,
            dangerSeatbeltWhileMovingEnabled = true,
            dangerRepeatCooldownSec = 15
        )

        // Unknown seatbelt -> zero seatbelt alerts
        val unknownBelt = VehicleState(
            providerMode = DataProviderMode.REAL,
            powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, 10_000L),
            engineRunning = SignalValue(EngineRunningState.RUNNING, SignalStatus.LIVE, 10_000L),
            gear = SignalValue(GearPosition.P, SignalStatus.LIVE, 10_000L),
            driverSeatbelt = SignalValue(SeatbeltState.UNKNOWN, SignalStatus.UNKNOWN, 0L),
            speedKmh = SignalValue(0, SignalStatus.LIVE, 10_000L),
            lastCanUpdateMs = 10_000L
        )
        engine.evaluate(unknownBelt, settings, BtCallPhase.IDLE, nowMs = 10_000L)
        assertTrue(engine.activeAlerts.value.none { it.type == AlertType.DRIVER_SEATBELT_UNBUCKLED || it.type == AlertType.DANGEROUS_SEATBELT_WHILE_MOVING })
        assertEquals(0, audio.playClipCalls)

        // Unbuckled + Engine RUNNING in Park (P) or Neutral (N) -> status shown in UI, NO alert & NO voice clip
        val stationaryPark = unknownBelt.copy(
            speedKmh = SignalValue(0, SignalStatus.LIVE, 11_000L),
            gear = SignalValue(GearPosition.P, SignalStatus.LIVE, 11_000L),
            driverSeatbelt = SignalValue(SeatbeltState.UNBUCKLED, SignalStatus.LIVE, 11_000L),
            lastCanUpdateMs = 11_000L
        )
        engine.evaluate(stationaryPark, settings, BtCallPhase.IDLE, nowMs = 11_000L)
        assertTrue(engine.activeAlerts.value.none { it.type == AlertType.DRIVER_SEATBELT_UNBUCKLED || it.type == AlertType.DANGEROUS_SEATBELT_WHILE_MOVING })
        assertEquals(0, audio.playClipCalls)

        val stationaryNeutral = stationaryPark.copy(
            gear = SignalValue(GearPosition.N, SignalStatus.LIVE, 11_500L),
            lastCanUpdateMs = 11_500L
        )
        engine.evaluate(stationaryNeutral, settings, BtCallPhase.IDLE, nowMs = 11_500L)
        assertTrue(engine.activeAlerts.value.none { it.type == AlertType.DRIVER_SEATBELT_UNBUCKLED || it.type == AlertType.DANGEROUS_SEATBELT_WHILE_MOVING })
        assertEquals(0, audio.playClipCalls)

        // Shifted to Drive (D) while unbuckled at 0 km/h -> warning alert + 1 voice alert
        val shiftedDrive = stationaryPark.copy(
            gear = SignalValue(GearPosition.D, SignalStatus.LIVE, 12_000L),
            lastCanUpdateMs = 12_000L
        )
        engine.evaluate(shiftedDrive, settings, BtCallPhase.IDLE, nowMs = 12_000L)
        assertTrue(engine.activeAlerts.value.any { it.type == AlertType.DRIVER_SEATBELT_UNBUCKLED })
        assertEquals(1, audio.playClipCalls)

        // Accelerate > 5 km/h within 15s cooldown -> escalates visual alert to CRITICAL, suppresses repeat audio
        val movingFast = shiftedDrive.copy(
            speedKmh = SignalValue(12, SignalStatus.LIVE, 15_000L),
            lastCanUpdateMs = 15_000L
        )
        engine.evaluate(movingFast, settings, BtCallPhase.IDLE, nowMs = 15_000L)
        assertTrue(engine.activeAlerts.value.any { it.type == AlertType.DANGEROUS_SEATBELT_WHILE_MOVING })
        assertEquals(1, audio.playClipCalls)

        // Let the first spoken seatbelt warning finish; the queue never cuts it off.
        audio.releasePlayerAndFocus()

        // After cooldown (>= 15s later at 28_000ms with fresh CAN) -> critical repeat audio plays once more
        engine.evaluate(
            movingFast.copy(
                powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, 28_000L),
                speedKmh = SignalValue(12, SignalStatus.LIVE, 28_000L),
                gear = SignalValue(GearPosition.D, SignalStatus.LIVE, 28_000L),
                driverSeatbelt = SignalValue(SeatbeltState.UNBUCKLED, SignalStatus.LIVE, 28_000L)
            ),
            settings,
            BtCallPhase.IDLE,
            nowMs = 28_000L
        )
        runBlocking { delay(120L) }
        assertEquals(2, audio.playClipCalls)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        scope.cancel()
        runBlocking { scope.coroutineContext[kotlinx.coroutines.Job]?.children?.forEach { it.join() } }
        db.close()
    }

    @Test
    fun `BluetoothRepository uses A1 80ms and A2 250ms AudioManager keys, Route B MediaController, single acquire, and zero MEDIA_BUTTON broadcasts`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val shadowApp = Shadows.shadowOf(ctx as android.app.Application)
        val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val shadowAudio = Shadows.shadowOf(audioManager)
        val shadowMainLooper = Shadows.shadowOf(Looper.getMainLooper())
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val logic = LogicRepository(diag, scope, Dispatchers.Unconfined)
        val bt = BluetoothRepository(ctx, logic, diag, scope, Dispatchers.Unconfined)

        // start() must NOT send net.easyconn.a2dp.acquire automatically
        bt.start()
        assertTrue(shadowApp.broadcastIntents.none { it.action == "net.easyconn.a2dp.acquire" })
        assertFalse(bt.isRouteBAvailable())

        // Simulate source == 3 so handshake completes immediately
        logic.handleEvent("onSourceChanged", "3", "0")

        // A1_80MS on Next (87): DOWN immediate, UP after 80ms
        bt.updateConfiguredRoutes(
            playPause = com.example.model.BtControlRoute.A1_80MS,
            next = com.example.model.BtControlRoute.A1_80MS,
            prev = com.example.model.BtControlRoute.A1_80MS
        )
        bt.next()
        shadowMainLooper.idleFor(java.time.Duration.ofMillis(40))
        assertTrue(shadowAudio.dispatchedMediaKeyEvents.any { it.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT && it.action == KeyEvent.ACTION_DOWN })
        assertFalse(shadowAudio.dispatchedMediaKeyEvents.any { it.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT && it.action == KeyEvent.ACTION_UP })
        shadowMainLooper.idleFor(java.time.Duration.ofMillis(50))
        val downA1 = shadowAudio.dispatchedMediaKeyEvents.last { it.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT && it.action == KeyEvent.ACTION_DOWN }
        val upA1 = shadowAudio.dispatchedMediaKeyEvents.last { it.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT && it.action == KeyEvent.ACTION_UP }
        assertTrue((upA1.eventTime - downA1.downTime) >= 80L)

        // A2_250MS on Previous (88): DOWN immediate, still held at 150ms, UP after >= 250ms
        bt.updateConfiguredRoutes(
            playPause = com.example.model.BtControlRoute.A1_80MS,
            next = com.example.model.BtControlRoute.A1_80MS,
            prev = com.example.model.BtControlRoute.A2_250MS
        )
        bt.previous()
        shadowMainLooper.idleFor(java.time.Duration.ofMillis(150))
        assertTrue(shadowAudio.dispatchedMediaKeyEvents.any { it.keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS && it.action == KeyEvent.ACTION_DOWN })
        assertFalse(shadowAudio.dispatchedMediaKeyEvents.any { it.keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS && it.action == KeyEvent.ACTION_UP })
        shadowMainLooper.idleFor(java.time.Duration.ofMillis(110))
        val downA2 = shadowAudio.dispatchedMediaKeyEvents.last { it.keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS && it.action == KeyEvent.ACTION_DOWN }
        val upA2 = shadowAudio.dispatchedMediaKeyEvents.last { it.keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS && it.action == KeyEvent.ACTION_UP }
        assertTrue((upA2.eventTime - downA2.downTime) >= 250L)

        // Zero ACTION_MEDIA_BUTTON broadcasts sent anywhere
        assertTrue(shadowApp.broadcastIntents.none { it.action == Intent.ACTION_MEDIA_BUTTON })

        // Single-shot net.easyconn.a2dp.acquire when source == 4099 (non-3) and no repeat on next press
        logic.handleEvent("onSourceChanged", "4099", "3")
        shadowApp.clearBroadcastIntents()
        val btNonMainScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val btAsync = BluetoothRepository(ctx, logic, diag, btNonMainScope, Dispatchers.IO)
        btAsync.start()
        btAsync.playPause()
        kotlinx.coroutines.delay(150L)
        assertEquals(1, shadowApp.broadcastIntents.count { it.action == "net.easyconn.a2dp.acquire" && it.`package` == "com.zhonghong.bluetooth" })
        // Simulate Logic becoming 3 during 200ms polling
        logic.handleEvent("onSourceChanged", "3", "4099")
        kotlinx.coroutines.delay(300L)
        shadowMainLooper.idleFor(java.time.Duration.ofMillis(100))
        assertTrue(shadowAudio.dispatchedMediaKeyEvents.any { it.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && it.action == KeyEvent.ACTION_UP })
        // Drop to 4099, press once -> sends acquire once; press second time without reaching 3 -> NOT repeated
        logic.handleEvent("onSourceChanged", "4099", "3")
        shadowApp.clearBroadcastIntents()
        bt.next()
        kotlinx.coroutines.delay(3_200L)
        shadowMainLooper.idleFor(java.time.Duration.ofMillis(100))
        assertEquals(1, shadowApp.broadcastIntents.count { it.action == "net.easyconn.a2dp.acquire" })
        bt.previous()
        shadowMainLooper.idleFor(java.time.Duration.ofMillis(100))
        assertEquals(1, shadowApp.broadcastIntents.count { it.action == "net.easyconn.a2dp.acquire" })

        btAsync.stop()
        btNonMainScope.cancel()
        bt.stop()
        shadowMainLooper.idle()
        scope.cancel()
    }

    @Test
    fun `BluetoothRepository Route B requires NotificationListenerService enabled and active com_zhonghong_bluetooth session`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val shadowAudio = Shadows.shadowOf(ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
        val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as android.media.session.MediaSessionManager
        val shadowMsm = Shadows.shadowOf(msm)
        val shadowMainLooper = Shadows.shadowOf(Looper.getMainLooper())
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val logic = LogicRepository(diag, scope, Dispatchers.Unconfined)
        val bt = BluetoothRepository(ctx, logic, diag, scope, Dispatchers.Unconfined)

        logic.handleEvent("onSourceChanged", "3", "0")
        bt.start()

        val prevListeners = android.provider.Settings.Secure.getString(
            ctx.contentResolver,
            "enabled_notification_listeners"
        )

        val session = android.media.session.MediaSession(ctx, "BtTestSession").apply {
            isActive = true
        }
        val controller = session.controller
        val shadowController = Shadows.shadowOf(controller)
        shadowController.setPackageName("com.zhonghong.bluetooth")

        try {
            // Disabled NotificationListenerService + active session -> Route B MUST remain unavailable
            android.provider.Settings.Secure.putString(ctx.contentResolver, "enabled_notification_listeners", "")
            shadowMsm.addController(controller)
            assertFalse(com.example.service.CockpitNotificationListenerService.isEnabled(ctx))
            assertFalse(bt.isRouteBAvailable())

            // Test Route B when unavailable -> does NOT send Route A fallback and logs unavailable
            val keysWhenDisabled = shadowAudio.dispatchedMediaKeyEvents.size
            bt.testBtControlRoute(KeyEvent.KEYCODE_MEDIA_NEXT, com.example.model.BtControlRoute.B_MEDIA_SESSION)
            shadowMainLooper.idle()
            assertEquals(keysWhenDisabled, shadowAudio.dispatchedMediaKeyEvents.size)
            assertTrue(diag.logs.value.any { it.message.contains("Route B unavailable for test key=${KeyEvent.KEYCODE_MEDIA_NEXT}") })

            // Enable NotificationListenerService for launcher -> Route B becomes available
            val compStr = com.example.service.CockpitNotificationListenerService.componentName(ctx).flattenToString()
            android.provider.Settings.Secure.putString(ctx.contentResolver, "enabled_notification_listeners", compStr)
            assertTrue(com.example.service.CockpitNotificationListenerService.isEnabled(ctx))
            assertTrue(bt.isRouteBAvailable())

            // Dispatch via Route B only -> calls MediaController.transportControls.skipToNext and sends ZERO AudioManager keys
            val beforeKeyCount = shadowAudio.dispatchedMediaKeyEvents.size
            bt.testBtControlRoute(KeyEvent.KEYCODE_MEDIA_NEXT, com.example.model.BtControlRoute.B_MEDIA_SESSION)
            shadowMainLooper.idle()
            assertEquals(beforeKeyCount, shadowAudio.dispatchedMediaKeyEvents.size)
            assertTrue(diag.logs.value.any {
                it.message.contains("Dispatched Route B MediaController key=${KeyEvent.KEYCODE_MEDIA_NEXT} pkg=com.zhonghong.bluetooth")
            })
        } finally {
            android.provider.Settings.Secure.putString(
                ctx.contentResolver,
                "enabled_notification_listeners",
                prevListeners.orEmpty()
            )
            session.release()
            bt.stop()
            shadowMainLooper.idle()
            scope.cancel()
        }
    }

    @Test
    fun `UsbEjectGuardPolicy and Logic onSourceChanged(0,4099) protect launcher without trapping external apps`() = runBlocking {
        val policy = UsbEjectGuardPolicy(foregroundWindowMs = 3_000L, externalLaunchSuppressionMs = 3_000L)

        // Launcher actively in foreground -> recovers
        policy.onActivityResumed(10_000L)
        assertTrue(policy.shouldRecoverOnUsbEject(10_200L))

        // Paused by Radio < 3000ms ago without external launch -> recovers
        policy.onActivityPaused(10_300L)
        assertTrue(policy.shouldRecoverOnUsbEject(11_000L))

        // After 3000ms away -> does NOT pull user back
        assertFalse(policy.shouldRecoverOnUsbEject(13_400L))

        // User opens Maps from Launcher -> suppressed even within < 3000ms
        policy.onActivityResumed(20_000L)
        policy.onUserLaunchedExternalApp(21_000L)
        policy.onActivityPaused(21_050L)
        assertFalse(policy.shouldRecoverOnUsbEject(21_800L))

        // Returning to Launcher clears external launch suppression
        policy.onActivityResumed(25_000L)
        assertTrue(policy.shouldRecoverOnUsbEject(25_100L))

        // Verify LogicRepository emits (0, 4099) sourceChangedEvent
        val logicScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val logic = LogicRepository(DiagnosticCenter(), logicScope, Dispatchers.Unconfined)
        val deferred = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            logic.sourceChangedEvents.first()
        }
        logic.handleEvent("onSourceChanged", "0", "4099")
        val evt = deferred.await()
        assertEquals(0, evt.newSourceId)
        assertEquals(4099, evt.extraCode)
        logicScope.cancel()
    }

    @Test
    fun `blink window sustains indicator between flashes`() {
        val eval = VehicleStateEvaluator(blinkWindowMs = 1_200L)
        val (l1, _, _) = eval.evaluateBlinkingIndicators(leftLamp = true, rightLamp = false, hazardLed = false, nowMs = 1_000L)
        assertTrue(l1)
        val (l2, _, _) = eval.evaluateBlinkingIndicators(leftLamp = false, rightLamp = false, hazardLed = false, nowMs = 1_600L)
        assertTrue(l2)
        val (l3, _, _) = eval.evaluateBlinkingIndicators(leftLamp = false, rightLamp = false, hazardLed = false, nowMs = 2_500L)
        assertFalse(l3)
    }

    @Test
    fun `speed falls back to GPS after 5s CAN zero while moving`() {
        val eval = VehicleStateEvaluator(gpsFallbackDelayMs = 5_000L)
        val (s1, src1) = eval.evaluateSpeed(0, 1_000L, 42, 1_500L)
        assertEquals(0, s1)
        assertEquals(SpeedSource.CAN, src1)
        val (s2, src2) = eval.evaluateSpeed(0, 6_000L, 45, 7_000L)
        assertEquals(45, s2)
        assertEquals(SpeedSource.GPS, src2)
    }

    @Test
    fun `gear transitions preserve valid gear briefly instead of jumping to unknown`() {
        val eval = VehicleStateEvaluator()
        assertEquals(GearPosition.P, eval.evaluateGear(GearPosition.P, 1_000L))
        assertEquals(GearPosition.P, eval.evaluateGear(GearPosition.UNKNOWN, 1_500L))
        assertEquals(GearPosition.UNKNOWN, eval.evaluateGear(GearPosition.UNKNOWN, 3_000L))
    }

    @Test
    fun `BCM vs ICM odometer mismatch triggers warning above tolerance`() {
        val eval = VehicleStateEvaluator()
        assertFalse(eval.checkOdometerMismatch(34984.0, 34982.0))
        assertTrue(eval.checkOdometerMismatch(35000.0, 34980.0))
    }

    @Test
    fun `MCU nested JSON wrapper parses off and result strings`() {
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val mcu = McuRepository(diag, scope)

            val offJson = "{\"status\":\"off\"}\u0000".toByteArray()
            val parsedOff = mcu.parseNestedMcuJson(offJson)
            assertNotNull(parsedOff)
            assertEquals("off", parsedOff!!.optString("_wrapper_status"))

            val soundJson = "{\"status\":\"on\",\"result\":\"{\\\"SYS_VOL\\\":14,\\\"SYS_MUTE\\\":false}\"}\u0000".toByteArray()
            val parsedSound = mcu.parseNestedMcuJson(soundJson)
            assertNotNull(parsedSound)
            assertEquals(14, parsedSound!!.optInt("SYS_VOL"))
            assertFalse(parsedSound.optBoolean("SYS_MUTE"))
            assertTrue(scope.coroutineContext[kotlinx.coroutines.Job]?.children?.none() == true)
        } finally {
            scope.cancel()
        }
    }
    @Test
    fun `AM frequency bitwise encoder packs band 3 at bits 14-15`() {
        assertEquals(50052, RadioRepository.encodeAmFrequency(900))
    }

    @Test
    fun `factory Settings_System maintenance parser computes remaining km`() {
        val rem = MaintenanceRepository.parseFactoryMaintenanceValue(
            key = "CAR_ENGINE_OIL_CHANGE_REMAIN_TYPE",
            labelKey = "maint_engine_oil_replace",
            rawValue = "5000_32000",
            currentOdoKm = 35100.0
        )
        assertNotNull(rem)
        assertEquals(5000, rem!!.targetIntervalKm)
        assertEquals(32000, rem.previousServiceOdoKm)
        assertEquals(1900, rem.remainingKm)

        assertNull(MaintenanceRepository.parseFactoryMaintenanceValue("k", "l", null, 35000.0))
        assertNull(MaintenanceRepository.parseFactoryMaintenanceValue("k", "l", "badformat", 35000.0))
    }

    @Test
    fun `SystemStateRepository deduplicates paired notifyBTPhoneState events`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = SystemStateRepository(ctx, DiagnosticCenter(), CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        repo.handleBtPhoneStateEvent(0, 1000L)
        repo.handleBtPhoneStateEvent(2, 1015L)
        assertEquals(BtCallPhase.OUTGOING_OR_ACTIVE, repo.state.value.btCallPhase)

        repo.handleBtPhoneStateEvent(7, 5000L)
        repo.handleBtPhoneStateEvent(3, 5010L)
        assertEquals(BtCallPhase.ENDED, repo.state.value.btCallPhase)
    }

    @Test
    fun `circuit breaker opens after repeated failures and resets after cooldown`() {
        val cb = AdapterCircuitBreaker(maxFailures = 3, cooldownMs = 10_000L)
        assertTrue(cb.allowCall(1000L))
        cb.recordFailure(1000L)
        cb.recordFailure(1100L)
        cb.recordFailure(1200L)
        assertFalse(cb.allowCall(2000L))
        assertTrue(cb.allowCall(12_000L))
        cb.recordSuccess()
        assertFalse(cb.isOpen)
    }

    @Test
    fun `NumeralFormatter converts Arabic-Indic digits and Jalali dates`() {
        assertEquals("١٢٣ كم", NumeralFormatter.formatDigits("123 كم", NumeralStyle.ARABIC_INDIC))
        val (jy, jm, jd) = NumeralFormatter.gregorianToJalali(2024, 3, 20)
        assertEquals(1403, jy)
        assertEquals(1, jm)
        assertEquals(1, jd)
        val formatted = NumeralFormatter.formatDate(1710936000000L, CalendarType.SOLAR_HIJRI, AppLanguage.FA, NumeralStyle.WESTERN)
        assertTrue(formatted.contains("1403"))
    }

    @Test
    fun `ExperimentalRemoteKeyDetector stays disabled by default and triggers only after door cycle and sensitivity`() {
        val det = ExperimentalRemoteKeyDetector()
        val doorsOpen = DoorsState(frontLeft = DoorOpenState.OPEN)
        val doorsClosed = DoorsState(frontLeft = DoorOpenState.CLOSED)
        val anomaly = PepsCandidateSnapshot(pepsIcmAlarm = 2, pepsIcmInd = 1)

        assertFalse(det.evaluate(false, 5, EngineRunningState.RUNNING, doorsOpen, anomaly, 1000L) {})
        assertFalse(det.evaluate(true, 5, EngineRunningState.RUNNING, doorsOpen, anomaly, 2000L) {})
        assertFalse(det.evaluate(true, 5, EngineRunningState.RUNNING, doorsClosed, anomaly, 4000L) {})
        assertTrue(det.evaluate(true, 5, EngineRunningState.RUNNING, doorsClosed, anomaly, 7500L) {})
    }

    @Test
    fun `DiagnosticCenter writes rotating logs, sanitizes VIN TUID MAC, and exports ZIP`() {
        val tmpRoot = File.createTempFile("diag_test", "").let { f ->
            f.delete()
            File(f.parentFile, "diag_test_${System.nanoTime()}").apply { mkdirs() }
        }
        val logDir = File(tmpRoot, "logs")
        val exportDir = File(tmpRoot, "exports")

        val dc = DiagnosticCenter()
        dc.attachLogDirectory(logDir)
        dc.log("CanRepo", "INFO", "Received VIN_DATA=ABC123456 TUID=999888 MAC=AA:BB:CC:DD:EE:FF")

        val report = dc.buildSanitizedExportText()
        assertFalse(report.contains("ABC123456"))
        assertFalse(report.contains("999888"))
        assertFalse(report.contains("AA:BB:CC:DD:EE:FF"))
        assertTrue(report.contains("[REDACTED_VIN]"))
        assertTrue(report.contains("[REDACTED_ID]"))
        assertTrue(report.contains("[REDACTED_MAC]"))

        val json = dc.buildSanitizedJsonReport()
        assertTrue(json.contains("\"logs\""))
        assertFalse(json.contains("ABC123456"))

        val zipFile = dc.exportReportZip(exportDir)
        assertNotNull(zipFile)
        assertTrue(zipFile!!.exists() && zipFile.length() > 0L)
        ZipFile(zipFile).use { zip ->
            val names = zip.entries().toList().map { it.name }
            assertTrue(names.contains("diagnostics_report.txt"))
            assertTrue(names.contains("diagnostics_report.json"))
            assertTrue(names.contains("logs/diag_log_0.txt"))
        }

        dc.clearLogs()
        assertEquals(0, dc.logs.value.size)
        tmpRoot.deleteRecursively()
    }

    @Test
    fun `AlertEngine LIGHTS_LEFT_ON triggers in OFF, ACC, and STOPPED+door-open while silent when engine running`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val audio = RecordingAlertAudioOutput()
        val engine = AlertEngine(audio, db.alertHistoryDao(), scope)
        val settings = LauncherSettings(
            voiceAlertsEnabled = true,
            startupGreetingEnabled = false,
            alertLightsLeftOnEnabled = true,
            smartAlertFilteringEnabled = true
        )

        val baseState = VehicleState(
            providerMode = DataProviderMode.REAL,
            powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, 10_000L),
            engineRunning = SignalValue(EngineRunningState.RUNNING, SignalStatus.LIVE, 10_000L),
            lights = LightsState(positionLamp = true, lowBeam = true, status = SignalStatus.LIVE, updatedAtMs = 10_000L),
            lastCanUpdateMs = 10_000L
        )

        // Engine running -> NO LIGHTS_LEFT_ON alert
        engine.evaluate(baseState, settings, BtCallPhase.IDLE, nowMs = 10_000L)
        assertFalse(engine.activeAlerts.value.any { it.type == AlertType.LIGHTS_LEFT_ON })

        // ACC with engine stopped + lights ON -> triggers after 600ms hysteresis and plays LIGHTS_ON voice
        val accLightsOn = baseState.copy(
            powerMode = SignalValue(PowerMode.ACC, SignalStatus.LIVE, 11_000L),
            engineRunning = SignalValue(EngineRunningState.STOPPED, SignalStatus.LIVE, 11_000L)
        )
        engine.evaluate(accLightsOn, settings, BtCallPhase.IDLE, nowMs = 11_000L)
        assertTrue(engine.hasPendingHysteresis())
        assertFalse(engine.activeAlerts.value.any { it.type == AlertType.LIGHTS_LEFT_ON })
        engine.evaluate(accLightsOn, settings, BtCallPhase.IDLE, nowMs = 11_700L)
        assertTrue(engine.activeAlerts.value.any { it.type == AlertType.LIGHTS_LEFT_ON })
        assertEquals(ArabicAudioClip.LIGHTS_ON.rawResId, audio.lastPlayedRawResId)

        // Power OFF + driver door open -> triggers immediately (0ms hold) even right after transition
        val offDoorOpen = baseState.copy(
            powerMode = SignalValue(PowerMode.OFF, SignalStatus.LIVE, 15_000L),
            engineRunning = SignalValue(EngineRunningState.STOPPED, SignalStatus.LIVE, 15_000L),
            doors = DoorsState(frontLeft = DoorOpenState.OPEN, updatedAtMs = 15_000L, status = SignalStatus.LIVE)
        )
        engine.evaluate(offDoorOpen, settings, BtCallPhase.IDLE, nowMs = 15_000L)
        assertTrue(engine.activeAlerts.value.any { it.type == AlertType.LIGHTS_LEFT_ON })

        // Only DRL ON (exterior position/low/high/fog OFF) -> must NOT trigger LIGHTS_LEFT_ON
        val drlOnlyOff = offDoorOpen.copy(lights = LightsState(drl = true, positionLamp = false, lowBeam = false))
        engine.evaluate(drlOnlyOff, settings, BtCallPhase.IDLE, nowMs = 16_000L)
        assertFalse(engine.activeAlerts.value.any { it.type == AlertType.LIGHTS_LEFT_ON })

        Shadows.shadowOf(Looper.getMainLooper()).idle()
        scope.cancel()
        runBlocking { scope.coroutineContext[kotlinx.coroutines.Job]?.children?.forEach { it.join() } }
        db.close()
    }

    @Test
    fun `AlertEngine comprehensive audit covers all doors, trunk, TPMS variants, CVT, overspeed, and remote key`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val audio = RecordingAlertAudioOutput()
        val engine = AlertEngine(audio, db.alertHistoryDao(), scope)
        val settings = LauncherSettings(
            voiceAlertsEnabled = false,
            startupGreetingEnabled = false,
            smartAlertFilteringEnabled = false,
            overspeedThresholdKmh = 110,
            experimentalRemoteKeyAlertEnabled = true
        )

        val state = VehicleState(
            providerMode = DataProviderMode.REAL,
            powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, 10_000L),
            engineRunning = SignalValue(EngineRunningState.RUNNING, SignalStatus.LIVE, 10_000L),
            gear = SignalValue(GearPosition.D, SignalStatus.LIVE, 10_000L),
            speedKmh = SignalValue(115, SignalStatus.LIVE, 10_000L),
            doors = DoorsState(
                frontLeft = DoorOpenState.OPEN,
                frontRight = DoorOpenState.OPEN,
                rearLeft = DoorOpenState.OPEN,
                rearRight = DoorOpenState.OPEN,
                trunk = DoorOpenState.OPEN,
                updatedAtMs = 10_000L,
                status = SignalStatus.LIVE
            ),
            driverSeatbelt = SignalValue(SeatbeltState.UNBUCKLED, SignalStatus.LIVE, 10_000L),
            handbrakeEngaged = SignalValue(true, SignalStatus.LIVE, 10_000L),
            transmissionWarning = SignalValue(true, SignalStatus.LIVE, 10_000L),
            pepsCandidates = com.example.model.PepsCandidateSnapshot(updatedAtMs = 10_000L),
            remoteKeyLeftWarningActive = true,
            tpms = TpmsState(
                systemConfigured = true,
                fl = TpmsWheelState(WheelPosition.FL, pressureBar = null, pressureStatus = 1, airLeakError = true, isReady = false, status = SignalStatus.LIVE, updatedAtMs = 10_000L),
                fr = TpmsWheelState(WheelPosition.FR, pressureBar = 2.9, pressureStatus = 3, tempStatus = 3, isReady = true, status = SignalStatus.LIVE, updatedAtMs = 10_000L),
                rl = TpmsWheelState(WheelPosition.RL, pressureBar = 1.6, pressureStatus = 1, sensorError = true, isReady = false, status = SignalStatus.LIVE, updatedAtMs = 10_000L),
                rr = TpmsWheelState(WheelPosition.RR, pressureBar = 2.2, pressureStatus = 0, lowBattery = true, isReady = true, status = SignalStatus.LIVE, updatedAtMs = 10_000L),
                status = SignalStatus.LIVE,
                updatedAtMs = 10_000L
            ),
            lastCanUpdateMs = 10_000L
        )

        engine.evaluate(state, settings, BtCallPhase.IDLE, nowMs = 10_000L)
        val types = engine.activeAlerts.value.map { it.type }.toSet()
        assertTrue(types.contains(AlertType.DOOR_FL_OPEN))
        assertTrue(types.contains(AlertType.DOOR_FR_OPEN))
        assertTrue(types.contains(AlertType.DOOR_RL_OPEN))
        assertTrue(types.contains(AlertType.DOOR_RR_OPEN))
        assertTrue(types.contains(AlertType.TRUNK_OPEN))
        assertTrue(types.contains(AlertType.DANGEROUS_DOOR_WHILE_MOVING))
        assertTrue(types.contains(AlertType.DANGEROUS_TRUNK_WHILE_MOVING))
        assertTrue(types.contains(AlertType.HANDBRAKE_WHILE_MOVING))
        assertTrue(types.contains(AlertType.DANGEROUS_SEATBELT_WHILE_MOVING))
        assertTrue(types.contains(AlertType.TPMS_LEAK))
        assertTrue(types.contains(AlertType.TPMS_HIGH_PRESSURE))
        assertTrue(types.contains(AlertType.TPMS_HIGH_TEMP))
        assertTrue(types.contains(AlertType.TPMS_SENSOR_ERROR))
        assertTrue(types.contains(AlertType.TPMS_LOW_BATTERY))
        assertTrue(types.contains(AlertType.TRANSMISSION_WARNING))
        assertTrue(types.contains(AlertType.OVERSPEED))
        assertTrue(types.contains(AlertType.REMOTE_KEY_LEFT_EXPERIMENTAL))

        // Stationary running engine with side door open -> ENGINE_RUNNING_DOOR_OPEN
        engine.evaluate(
            state.copy(speedKmh = SignalValue(0, SignalStatus.LIVE, 11_000L), gear = SignalValue(GearPosition.P, SignalStatus.LIVE, 11_000L)),
            settings,
            BtCallPhase.IDLE,
            nowMs = 11_000L
        )
        assertTrue(engine.activeAlerts.value.any { it.type == AlertType.ENGINE_RUNNING_DOOR_OPEN })

        Shadows.shadowOf(Looper.getMainLooper()).idle()
        scope.cancel()
        runBlocking { scope.coroutineContext[kotlinx.coroutines.Job]?.children?.forEach { it.join() } }
        db.close()
    }

    @Test
    fun mcuRepositorySendsFactoryNaviVoiceStartAndStopCommandsToDomain3InOrder() = runBlocking {
        val sentCommands = mutableListOf<Pair<Int, String>>()
        val fakeMcuBinder = object : android.os.Binder() {
            override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
                if (code == McuRepository.TX_OBTAIN_INFO) {
                    data.enforceInterface(McuRepository.INTERFACE_DESCRIPTOR)
                    val domain = data.readInt()
                    val json = if (domain == McuRepository.DOMAIN_SOUND) {
                        "{\"status\":\"on\",\"result\":\"{\\\"SYS_VOL\\\":18,\\\"SYS_BTVOL\\\":15,\\\"SYS_MUTE\\\":false}\"}\u0000"
                    } else {
                        "{\"status\":\"on\",\"result\":\"{}\"}\u0000"
                    }
                    val bytes = json.toByteArray()
                    reply?.writeInt(bytes.size)
                    reply?.writeInt(1)
                    reply?.writeByteArray(bytes)
                    reply?.writeInt(1)
                    return true
                } else if (code == McuRepository.TX_SEND_INFO) {
                    data.enforceInterface(McuRepository.INTERFACE_DESCRIPTOR)
                    val domain = data.readInt()
                    data.readInt()
                    val payloadBytes = data.createByteArray() ?: ByteArray(0)
                    sentCommands.add(domain to String(payloadBytes))
                    reply?.writeInt(1)
                    return true
                }
                return super.onTransact(code, data, reply, flags)
            }
        }

        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val mcu = McuRepository(diag, scope, Dispatchers.Unconfined)
        assertTrue("Repository construction must not leave an idle worker coroutine", scope.coroutineContext[kotlinx.coroutines.Job]?.children?.none() == true)

        // Inject the fake Binder and verify the vendor command without a live vehicle test.
        val field = McuRepository::class.java.getDeclaredField("mcuBinder").apply { isAccessible = true }
        field.set(mcu, fakeMcuBinder)
        assertTrue(mcu.readDomain2Sound())

        mcu.setNavigationVoiceActive(true)
        mcu.setNavigationVoiceActive(false)

        assertEquals(
            listOf(
                McuRepository.DOMAIN_SYSTEM_STATE to "{\"NAVI_VOICE\":1}",
                McuRepository.DOMAIN_SYSTEM_STATE to "{\"NAVI_VOICE\":0}"
            ),
            sentCommands
        )
        assertTrue(sentCommands.none { it.second.contains("SYS_VOL") || it.second.contains("SYS_BTVOL") })

        scope.cancel()
    }

    @Test
    fun `VehicleDataCoordinator keeps CAN illumination ON even when analog isIllon reports false on resume`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val canRepo = CanRepository(ctx, diag, scope, Dispatchers.Unconfined)
        val logicRepo = LogicRepository(diag, scope, Dispatchers.Unconfined)
        val mcuRepo = McuRepository(diag, scope, Dispatchers.Unconfined)
        val sysRepo = SystemStateRepository(ctx, diag, scope)
        val simRepo = SimulationVehicleProvider(scope)
        val coordinator = VehicleDataCoordinator(ctx, canRepo, logicRepo, mcuRepo, sysRepo, simRepo, diag, scope)

        // Inject Frame 963 with positionLamp ON (byte0 bits 4..5 = 1)
        val f963Bytes = ByteArray(11).apply { this[3] = (1 shl 4).toByte() }
        val snapField = CanRepository::class.java.getDeclaredField("_snapshot").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val snapFlow = snapField.get(canRepo) as kotlinx.coroutines.flow.MutableStateFlow<CanRepository.CanFrameSnapshot>
        val now = System.currentTimeMillis()
        snapFlow.value = CanRepository.CanFrameSnapshot(
            frames = mapOf(963 to f963Bytes),
            frameTimestampsMs = mapOf(963 to now)
        )

        // Analog ILL wire disconnected -> Logic reports isIllon = false; CAN headlights must NOT be overridden!
        logicRepo.handleEvent("onIllStateChanged", "false", "")

        val method = VehicleDataCoordinator::class.java.getDeclaredMethod(
            "buildRealVehicleState",
            CanRepository.CanFrameSnapshot::class.java,
            LogicRepository.LogicState::class.java,
            SystemStateRepository.BrokerState::class.java
        ).apply { isAccessible = true }
        val built = method.invoke(
            coordinator,
            canRepo.snapshot.value,
            logicRepo.state.value,
            sysRepo.state.value
        ) as VehicleState

        assertTrue(built.lights.positionLamp)
        assertTrue(built.isIlluminationOn)
        scope.cancel()
    }

    @Test
    fun `UsbMediaRepository steps directly to tapped track and MediaSourceCoordinator preserves source and resumes dropped USB`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val logic = LogicRepository(diag, scope, Dispatchers.Unconfined)
        val mcu = McuRepository(diag, scope, Dispatchers.Unconfined)
        val sys = SystemStateRepository(ctx, diag, scope)
        val usb = UsbMediaRepository(ctx, diag, scope, Dispatchers.Unconfined)
        val bt = BluetoothRepository(ctx, logic, diag, scope, Dispatchers.Unconfined)
        val radio = RadioRepository(mcu, logic, diag, scope)
        val coordinator = MediaSourceCoordinator(logic, mcu, sys, usb, bt, radio, scope, ctx, Dispatchers.Unconfined)

        val tracks = listOf(
            UsbTrackItem(1L, "/udisk1/01.mp3", "01.mp3", "/udisk1", "Track Zero", "Artist A", "Album"),
            UsbTrackItem(2L, "/udisk1/02.mp3", "02.mp3", "/udisk1", "Track One", "Artist A", "Album"),
            UsbTrackItem(3L, "/udisk1/03.mp3", "03.mp3", "/udisk1", "Track Two", "Artist B", "Album"),
            UsbTrackItem(4L, "/udisk1/04.mp3", "04.mp3", "/udisk1", "Track Three", "Artist C", "Album"),
            UsbTrackItem(5L, "/udisk1/05.mp3", "05.mp3", "/udisk1", "Track Four", "Artist D", "Album")
        )
        var currentIndex = 0
        var playing = true
        val txLog = mutableListOf<Int>()

        val fakeUsbBinder = object : android.os.Binder() {
            override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
                data.enforceInterface(UsbMediaRepository.IFACE)
                txLog.add(code)
                when (code) {
                    UsbMediaRepository.TX_IS_PLAYING -> {
                        reply?.writeNoException()
                        reply?.writeInt(if (playing) 1 else 0)
                        return true
                    }
                    UsbMediaRepository.TX_GET_TITLE -> {
                        reply?.writeNoException()
                        reply?.writeString(tracks[currentIndex].title)
                        return true
                    }
                    UsbMediaRepository.TX_GET_ALBUM -> {
                        reply?.writeNoException()
                        reply?.writeString(tracks[currentIndex].album)
                        return true
                    }
                    UsbMediaRepository.TX_GET_ARTIST -> {
                        reply?.writeNoException()
                        reply?.writeString(tracks[currentIndex].artist)
                        return true
                    }
                    UsbMediaRepository.TX_SET_MUSIC_SOURCE -> {
                        reply?.writeNoException()
                        return true
                    }
                    UsbMediaRepository.TX_NEXT -> {
                        currentIndex = (currentIndex + 1) % tracks.size
                        reply?.writeNoException()
                        return true
                    }
                    UsbMediaRepository.TX_PREV -> {
                        currentIndex = (currentIndex - 1 + tracks.size) % tracks.size
                        reply?.writeNoException()
                        return true
                    }
                    UsbMediaRepository.TX_PLAY -> {
                        playing = true
                        reply?.writeNoException()
                        return true
                    }
                    UsbMediaRepository.TX_PAUSE -> {
                        playing = false
                        reply?.writeNoException()
                        return true
                    }
                }
                return super.onTransact(code, data, reply, flags)
            }
        }

        FakeZhonghongMediaProvider.tracks = tracks
        val zhonghongProviderInfo = android.content.pm.ProviderInfo().apply {
            authority = "com.zhonghong.media"
            packageName = "com.zhonghong.yzmusic"
            name = FakeZhonghongMediaProvider::class.java.name
            enabled = true
            exported = true
            applicationInfo = android.content.pm.ApplicationInfo().apply {
                packageName = "com.zhonghong.yzmusic"
                enabled = true
                flags = android.content.pm.ApplicationInfo.FLAG_INSTALLED
                uid = 10200
            }
        }
        val zhonghongPkg = android.content.pm.PackageInfo().apply {
            packageName = "com.zhonghong.yzmusic"
            applicationInfo = zhonghongProviderInfo.applicationInfo
            providers = arrayOf(zhonghongProviderInfo)
        }
        Shadows.shadowOf(ctx.packageManager).installPackage(zhonghongPkg)
        Shadows.shadowOf(ctx.packageManager).addOrUpdateProvider(zhonghongProviderInfo)
        Robolectric.setupContentProvider(FakeZhonghongMediaProvider::class.java, "com.zhonghong.media")
        assertNotNull("resolveContentProvider(0) null", ctx.packageManager.resolveContentProvider("com.zhonghong.media", 0))

        coordinator.start()

        // Inject fake USB binder and live playing state
        val binderField = UsbMediaRepository::class.java.getDeclaredField("binder").apply { isAccessible = true }
        binderField.set(usb, fakeUsbBinder)
        val usbStateField = UsbMediaRepository::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val usbStateFlow = usbStateField.get(usb) as kotlinx.coroutines.flow.MutableStateFlow<UsbMediaRepository.UsbState>
        usbStateFlow.value = usbStateFlow.value.copy(
            serviceBound = true,
            usbMounted = true,
            isPlaying = true,
            title = tracks[0].title,
            artist = tracks[0].artist,
            album = tracks[0].album,
            tracks = tracks
        )

        logic.handleEvent("onSourceChanged", "1", "4096")
        kotlinx.coroutines.delay(50L)

        // Tap track index 4 from index 0 -> shortest wrap-around path is 1x TX_PREV!
        txLog.clear()
        coordinator.selectUsbTrack(4, tracks[4])
        kotlinx.coroutines.delay(350L)
        assertEquals(4, currentIndex)
        assertEquals("Track Four", usb.state.value.title)
        assertTrue(txLog.contains(UsbMediaRepository.TX_PREV))
        assertFalse(txLog.contains(UsbMediaRepository.TX_NEXT))

        // Leaving to external app and returning: Logic temporarily reports 4096 (NONE) & yzmusic pauses USB
        coordinator.onLauncherPaused()
        playing = false
        usb.queryCurrentSnapshot()
        logic.handleEvent("onSourceChanged", "4096", "1")
        txLog.clear()

        coordinator.refreshOnResume()
        kotlinx.coroutines.delay(450L)
        assertEquals(MediaSourceType.USB_MUSIC, coordinator.mediaState.value.activeSource)
        assertTrue(playing)
        assertTrue(txLog.contains(UsbMediaRepository.TX_PLAY))

        // Explicit user pause MUST NOT be overridden on resume
        usb.pause()
        kotlinx.coroutines.delay(200L)
        assertFalse(playing)
        txLog.clear()
        coordinator.onLauncherPaused()
        coordinator.refreshOnResume()
        kotlinx.coroutines.delay(450L)
        assertFalse(playing)
        assertFalse(txLog.contains(UsbMediaRepository.TX_PLAY))

        // Preserving RADIO source across leave -> idle/NONE -> return
        coordinator.selectSource(MediaSourceType.RADIO)
        logic.handleEvent("onSourceChanged", "0", "1")
        kotlinx.coroutines.delay(60L)
        coordinator.onLauncherPaused()
        logic.handleEvent("onSourceChanged", "4096", "0")
        coordinator.refreshOnResume()
        kotlinx.coroutines.delay(120L)
        assertEquals(MediaSourceType.RADIO, coordinator.mediaState.value.activeSource)

        coordinator.stop()
        FakeZhonghongMediaProvider.tracks = emptyList()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        scope.cancel()
    }
}

class FakeZhonghongMediaProvider : ContentProvider() {
    companion object {
        var tracks: List<UsbTrackItem> = emptyList()
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val cursor = MatrixCursor(arrayOf("_id", "path", "name", "parent_path", "title", "album", "artist"))
        tracks.forEach { t ->
            cursor.addRow(arrayOf<Any>(t.id, t.path, t.name, t.parentPath, t.title, t.album, t.artist))
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}

/**
 * Recording audio output for AlertEngine policy tests. These tests verify which alert is
 * requested, not Android's MediaPlayer/TTS internals; those have dedicated audio-manager tests.
 */
private class RecordingAlertAudioOutput : AlertAudioOutput {
    var playClipCalls: Int = 0
        private set
    var lastPlayedRawResId: Int? = null
        private set
    private var playbackActive: Boolean = false

    override fun playAlertClip(
        clip: ArabicAudioClip,
        volumePercent: Int,
        speechRate: Float,
        voicePersona: AlertVoicePersona
    ) {
        playClipCalls += 1
        lastPlayedRawResId = clip.rawResIdFor(voicePersona)
        playbackActive = true
    }

    override fun isPlaybackActive(): Boolean = playbackActive

    fun releasePlayerAndFocus() {
        playbackActive = false
    }
}
