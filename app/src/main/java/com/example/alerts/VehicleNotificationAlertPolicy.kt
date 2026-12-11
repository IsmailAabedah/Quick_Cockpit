package com.example.alerts

import com.example.model.ActiveAlert
import com.example.model.AlertType

/**
 * Keeps the live banner count aligned with the distinct vehicle events written to the inbox.
 *
 * The live AlertEngine may expose both a base condition and its escalated form at once.
 * The inbox intentionally persists only the escalated event in those cases, so both surfaces
 * must share this projection instead of counting the raw AlertEngine list independently.
 */
object VehicleNotificationAlertPolicy {

    private val individualDoorTypes = setOf(
        AlertType.DOOR_FL_OPEN,
        AlertType.DOOR_FR_OPEN,
        AlertType.DOOR_RL_OPEN,
        AlertType.DOOR_RR_OPEN
    )

    fun alertsForInbox(alerts: List<ActiveAlert>): List<ActiveAlert> {
        // NotificationEventRepository uses one event key per AlertType. Deduplicate here too,
        // so a duplicate producer row can never inflate the banner count.
        val uniqueAlerts = alerts.distinctBy { it.type }
        val activeTypes = uniqueAlerts.mapTo(mutableSetOf()) { it.type }
        val dangerousDoorEscalation =
            AlertType.DANGEROUS_DOOR_WHILE_MOVING in activeTypes
        val dangerousTrunkEscalation =
            AlertType.DANGEROUS_TRUNK_WHILE_MOVING in activeTypes

        return uniqueAlerts.filterNot { alert ->
            alert.type == AlertType.ENGINE_RUNNING_DOOR_OPEN ||
                (dangerousDoorEscalation && alert.type in individualDoorTypes) ||
                (dangerousTrunkEscalation && alert.type == AlertType.TRUNK_OPEN)
        }
    }

    fun countForBanner(alerts: List<ActiveAlert>): Int = alertsForInbox(alerts).size
}
