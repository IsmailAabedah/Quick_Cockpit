package com.example.ui.screens

import com.example.data.NotificationEventEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationCenterPolicyTest {

    private fun event(
        id: Long,
        category: String,
        severity: String,
        status: String,
        isRead: Boolean,
        createdAtMs: Long
    ) = NotificationEventEntity(
        id = id,
        eventKey = "event:$id",
        category = category,
        eventType = "TEST_$id",
        title = "Event $id",
        severity = severity,
        message = "Message $id",
        createdAtMs = createdAtMs,
        lastUpdatedAtMs = createdAtMs,
        status = status,
        isRead = isRead
    )

    @Test
    fun countsKeepLifecycleAndCategoryIndependent() {
        val events = listOf(
            event(1, "VEHICLE", "CRITICAL", "ACTIVE", false, 500),
            event(2, "MAINTENANCE", "INFO", "ACTIVE", true, 400),
            event(3, "VEHICLE", "WARNING", "RESOLVED", false, 300),
            event(4, "SYSTEM", "INFO", "CANCELLED", true, 200)
        )

        assertEquals(
            NotificationCenterCounts(
                all = 2,
                active = 1,
                unread = 1,
                maintenance = 1,
                history = 2
            ),
            NotificationCenterPolicy.counts(events)
        )
    }

    @Test
    fun attentionCountKeepsVehicleConditionsUntilResolutionAndRemindersUntilRead() {
        val events = listOf(
            event(1, "VEHICLE", "CRITICAL", "ACTIVE", false, 800),
            event(2, "VEHICLE", "WARNING", "ACTIVE", true, 700),
            event(3, "VEHICLE", "WARNING", "RESOLVED", false, 600),
            event(4, "MAINTENANCE", "INFO", "ACTIVE", false, 500),
            event(5, "MAINTENANCE", "INFO", "ACTIVE", true, 400),
            event(6, "SYSTEM", "INFO", "ACTIVE", false, 300),
            event(7, "SYSTEM", "INFO", "ACTIVE", true, 200),
            event(8, "SYSTEM", "INFO", "CANCELLED", false, 100)
        )

        // Both unread and already-read vehicle conditions remain pending until their lifecycle ends.
        // Active maintenance/system records stop contributing as soon as they are read.
        assertEquals(4, NotificationCenterPolicy.attentionCount(events))
        assertEquals(3, NotificationCenterPolicy.counts(events).unread)

        val allActiveRecordsRead = events.map { event ->
            if (event.status == "ACTIVE") event.copy(isRead = true) else event
        }
        assertEquals(2, NotificationCenterPolicy.attentionCount(allActiveRecordsRead))
        assertEquals(0, NotificationCenterPolicy.counts(allActiveRecordsRead).unread)

        val vehicleConditionsResolved = allActiveRecordsRead.map { event ->
            if (event.category == "VEHICLE" && event.status == "ACTIVE") {
                event.copy(status = "RESOLVED")
            } else {
                event
            }
        }
        assertEquals(0, NotificationCenterPolicy.attentionCount(vehicleConditionsResolved))
    }

    @Test
    fun unreadFilterOnlyIncludesActiveUnreadItems() {
        val events = listOf(
            event(1, "VEHICLE", "CRITICAL", "ACTIVE", false, 500),
            event(2, "VEHICLE", "WARNING", "RESOLVED", false, 300),
            event(3, "VEHICLE", "INFO", "ACTIVE", true, 400)
        )

        assertEquals(
            listOf(1L),
            NotificationCenterPolicy.visibleEvents(events, NotificationFilter.UNREAD).map { it.id }
        )
        assertEquals(
            listOf(1L, 3L),
            NotificationCenterPolicy.visibleEvents(events, NotificationFilter.ALL).map { it.id }
        )
    }

    @Test
    fun maintenanceFilterContainsOnlyActiveMaintenanceEvents() {
        val events = listOf(
            event(1, "MAINTENANCE", "INFO", "ACTIVE", false, 500),
            event(2, "MAINTENANCE", "INFO", "RESOLVED", false, 400),
            event(3, "VEHICLE", "WARNING", "ACTIVE", false, 300)
        )

        assertEquals(
            listOf(1L),
            NotificationCenterPolicy.visibleEvents(events, NotificationFilter.MAINTENANCE).map { it.id }
        )
    }

    @Test
    fun historyIsOrderedByMostRecentEventRatherThanSeverity() {
        val events = listOf(
            event(1, "VEHICLE", "CRITICAL", "RESOLVED", true, 100),
            event(2, "SYSTEM", "INFO", "CANCELLED", true, 300),
            event(3, "VEHICLE", "WARNING", "HISTORICAL", true, 200)
        )

        assertEquals(
            listOf(2L, 3L, 1L),
            NotificationCenterPolicy.visibleEvents(events, NotificationFilter.HISTORY).map { it.id }
        )
    }
    @Test
    fun resolvedUnreadEventsRemainInHistoryButNotInUnreadCountOrFilter() {
        val events = listOf(
            event(1, "VEHICLE", "WARNING", "ACTIVE", false, 500),
            event(2, "VEHICLE", "WARNING", "RESOLVED", false, 400),
            event(3, "SYSTEM", "INFO", "CANCELLED", false, 300)
        )

        assertEquals(1, NotificationCenterPolicy.counts(events).unread)
        assertEquals(
            listOf(1L),
            NotificationCenterPolicy.visibleEvents(events, NotificationFilter.UNREAD).map { it.id }
        )
        assertEquals(
            listOf(2L, 3L),
            NotificationCenterPolicy.visibleEvents(events, NotificationFilter.HISTORY).map { it.id }
        )
    }

}
