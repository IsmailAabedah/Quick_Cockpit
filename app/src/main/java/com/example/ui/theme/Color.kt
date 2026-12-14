package com.example.ui.theme

import androidx.compose.ui.graphics.Color

object CockpitColors {
    // Midnight Luxury: deep sapphire-obsidian, luminous satin gold and crisp ice-titanium.
    val MidnightBg = Color(0xFF070C15)
    val MidnightSurface = Color(0xFF101C2C)
    val MidnightSurfaceAlt = Color(0xFF1B2C42)
    val MidnightPrimary = Color(0xFFEAC578)
    val MidnightSecondary = Color(0xFF8BC4E6)
    val MidnightAccent = Color(0xFF8BC4E6)
    val MidnightBorder = Color(0xFF3E5670)

    // Obsidian Sport: graphite, race red and cool steel.
    val SportBg = Color(0xFF080A0E)
    val SportSurface = Color(0xFF121720)
    val SportSurfaceAlt = Color(0xFF1D2632)
    val SportPrimary = Color(0xFFFF5548)
    val SportAccent = Color(0xFFB8CBDD)
    val SportBorder = Color(0xFF34404E)

    // Royal Sapphire: ink blue, vivid sapphire and warm metallic details.
    val SapphireBg = Color(0xFF050A18)
    val SapphireSurface = Color(0xFF0D1830)
    val SapphireSurfaceAlt = Color(0xFF172845)
    val SapphirePrimary = Color(0xFF78ADFF)
    val SapphireAccent = Color(0xFFE8C27F)
    val SapphireBorder = Color(0xFF2C4368)

    // Champagne Titanium: warm black, satin gold and titanium.
    val TitaniumBg = Color(0xFF0B0A09)
    val TitaniumSurface = Color(0xFF171512)
    val TitaniumSurfaceAlt = Color(0xFF25211B)
    val TitaniumPrimary = Color(0xFFE8C991)
    val TitaniumAccent = Color(0xFFADB9C3)
    val TitaniumBorder = Color(0xFF493D2D)

    // Carbon Amber: technical graphite with a restrained amber instrument glow.
    val CarbonBg = Color(0xFF080B0F)
    val CarbonSurface = Color(0xFF141A21)
    val CarbonSurfaceAlt = Color(0xFF202A34)
    val CarbonPrimary = Color(0xFFF5B94E)
    val CarbonAccent = Color(0xFF9BC5CF)
    val CarbonBorder = Color(0xFF34434F)

    // Daylight Silver: warm porcelain, ink typography and deep teal.
    val DayBg = Color(0xFFE8EEF3)
    val DaySurface = Color(0xFFFAFCFE)
    val DaySurfaceAlt = Color(0xFFE1E9EF)
    val DayPrimary = Color(0xFF146C84)
    val DayOnBg = Color(0xFF172B3B)
    val DayBorder = Color(0xFFC2D0DA)

    // Daylight Silver keeps its own cool-metal identity when the automatic mode switches to night.
    val SilverNightBg = Color(0xFF0A131B)
    val SilverNightSurface = Color(0xFF131F29)
    val SilverNightSurfaceAlt = Color(0xFF1D2B36)
    val SilverNightPrimary = Color(0xFF9BC8D9)
    val SilverNightAccent = Color(0xFFD1DCE3)
    val SilverNightBorder = Color(0xFF3B5362)

    // Emerald Drive: midnight green, jade and pale mint.
    val EmeraldBg = Color(0xFF061411)
    val EmeraldSurface = Color(0xFF0D211D)
    val EmeraldSurfaceAlt = Color(0xFF15372F)
    val EmeraldPrimary = Color(0xFF56D6AC)
    val EmeraldAccent = Color(0xFFB7E7D7)
    val EmeraldBorder = Color(0xFF28574A)

    // Dark-mode semantic statuses (vivid, crisp, high-contrast on deep cockpit surfaces).
    val StatusGoodDark = Color(0xFF26C26A)
    val StatusWarningDark = Color(0xFFFA8619)
    val StatusCriticalDark = Color(0xFFEF5D63)
    val StatusInfoDark = Color(0xFF4CC3F7)
    val StatusMutedDark = Color(0xFF8C9EB0)

    // Light-mode semantic statuses (deep, saturated pigments for WCAG AA+ readability on bright surfaces).
    val StatusGoodLight = Color(0xFF0E743D)
    val StatusWarningLight = Color(0xFFAB3F00)
    val StatusCriticalLight = Color(0xFFC62828)
    val StatusInfoLight = Color(0xFF0369A1)
    val StatusMutedLight = Color(0xFF526373)

    // Non-Compose fallback aliases preserve crisp dark-cockpit tones; Compose UI uses LocalCockpitSemanticColors.
    val StatusGood = StatusGoodDark
    val StatusWarning = StatusWarningDark
    val StatusCritical = StatusCriticalDark
    val StatusInfo = StatusInfoDark
    val StatusMuted = StatusMutedDark
}
