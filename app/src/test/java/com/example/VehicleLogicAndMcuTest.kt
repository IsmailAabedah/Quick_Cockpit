package com.example

import com.example.data.MaintenanceRepository
import com.example.media.RadioRepository
import com.example.model.AppLanguage
import com.example.model.BtCallPhase
import com.example.model.CalendarType
import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.EngineRunningState
import com.example.model.GearPosition
import com.example.model.NumeralStyle
import com.example.model.PepsCandidateSnapshot
import com.example.model.PowerMode
import com.example.model.SignalStatus
import com.example.model.SpeedSource
import com.example.ui.theme.NumeralFormatter
import com.example.vehicle.AdapterCircuitBreaker
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.ExperimentalRemoteKeyDetector
import com.example.vehicle.McuRepository
import com.example.vehicle.SystemStateRepository
import com.example.vehicle.VehicleStateEvaluator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.test.core.app.ApplicationProvider

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VehicleLogicAndMcuTest {

    @Test
    fun `shutdown debounce ignores 800ms cranking transient and confirms at 2000ms`() {
        val eval = VehicleStateEvaluator(shutdownDebounceMs = 2_000L)
        assertEquals(PowerMode.IGNITION_ON, eval.evaluatePowerMode(2, 1_000L))
        // Transient drop to 0 for 800ms
        assertEquals(PowerMode.IGNITION_ON, eval.evaluatePowerMode(0, 1_200L))
        assertEquals(PowerMode.IGNITION_ON, eval.evaluatePowerMode(0, 2_000L))
        // Recovers to cranking / ignition
        assertEquals(PowerMode.CRANKING, eval.evaluatePowerMode(3, 2_200L))
        // Real shutdown held >= 2000ms
        assertEquals(PowerMode.CRANKING, eval.evaluatePowerMode(0, 5_000L))
        assertEquals(PowerMode.IGNITION_ON.let { PowerMode.CRANKING }, eval.evaluatePowerMode(0, 6_500L))
        assertEquals(PowerMode.OFF, eval.evaluatePowerMode(0, 7_100L))
    }

    @Test
    fun `engine running requires corroborated green LED 1 and anti-theft 0`() {
        val eval = VehicleStateEvaluator()
        assertEquals(EngineRunningState.RUNNING, eval.evaluateEngineRunning(1, 0, PowerMode.IGNITION_ON))
        assertEquals(EngineRunningState.STOPPED, eval.evaluateEngineRunning(0, 1, PowerMode.IGNITION_ON))
        assertEquals(EngineRunningState.UNKNOWN, eval.evaluateEngineRunning(1, 1, PowerMode.IGNITION_ON))
        assertEquals(EngineRunningState.STOPPED, eval.evaluateEngineRunning(1, 0, PowerMode.ACC))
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
        val mcu = McuRepository(diag, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))

        val offJson = "{\"status\":\"off\"}\u0000".toByteArray()
        val parsedOff = mcu.parseNestedMcuJson(offJson)
        assertNotNull(parsedOff)
        assertEquals("off", parsedOff!!.optString("_wrapper_status"))

        val soundJson = "{\"status\":\"on\",\"result\":\"{\\\"SYS_VOL\\\":14,\\\"SYS_MUTE\\\":false}\"}\u0000".toByteArray()
        val parsedSound = mcu.parseNestedMcuJson(soundJson)
        assertNotNull(parsedSound)
        assertEquals(14, parsedSound!!.optInt("SYS_VOL"))
        assertFalse(parsedSound.optBoolean("SYS_MUTE"))
    }

    @Test
    fun `AM frequency bitwise encoder packs band 3 at bits 14-15`() {
        // (3 shl 14) or 900 = 49152 + 900 = 50052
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
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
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

        // Disabled -> false
        assertFalse(det.evaluate(false, 5, EngineRunningState.RUNNING, doorsOpen, anomaly, 1000L) {})
        // Enabled, door opened then closed, before 5s threshold -> false
        assertFalse(det.evaluate(true, 5, EngineRunningState.RUNNING, doorsOpen, anomaly, 2000L) {})
        assertFalse(det.evaluate(true, 5, EngineRunningState.RUNNING, doorsClosed, anomaly, 4000L) {})
        // Past sensitivity threshold (7500ms >= 2000ms + 5000ms) -> true
        assertTrue(det.evaluate(true, 5, EngineRunningState.RUNNING, doorsClosed, anomaly, 7500L) {})
    }

    @Test
    fun `DiagnosticCenter sanitizes VIN and TUID tokens`() {
        val dc = DiagnosticCenter()
        dc.log("CanRepo", "INFO", "Received VIN_DATA=ABC123456 and TUID=999888")
        val report = dc.buildSanitizedExportText()
        assertFalse(report.contains("ABC123456"))
        assertFalse(report.contains("999888"))
        assertTrue(report.contains("[REDACTED]"))
    }
}
