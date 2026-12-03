package com.example

import com.example.model.DriveModePolicy
import com.example.model.DashboardLayoutType
import com.example.model.DoorOpenState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.VehicleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveModePolicyTest {
    @Test
    fun driveGearSelectsDrivingModeAndParkRestoresSavedLayout() {
        val settings = LauncherSettings(
            layout = DashboardLayoutType.LUXURY_COCKPIT,
            autoDriveModeEnabled = true,
            driveModeLayout = DashboardLayoutType.MINIMAL_DRIVE
        )
        val driving = VehicleState(gear = SignalValue(GearPosition.D, SignalStatus.LIVE))
        val stopped = VehicleState(gear = SignalValue(GearPosition.P, SignalStatus.LIVE))

        assertEquals(DashboardLayoutType.MINIMAL_DRIVE, DriveModePolicy.dashboardLayout(settings, driving))
        assertEquals(DashboardLayoutType.LUXURY_COCKPIT, DriveModePolicy.dashboardLayout(settings, stopped))
    }

    @Test
    fun speedCanActivateDrivingModeButReverseNeverDoes() {
        val settings = LauncherSettings(
            layout = DashboardLayoutType.LUXURY_COCKPIT,
            autoDriveModeEnabled = true,
            driveModeLayout = DashboardLayoutType.SPORT_DIGITAL
        )
        val moving = VehicleState(speedKmh = SignalValue(8, SignalStatus.LIVE))
        val reverse = VehicleState(
            isInReverse = true,
            speedKmh = SignalValue(8, SignalStatus.LIVE),
            gear = SignalValue(GearPosition.R, SignalStatus.LIVE)
        )

        assertTrue(DriveModePolicy.shouldUseDrivingLayout(moving))
        assertFalse(DriveModePolicy.shouldUseDrivingLayout(reverse))
        assertEquals(DashboardLayoutType.LUXURY_COCKPIT, DriveModePolicy.dashboardLayout(settings, reverse))
    }

    @Test
    fun disabledAutomaticModeLeavesSavedLayoutUntouched() {
        val settings = LauncherSettings(layout = DashboardLayoutType.CLASSIC_AUTOMOTIVE)
        val driving = VehicleState(gear = SignalValue(GearPosition.D, SignalStatus.LIVE))

        assertEquals(DashboardLayoutType.CLASSIC_AUTOMOTIVE, DriveModePolicy.dashboardLayout(settings, driving))
    }
}
