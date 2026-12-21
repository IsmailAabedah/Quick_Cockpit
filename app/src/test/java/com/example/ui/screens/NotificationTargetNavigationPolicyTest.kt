package com.example.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationTargetNavigationPolicyTest {

    @Test
    fun vehicleDetailsTargetsResolveToTheirOwningScrollableSection() {
        assertEquals(0, NotificationTargetNavigationPolicy.vehicleDetailsSectionIndex("doors"))
        assertEquals(0, NotificationTargetNavigationPolicy.vehicleDetailsSectionIndex("seatbelt"))
        assertEquals(1, NotificationTargetNavigationPolicy.vehicleDetailsSectionIndex("tpms"))
        assertEquals(2, NotificationTargetNavigationPolicy.vehicleDetailsSectionIndex("lighting"))
        assertEquals(0, NotificationTargetNavigationPolicy.vehicleDetailsSectionIndex(null))
    }

    @Test
    fun maintenanceTargetsMatchTheActualLazyColumnCompositionOrder() {
        assertEquals(0, NotificationTargetNavigationPolicy.maintenanceListIndex("maintenance_backup"))
        assertEquals(1, NotificationTargetNavigationPolicy.maintenanceListIndex("factory_reminder"))
        assertEquals(2, NotificationTargetNavigationPolicy.maintenanceListIndex("maintenance_item", 0))
        assertEquals(4, NotificationTargetNavigationPolicy.maintenanceListIndex("maintenance_item", 2))
    }

    @Test
    fun missingMaintenanceItemFallsBackToTheMaintenanceSection() {
        assertEquals(0, NotificationTargetNavigationPolicy.maintenanceListIndex("maintenance_item", null))
        assertEquals(0, NotificationTargetNavigationPolicy.maintenanceListIndex("maintenance_item", -1))
        assertEquals(0, NotificationTargetNavigationPolicy.maintenanceListIndex(null))
    }
}
