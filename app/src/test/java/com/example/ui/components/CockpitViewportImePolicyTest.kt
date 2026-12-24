package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class CockpitViewportImePolicyTest {

    @Test
    fun imeInsetRestoresThePreKeyboardReferenceHeight() {
        assertEquals(
            400f,
            resolveImeStableViewportHeightDp(
                availableHeightDp = 250f,
                imeBottomInsetDp = 150f
            ),
            0.01f
        )
    }

    @Test
    fun hiddenImeLeavesTheMeasuredViewportHeightUnchanged() {
        assertEquals(
            340f,
            resolveImeStableViewportHeightDp(
                availableHeightDp = 340f,
                imeBottomInsetDp = 0f
            ),
            0.01f
        )
    }

    @Test
    fun firstCompositionWithoutAnImeBaselineUsesOnlyTheReportedInset() {
        assertEquals(
            0f,
            resolveEffectiveImeBottomInsetDp(
                currentRootHeightDp = 250f,
                preImeRootHeightDp = null,
                reportedImeBottomInsetDp = 0f
            ),
            0.01f
        )
    }

    @Test
    fun adjustResizeRootDeltaRestoresMetricsWhenImeInsetIsMissing() {
        assertEquals(
            150f,
            resolveEffectiveImeBottomInsetDp(
                currentRootHeightDp = 250f,
                preImeRootHeightDp = 400f,
                reportedImeBottomInsetDp = 0f
            ),
            0.01f
        )
    }

    @Test
    fun measuredRootResizeTakesPrecedenceOverAnApproximateLegacyInset() {
        assertEquals(
            150f,
            resolveEffectiveImeBottomInsetDp(
                currentRootHeightDp = 250f,
                preImeRootHeightDp = 400f,
                reportedImeBottomInsetDp = 176f
            ),
            0.01f
        )
    }

    @Test
    fun reportedImeInsetIsUsedWhenTheActivityRootDoesNotResize() {
        assertEquals(
            150f,
            resolveEffectiveImeBottomInsetDp(
                currentRootHeightDp = 400f,
                preImeRootHeightDp = 400f,
                reportedImeBottomInsetDp = 150f
            ),
            0.01f
        )
    }

    @Test
    fun routeBannerCompressionCannotAlterTheActivityRootImeBaseline() {
        // The global alert changes the route's child height, not the Activity root.
        assertEquals(
            0f,
            resolveEffectiveImeBottomInsetDp(
                currentRootHeightDp = 400f,
                preImeRootHeightDp = 400f,
                reportedImeBottomInsetDp = 0f
            ),
            0.01f
        )
    }

    @Test
    fun invalidNegativeImeInsetCannotShrinkTheReferenceHeight() {
        assertEquals(
            300f,
            resolveImeStableViewportHeightDp(
                availableHeightDp = 300f,
                imeBottomInsetDp = -24f
            ),
            0.01f
        )
    }
}
