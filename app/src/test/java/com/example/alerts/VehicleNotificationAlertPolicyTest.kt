package com.example.alerts

import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AlertType
import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleNotificationAlertPolicyTest {

    @Test
    fun escalatedDoorAlertReplacesIndividualDoorAlertsInBannerCount() {
        val frontDoor = alert(AlertType.DOOR_FL_OPEN, AlertSeverity.WARNING)
        val rearDoor = alert(AlertType.DOOR_RR_OPEN, AlertSeverity.WARNING)
        val dangerousDoor = alert(AlertType.DANGEROUS_DOOR_WHILE_MOVING, AlertSeverity.CRITICAL)
        val overspeed = alert(AlertType.OVERSPEED, AlertSeverity.WARNING)

        val alerts = listOf(frontDoor, rearDoor, dangerousDoor, overspeed)

        assertEquals(
            listOf(AlertType.DANGEROUS_DOOR_WHILE_MOVING, AlertType.OVERSPEED),
            VehicleNotificationAlertPolicy.alertsForInbox(alerts).map { it.type }
        )
        assertEquals(2, VehicleNotificationAlertPolicy.countForBanner(alerts))
    }

    @Test
    fun trunkEscalationReplacesBaseTrunkAlert() {
        val trunk = alert(AlertType.TRUNK_OPEN, AlertSeverity.WARNING)
        val dangerousTrunk = alert(AlertType.DANGEROUS_TRUNK_WHILE_MOVING, AlertSeverity.CRITICAL)

        assertEquals(
            listOf(AlertType.DANGEROUS_TRUNK_WHILE_MOVING),
            VehicleNotificationAlertPolicy.alertsForInbox(listOf(trunk, dangerousTrunk)).map { it.type }
        )
        assertEquals(1, VehicleNotificationAlertPolicy.countForBanner(listOf(trunk, dangerousTrunk)))
    }

    @Test
    fun contextOnlyAndDuplicateAlertsDoNotInflateTheCount() {
        val door = alert(AlertType.DOOR_FR_OPEN, AlertSeverity.WARNING)
        val engineContext = alert(AlertType.ENGINE_RUNNING_DOOR_OPEN, AlertSeverity.INFO)
        val duplicateDoor = door.copy(id = "duplicate")
        val uniqueAlert = alert(AlertType.TPMS_LOW_PRESSURE, AlertSeverity.CRITICAL)

        val alerts = listOf(door, duplicateDoor, engineContext, uniqueAlert)
        assertEquals(
            listOf(AlertType.DOOR_FR_OPEN, AlertType.TPMS_LOW_PRESSURE),
            VehicleNotificationAlertPolicy.alertsForInbox(alerts).map { it.type }
        )
        assertEquals(2, VehicleNotificationAlertPolicy.countForBanner(alerts))
    }

    @Test
    fun resolvingEscalationKeepsCountStableUntilUnderlyingConditionIsGone() {
        val door = alert(AlertType.DOOR_FL_OPEN, AlertSeverity.WARNING)
        val dangerousDoor = alert(AlertType.DANGEROUS_DOOR_WHILE_MOVING, AlertSeverity.CRITICAL)

        assertEquals(1, VehicleNotificationAlertPolicy.countForBanner(listOf(door, dangerousDoor)))
        assertEquals(1, VehicleNotificationAlertPolicy.countForBanner(listOf(door)))
        assertEquals(0, VehicleNotificationAlertPolicy.countForBanner(emptyList()))
    }

    private fun alert(type: AlertType, severity: AlertSeverity) = ActiveAlert(
        id = type.name.lowercase(),
        type = type,
        severity = severity,
        titleKey = type.name,
        message = type.name,
        triggeredAtMs = 1L
    )
}
