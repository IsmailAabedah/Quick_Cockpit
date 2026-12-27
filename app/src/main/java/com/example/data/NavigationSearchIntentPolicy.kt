package com.example.data

import android.content.Intent
import android.net.Uri

internal enum class NavigationSearchLaunchResult {
    LAUNCHED,
    ACCESSIBILITY_STARTED,
    ACCESSIBILITY_REQUIRED,
    NO_HANDLER,
    SEARCH_UNSUPPORTED,
    LAUNCH_FAILED
}

internal enum class NavigationSearchTransport {
    GEO_INTENT,
    ACCESSIBILITY_UI
}

internal data class NavigationSearchIntentPlan(
    val transport: NavigationSearchTransport,
    val packageName: String,
    val query: String,
    val intent: Intent?,
    val unresolvedResult: NavigationSearchLaunchResult
)

/**
 * Resolve one package for both the Navigation screen selector and the launch path.
 * A stale or empty preference falls back to Neshan, then to the first installed map app.
 */
internal object NavigationProviderSelectionPolicy {
    fun resolvePackage(
        availablePackages: List<String>,
        preferredPackage: String
    ): String? {
        val available = availablePackages.filter(String::isNotBlank).distinct()
        val preferred = preferredPackage.trim()
        return available.firstOrNull { it == preferred }
            ?: available.firstOrNull { it == AppCatalogRepository.PKG_NESHAN }
            ?: available.firstOrNull()
    }
}

/**
 * Builds provider-specific search plans.
 *
 * Google Maps receives its documented coordinate-biased geo query. Neshan and Balad do not
 * expose a verified public keyword-search deep link in the reviewed Android references, so
 * their query is entered into the selected app's own search UI through the guarded
 * AccessibilityService bridge. Other providers receive a package-scoped geo query and are
 * launched only when that exact package resolves the intent.
 */
internal object NavigationSearchIntentPolicy {
    private val accessibilitySearchPackages = setOf(
        AppCatalogRepository.PKG_NESHAN,
        AppCatalogRepository.PKG_BALAD,
        AppCatalogRepository.PKG_BALAD_LEGACY,
        AppCatalogRepository.PKG_BALAD_OFFLINE
    )

    fun usesAccessibilitySearch(packageName: String): Boolean =
        packageName.trim() in accessibilitySearchPackages

    fun createPlan(
        query: String,
        preferredPackage: String,
        latitude: Double?,
        longitude: Double?,
        maxQueryLength: Int = 160
    ): NavigationSearchIntentPlan {
        val safeQuery = query.trim().take(maxQueryLength.coerceAtLeast(0))
        val packageName = preferredPackage.trim()
        val unresolved = when {
            safeQuery.isBlank() || packageName.isBlank() ->
                NavigationSearchLaunchResult.NO_HANDLER
            else -> NavigationSearchLaunchResult.SEARCH_UNSUPPORTED
        }

        if (safeQuery.isBlank() || packageName.isBlank()) {
            return NavigationSearchIntentPlan(
                transport = NavigationSearchTransport.GEO_INTENT,
                packageName = packageName,
                query = safeQuery,
                intent = null,
                unresolvedResult = unresolved
            )
        }

        if (usesAccessibilitySearch(packageName)) {
            return NavigationSearchIntentPlan(
                transport = NavigationSearchTransport.ACCESSIBILITY_UI,
                packageName = packageName,
                query = safeQuery,
                intent = null,
                unresolvedResult = NavigationSearchLaunchResult.SEARCH_UNSUPPORTED
            )
        }

        val hasCenter = latitude != null && longitude != null &&
            latitude.isFinite() && latitude in -90.0..90.0 &&
            longitude.isFinite() && longitude in -180.0..180.0
        val googleProvider = packageName == AppCatalogRepository.PKG_GMAPS ||
            packageName == AppCatalogRepository.PKG_GMAPS_LITE
        val providerQuery = if (hasCenter && !googleProvider) {
            "$safeQuery نزدیک من"
        } else {
            safeQuery
        }

        val uri = if (googleProvider && hasCenter) {
            Uri.parse("geo:$latitude,$longitude?q=${Uri.encode(providerQuery)}")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(providerQuery)}")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return NavigationSearchIntentPlan(
            transport = NavigationSearchTransport.GEO_INTENT,
            packageName = packageName,
            query = providerQuery,
            intent = intent,
            unresolvedResult = unresolved
        )
    }
}
