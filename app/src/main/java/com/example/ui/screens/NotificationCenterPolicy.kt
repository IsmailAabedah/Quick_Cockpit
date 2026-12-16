package com.example.ui.screens

import com.example.data.NotificationEventEntity

data class NotificationCenterCounts(
    val all: Int,
    val active: Int,
    val unread: Int,
    val maintenance: Int,
    val history: Int
)

/**
 * Pure filtering/counting policy for the notification inbox.
 *
 * Active items are severity-first. Historical items are chronological so the history remains
 * a readable timeline instead of unexpectedly reordering older events by their former severity.
 */
object NotificationCenterPolicy {

    fun counts(events: List<NotificationEventEntity>): NotificationCenterCounts {
        val activeEvents = events.filter { it.status == ACTIVE }
        return NotificationCenterCounts(
            all = activeEvents.size,
            active = activeEvents.count { it.category != MAINTENANCE },
            unread = activeEvents.count { !it.isRead },
            maintenance = activeEvents.count { it.category == MAINTENANCE },
            history = events.count { it.status != ACTIVE }
        )
    }

    /**
     * Number of events that still need the driver's attention on the top-bar bell.
     *
     * Vehicle events represent a live vehicle condition, so opening/reading the record must
     * not clear it; its producer clears it only when the condition is resolved or cancelled.
     * Maintenance and system records are reminders/information, so reading an active record
     * dismisses it from the attention badge without deleting it from the inbox.
     *
     * Unknown future categories use the read-to-dismiss rule until they explicitly define a
     * persistent condition lifecycle.
     */
    fun attentionCount(events: List<NotificationEventEntity>): Int =
        events.count { event ->
            event.status == ACTIVE && (event.category == VEHICLE || !event.isRead)
        }

    fun visibleEvents(
        events: List<NotificationEventEntity>,
        filter: NotificationFilter
    ): List<NotificationEventEntity> {
        val selected = when (filter) {
            NotificationFilter.ALL -> events.filter { it.status == ACTIVE }
            NotificationFilter.ACTIVE -> events.filter {
                it.status == ACTIVE && it.category != MAINTENANCE
            }
            NotificationFilter.UNREAD -> events.filter { it.status == ACTIVE && !it.isRead }
            NotificationFilter.MAINTENANCE -> events.filter {
                it.status == ACTIVE && it.category == MAINTENANCE
            }
            NotificationFilter.HISTORY -> events.filter { it.status != ACTIVE }
        }

        if (filter == NotificationFilter.HISTORY) {
            return selected.sortedWith(
                compareByDescending<NotificationEventEntity> { it.createdAtMs }
                    .thenByDescending { it.id }
            )
        }

        return selected.sortedWith(
            compareBy<NotificationEventEntity> {
                if (it.status == ACTIVE) 0 else 1
            }.thenBy {
                when (it.severity) {
                    CRITICAL -> 0
                    WARNING -> 1
                    else -> 2
                }
            }.thenByDescending { it.createdAtMs }
                .thenByDescending { it.id }
        )
    }

    private const val ACTIVE = "ACTIVE"
    private const val VEHICLE = "VEHICLE"
    private const val MAINTENANCE = "MAINTENANCE"
    private const val CRITICAL = "CRITICAL"
    private const val WARNING = "WARNING"
}
