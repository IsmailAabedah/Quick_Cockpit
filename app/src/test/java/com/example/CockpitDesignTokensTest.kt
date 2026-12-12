package com.example

import com.example.ui.theme.CockpitCardGradientAxis
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.cockpitDesignTokensFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CockpitDesignTokensTest {

    @Test
    fun allFourProfilesHaveDistinctGeometryAndSurfaceSignatures() {
        val profiles = CockpitDesignProfile.values()
        assertEquals(4, profiles.size)

        val signatures = profiles.map { profile ->
            val tokens = cockpitDesignTokensFor(profile)
            listOf(
                tokens.shapeExtraSmall,
                tokens.shapeSmall,
                tokens.shapeMedium,
                tokens.shapeLarge,
                tokens.shapeExtraLarge,
                tokens.cardGradientAxis,
                tokens.cardGlowAlphaDark,
                tokens.sectionMarkerWidth,
                tokens.sectionMarkerHeight,
                tokens.headerBadgeRadius,
                tokens.controlHeight,
                tokens.iconContainerRadius,
                tokens.metricPanelRadius,
                tokens.dialGlowAlpha
            )
        }

        assertEquals("Each supported appearance must have its own token identity", 4, signatures.distinct().size)
        assertTrue(signatures.any { it.contains(CockpitCardGradientAxis.HORIZONTAL) })
        assertEquals(
            1,
            profiles.count { cockpitDesignTokensFor(it).cardGradientAxis == CockpitCardGradientAxis.HORIZONTAL }
        )
    }

    @Test
    fun tokenAlphaValuesStayWithinSafeCompositingRange() {
        CockpitDesignProfile.values().forEach { profile ->
            val tokens = cockpitDesignTokensFor(profile)
            val alphas = listOf(
                tokens.cardBorderAlphaDark,
                tokens.cardBorderAlphaLight,
                tokens.cardHighlightBorderAlpha,
                tokens.cardAccentBorderAlpha,
                tokens.cardGlowAlphaDark,
                tokens.cardGlowAlphaLight,
                tokens.cardHighlightGlowAlpha,
                tokens.cardGradientStartAlphaDark,
                tokens.cardGradientStartAlphaLight,
                tokens.cardGradientMiddleAlphaDark,
                tokens.cardGradientMiddleAlphaLight,
                tokens.cardGradientEndAlphaDark,
                tokens.cardGradientEndAlphaLight,
                tokens.cardTopSheenAlphaDark,
                tokens.cardTopSheenAlphaLight,
                tokens.headerBadgeFillAlpha,
                tokens.headerBadgeBorderAlpha,
                tokens.controlSelectedFillAlpha,
                tokens.controlSelectedBorderAlpha,
                tokens.controlIdleFillAlpha,
                tokens.controlIdleBorderAlpha,
                tokens.statusPillFillAlpha,
                tokens.statusPillBorderAlpha,
                tokens.iconContainerFillAlpha,
                tokens.iconContainerBorderAlpha,
                tokens.metricPanelFillAlpha,
                tokens.metricPanelBorderAlpha,
                tokens.metricAccentAlpha,
                tokens.separatorAlpha,
                tokens.dialTrackAlpha,
                tokens.dialGlowAlpha
            )
            assertTrue("$profile contains an invalid alpha", alphas.all { it in 0f..1f })
            assertTrue("$profile card border width must be positive", tokens.cardBorderWidth.value > 0f)
            assertTrue("$profile icon container size must be positive", tokens.iconContainerSize.value > 0f)
            assertTrue("$profile metric radius must be positive", tokens.metricPanelRadius.value > 0f)
            assertTrue("$profile separator thickness must be positive", tokens.separatorThickness.value > 0f)
        }
    }
}
