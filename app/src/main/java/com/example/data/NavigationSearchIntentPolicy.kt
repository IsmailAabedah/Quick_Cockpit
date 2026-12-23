package com.example.data

import android.content.Intent
import android.net.Uri

internal enum class NavigationSearchLaunchResult {
    LAUNCHED,
    NO_HANDLER,
    SEARCH_UNSUPPORTED
}

internal data class NavigationSearchIntentPlan(
    val intents: List<Intent>,
    val unresolvedResult: NavigationSearchLaunchResult
)

/**
 * Builds standards-based, provider-scoped search intents.
 * Google Maps receives a coordinate-biased geo query. Other providers receive geo:0,0 and an
 * explicit Persian nearby qualifier when the caller identifies a nearby-category request.
 * This avoids sending a coordinate marker alongside q to providers that may ignore the search text.
 */
internal object NavigationSearchIntentPolicy {
    fun createPlan(
        query: String,
        preferredPackage: String,
        latitude: Double?,
        longitude: Double?,
        maxQueryLength: Int = 160
    ): NavigationSearchIntentPlan {
        val safeQuery = query.trim().take(maxQueryLength.coerceAtLeast(0))
        if (safeQuery.isBlank()) {
            return NavigationSearchIntentPlan(
                intents = emptyList(),
                unresolvedResult = NavigationSearchLaunchResult.NO_HANDLER
            )
        }

        val hasCenter = latitude != null && longitude != null &&
            latitude.isFinite() && latitude in -90.0..90.0 &&
            longitude.isFinite() && longitude in -180.0..180.0
        val packageName = preferredPackage.trim()
        val googleProvider = packageName == AppCatalogRepository.PKG_GMAPS ||
            packageName == AppCatalogRepository.PKG_GMAPS_LITE
        val providerQuery = if (hasCenter && !googleProvider) {
            "$safeQuery نزدیک من"
        } else {
            safeQuery
        }

        // Google documents geo:lat,lon?q=... to bias category results toward a coordinate.
        // Other providers receive geo:0,0?q=... so the query is not confused with a map marker.
        val uri = if (googleProvider) {
            val center = if (hasCenter) "$latitude,$longitude" else "0,0"
            Uri.parse("geo:$center?q=${Uri.encode(providerQuery)}")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(providerQuery)}")
        }

        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            if (packageName.isNotBlank()) setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val unresolvedResult = if (packageName.isBlank()) {
            NavigationSearchLaunchResult.NO_HANDLER
        } else {
            NavigationSearchLaunchResult.SEARCH_UNSUPPORTED
        }
        return NavigationSearchIntentPlan(
            intents = listOf(intent),
            unresolvedResult = unresolvedResult
        )
    }
}
