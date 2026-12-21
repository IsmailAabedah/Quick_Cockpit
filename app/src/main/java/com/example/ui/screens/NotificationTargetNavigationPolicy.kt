package com.example.ui.screens

/**
 * Stable section/index mapping for notification deep links.
 *
 * Keep these values aligned with the actual LazyColumn composition order in
 * MaintenanceTab: header (0), factory-reminder card (1), then user maintenance rows.
 */
internal object NotificationTargetNavigationPolicy {
    private const val MAINTENANCE_HEADER_INDEX = 0
    private const val FACTORY_REMINDERS_CARD_INDEX = 1
    private const val FIRST_MAINTENANCE_ITEM_INDEX = 2

    fun vehicleDetailsSectionIndex(entityId: String?): Int = when (entityId) {
        "tpms" -> 1
        "lighting" -> 2
        else -> 0
    }

    fun maintenanceListIndex(
        subId: String?,
        maintenanceItemIndex: Int? = null
    ): Int = when (subId) {
        "factory_reminder" -> FACTORY_REMINDERS_CARD_INDEX
        "maintenance_backup" -> MAINTENANCE_HEADER_INDEX
        "maintenance_item" -> maintenanceItemIndex
            ?.takeIf { it >= 0 }
            ?.let { FIRST_MAINTENANCE_ITEM_INDEX + it }
            ?: MAINTENANCE_HEADER_INDEX
        else -> MAINTENANCE_HEADER_INDEX
    }
}
