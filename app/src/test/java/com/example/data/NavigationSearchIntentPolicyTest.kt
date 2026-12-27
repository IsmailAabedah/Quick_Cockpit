package com.example.data

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36])
class NavigationSearchIntentPolicyTest {

    private fun queryParameter(uri: Uri, name: String): String? {
        val queryPart = uri.schemeSpecificPart.substringAfter("?", "")
        if (queryPart.isEmpty()) return null
        val entry = queryPart.split('&').firstOrNull { it.substringBefore('=') == name }
        return entry?.substringAfter('=', "")?.let { Uri.decode(it) }
    }

    @Test
    fun googleMapsReceivesCoordinateBiasedCategoricalGeoSearch() {
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = "پمپ بنزین",
            preferredPackage = AppCatalogRepository.PKG_GMAPS,
            latitude = 35.7001,
            longitude = 51.4001,
            maxQueryLength = 100
        )

        assertEquals(NavigationSearchTransport.GEO_INTENT, plan.transport)
        val intent = plan.intent ?: throw AssertionError("Expected Google geo intent")
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertTrue(intent.categories?.contains(Intent.CATEGORY_DEFAULT) == true)
        assertEquals(AppCatalogRepository.PKG_GMAPS, intent.getPackage())
        assertEquals("geo", intent.data?.scheme)
        assertEquals("35.7001,51.4001", intent.data?.schemeSpecificPart?.substringBefore("?"))
        assertEquals("پمپ بنزین", intent.data?.let { queryParameter(it, "q") })
    }

    @Test
    fun neshanUsesItsOwnSearchUiInsteadOfAnUndocumentedGeoQuery() {
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = "پمپ بنزین",
            preferredPackage = AppCatalogRepository.PKG_NESHAN,
            latitude = 35.7001,
            longitude = 51.4001,
            maxQueryLength = 100
        )

        assertEquals(NavigationSearchTransport.ACCESSIBILITY_UI, plan.transport)
        assertEquals(AppCatalogRepository.PKG_NESHAN, plan.packageName)
        assertEquals("پمپ بنزین", plan.query)
        assertNull(plan.intent)
        assertEquals(NavigationSearchLaunchResult.SEARCH_UNSUPPORTED, plan.unresolvedResult)
    }

    @Test
    fun baladMainLegacyAndOfflinePackagesUseTheGuardedInAppSearchBridge() {
        listOf(
            AppCatalogRepository.PKG_BALAD,
            AppCatalogRepository.PKG_BALAD_LEGACY,
            AppCatalogRepository.PKG_BALAD_OFFLINE
        ).forEach { packageName ->
            val plan = NavigationSearchIntentPolicy.createPlan(
                query = "تعمیرگاه",
                preferredPackage = packageName,
                latitude = 35.7001,
                longitude = 51.4001,
                maxQueryLength = 100
            )
            assertEquals(NavigationSearchTransport.ACCESSIBILITY_UI, plan.transport)
            assertEquals(packageName, plan.packageName)
            assertEquals("تعمیرگاه", plan.query)
            assertNull(plan.intent)
        }
    }

    @Test
    fun genericGeoProvidersReceiveOnlyTheSelectedPackageIntent() {
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = "تعمیرگاه",
            preferredPackage = "org.example.customnav",
            latitude = 35.7,
            longitude = 51.4
        )

        assertEquals(NavigationSearchTransport.GEO_INTENT, plan.transport)
        val intent = plan.intent ?: throw AssertionError("Expected geo intent")
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertTrue(intent.categories?.contains(Intent.CATEGORY_DEFAULT) == true)
        assertEquals("org.example.customnav", intent.getPackage())
        assertEquals("0,0", intent.data?.schemeSpecificPart?.substringBefore("?"))
        assertEquals("تعمیرگاه نزدیک من", intent.data?.let { queryParameter(it, "q") })
    }

    @Test
    fun typedGenericSearchDoesNotAddNearbyQualifierWithoutGpsCoordinates() {
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = "خیابان آزادی",
            preferredPackage = "org.example.customnav",
            latitude = null,
            longitude = null
        )

        val intent = plan.intent ?: throw AssertionError("Expected geo intent")
        assertEquals("خیابان آزادی", intent.data?.let { queryParameter(it, "q") })
        assertEquals("0,0", intent.data?.schemeSpecificPart?.substringBefore("?"))
    }

    @Test
    fun invalidGoogleGpsUsesZeroCenterAndBlankQueriesAreRejected() {
        val invalidGps = NavigationSearchIntentPolicy.createPlan(
            query = "food",
            preferredPackage = AppCatalogRepository.PKG_GMAPS,
            latitude = 95.0,
            longitude = 51.0
        )
        assertEquals("0,0", invalidGps.intent?.data?.schemeSpecificPart?.substringBefore("?"))

        val blank = NavigationSearchIntentPolicy.createPlan(
            query = "   ",
            preferredPackage = AppCatalogRepository.PKG_GMAPS,
            latitude = null,
            longitude = null
        )
        assertNull(blank.intent)
        assertEquals(NavigationSearchLaunchResult.NO_HANDLER, blank.unresolvedResult)
    }

    @Test
    fun selectorAndRepositoryShareTheSamePreferredProviderResolution() {
        val available = listOf(
            AppCatalogRepository.PKG_GMAPS,
            AppCatalogRepository.PKG_NESHAN,
            AppCatalogRepository.PKG_BALAD
        )

        assertEquals(
            AppCatalogRepository.PKG_BALAD,
            NavigationProviderSelectionPolicy.resolvePackage(
                available,
                AppCatalogRepository.PKG_BALAD
            )
        )
        assertEquals(
            AppCatalogRepository.PKG_NESHAN,
            NavigationProviderSelectionPolicy.resolvePackage(available, "")
        )
        assertEquals(
            AppCatalogRepository.PKG_GMAPS,
            NavigationProviderSelectionPolicy.resolvePackage(
                listOf(AppCatalogRepository.PKG_GMAPS),
                ""
            )
        )
        assertNull(NavigationProviderSelectionPolicy.resolvePackage(emptyList(), ""))
    }

    @Test
    fun knownRegionalProvidersUseAccessibilityInsteadOfInventedSearchParameters() {
        assertTrue(NavigationSearchIntentPolicy.usesAccessibilitySearch(AppCatalogRepository.PKG_NESHAN))
        assertTrue(NavigationSearchIntentPolicy.usesAccessibilitySearch(AppCatalogRepository.PKG_BALAD))
        assertTrue(NavigationSearchIntentPolicy.usesAccessibilitySearch(AppCatalogRepository.PKG_BALAD_OFFLINE))
        assertTrue(!NavigationSearchIntentPolicy.usesAccessibilitySearch(AppCatalogRepository.PKG_GMAPS))
    }
}
