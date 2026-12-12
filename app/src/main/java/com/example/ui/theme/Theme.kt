package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.DayNightMode
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.model.toAvailableThemePalette
import java.util.Calendar

enum class CockpitDesignProfile {
    MIDNIGHT_LUXURY,
    OBSIDIAN_SPORT,
    CHAMPAGNE_TITANIUM,
    DAYLIGHT_SILVER
}

@Immutable
data class CockpitThemeSpec(
    // The selected palette and visual design identity remain stable across day/night transitions.
    val effectivePalette: ThemePalette = ThemePalette.MIDNIGHT_LUXURY,
    val designProfile: CockpitDesignProfile = CockpitDesignProfile.MIDNIGHT_LUXURY,
    val isDaylight: Boolean = false
)

val LocalCockpitThemeSpec = staticCompositionLocalOf { CockpitThemeSpec() }

private fun cockpitShapes(profile: CockpitDesignProfile) = when (profile) {
    CockpitDesignProfile.MIDNIGHT_LUXURY -> Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(11.dp),
        medium = RoundedCornerShape(15.dp),
        large = RoundedCornerShape(19.dp),
        extraLarge = RoundedCornerShape(23.dp)
    )
    CockpitDesignProfile.OBSIDIAN_SPORT -> Shapes(
        extraSmall = RoundedCornerShape(2.dp),
        small = RoundedCornerShape(5.dp),
        medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(11.dp),
        extraLarge = RoundedCornerShape(14.dp)
    )
    CockpitDesignProfile.CHAMPAGNE_TITANIUM -> Shapes(
        extraSmall = RoundedCornerShape(5.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(20.dp)
    )
    CockpitDesignProfile.DAYLIGHT_SILVER -> Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(9.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(15.dp),
        extraLarge = RoundedCornerShape(18.dp)
    )
}

private fun designProfileFor(palette: ThemePalette): CockpitDesignProfile = when (palette.toAvailableThemePalette()) {
    ThemePalette.MIDNIGHT_LUXURY, ThemePalette.CUSTOM_ACCENT, ThemePalette.ROYAL_SAPPHIRE ->
        CockpitDesignProfile.MIDNIGHT_LUXURY
    ThemePalette.OBSIDIAN_SPORT, ThemePalette.CARBON_AMBER ->
        CockpitDesignProfile.OBSIDIAN_SPORT
    ThemePalette.CHAMPAGNE_TITANIUM -> CockpitDesignProfile.CHAMPAGNE_TITANIUM
    ThemePalette.DAYLIGHT_SILVER, ThemePalette.EMERALD_DRIVE ->
        CockpitDesignProfile.DAYLIGHT_SILVER
}

/**
 * Resolves real Day/Night polarity independently of theme palette:
 * - DAY: always light mode
 * - NIGHT: always dark mode
 * - AUTO: strictly follows the head unit's local clock hours
 *         (06:00..18:59 Day, 19:00..05:59 Night) without flickering from CAN/ILL signals.
 */
fun resolveDaylightState(
    dayNightMode: DayNightMode,
    illuminationOn: Boolean = false,
    hasLiveIlluminationSignal: Boolean = false,
    hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
): Boolean = when (dayNightMode) {
    DayNightMode.DAY -> true
    DayNightMode.NIGHT -> false
    DayNightMode.AUTO -> hourOfDay in 6..18
}

fun resolveCockpitThemeSpec(
    settings: LauncherSettings,
    hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
): CockpitThemeSpec = CockpitThemeSpec(
    effectivePalette = settings.palette,
    designProfile = designProfileFor(settings.palette),
    isDaylight = resolveDaylightState(
        dayNightMode = settings.dayNightMode,
        hourOfDay = hourOfDay
    )
)

@Composable
fun QuickCockpitTheme(
    settings: LauncherSettings,
    hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    content: @Composable () -> Unit
) {
    // Palette identity is immutable unless the user changes settings.palette.
    // AUTO may switch only the light/dark variant, never the selected palette itself.
    val themeSpec = resolveCockpitThemeSpec(settings, hourOfDay)

    val colorScheme: ColorScheme = if (themeSpec.isDaylight) {
        buildDaylightScheme(themeSpec.effectivePalette, settings.customAccentHex)
    } else {
        buildNightScheme(themeSpec.effectivePalette, settings.customAccentHex)
    }

    val dir = if (settings.language == AppLanguage.EN) LayoutDirection.Ltr else LayoutDirection.Rtl
    val typography = buildCockpitTypography(settings.language, settings.fontScale)

    CompositionLocalProvider(
        LocalLayoutDirection provides dir,
        LocalCockpitThemeSpec provides themeSpec
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = cockpitShapes(themeSpec.designProfile),
            content = content
        )
    }
}

private data class DaySchemeColors(
    val primary: Color,
    val secondary: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onBackground: Color,
    val outline: Color,
    val outlineVariant: Color,
    val containerHigh: Color,
    val containerHighest: Color
)

private fun buildDaylightScheme(palette: ThemePalette, customAccentHex: Long): ColorScheme {
    // Day mode has four genuinely different material families rather than a shared pale background.
    val colors = when (palette.toAvailableThemePalette()) {
        ThemePalette.MIDNIGHT_LUXURY -> DaySchemeColors(
            primary = Color(0xFF176B83),
            secondary = Color(0xFFC39A5B),
            background = Color(0xFFE9EFF5),
            surface = Color(0xFFF6FAFD),
            surfaceVariant = Color(0xFFDDE6EF),
            onBackground = Color(0xFF15283C),
            outline = Color(0xFF637C90),
            outlineVariant = Color(0xFF9EAFBD),
            containerHigh = Color(0xFFD3DFE9),
            containerHighest = Color(0xFFC7D5E2)
        )
        ThemePalette.OBSIDIAN_SPORT -> DaySchemeColors(
            primary = Color(0xFFC92F36),
            secondary = Color(0xFF415269),
            background = Color(0xFFE9EBEF),
            surface = Color(0xFFFAFBFC),
            surfaceVariant = Color(0xFFD8DCE3),
            onBackground = Color(0xFF171C24),
            outline = Color(0xFF6B7583),
            outlineVariant = Color(0xFF9DA6B2),
            containerHigh = Color(0xFFE0E4EA),
            containerHighest = Color(0xFFCBD1DA)
        )
        ThemePalette.CHAMPAGNE_TITANIUM -> DaySchemeColors(
            primary = Color(0xFF95652B),
            secondary = Color(0xFF6D7881),
            background = Color(0xFFEEEAE2),
            surface = Color(0xFFFAF8F3),
            surfaceVariant = Color(0xFFE1D9CC),
            onBackground = Color(0xFF2B241C),
            outline = Color(0xFF796D5E),
            outlineVariant = Color(0xFFB7AA98),
            containerHigh = Color(0xFFEAE4DA),
            containerHighest = Color(0xFFD8CEBF)
        )
        ThemePalette.DAYLIGHT_SILVER -> DaySchemeColors(
            primary = Color(0xFF146C84),
            secondary = Color(0xFF496B7C),
            background = Color(0xFFF3F6F8),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFE6EDF2),
            onBackground = Color(0xFF172B3B),
            outline = Color(0xFF718795),
            outlineVariant = Color(0xFFB4C1C9),
            containerHigh = Color(0xFFEEF2F5),
            containerHighest = Color(0xFFDCE5EB)
        )
        ThemePalette.CUSTOM_ACCENT -> DaySchemeColors(
            primary = Color(customAccentHex),
            secondary = Color(0xFFC39A5B),
            background = Color(0xFFE9EFF5),
            surface = Color(0xFFF6FAFD),
            surfaceVariant = Color(0xFFDDE6EF),
            onBackground = Color(0xFF15283C),
            outline = Color(0xFF637C90),
            outlineVariant = Color(0xFF9EAFBD),
            containerHigh = Color(0xFFD3DFE9),
            containerHighest = Color(0xFFC7D5E2)
        )
        // These branches are retained for enum exhaustiveness; normalization maps them above.
        ThemePalette.ROYAL_SAPPHIRE -> DaySchemeColors(
            Color(0xFF176B83), Color(0xFFC39A5B), Color(0xFFE9EFF5), Color(0xFFF6FAFD),
            Color(0xFFDDE6EF), Color(0xFF15283C), Color(0xFF637C90), Color(0xFF9EAFBD),
            Color(0xFFD3DFE9), Color(0xFFC7D5E2)
        )
        ThemePalette.CARBON_AMBER -> DaySchemeColors(
            Color(0xFFC92F36), Color(0xFF415269), Color(0xFFE9EBEF), Color(0xFFFAFBFC),
            Color(0xFFD8DCE3), Color(0xFF171C24), Color(0xFF6B7583), Color(0xFF9DA6B2),
            Color(0xFFE0E4EA), Color(0xFFCBD1DA)
        )
        ThemePalette.EMERALD_DRIVE -> DaySchemeColors(
            Color(0xFF146C84), Color(0xFF496B7C), Color(0xFFF3F6F8), Color(0xFFFFFFFF),
            Color(0xFFE6EDF2), Color(0xFF172B3B), Color(0xFF718795), Color(0xFFB4C1C9),
            Color(0xFFEEF2F5), Color(0xFFDCE5EB)
        )
    }
    return lightColorScheme(
        primary = colors.primary,
        onPrimary = Color.White,
        primaryContainer = colors.primary.copy(alpha = 0.14f),
        onPrimaryContainer = colors.primary,
        secondary = colors.secondary,
        onSecondary = Color.White,
        tertiary = CockpitColors.StatusGood,
        background = colors.background,
        onBackground = colors.onBackground,
        surface = colors.surface,
        onSurface = colors.onBackground,
        surfaceVariant = colors.surfaceVariant,
        surfaceContainerHighest = colors.containerHighest,
        surfaceContainerHigh = colors.containerHigh,
        onSurfaceVariant = colors.onBackground.copy(alpha = 0.82f),
        outline = colors.outline,
        outlineVariant = colors.outlineVariant,
        error = CockpitColors.StatusCritical,
        onError = Color.White
    )
}

private fun buildNightScheme(palette: ThemePalette, customAccentHex: Long): ColorScheme {
    // Crisp high-visibility dark outline & switch container tones prevent inactive/off buttons from blending in
    val visibleSlateOutline = Color(0xFF526680)
    return when (palette.toAvailableThemePalette()) {
        ThemePalette.OBSIDIAN_SPORT -> darkColorScheme(
            primary = CockpitColors.SportPrimary,
            onPrimary = Color.White,
            secondary = CockpitColors.SportAccent,
            onSecondary = Color.Black,
            tertiary = CockpitColors.StatusWarning,
            background = CockpitColors.SportBg,
            onBackground = Color(0xFFF8FAFC),
            surface = CockpitColors.SportSurface,
            onSurface = Color(0xFFF8FAFC),
            surfaceVariant = CockpitColors.SportSurfaceAlt,
            surfaceContainerHighest = Color(0xFF2B2E42),
            surfaceContainerHigh = Color(0xFF232638),
            onSurfaceVariant = Color(0xFFCBD5E1),
            outline = visibleSlateOutline,
            outlineVariant = CockpitColors.SportBorder,
            error = CockpitColors.StatusCritical
        )
        ThemePalette.ROYAL_SAPPHIRE -> darkColorScheme(
            primary = CockpitColors.SapphirePrimary,
            onPrimary = Color(0xFF041024),
            secondary = CockpitColors.SapphireAccent,
            onSecondary = Color.Black,
            tertiary = CockpitColors.StatusGood,
            background = CockpitColors.SapphireBg,
            onBackground = Color(0xFFF1F5F9),
            surface = CockpitColors.SapphireSurface,
            onSurface = Color(0xFFF1F5F9),
            surfaceVariant = CockpitColors.SapphireSurfaceAlt,
            surfaceContainerHighest = Color(0xFF1F335E),
            surfaceContainerHigh = Color(0xFF18284B),
            onSurfaceVariant = Color(0xFFBFDBFE),
            outline = visibleSlateOutline,
            outlineVariant = CockpitColors.SapphireBorder,
            error = CockpitColors.StatusCritical
        )
        ThemePalette.CHAMPAGNE_TITANIUM -> darkColorScheme(
            primary = CockpitColors.TitaniumPrimary,
            onPrimary = Color(0xFF1F1609),
            secondary = CockpitColors.TitaniumAccent,
            onSecondary = Color.Black,
            tertiary = CockpitColors.StatusGood,
            background = CockpitColors.TitaniumBg,
            onBackground = Color(0xFFFAF6F0),
            surface = CockpitColors.TitaniumSurface,
            onSurface = Color(0xFFFAF6F0),
            surfaceVariant = CockpitColors.TitaniumSurfaceAlt,
            surfaceContainerHighest = Color(0xFF332D25),
            surfaceContainerHigh = Color(0xFF29241E),
            onSurfaceVariant = Color(0xFFD6CEC2),
            outline = Color(0xFF6B5E4E),
            outlineVariant = CockpitColors.TitaniumBorder,
            error = CockpitColors.StatusCritical
        )
        ThemePalette.CARBON_AMBER -> darkColorScheme(
            primary = CockpitColors.CarbonPrimary,
            onPrimary = Color(0xFF1B1102),
            secondary = CockpitColors.CarbonAccent,
            onSecondary = Color.Black,
            tertiary = CockpitColors.StatusGood,
            background = CockpitColors.CarbonBg,
            onBackground = Color(0xFFF8FAFC),
            surface = CockpitColors.CarbonSurface,
            onSurface = Color(0xFFF8FAFC),
            surfaceVariant = CockpitColors.CarbonSurfaceAlt,
            surfaceContainerHighest = Color(0xFF29303B),
            surfaceContainerHigh = Color(0xFF212731),
            onSurfaceVariant = Color(0xFFCBD5E1),
            outline = visibleSlateOutline,
            outlineVariant = CockpitColors.CarbonBorder,
            error = CockpitColors.StatusCritical
        )
        ThemePalette.EMERALD_DRIVE -> darkColorScheme(
            primary = CockpitColors.EmeraldPrimary,
            onPrimary = Color.Black,
            secondary = CockpitColors.EmeraldAccent,
            onSecondary = Color.Black,
            tertiary = CockpitColors.StatusWarning,
            background = CockpitColors.EmeraldBg,
            onBackground = Color(0xFFECFDF5),
            surface = CockpitColors.EmeraldSurface,
            onSurface = Color(0xFFECFDF5),
            surfaceVariant = CockpitColors.EmeraldSurfaceAlt,
            surfaceContainerHighest = Color(0xFF1A463C),
            surfaceContainerHigh = Color(0xFF143830),
            onSurfaceVariant = Color(0xFFA7F3D0),
            outline = Color(0xFF47786B),
            outlineVariant = CockpitColors.EmeraldBorder,
            error = CockpitColors.StatusCritical
        )
        ThemePalette.CUSTOM_ACCENT -> {
            val accent = Color(customAccentHex)
            darkColorScheme(
                primary = accent,
                onPrimary = Color.Black,
                secondary = CockpitColors.MidnightAccent,
                background = CockpitColors.MidnightBg,
                onBackground = Color(0xFFF8FAFC),
                surface = CockpitColors.MidnightSurface,
                onSurface = Color(0xFFF8FAFC),
                surfaceVariant = CockpitColors.MidnightSurfaceAlt,
                surfaceContainerHighest = Color(0xFF24344E),
                surfaceContainerHigh = Color(0xFF1D2B42),
                onSurfaceVariant = Color(0xFFCBD5E1),
                outline = visibleSlateOutline,
                outlineVariant = CockpitColors.MidnightBorder,
                error = CockpitColors.StatusCritical
            )
        }
        ThemePalette.DAYLIGHT_SILVER -> darkColorScheme(
            primary = CockpitColors.SilverNightPrimary,
            onPrimary = Color(0xFF07131B),
            secondary = CockpitColors.SilverNightAccent,
            onSecondary = Color(0xFF101820),
            tertiary = CockpitColors.StatusGood,
            background = CockpitColors.SilverNightBg,
            onBackground = Color(0xFFF1F5F8),
            surface = CockpitColors.SilverNightSurface,
            onSurface = Color(0xFFF1F5F8),
            surfaceVariant = CockpitColors.SilverNightSurfaceAlt,
            surfaceContainerHighest = Color(0xFF2A3A46),
            surfaceContainerHigh = Color(0xFF22313C),
            onSurfaceVariant = Color(0xFFD0DCE3),
            outline = CockpitColors.SilverNightBorder,
            outlineVariant = Color(0xFF526A78),
            error = CockpitColors.StatusCritical
        )
        ThemePalette.MIDNIGHT_LUXURY -> darkColorScheme(
            primary = CockpitColors.MidnightPrimary,
            onPrimary = Color(0xFF041423),
            secondary = CockpitColors.MidnightAccent,
            onSecondary = Color.Black,
            tertiary = CockpitColors.StatusGood,
            background = CockpitColors.MidnightBg,
            onBackground = Color(0xFFF8FAFC),
            surface = CockpitColors.MidnightSurface,
            onSurface = Color(0xFFF8FAFC),
            surfaceVariant = CockpitColors.MidnightSurfaceAlt,
            surfaceContainerHighest = Color(0xFF24344E),
            surfaceContainerHigh = Color(0xFF1D2B42),
            onSurfaceVariant = Color(0xFFCBD5E1),
            outline = visibleSlateOutline,
            outlineVariant = CockpitColors.MidnightBorder,
            error = CockpitColors.StatusCritical
        )
    }
}

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
    QuickCockpitTheme(settings = LauncherSettings(), content = content)
}
