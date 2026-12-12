package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppLanguage

val IbmPlexArabicFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Bold)
)

val VazirmatnFamily = FontFamily(
    Font(R.font.vazirmatn, FontWeight.Normal),
    Font(R.font.vazirmatn, FontWeight.Medium),
    Font(R.font.vazirmatn, FontWeight.Bold)
)

val InterFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.Bold)
)

val DigitalSpeedFontFamily = FontFamily(
    Font(R.font.chakra_petch, FontWeight.Bold)
)

fun buildCockpitTypography(
    language: AppLanguage,
    fontScale: Float,
    profile: CockpitDesignProfile = CockpitDesignProfile.MIDNIGHT_LUXURY
): Typography {
    val bodyFamily = when (language) {
        AppLanguage.AR -> IbmPlexArabicFamily
        AppLanguage.FA -> VazirmatnFamily
        AppLanguage.EN -> InterFamily
    }
    val s = fontScale.coerceIn(0.85f, 1.25f)
    val headlineWeight = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> FontWeight.Bold
        CockpitDesignProfile.OBSIDIAN_SPORT -> FontWeight.ExtraBold
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> FontWeight.SemiBold
        CockpitDesignProfile.DAYLIGHT_SILVER -> FontWeight.Bold
    }
    val titleWeight = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> FontWeight.SemiBold
        CockpitDesignProfile.OBSIDIAN_SPORT -> FontWeight.Bold
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> FontWeight.Medium
        CockpitDesignProfile.DAYLIGHT_SILVER -> FontWeight.Medium
    }
    return Typography(
        displayLarge = TextStyle(
            fontFamily = DigitalSpeedFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (48f * s).sp,
            lineHeight = (54f * s).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = headlineWeight,
            fontSize = (24f * s).sp,
            lineHeight = (30f * s).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = headlineWeight,
            fontSize = (18f * s).sp,
            lineHeight = (24f * s).sp
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = titleWeight,
            fontSize = (15f * s).sp,
            lineHeight = (20f * s).sp
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (14f * s).sp,
            lineHeight = (20f * s).sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (12f * s).sp,
            lineHeight = (16f * s).sp
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (11f * s).sp,
            lineHeight = (14f * s).sp
        )
    )
}