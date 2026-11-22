package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.model.AppLanguage
import com.example.model.DayNightMode
import com.example.model.LauncherSettings
import com.example.model.ThemePalette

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
                    onSurfaceVariant = Color(0xFF334155)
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
                    onSurfaceVariant = Color(0xFFCBD5E1)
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
            error = CockpitColors.StatusCritical
        )
    }

    val dir = if (settings.language == AppLanguage.EN) LayoutDirection.Ltr else LayoutDirection.Rtl
    val typography = buildCockpitTypography(settings.language, settings.fontScale)

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
    QuickCockpitTheme(settings = LauncherSettings(), illuminationOn = false, content = content)
}
