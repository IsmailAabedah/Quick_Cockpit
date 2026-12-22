package com.example.model

/**
 * A locally stored destination. Coordinates are kept on-device so saved places remain
 * available when the head unit has no internet connection.
 */
data class SavedNavigationDestination(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val createdAtMs: Long,
    val isPinned: Boolean = false
) {
    val hasValidCoordinates: Boolean
        get() = latitude.isFinite() && latitude in -90.0..90.0 &&
            longitude.isFinite() && longitude in -180.0..180.0
}
