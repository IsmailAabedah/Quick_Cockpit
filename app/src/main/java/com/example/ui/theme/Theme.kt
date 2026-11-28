package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.DayNightMode
import com.example.model.LauncherSettings
import com.example.model.ThemePalette

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

@Immutable
data class CockpitThemeSpec(
    val effectivePalette: ThemePalette = ThemePalette.MIDNIGHT_LUXURY,
    val isDaylight: Boolean = false
)

val LocalCockpitThemeSpec = staticCompositionLocalOf { CockpitThemeSpec() }

val CockpitShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun QuickCockpitTheme(
    settings: LauncherSettings,
    illuminationOn: Boolean,
    content: @Composable () -> Unit
) {
    val isDaylight = when (settings.dayNightMode) {
        DayNightMode.DAY -> true
        DayNightMode.NIGHT -> false
        DayNightMode.AUTO -> settings.palette == ThemePalette.DAYLIGHT_SILVER && !illuminationOn
    }

    val effectivePalette = when (settings.dayNightMode) {
        DayNightMode.DAY -> if (settings.palette == ThemePalette.CUSTOM_ACCENT) ThemePalette.CUSTOM_ACCENT else ThemePalette.DAYLIGHT_SILVER
        DayNightMode.NIGHT -> if (settings.palette == ThemePalette.DAYLIGHT_SILVER) ThemePalette.MIDNIGHT_LUXURY else settings.palette
        DayNightMode.AUTO -> if (settings.palette == ThemePalette.DAYLIGHT_SILVER && illuminationOn) ThemePalette.MIDNIGHT_LUXURY else settings.palette
    }

    val colorScheme: ColorScheme = when (effectivePalette) {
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
            onSurfaceVariant = Color(0xFFCBD5E1),
            outline = CockpitColors.SportBorder,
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
            onSurfaceVariant = Color(0xFFBFDBFE),
            outline = CockpitColors.SapphireBorder,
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
            onSurfaceVariant = Color(0xFFD6CEC2),
            outline = CockpitColors.TitaniumBorder,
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
            onSurfaceVariant = Color(0xFFCBD5E1),
            outline = CockpitColors.CarbonBorder,
            outlineVariant = CockpitColors.CarbonBorder,
            error = CockpitColors.StatusCritical
        )
        ThemePalette.DAYLIGHT_SILVER -> lightColorScheme(
            primary = CockpitColors.DayPrimary,
            onPrimary = Color.White,
            secondary = CockpitColors.StatusWarning,
            onSecondary = Color.Black,
            tertiary = CockpitColors.StatusGood,
            background = CockpitColors.DayBg,
            onBackground = CockpitColors.DayOnBg,
            surface = CockpitColors.DaySurface,
            onSurface = CockpitColors.DayOnBg,
            surfaceVariant = CockpitColors.DaySurfaceAlt,
            onSurfaceVariant = Color(0xFF334155),
            outline = CockpitColors.DayBorder,
            outlineVariant = CockpitColors.DayBorder,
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
            onSurfaceVariant = Color(0xFFA7F3D0),
            outline = CockpitColors.EmeraldBorder,
            outlineVariant = CockpitColors.EmeraldBorder,
            error = CockpitColors.StatusCritical
        )
        ThemePalette.CUSTOM_ACCENT -> {
            val accent = Color(settings.customAccentHex)
            if (isDaylight) {
                lightColorScheme(
                    primary = accent,
                    background = CockpitColors.DayBg,
                    onBackground = CockpitColors.DayOnBg,
                    surface = CockpitColors.DaySurface,
                    onSurface = CockpitColors.DayOnBg,
                    surfaceVariant = CockpitColors.DaySurfaceAlt,
                    onSurfaceVariant = Color(0xFF334155),
                    outline = CockpitColors.DayBorder,
                    outlineVariant = CockpitColors.DayBorder
                )
            } else {
                darkColorScheme(
                    primary = accent,
                    onPrimary = Color.Black,
                    secondary = CockpitColors.MidnightAccent,
                    background = CockpitColors.MidnightBg,
                    onBackground = Color(0xFFF8FAFC),
                    surface = CockpitColors.MidnightSurface,
                    onSurface = Color(0xFFF8FAFC),
                    surfaceVariant = CockpitColors.MidnightSurfaceAlt,
                    onSurfaceVariant = Color(0xFFCBD5E1),
                    outline = CockpitColors.MidnightBorder,
                    outlineVariant = CockpitColors.MidnightBorder
                )
            }
        }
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
            onSurfaceVariant = Color(0xFFCBD5E1),
            outline = CockpitColors.MidnightBorder,
            outlineVariant = CockpitColors.MidnightBorder,
            error = CockpitColors.StatusCritical
        )
    }

    val dir = if (settings.language == AppLanguage.EN) LayoutDirection.Ltr else LayoutDirection.Rtl
    val typography = buildCockpitTypography(settings.language, settings.fontScale)

    CompositionLocalProvider(
        LocalLayoutDirection provides dir,
        LocalCockpitThemeSpec provides CockpitThemeSpec(
            effectivePalette = effectivePalette,
            isDaylight = isDaylight
        )
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = CockpitShapes,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
    QuickCockpitTheme(settings = LauncherSettings(), illuminationOn = false, content = content)
}
