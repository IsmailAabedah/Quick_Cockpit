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
                tokens.dialGlowAlpha,
                tokens.headlineWeight,
                tokens.titleWeight,
                tokens.dialStartAngle,
                tokens.dialSweepAngle,
                tokens.dialStrokeScale,
                tokens.dialBezelStroke,
                tokens.dialInnerBezelStroke,
                tokens.dialMajorTickStroke,
                tokens.dialMinorTickStroke,
                tokens.backdropGridAlphaDark,
                tokens.backdropSilverBaselineAlphaLight
            )
        }

        assertEquals("Each supported appearance must have its own token identity", 4, signatures.distinct().size)
        val midnight = cockpitDesignTokensFor(CockpitDesignProfile.MIDNIGHT_LUXURY)
        assertEquals("Default theme buttons share one control radius", 10f, midnight.controlCornerRadius.value, 0.01f)
        assertEquals("Default theme metric frames preserve an inner inset", 4f, midnight.metricPanelContentInset.value, 0.01f)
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
                tokens.inlineSeparatorDayAlpha,
                tokens.inlineSeparatorNightAlpha,
                tokens.dialTrackAlpha,
                tokens.dialGlowAlpha,
                tokens.dialBezelAlpha,
                tokens.dialInnerBezelAlpha,
                tokens.backdropPrimaryGlowAlphaDark,
                tokens.backdropPrimaryGlowAlphaLight,
                tokens.backdropSecondaryGlowAlphaDark,
                tokens.backdropSecondaryGlowAlphaLight,
                tokens.backdropGridAlphaDark,
                tokens.backdropGridAlphaLight,
                tokens.backdropSportBandStartAlpha,
                tokens.backdropSportBandEndAlpha,
                tokens.backdropSportMainLaneAlpha,
                tokens.backdropSportSecondaryLaneAlpha,
                tokens.backdropChampagneGlowAlphaDark,
                tokens.backdropChampagneGlowAlphaLight,
                tokens.backdropChampagneLineAlphaDark,
                tokens.backdropChampagneLineAlphaLight,
                tokens.backdropSilverWhiteAlphaDark,
                tokens.backdropSilverWhiteAlphaLight,
                tokens.backdropSilverPrimaryAlphaDark,
                tokens.backdropSilverPrimaryAlphaLight,
                tokens.backdropSilverBaselineAlphaDark,
                tokens.backdropSilverBaselineAlphaLight
            )
            assertTrue("$profile contains an invalid alpha", alphas.all { it in 0f..1f })
            assertTrue("$profile card border width must be positive", tokens.cardBorderWidth.value > 0f)
            assertTrue("$profile icon container size must be positive", tokens.iconContainerSize.value > 0f)
            assertTrue("$profile metric radius must be positive", tokens.metricPanelRadius.value > 0f)
            assertTrue("$profile separator thickness must be positive", tokens.separatorThickness.value > 0f)
            assertTrue("$profile inline separator must resolve to two pixels on the target 1.5-density display", tokens.inlineSeparatorThickness.value >= 1.2f)
            assertTrue("$profile day inline divider must remain clearly visible", tokens.inlineSeparatorDayAlpha >= 0.90f)
            assertTrue("$profile night inline divider must remain clearly visible", tokens.inlineSeparatorNightAlpha >= 0.45f)
            assertTrue("$profile dial sweep must be positive", tokens.dialSweepAngle > 0f)
            assertTrue("$profile dial stroke scale must be positive", tokens.dialStrokeScale > 0f)
            assertTrue("$profile dial bezel must be positive", tokens.dialBezelStroke > 0f)
            assertTrue("$profile major tick stroke must be positive", tokens.dialMajorTickStroke > 0f)
            assertTrue("$profile minor tick stroke must be positive", tokens.dialMinorTickStroke > 0f)
        }
    }
}