package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alerts.AlertEngine
import com.example.alerts.ArabicAudioManager
import com.example.data.AppDatabase
import com.example.data.NotificationEventRepository
import com.example.model.AlertType
import com.example.model.BtCallPhase
import com.example.model.DataProviderMode
import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.LightsState
import com.example.model.PowerMode
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.SpeedSource
import com.example.model.VehicleState
import com.example.vehicle.DiagnosticCenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VehicleAlertFreshnessTest {

    private data class Harness(
        val engine: AlertEngine,
        val scope: CoroutineScope,
        val database: AppDatabase
    )

    private fun createHarness(): Harness {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val audio = ArabicAudioManager(context, scope, DiagnosticCenter())
        return Harness(AlertEngine(audio, NotificationEventRepository(database), scope), scope, database)
    }

    private fun close(harness: Harness) {
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        harness.scope.cancel()
        runBlocking { harness.scope.coroutineContext[Job]?.children?.forEach { it.join() } }
        harness.database.close()
    }

    @Test
    fun `stale GPS speed never triggers overspeed even if general CAN snapshot is fresh`() {
        val harness = createHarness()
        try {
            val settings = LauncherSettings(
                voiceAlertsEnabled = false,
                startupGreetingEnabled = false,
                alertOverspeedEnabled = true,
                smartAlertFilteringEnabled = false,
                overspeedThresholdKmh = 80
            )
            val state = VehicleState(
                providerMode = DataProviderMode.REAL,
                powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, 10_000L),
                speedKmh = SignalValue(130, SignalStatus.STALE, 5_999L, "GPS"),
                speedSource = SpeedSource.GPS,
                gear = SignalValue(GearPosition.D, SignalStatus.LIVE, 10_000L),
                lastCanUpdateMs = 10_000L
            )

            harness.engine.evaluate(state, settings, BtCallPhase.IDLE, nowMs = 10_000L)

            assertFalse(harness.engine.activeAlerts.value.any { it.type == AlertType.OVERSPEED })
        } finally {
            close(harness)
        }
    }

    @Test
    fun `stale door frame cannot trigger door or dangerous moving alerts when other CAN signals are fresh`() {
        val harness = createHarness()
        try {
            val settings = LauncherSettings(
                voiceAlertsEnabled = false,
                startupGreetingEnabled = false,
                alertDoorEnabled = true,
                dangerAlertsEnabled = true,
                dangerDoorWhileMovingEnabled = true,
                smartAlertFilteringEnabled = false
            )
            val state = VehicleState(
                providerMode = DataProviderMode.REAL,
                powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, 10_000L),
                speedKmh = SignalValue(30, SignalStatus.LIVE, 10_000L, "CAN"),
                speedSource = SpeedSource.CAN,
                gear = SignalValue(GearPosition.D, SignalStatus.LIVE, 10_000L, "CAN1218"),
                doors = DoorsState(
                    frontLeft = DoorOpenState.OPEN,
                    updatedAtMs = 4_999L,
                    status = SignalStatus.STALE
                ),
                lastCanUpdateMs = 10_000L
            )

            harness.engine.evaluate(state, settings, BtCallPhase.IDLE, nowMs = 10_000L)

            assertFalse(harness.engine.activeAlerts.value.any { it.type == AlertType.DOOR_FL_OPEN })
            assertFalse(harness.engine.activeAlerts.value.any { it.type == AlertType.DANGEROUS_DOOR_WHILE_MOVING })
        } finally {
            close(harness)
        }
    }

    @Test
    fun `fresh GPS speed can trigger overspeed using its own timestamp`() {
        val harness = createHarness()
        try {
            val settings = LauncherSettings(
                voiceAlertsEnabled = false,
                startupGreetingEnabled = false,
                alertOverspeedEnabled = true,
                smartAlertFilteringEnabled = false,
                overspeedThresholdKmh = 80
            )
            val state = VehicleState(
                providerMode = DataProviderMode.REAL,
                powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, 10_000L),
                speedKmh = SignalValue(95, SignalStatus.LIVE, 9_000L, "GPS"),
                speedSource = SpeedSource.GPS,
                gear = SignalValue(GearPosition.D, SignalStatus.LIVE, 10_000L),
                lastCanUpdateMs = 10_000L
            )

            harness.engine.evaluate(state, settings, BtCallPhase.IDLE, nowMs = 10_000L)

            assertTrue(harness.engine.activeAlerts.value.any { it.type == AlertType.OVERSPEED })
        } finally {
            close(harness)
        }
    }

    @Test
    fun recentLastKnownExteriorLightsStillWarnImmediatelyAfterPowerDown() {
        val harness = createHarness()
        try {
            val settings = LauncherSettings(
                voiceAlertsEnabled = false,
                startupGreetingEnabled = false,
                alertLightsLeftOnEnabled = true,
                smartAlertFilteringEnabled = false
            )
            val state = VehicleState(
                powerMode = SignalValue(PowerMode.OFF, SignalStatus.LIVE, 20_000L),
                lights = LightsState(
                    positionLamp = true,
                    updatedAtMs = 12_000L,
                    status = SignalStatus.STALE
                )
            )

            harness.engine.evaluate(state, settings, BtCallPhase.IDLE, nowMs = 20_000L)

            assertTrue(harness.engine.activeAlerts.value.any { it.type == AlertType.LIGHTS_LEFT_ON })
        } finally {
            close(harness)
        }
    }

    @Test
    fun staleExteriorLightSnapshotOlderThanShutdownGraceDoesNotWarn() {
        val harness = createHarness()
        try {
            val settings = LauncherSettings(
                voiceAlertsEnabled = false,
                startupGreetingEnabled = false,
                alertLightsLeftOnEnabled = true,
                smartAlertFilteringEnabled = false
            )
            val state = VehicleState(
                powerMode = SignalValue(PowerMode.OFF, SignalStatus.LIVE, 20_000L),
                lights = LightsState(
                    positionLamp = true,
                    updatedAtMs = 4_000L,
                    status = SignalStatus.STALE
                )
            )

            harness.engine.evaluate(state, settings, BtCallPhase.IDLE, nowMs = 20_000L)

            assertFalse(harness.engine.activeAlerts.value.any { it.type == AlertType.LIGHTS_LEFT_ON })
        } finally {
            close(harness)
        }
    }
}
