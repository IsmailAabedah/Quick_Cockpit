package com.example.data

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36])
class NavigationSearchIntentPolicyTest {

    private fun queryParameter(uri: Uri, name: String): String? {
        // geo: is an opaque URI on Android. Uri.getQueryParameter() throws for it, so
        // read and decode the query carried in schemeSpecificPart explicitly.
        val queryPart = uri.schemeSpecificPart.substringAfter("?", "")
        if (queryPart.isEmpty()) return null
        val entry = queryPart.split('&').firstOrNull { it.substringBefore('=') == name }
        return entry?.substringAfter('=', "")?.let { Uri.decode(it) }
    }

    @Test
    fun googleMapsReceivesCoordinateBiasedCategoricalGeoSearch() {
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = "رستوران",
            preferredPackage = AppCatalogRepository.PKG_GMAPS,
            latitude = 35.7001,
            longitude = 51.4001,
            maxQueryLength = 100
        )

        assertEquals(NavigationSearchLaunchResult.SEARCH_UNSUPPORTED, plan.unresolvedResult)
        assertEquals(1, plan.intents.size)
        val intent = plan.intents.single()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertTrue(intent.categories?.contains(Intent.CATEGORY_DEFAULT) == true)
        assertEquals(AppCatalogRepository.PKG_GMAPS, intent.getPackage())
        assertEquals("geo", intent.data?.scheme)
        assertEquals("35.7001,51.4001", intent.data?.schemeSpecificPart?.substringBefore("?"))
        assertEquals("رستوران", intent.data?.let { queryParameter(it, "q") })
    }

    @Test
    fun neshanGetsSearchQueryWithoutCoordinateMarker() {
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = "پمپ بنزین",
            preferredPackage = AppCatalogRepository.PKG_NESHAN,
            latitude = 35.7001,
            longitude = 51.4001,
            maxQueryLength = 100
        )

        assertEquals(NavigationSearchLaunchResult.SEARCH_UNSUPPORTED, plan.unresolvedResult)
        assertEquals(1, plan.intents.size)
        val intent = plan.intents.single()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertTrue(intent.categories?.contains(Intent.CATEGORY_DEFAULT) == true)
        assertEquals(AppCatalogRepository.PKG_NESHAN, intent.getPackage())
        assertEquals("0,0", intent.data?.schemeSpecificPart?.substringBefore("?"))
        assertEquals("پمپ بنزین نزدیک من", intent.data?.let { queryParameter(it, "q") })
    }

    @Test
    fun baladReceivesPackageScopedStandardGeoSearchWithNoCoordinateAsDestination() {
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = "تعمیرگاه",
            preferredPackage = AppCatalogRepository.PKG_BALAD,
            latitude = 35.7001,
            longitude = 51.4001,
            maxQueryLength = 100
        )

        assertEquals(NavigationSearchLaunchResult.SEARCH_UNSUPPORTED, plan.unresolvedResult)
        assertEquals(1, plan.intents.size)
        val intent = plan.intents.single()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertTrue(intent.categories?.contains(Intent.CATEGORY_DEFAULT) == true)
        assertEquals(AppCatalogRepository.PKG_BALAD, intent.getPackage())
        assertEquals("0,0", intent.data?.schemeSpecificPart?.substringBefore("?"))
        assertEquals("تعمیرگاه نزدیک من", intent.data?.let { queryParameter(it, "q") })
    }

    @Test
    fun unknownProviderRemainsPackageScopedAndNeverFallsThroughToAnotherMap() {
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = "hospital",
            preferredPackage = "org.example.customnav",
            latitude = 35.7,
            longitude = 51.4
        )

        assertEquals(1, plan.intents.size)
        val intent = plan.intents.single()
        assertEquals("org.example.customnav", intent.getPackage())
        assertEquals("0,0", intent.data?.schemeSpecificPart?.substringBefore("?"))
        assertEquals("hospital نزدیک من", intent.data?.let { queryParameter(it, "q") })
        assertTrue(plan.intents.none { it.getPackage() == AppCatalogRepository.PKG_NESHAN })
    }

    @Test
    fun emptyPreferredPackageUsesGenericAndroidGeoSearch() {
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = "pharmacy",
            preferredPackage = "",
            latitude = 35.7,
            longitude = 51.4
        )

        assertEquals(1, plan.intents.size)
        assertEquals(Intent.ACTION_VIEW, plan.intents.single().action)
        assertEquals(null, plan.intents.single().getPackage())
        assertEquals("0,0", plan.intents.single().data?.schemeSpecificPart?.substringBefore("?"))
        assertEquals("pharmacy نزدیک من", plan.intents.single().data?.let { queryParameter(it, "q") })
    }

    @Test
    fun invalidGpsCenterDoesNotCreateAnInvalidGoogleGeoUriAndBlankQueryIsRejected() {
        val invalidGpsPlan = NavigationSearchIntentPolicy.createPlan(
            query = "food",
            preferredPackage = AppCatalogRepository.PKG_GMAPS,
            latitude = 95.0,
            longitude = 51.0
        )
        assertEquals("0,0", invalidGpsPlan.intents.single().data?.schemeSpecificPart?.substringBefore("?"))

        val blankPlan = NavigationSearchIntentPolicy.createPlan(
            query = "   ",
            preferredPackage = AppCatalogRepository.PKG_GMAPS,
            latitude = null,
            longitude = null
        )
        assertTrue(blankPlan.intents.isEmpty())
    }


    @Test
    fun typedDestinationQueryDoesNotAddNearbyQualifierWithoutGpsCenter() {
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = "خیابان آزادی",
            preferredPackage = AppCatalogRepository.PKG_NESHAN,
            latitude = null,
            longitude = null
        )

        assertEquals(
            "خیابان آزادی",
            plan.intents.single().data?.let { queryParameter(it, "q") }
        )
        assertEquals("0,0", plan.intents.single().data?.schemeSpecificPart?.substringBefore("?"))
    }

    @Test
    fun currentAndLegacyBaladPackagesAreRecognizedAsNavigationApps() {
        assertTrue(AppCatalogRepository.NAV_CANDIDATE_PACKAGES.contains(AppCatalogRepository.PKG_BALAD))
        assertTrue(AppCatalogRepository.NAV_CANDIDATE_PACKAGES.contains(AppCatalogRepository.PKG_BALAD_LEGACY))
    }

    @Test
    fun otherInstalledAppsAreRecognizedWhenTheyAdvertiseGeoSearchSupport() {
        assertTrue(
            AppCatalogRepository.isNavigationPackage(
                packageName = "org.example.custommaps",
                label = "Custom",
                geoSearchPackages = setOf("org.example.custommaps")
            )
        )
        assertTrue(
            !AppCatalogRepository.isNavigationPackage(
                packageName = "org.example.other",
                label = "Custom",
                geoSearchPackages = emptySet()
            )
        )
    }
}
