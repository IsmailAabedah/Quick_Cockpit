package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.model.AVAILABLE_THEME_PALETTES
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.model.toAvailableThemePalette
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.cockpitSemanticColors
import com.example.ui.theme.resolveCockpitThemeSpec
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePalettePolicyTest {

    @Test
    fun exposesExactlyFourCoreDesignThemes() {
        assertEquals(
            listOf(
                ThemePalette.MIDNIGHT_LUXURY,
                ThemePalette.OBSIDIAN_SPORT,
                ThemePalette.CHAMPAGNE_TITANIUM,
                ThemePalette.DAYLIGHT_SILVER
            ),
            AVAILABLE_THEME_PALETTES
        )
    }

    @Test
    fun legacySavedPalettesNormalizeWithoutBreakingSettingsReads() {
        assertEquals(
            ThemePalette.MIDNIGHT_LUXURY,
            ThemePalette.ROYAL_SAPPHIRE.toAvailableThemePalette()
        )
        assertEquals(
            ThemePalette.OBSIDIAN_SPORT,
            ThemePalette.CARBON_AMBER.toAvailableThemePalette()
        )
        assertEquals(
            ThemePalette.DAYLIGHT_SILVER,
            ThemePalette.EMERALD_DRIVE.toAvailableThemePalette()
        )
    }

    @Test
    fun retiredPaletteSelectionsKeepTheirIdentityWhileUsingFourDesignFamilies() {
        val mappings = listOf(
            ThemePalette.ROYAL_SAPPHIRE to CockpitDesignProfile.MIDNIGHT_LUXURY,
            ThemePalette.CARBON_AMBER to CockpitDesignProfile.OBSIDIAN_SPORT,
            ThemePalette.EMERALD_DRIVE to CockpitDesignProfile.DAYLIGHT_SILVER
        )

        mappings.forEach { (savedPalette, expectedProfile) ->
            val spec = resolveCockpitThemeSpec(
                settings = LauncherSettings(palette = savedPalette),
                hourOfDay = 23
            )
            assertEquals(savedPalette, spec.effectivePalette)
            assertEquals(expectedProfile, spec.designProfile)
        }
    }

    @Test
    fun formerCustomAccentSelectionMapsToMidnightWithoutCreatingAFifthTheme() {
        assertEquals(
            ThemePalette.MIDNIGHT_LUXURY,
            ThemePalette.CUSTOM_ACCENT.toAvailableThemePalette()
        )
        assertEquals(
            false,
            AVAILABLE_THEME_PALETTES.contains(ThemePalette.CUSTOM_ACCENT)
        )

        val spec = resolveCockpitThemeSpec(
            settings = LauncherSettings(palette = ThemePalette.CUSTOM_ACCENT),
            hourOfDay = 22
        )
        assertEquals(CockpitDesignProfile.MIDNIGHT_LUXURY, spec.designProfile)
        assertEquals(
            ThemePalette.MIDNIGHT_LUXURY,
            spec.effectivePalette.toAvailableThemePalette()
        )
    }

    @Test
    fun semanticWarningAndGoodColorsMeetWcagContrastAcrossDayAndNightSurfaces() {
        val daySemantic = cockpitSemanticColors(isDaylight = true)
        val nightSemantic = cockpitSemanticColors(isDaylight = false)

        assertNotEquals(daySemantic.warning, nightSemantic.warning)
        assertNotEquals(daySemantic.good, nightSemantic.good)

        val lightSurfaces = listOf(Color.White, CockpitColors.DaySurface, CockpitColors.DaySurfaceAlt)
        lightSurfaces.forEach { surface ->
            assertTrue(
                "Day warning contrast on $surface",
                contrastRatio(daySemantic.warning, surface) >= 4.5f
            )
            assertTrue(
                "Day good contrast on $surface",
                contrastRatio(daySemantic.good, surface) >= 4.5f
            )
            assertTrue(
                "Day critical contrast on $surface",
                contrastRatio(daySemantic.critical, surface) >= 4.5f
            )
        }

        val darkSurfaces = listOf(
            CockpitColors.MidnightSurface,
            CockpitColors.SportSurface,
            CockpitColors.TitaniumSurface,
            CockpitColors.SilverNightSurface
        )
        darkSurfaces.forEach { surface ->
            assertTrue(
                "Night warning contrast on $surface",
                contrastRatio(nightSemantic.warning, surface) >= 5.0f
            )
            assertTrue(
                "Night good contrast on $surface",
                contrastRatio(nightSemantic.good, surface) >= 5.0f
            )
            assertTrue(
                "Night critical contrast on $surface",
                contrastRatio(nightSemantic.critical, surface) >= 4.5f
            )
        }

        assertTrue(contrastRatio(daySemantic.onGood, daySemantic.good) >= 4.5f)
        assertTrue(contrastRatio(daySemantic.onWarning, daySemantic.warning) >= 4.5f)
        assertTrue(contrastRatio(daySemantic.onCritical, daySemantic.critical) >= 4.5f)
        assertTrue(contrastRatio(nightSemantic.onGood, nightSemantic.good) >= 4.5f)
        assertTrue(contrastRatio(nightSemantic.onWarning, nightSemantic.warning) >= 4.5f)
        assertTrue(contrastRatio(nightSemantic.onCritical, nightSemantic.critical) >= 4.5f)
    }

    @Test
    fun defaultMidnightLuxuryPaletteContrastIsCrispAcrossDayAndNight() {
        // Night mode: satin champagne gold & ice-titanium over obsidian-navy surface & background
        assertTrue(contrastRatio(CockpitColors.MidnightPrimary, CockpitColors.MidnightSurface) >= 8.5f)
        assertTrue(contrastRatio(CockpitColors.MidnightSecondary, CockpitColors.MidnightSurface) >= 7.5f)
        assertTrue(contrastRatio(Color(0xFF1E1508), CockpitColors.MidnightPrimary) >= 7.0f)
        assertTrue(contrastRatio(Color(0xFF0A1D2E), CockpitColors.MidnightSecondary) >= 7.0f)
        assertTrue(contrastRatio(Color(0xFFD2DEE9), CockpitColors.MidnightSurface) >= 9.0f)

        // Day mode: deep bronze-amber & deep steel sapphire over bright porcelain surface & surfaceVariant
        val dayPrimary = Color(0xFF8C530D)
        val daySecondary = Color(0xFF1C5E80)
        val daySurface = Color(0xFFFFFFFF)
        val daySurfaceVariant = Color(0xFFDCE5EE)
        assertTrue(contrastRatio(dayPrimary, daySurface) >= 6.0f)
        assertTrue(contrastRatio(dayPrimary, daySurfaceVariant) >= 4.5f)
        assertTrue(contrastRatio(daySecondary, daySurface) >= 6.0f)
        assertTrue(contrastRatio(daySecondary, daySurfaceVariant) >= 4.5f)
        assertTrue(contrastRatio(Color.White, dayPrimary) >= 6.0f)
        assertTrue(contrastRatio(Color.White, daySecondary) >= 6.0f)
    }

    private fun contrastRatio(first: Color, second: Color): Float {
        val l1 = first.luminance() + 0.05f
        val l2 = second.luminance() + 0.05f
        return max(l1, l2) / min(l1, l2)
    }
}
