package com.example

/**
 * The global vehicle-alert banner is useful on ordinary routes, but redundant in the
 * notification center because that route already presents the complete alert inbox.
 *
 * Hiding the presentation must not resolve, read, dismiss or otherwise mutate alerts.
 */
internal fun shouldShowGlobalVehicleAlertBanner(
    hasActiveAlerts: Boolean,
    currentRoute: CockpitRoute
): Boolean = hasActiveAlerts && currentRoute != CockpitRoute.NOTIFICATION_CENTER
