package com.example.model

/**
 * Read-only policy for selecting the compact driving dashboard.
 * Reverse is deliberately excluded so the factory reverse-camera flow is never disrupted.
 */
object DriveModePolicy {
    fun shouldUseDrivingLayout(vehicle: VehicleState): Boolean {
        if (vehicle.isInReverse) return false
        val gear = vehicle.gear.takeIf { it.isUsable }?.value
        if (gear == GearPosition.R) return false
        val speed = vehicle.speedKmh.takeIf { it.isUsable }?.value ?: 0
        return speed >= 5 || gear == GearPosition.D || gear == GearPosition.S
    }

    fun dashboardLayout(settings: LauncherSettings, vehicle: VehicleState): DashboardLayoutType =
        if (settings.autoDriveModeEnabled && shouldUseDrivingLayout(vehicle)) {
            settings.driveModeLayout
        } else {
            settings.layout
        }
}
