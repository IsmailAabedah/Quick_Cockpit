package com.example

import com.example.model.AVAILABLE_THEME_PALETTES
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.model.toAvailableThemePalette
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.resolveCockpitThemeSpec
import org.junit.Assert.assertEquals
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
}
