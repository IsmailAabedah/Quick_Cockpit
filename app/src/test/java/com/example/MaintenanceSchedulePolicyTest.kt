package com.example

import com.example.data.MaintenanceEntity
import com.example.data.MaintenanceSchedulePolicy
import com.example.model.LauncherSettings
import com.example.model.OdometerPreference
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.VehicleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaintenanceSchedulePolicyTest {
    private val dayMs = 24L * 60L * 60L * 1000L

    @Test
    fun calendarIntervalCanWarnWithoutAnOdometerReading() {
        val now = 10_000L * dayMs
        val item = MaintenanceEntity(
            sortOrder = 1,
            titleKey = "maint_engine_oil_replace",
            intervalKm = null,
            intervalDays = 60,
            lastServiceOdoKm = null,
            lastServiceDateMs = now - 35L * dayMs
        )

        val status = MaintenanceSchedulePolicy.evaluate(item, currentOdoKm = null, nowMs = now)

        assertEquals(25, status.daysRemaining)
        assertTrue(status.isDueSoon)
        assertFalse(status.isOverdue)
    }

    @Test
    fun calendarIntervalMarksOverdueWhenItsDateHasPassed() {
        val now = 10_000L * dayMs
        val item = MaintenanceEntity(
            sortOrder = 1,
            titleKey = "maint_brake_fluid",
            intervalKm = null,
            intervalDays = 365,
            lastServiceOdoKm = null,
            lastServiceDateMs = now - 366L * dayMs
        )

        val status = MaintenanceSchedulePolicy.evaluate(item, currentOdoKm = null, nowMs = now)

        assertEquals(-1, status.daysRemaining)
        assertTrue(status.isOverdue)
        assertTrue(status.isDueSoon)
    }

    @Test
    fun odometerIntervalKeepsTheExistingFiveHundredKmWarningWindow() {
        val item = MaintenanceEntity(
            sortOrder = 1,
            titleKey = "maint_air_filter",
            intervalKm = 10_000,
            intervalDays = null,
            lastServiceOdoKm = 20_000.0,
            lastServiceDateMs = null
        )

        val status = MaintenanceSchedulePolicy.evaluate(item, currentOdoKm = 29_500.0, nowMs = 0L)

        assertEquals(500, status.kmRemaining)
        assertTrue(status.isDueSoon)
        assertFalse(status.isOverdue)
    }

    @Test
    fun unconfiguredIntervalsDoNotShowAsHealthyOrDue() {
        val item = MaintenanceEntity(
            sortOrder = 1,
            titleKey = "maint_suspension",
            intervalKm = null,
            intervalDays = null,
            lastServiceOdoKm = null,
            lastServiceDateMs = null
        )

        val status = MaintenanceSchedulePolicy.evaluate(item, currentOdoKm = null, nowMs = 0L)

        assertFalse(status.hasConfiguredSchedule)
        assertFalse(status.hasKnownSchedule)
        assertFalse(status.isDueSoon)
        assertFalse(status.isOverdue)
    }

    @Test
    fun configuredIntervalsWithoutServiceBaselineWaitForActualServiceRecord() {
        val item = MaintenanceEntity(
            sortOrder = 1,
            titleKey = "maint_engine_oil_replace",
            intervalKm = 5_000,
            intervalDays = 180,
            lastServiceOdoKm = null,
            lastServiceDateMs = null
        )

        val status = MaintenanceSchedulePolicy.evaluate(item, currentOdoKm = 45_000.0, nowMs = 1_000L)

        assertTrue(status.hasConfiguredSchedule)
        assertFalse(status.hasKnownSchedule)
        assertTrue(status.awaitingServiceRecord)
        assertFalse(status.awaitingServiceDate)
        assertFalse(status.awaitingServiceOdometer)
        assertFalse(status.awaitingCurrentOdometer)
    }

    @Test
    fun mileageIntervalWithRecordedDateButNoServiceOdometerRequestsThatReading() {
        val item = MaintenanceEntity(
            sortOrder = 1,
            titleKey = "maint_engine_oil_replace",
            intervalKm = 5_000,
            intervalDays = null,
            lastServiceOdoKm = null,
            lastServiceDateMs = 2_000L
        )

        val status = MaintenanceSchedulePolicy.evaluate(item, currentOdoKm = 45_000.0, nowMs = 2_000L)

        assertTrue(status.hasConfiguredSchedule)
        assertFalse(status.hasKnownSchedule)
        assertFalse(status.awaitingServiceRecord)
        assertTrue(status.awaitingServiceOdometer)
        assertFalse(status.awaitingCurrentOdometer)
    }

    @Test
    fun calendarIntervalWithMileageSnapshotButNoServiceDateRequestsTheDate() {
        val item = MaintenanceEntity(
            sortOrder = 1,
            titleKey = "maint_engine_oil_replace",
            intervalKm = null,
            intervalDays = 180,
            lastServiceOdoKm = 40_000.0,
            lastServiceDateMs = null
        )

        val status = MaintenanceSchedulePolicy.evaluate(item, currentOdoKm = null, nowMs = 2_000L)

        assertTrue(status.hasConfiguredSchedule)
        assertFalse(status.hasKnownSchedule)
        assertTrue(status.awaitingServiceDate)
        assertFalse(status.awaitingServiceRecord)
    }

    @Test
    fun mileageIntervalWithServiceOdometerButNoFreshVehicleReadingWaitsForCurrentOdometer() {
        val item = MaintenanceEntity(
            sortOrder = 1,
            titleKey = "maint_engine_oil_replace",
            intervalKm = 5_000,
            intervalDays = null,
            lastServiceOdoKm = 40_000.0,
            lastServiceDateMs = 2_000L
        )

        val status = MaintenanceSchedulePolicy.evaluate(item, currentOdoKm = null, nowMs = 2_000L)

        assertTrue(status.hasConfiguredSchedule)
        assertFalse(status.hasKnownSchedule)
        assertFalse(status.awaitingServiceRecord)
        assertFalse(status.awaitingServiceOdometer)
        assertTrue(status.awaitingCurrentOdometer)
    }

    @Test
    fun selectedOdometerPreferenceIsRespected() {
        val now = 50_000L
        val vehicle = VehicleState(
            odometerBcmKm = SignalValue(value = 42_100.0, status = SignalStatus.LIVE, updatedAtMs = now),
            odometerIcmKm = SignalValue(value = 42_250.0, status = SignalStatus.LIVE, updatedAtMs = now)
        )

        assertEquals(
            42_100.0,
            MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
                vehicle, LauncherSettings(odometerPreference = OdometerPreference.BCM_ONLY), now
            )!!,
            0.0
        )
        assertEquals(
            42_250.0,
            MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
                vehicle, LauncherSettings(odometerPreference = OdometerPreference.ICM_ONLY), now
            )!!,
            0.0
        )
        assertEquals(
            42_250.0,
            MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
                vehicle, LauncherSettings(odometerPreference = OdometerPreference.AUTO_ICM_FIRST), now
            )!!,
            0.0
        )
    }

    @Test
    fun automaticOdometerFallsBackToBcmWhenIcmIsStale() {
        val now = 50_000L
        val vehicle = VehicleState(
            odometerBcmKm = SignalValue(value = 42_100.0, status = SignalStatus.LIVE, updatedAtMs = now),
            odometerIcmKm = SignalValue(value = 42_250.0, status = SignalStatus.LIVE, updatedAtMs = now - 10_000L)
        )

        assertEquals(
            42_100.0,
            MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
                vehicle, LauncherSettings(odometerPreference = OdometerPreference.AUTO_ICM_FIRST), now
            )!!,
            0.0
        )
        assertEquals(
            null,
            MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
                vehicle, LauncherSettings(odometerPreference = OdometerPreference.ICM_ONLY), now
            )
        )
    }

}
