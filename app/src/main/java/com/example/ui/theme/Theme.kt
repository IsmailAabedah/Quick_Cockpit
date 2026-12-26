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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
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

@Immutable
data class CockpitSemanticColors(
    val good: Color,
    val warning: Color,
    val critical: Color,
    val info: Color,
    val muted: Color,
    val onGood: Color,
    val onWarning: Color,
    val onCritical: Color
)

fun cockpitSemanticColors(isDaylight: Boolean): CockpitSemanticColors = if (isDaylight) {
    CockpitSemanticColors(
        good = CockpitColors.StatusGoodLight,
        warning = CockpitColors.StatusWarningLight,
        critical = CockpitColors.StatusCriticalLight,
        info = CockpitColors.StatusInfoLight,
        muted = CockpitColors.StatusMutedLight,
        onGood = Color.White,
        onWarning = Color.White,
        onCritical = Color.White
    )
} else {
    CockpitSemanticColors(
        good = CockpitColors.StatusGoodDark,
        warning = CockpitColors.StatusWarningDark,
        critical = CockpitColors.StatusCriticalDark,
        info = CockpitColors.StatusInfoDark,
        muted = CockpitColors.StatusMutedDark,
        onGood = Color(0xFF041D11),
        onWarning = Color(0xFF1F1002),
        onCritical = Color(0xFF280507)
    )
}

val LocalCockpitSemanticColors = staticCompositionLocalOf {
    cockpitSemanticColors(isDaylight = false)
}


enum class CockpitCardGradientAxis { VERTICAL, HORIZONTAL }

/**
 * Single source of truth for profile-specific geometry and surface treatment.
 * Keep values lightweight and density-aware: they are consumed by shared Compose
 * primitives and later dashboard compositions, not by a runtime styling engine.
 */
@Immutable
data class CockpitDesignTokens(
    val shapeExtraSmall: Dp = 6.dp,
    val shapeSmall: Dp = 9.dp,
    val shapeMedium: Dp = 12.dp,
    val shapeLarge: Dp = 15.dp,
    val shapeExtraLarge: Dp = 18.dp,
    val headlineWeight: FontWeight = FontWeight.Bold,
    val titleWeight: FontWeight = FontWeight.SemiBold,
    val cardGradientAxis: CockpitCardGradientAxis = CockpitCardGradientAxis.VERTICAL,
    val cardBorderWidth: Dp = 1.dp,
    val cardBorderAlphaDark: Float = 0.60f,
    val cardBorderAlphaLight: Float = 0.72f,
    val cardHighlightBorderAlpha: Float = 0.70f,
    val cardAccentBorderAlpha: Float = 0.40f,
    val cardGlowAlphaDark: Float = 0.04f,
    val cardGlowAlphaLight: Float = 0.02f,
    val cardHighlightGlowAlpha: Float = 0.16f,
    val cardGradientStartAlphaDark: Float = 0.98f,
    val cardGradientStartAlphaLight: Float = 0.995f,
    val cardGradientMiddleAlphaDark: Float = 0.94f,
    val cardGradientMiddleAlphaLight: Float = 0.985f,
    val cardGradientMiddleStop: Float = 0.56f,
    val cardGradientMiddleUsesSurfaceVariant: Boolean = false,
    val cardGradientEndUsesSurfaceVariant: Boolean = true,
    val cardGradientEndAlphaDark: Float = 0.58f,
    val cardGradientEndAlphaLight: Float = 0.34f,
    val cardHorizontalMiddleAlpha: Float = 0.78f,
    val cardTopSheenAlphaDark: Float = 0.14f,
    val cardTopSheenAlphaLight: Float = 0.50f,
    val cardSheenInset: Dp = 10.67.dp,
    val cardSheenTopOffset: Dp = 1.dp,
    val cardSheenStroke: Dp = 1.dp,
    val cardAccentStripeTopOffset: Dp = 8.dp,
    val cardAccentStripeStroke: Dp = 2.dp,
    val cardSecondaryStripeStartFraction: Float = 0.78f,
    val cardSecondaryStripeEndInset: Dp = 5.33.dp,
    val cardSecondaryStripeBottomOffset: Dp = 0.67.dp,
    val cardSecondaryStripeStroke: Dp = 0.8.dp,
    val cardBottomLineInset: Dp = 10.67.dp,
    val cardBottomLineOffset: Dp = 0.67.dp,
    val cardBottomLineStroke: Dp = 0.67.dp,
    val cardAccentStripeLength: Float = 0.20f,
    val cardAccentSecondaryStripeAlpha: Float = 0.22f,
    val cardBottomLineAlphaDark: Float = 0.16f,
    val cardBottomLineAlphaLight: Float = 0.30f,
    val cardHighlightStripeAlpha: Float = 0.56f,
    val cardHighlightStripeStartInset: Dp = 1.dp,
    val cardHighlightStripeVerticalInset: Dp = 9.33.dp,
    val cardHighlightStripeStroke: Dp = 1.2.dp,
    val sectionMarkerWidth: Dp = 3.dp,
    val sectionMarkerHeight: Dp = 14.dp,
    val sectionMarkerRadius: Dp = 2.dp,
    val sectionHeaderGap: Dp = 6.dp,
    val headerBadgeRadius: Dp = 8.dp,
    val headerBadgeFillAlpha: Float = 0.14f,
    val headerBadgeBorderAlpha: Float = 0.35f,
    val controlHeight: Dp = 38.dp,
    val controlCornerRadius: Dp = 9.dp,
    val metricPanelContentInset: Dp = 4.dp,
    val controlHorizontalPadding: Dp = 12.dp,
    val controlSelectedFillAlpha: Float = 0.20f,
    val controlSelectedBorderAlpha: Float = 0.82f,
    val controlIdleFillAlpha: Float = 0.85f,
    val controlIdleBorderAlpha: Float = 0.52f,
    val statusPillFillAlpha: Float = 0.15f,
    val statusPillBorderAlpha: Float = 0.42f,
    val iconContainerSize: Dp = 36.dp,
    val iconContainerRadius: Dp = 10.dp,
    val iconContainerFillAlpha: Float = 0.12f,
    val iconContainerBorderAlpha: Float = 0.28f,
    val metricPanelRadius: Dp = 10.dp,
    val metricPanelFillAlpha: Float = 0.72f,
    val metricPanelBorderAlpha: Float = 0.34f,
    val metricAccentAlpha: Float = 0.16f,
    // Inline metadata dividers need their own contrast budget; horizontal rules keep the legacy tokens above.
    val separatorThickness: Dp = 1.dp,
    val separatorAlpha: Float = 0.24f,
    val inlineSeparatorThickness: Dp = 1.25.dp,
    val inlineSeparatorDayAlpha: Float = 0.92f,
    val inlineSeparatorNightAlpha: Float = 0.46f,
    val dialTrackAlpha: Float = 0.48f,
    val dialGlowAlpha: Float = 0.25f,
    val dialStartAngle: Float = 135f,
    val dialSweepAngle: Float = 270f,
    val dialStrokeScale: Float = 0.068f,
    val dialTrackUsesButtCap: Boolean = false,
    val dialBezelStroke: Float = 2.5f,
    val dialBezelAlpha: Float = 0.55f,
    val dialInnerBezelStroke: Float = 0f,
    val dialInnerBezelAlpha: Float = 0f,
    val dialMajorTickStroke: Float = 3.2f,
    val dialMinorTickStroke: Float = 1.8f,
    val backdropPrimaryGlowAlphaDark: Float = 0.14f,
    val backdropPrimaryGlowAlphaLight: Float = 0.09f,
    val backdropSecondaryGlowAlphaDark: Float = 0.08f,
    val backdropSecondaryGlowAlphaLight: Float = 0.045f,
    val backdropGridAlphaDark: Float = 0.028f,
    val backdropGridAlphaLight: Float = 0.024f,
    val backdropSportBandStartAlpha: Float = 0.065f,
    val backdropSportBandEndAlpha: Float = 0.035f,
    val backdropSportMainLaneAlpha: Float = 0.12f,
    val backdropSportSecondaryLaneAlpha: Float = 0.045f,
    val backdropChampagneGlowAlphaDark: Float = 0.11f,
    val backdropChampagneGlowAlphaLight: Float = 0.07f,
    val backdropChampagneLineAlphaDark: Float = 0.035f,
    val backdropChampagneLineAlphaLight: Float = 0.055f,
    val backdropSilverWhiteAlphaDark: Float = 0.035f,
    val backdropSilverWhiteAlphaLight: Float = 0.32f,
    val backdropSilverPrimaryAlphaDark: Float = 0.025f,
    val backdropSilverPrimaryAlphaLight: Float = 0.018f,
    val backdropSilverBaselineAlphaDark: Float = 0.06f,
    val backdropSilverBaselineAlphaLight: Float = 0.045f
)

fun cockpitDesignTokensFor(profile: CockpitDesignProfile): CockpitDesignTokens = when (profile) {
    CockpitDesignProfile.MIDNIGHT_LUXURY -> CockpitDesignTokens(
        shapeExtraSmall = 6.dp, shapeSmall = 10.dp, shapeMedium = 14.dp,
        shapeLarge = 18.dp, shapeExtraLarge = 22.dp,
        headlineWeight = FontWeight.Bold, titleWeight = FontWeight.SemiBold,
        cardBorderAlphaDark = 0.82f, cardBorderAlphaLight = 0.84f,
        cardGlowAlphaDark = 0.055f, cardGlowAlphaLight = 0.028f,
        cardGradientMiddleAlphaDark = 0.96f, cardGradientMiddleAlphaLight = 0.99f,
        cardGradientEndAlphaDark = 0.88f, cardGradientEndAlphaLight = 0.94f,
        cardTopSheenAlphaDark = 0.22f, cardTopSheenAlphaLight = 0.54f,
        sectionMarkerWidth = 3.5.dp, sectionMarkerHeight = 15.dp,
        sectionMarkerRadius = 2.dp, headerBadgeRadius = 7.dp,
        controlHeight = 40.dp, controlCornerRadius = 10.dp,
        controlHorizontalPadding = 12.dp,
        controlSelectedFillAlpha = 0.22f, controlSelectedBorderAlpha = 0.86f,
        controlIdleFillAlpha = 0.90f, controlIdleBorderAlpha = 0.56f,
        iconContainerSize = 38.dp, iconContainerRadius = 10.dp,
        iconContainerFillAlpha = 0.14f, iconContainerBorderAlpha = 0.42f,
        metricPanelRadius = 10.dp, metricPanelContentInset = 4.dp,
        metricPanelFillAlpha = 0.88f, metricPanelBorderAlpha = 0.50f,
        metricAccentAlpha = 0.14f, dialTrackAlpha = 0.48f, dialGlowAlpha = 0.24f,
        dialStartAngle = 135f, dialSweepAngle = 270f, dialStrokeScale = 0.068f,
        dialBezelStroke = 2.5f, dialMajorTickStroke = 3.2f, dialMinorTickStroke = 1.8f
    )
    CockpitDesignProfile.OBSIDIAN_SPORT -> CockpitDesignTokens(
        shapeExtraSmall = 2.dp, shapeSmall = 5.dp, shapeMedium = 8.dp,
        controlCornerRadius = 5.dp,
        shapeLarge = 11.dp, shapeExtraLarge = 14.dp,
        cardGradientAxis = CockpitCardGradientAxis.HORIZONTAL,
        cardBorderAlphaDark = 0.66f, cardBorderAlphaLight = 0.78f,
        cardAccentBorderAlpha = 0.36f, cardGlowAlphaDark = 0.025f,
        cardGlowAlphaLight = 0.020f, cardHorizontalMiddleAlpha = 0.78f,
        headlineWeight = FontWeight.ExtraBold, titleWeight = FontWeight.Bold,
        cardAccentStripeStroke = 2.dp, cardAccentStripeLength = 0.20f,
        sectionMarkerWidth = 5.dp, sectionMarkerHeight = 10.dp,
        sectionMarkerRadius = 1.dp, sectionHeaderGap = 6.dp,
        headerBadgeRadius = 3.dp, controlHeight = 36.dp,
        controlHorizontalPadding = 10.dp, controlSelectedFillAlpha = 0.24f,
        controlSelectedBorderAlpha = 0.88f, statusPillFillAlpha = 0.13f,
        iconContainerSize = 34.dp, iconContainerRadius = 4.dp,
        iconContainerFillAlpha = 0.10f, iconContainerBorderAlpha = 0.38f,
        metricPanelRadius = 5.dp, metricPanelFillAlpha = 0.64f,
        metricPanelBorderAlpha = 0.42f, metricAccentAlpha = 0.20f,
        separatorThickness = 1.2.dp, separatorAlpha = 0.32f,
        dialTrackAlpha = 0.52f, dialGlowAlpha = 0.30f,
        dialStartAngle = 120f, dialSweepAngle = 300f, dialStrokeScale = 0.078f,
        dialTrackUsesButtCap = true, dialBezelStroke = 1.7f,
        dialMajorTickStroke = 4.0f, dialMinorTickStroke = 2.4f,
        backdropSportBandStartAlpha = 0.065f, backdropSportBandEndAlpha = 0.035f,
        backdropSportMainLaneAlpha = 0.12f, backdropSportSecondaryLaneAlpha = 0.045f
    )
    CockpitDesignProfile.CHAMPAGNE_TITANIUM -> CockpitDesignTokens(
        shapeExtraSmall = 5.dp, shapeSmall = 8.dp, shapeMedium = 12.dp,
        controlCornerRadius = 8.dp,
        shapeLarge = 16.dp, shapeExtraLarge = 20.dp,
        headlineWeight = FontWeight.SemiBold, titleWeight = FontWeight.Medium,
        cardBorderAlphaDark = 0.64f, cardBorderAlphaLight = 0.76f,
        cardAccentBorderAlpha = 0.42f, cardGlowAlphaDark = 0.045f,
        cardGlowAlphaLight = 0.035f, cardGradientStartAlphaDark = 0.99f,
        cardGradientMiddleAlphaDark = 0.60f, cardGradientMiddleStop = 0.56f,
        cardGradientMiddleUsesSurfaceVariant = true, cardGradientEndUsesSurfaceVariant = false,
        cardGradientEndAlphaDark = 0.98f, cardGradientEndAlphaLight = 0.96f,
        cardTopSheenAlphaDark = 0.32f, cardTopSheenAlphaLight = 0.42f,
        cardSheenInset = 8.dp, cardSheenTopOffset = 0.67.dp, cardSheenStroke = 0.8.dp,
        cardBottomLineInset = 10.67.dp, cardBottomLineOffset = 0.67.dp, cardBottomLineStroke = 0.67.dp,
        sectionMarkerWidth = 2.dp, sectionMarkerHeight = 18.dp,
        sectionMarkerRadius = 2.dp, headerBadgeRadius = 6.dp,
        headerBadgeFillAlpha = 0.16f, headerBadgeBorderAlpha = 0.38f,
        controlHeight = 40.dp, controlHorizontalPadding = 13.dp,
        iconContainerSize = 38.dp, iconContainerRadius = 10.dp,
        iconContainerFillAlpha = 0.15f, iconContainerBorderAlpha = 0.34f,
        metricPanelRadius = 12.dp, metricPanelFillAlpha = 0.76f,
        metricPanelBorderAlpha = 0.38f, metricAccentAlpha = 0.14f,
        separatorThickness = 1.dp, separatorAlpha = 0.30f,
        dialTrackAlpha = 0.44f, dialGlowAlpha = 0.18f,
        dialStartAngle = 138f, dialSweepAngle = 264f, dialStrokeScale = 0.056f,
        dialBezelStroke = 3.0f, dialBezelAlpha = 0.55f,
        dialInnerBezelStroke = 1.6f, dialInnerBezelAlpha = 0.42f,
        dialMajorTickStroke = 2.3f, dialMinorTickStroke = 1.2f,
        backdropChampagneGlowAlphaDark = 0.11f, backdropChampagneGlowAlphaLight = 0.07f,
        backdropChampagneLineAlphaDark = 0.035f, backdropChampagneLineAlphaLight = 0.055f
    )
    CockpitDesignProfile.DAYLIGHT_SILVER -> CockpitDesignTokens(
        shapeExtraSmall = 6.dp, shapeSmall = 9.dp, shapeMedium = 12.dp,
        controlCornerRadius = 9.dp,
        shapeLarge = 15.dp, shapeExtraLarge = 18.dp,
        headlineWeight = FontWeight.Bold, titleWeight = FontWeight.Medium,
        cardBorderAlphaDark = 0.58f, cardBorderAlphaLight = 0.76f,
        cardAccentBorderAlpha = 0.34f, cardGlowAlphaDark = 0.012f,
        cardGlowAlphaLight = 0.010f, cardGradientStartAlphaDark = 1f,
        cardGradientStartAlphaLight = 1f, cardGradientMiddleAlphaDark = 0.985f,
        cardGradientMiddleAlphaLight = 0.99f, cardGradientEndAlphaDark = 0.28f,
        cardGradientEndAlphaLight = 0.28f, cardTopSheenAlphaDark = 0.08f,
        cardTopSheenAlphaLight = 0.30f,
        cardSheenStroke = 0.67.dp, cardSheenInset = 6.67.dp, cardSheenTopOffset = 0.67.dp,
        cardBottomLineInset = 6.67.dp, cardBottomLineOffset = 0.67.dp, cardBottomLineStroke = 0.67.dp,
        cardBottomLineAlphaDark = 0.16f, cardBottomLineAlphaLight = 0.30f, sectionMarkerWidth = 2.dp,
        sectionMarkerHeight = 16.dp, sectionMarkerRadius = 2.dp,
        headerBadgeRadius = 5.dp, headerBadgeFillAlpha = 0.12f,
        headerBadgeBorderAlpha = 0.30f, controlHeight = 38.dp,
        controlHorizontalPadding = 12.dp, controlSelectedFillAlpha = 0.16f,
        controlSelectedBorderAlpha = 0.72f, controlIdleFillAlpha = 0.96f,
        controlIdleBorderAlpha = 0.60f, statusPillFillAlpha = 0.12f,
        statusPillBorderAlpha = 0.34f, iconContainerSize = 36.dp,
        iconContainerRadius = 9.dp, iconContainerFillAlpha = 0.08f,
        iconContainerBorderAlpha = 0.24f, metricPanelRadius = 10.dp,
        metricPanelFillAlpha = 0.90f, metricPanelBorderAlpha = 0.28f,
        metricAccentAlpha = 0.10f, separatorThickness = 1.dp,
        separatorAlpha = 0.22f, dialTrackAlpha = 0.45f, dialGlowAlpha = 0.10f,
        dialStartAngle = 140f, dialSweepAngle = 260f, dialStrokeScale = 0.047f,
        dialBezelStroke = 1.2f, dialBezelAlpha = 0.86f,
        dialInnerBezelStroke = 0.9f, dialInnerBezelAlpha = 0.22f,
        dialMajorTickStroke = 2.0f, dialMinorTickStroke = 1.0f,
        backdropPrimaryGlowAlphaDark = 0.025f, backdropPrimaryGlowAlphaLight = 0.018f,
        backdropSilverWhiteAlphaDark = 0.035f, backdropSilverWhiteAlphaLight = 0.32f,
        backdropSilverPrimaryAlphaDark = 0.025f, backdropSilverPrimaryAlphaLight = 0.018f,
        backdropSilverBaselineAlphaDark = 0.06f, backdropSilverBaselineAlphaLight = 0.045f
    )
}

fun cockpitInlineSeparatorColor(
    colorScheme: ColorScheme,
    isDaylight: Boolean,
    tokens: CockpitDesignTokens
): Color = if (isDaylight) {
    colorScheme.outline.copy(alpha = tokens.inlineSeparatorDayAlpha)
} else {
    colorScheme.onSurfaceVariant.copy(alpha = tokens.inlineSeparatorNightAlpha)
}

val LocalCockpitDesignTokens = staticCompositionLocalOf {
    cockpitDesignTokensFor(CockpitDesignProfile.MIDNIGHT_LUXURY)
}

private fun cockpitShapes(tokens: CockpitDesignTokens) = Shapes(
    extraSmall = RoundedCornerShape(tokens.shapeExtraSmall),
    small = RoundedCornerShape(tokens.shapeSmall),
    medium = RoundedCornerShape(tokens.shapeMedium),
    large = RoundedCornerShape(tokens.shapeLarge),
    extraLarge = RoundedCornerShape(tokens.shapeExtraLarge)
)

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

    val semanticColors = cockpitSemanticColors(themeSpec.isDaylight)
    val colorScheme: ColorScheme = if (themeSpec.isDaylight) {
        buildDaylightScheme(themeSpec.effectivePalette, settings.customAccentHex, semanticColors)
    } else {
        buildNightScheme(themeSpec.effectivePalette, settings.customAccentHex, semanticColors)
    }

    val dir = if (settings.language == AppLanguage.EN) LayoutDirection.Ltr else LayoutDirection.Rtl
    val designTokens = cockpitDesignTokensFor(themeSpec.designProfile)
    val typography = buildCockpitTypography(settings.language, settings.fontScale, themeSpec.designProfile)

    CompositionLocalProvider(
        LocalLayoutDirection provides dir,
        LocalCockpitThemeSpec provides themeSpec,
        LocalCockpitDesignTokens provides designTokens,
        LocalCockpitSemanticColors provides semanticColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = cockpitShapes(designTokens),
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

private fun buildDaylightScheme(
    palette: ThemePalette,
    customAccentHex: Long,
    semanticColors: CockpitSemanticColors
): ColorScheme {
    // Day mode has four genuinely different material families rather than a shared pale background.
    val colors = when (palette.toAvailableThemePalette()) {
        ThemePalette.MIDNIGHT_LUXURY -> DaySchemeColors(
            primary = Color(0xFF8C530D),
            secondary = Color(0xFF1C5E80),
            background = Color(0xFFEDF2F7),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFDCE5EE),
            onBackground = Color(0xFF112233),
            outline = Color(0xFF586E82),
            outlineVariant = Color(0xFFA3B5C6),
            containerHigh = Color(0xFFE3EBF2),
            containerHighest = Color(0xFFD0DCE7)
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
        tertiary = semanticColors.good,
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
        error = semanticColors.critical,
        onError = semanticColors.onCritical
    )
}

private fun buildNightScheme(
    palette: ThemePalette,
    customAccentHex: Long,
    semanticColors: CockpitSemanticColors
): ColorScheme {
    // Crisp high-visibility dark outline & switch container tones prevent inactive/off buttons from blending in
    val visibleSlateOutline = Color(0xFF526680)
    return when (palette.toAvailableThemePalette()) {
        ThemePalette.OBSIDIAN_SPORT -> darkColorScheme(
            primary = CockpitColors.SportPrimary,
            onPrimary = Color.White,
            secondary = CockpitColors.SportAccent,
            onSecondary = Color.Black,
            tertiary = semanticColors.warning,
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
            error = semanticColors.critical
        )
        ThemePalette.ROYAL_SAPPHIRE -> darkColorScheme(
            primary = CockpitColors.SapphirePrimary,
            onPrimary = Color(0xFF041024),
            secondary = CockpitColors.SapphireAccent,
            onSecondary = Color.Black,
            tertiary = semanticColors.good,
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
            error = semanticColors.critical
        )
        ThemePalette.CHAMPAGNE_TITANIUM -> darkColorScheme(
            primary = CockpitColors.TitaniumPrimary,
            onPrimary = Color(0xFF1F1609),
            secondary = CockpitColors.TitaniumAccent,
            onSecondary = Color.Black,
            tertiary = semanticColors.good,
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
            error = semanticColors.critical
        )
        ThemePalette.CARBON_AMBER -> darkColorScheme(
            primary = CockpitColors.CarbonPrimary,
            onPrimary = Color(0xFF1B1102),
            secondary = CockpitColors.CarbonAccent,
            onSecondary = Color.Black,
            tertiary = semanticColors.good,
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
            error = semanticColors.critical
        )
        ThemePalette.EMERALD_DRIVE -> darkColorScheme(
            primary = CockpitColors.EmeraldPrimary,
            onPrimary = Color.Black,
            secondary = CockpitColors.EmeraldAccent,
            onSecondary = Color.Black,
            tertiary = semanticColors.warning,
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
            error = semanticColors.critical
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
                error = semanticColors.critical
            )
        }
        ThemePalette.DAYLIGHT_SILVER -> darkColorScheme(
            primary = CockpitColors.SilverNightPrimary,
            onPrimary = Color(0xFF07131B),
            secondary = CockpitColors.SilverNightAccent,
            onSecondary = Color(0xFF101820),
            tertiary = semanticColors.good,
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
            error = semanticColors.critical
        )
        ThemePalette.MIDNIGHT_LUXURY -> darkColorScheme(
            primary = CockpitColors.MidnightPrimary,
            onPrimary = Color(0xFF1E1508),
            secondary = CockpitColors.MidnightAccent,
            onSecondary = Color(0xFF0A1D2E),
            tertiary = semanticColors.good,
            background = CockpitColors.MidnightBg,
            onBackground = Color(0xFFF8FAFC),
            surface = CockpitColors.MidnightSurface,
            onSurface = Color(0xFFF8FAFC),
            surfaceVariant = CockpitColors.MidnightSurfaceAlt,
            surfaceContainerHighest = Color(0xFF213450),
            surfaceContainerHigh = Color(0xFF18283E),
            onSurfaceVariant = Color(0xFFD2DEE9),
            outline = Color(0xFF5D7694),
            outlineVariant = CockpitColors.MidnightBorder,
            error = semanticColors.critical
        )
    }
}

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
    QuickCockpitTheme(settings = LauncherSettings(), content = content)
}