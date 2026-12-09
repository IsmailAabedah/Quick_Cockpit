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
 * Pure filtering and ordering rules for the notification inbox.
 * Keeping this separate from Compose makes the count and lifecycle rules testable.
 */
object NotificationCenterPolicy {

    fun counts(events: List<NotificationEventEntity>): NotificationCenterCounts {
        val activeEvents = events.filter { it.status == "ACTIVE" }
        return NotificationCenterCounts(
            all = activeEvents.size,
            active = activeEvents.count { it.category != "MAINTENANCE" },
            unread = events.count { !it.isRead },
            maintenance = activeEvents.count { it.category == "MAINTENANCE" },
            history = events.count { it.status != "ACTIVE" }
        )
    }

    fun visibleEvents(
        events: List<NotificationEventEntity>,
        filter: NotificationFilter
    ): List<NotificationEventEntity> {
        val selected = when (filter) {
            NotificationFilter.ALL -> events.filter { it.status == "ACTIVE" }
            NotificationFilter.ACTIVE -> events.filter {
                it.status == "ACTIVE" && it.category != "MAINTENANCE"
            }
            NotificationFilter.UNREAD -> events.filter { !it.isRead }
            NotificationFilter.MAINTENANCE -> events.filter {
                it.status == "ACTIVE" && it.category == "MAINTENANCE"
            }
            NotificationFilter.HISTORY -> events.filter { it.status != "ACTIVE" }
        }

        return if (filter == NotificationFilter.HISTORY) {
            selected.sortedByDescending { it.createdAtMs }
        } else {
            selected.sortedWith(
                compareBy<NotificationEventEntity> {
                    if (it.status == "ACTIVE") 0 else 1
                }.thenBy {
                    when (it.severity) {
                        "CRITICAL" -> 0
                        "WARNING" -> 1
                        else -> 2
                    }
                }.thenByDescending { it.createdAtMs }
            )
        }
    }
}
