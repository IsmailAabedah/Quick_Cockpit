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
    effectivePalette = settings.palette.toAvailableThemePalette(),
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

private fun buildDaylightScheme(palette: ThemePalette, customAccentHex: Long): ColorScheme {
    val (primary, secondary) = when (palette) {
        ThemePalette.OBSIDIAN_SPORT -> Color(0xFFDC2626) to Color(0xFF0284C7)
        ThemePalette.ROYAL_SAPPHIRE -> Color(0xFF2563EB) to Color(0xFFD97706)
        ThemePalette.CHAMPAGNE_TITANIUM -> Color(0xFFB45309) to Color(0xFF475569)
        ThemePalette.CARBON_AMBER -> Color(0xFFD97706) to Color(0xFF0284C7)
        ThemePalette.EMERALD_DRIVE -> Color(0xFF059669) to Color(0xFF0D9488)
        ThemePalette.CUSTOM_ACCENT -> Color(customAccentHex) to CockpitColors.DayPrimary
        ThemePalette.MIDNIGHT_LUXURY, ThemePalette.DAYLIGHT_SILVER -> CockpitColors.DayPrimary to Color(0xFFD97706)
    }
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primary.copy(alpha = 0.14f),
        onPrimaryContainer = primary,
        secondary = secondary,
        onSecondary = Color.White,
        tertiary = CockpitColors.StatusGood,
        background = CockpitColors.DayBg,
        onBackground = CockpitColors.DayOnBg,
        surface = CockpitColors.DaySurface,
        onSurface = CockpitColors.DayOnBg,
        surfaceVariant = CockpitColors.DaySurfaceAlt,
        surfaceContainerHighest = Color(0xFFCBD5E1),
        surfaceContainerHigh = Color(0xFFE2E8F0),
        onSurfaceVariant = Color(0xFF334155),
        outline = Color(0xFF64748B),
        outlineVariant = Color(0xFF94A3B8),
        error = CockpitColors.StatusCritical,
        onError = Color.White
    )
}

private fun buildNightScheme(palette: ThemePalette, customAccentHex: Long): ColorScheme {
    // Crisp high-visibility dark outline & switch container tones prevent inactive/off buttons from blending in
    val visibleSlateOutline = Color(0xFF526680)
    return when (palette) {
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
