package com.example

import com.example.model.AppLanguage
import com.example.ui.strings.NavigationUiStrings
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationUiStringsTest {

    @Test
    fun arabicAndPersianTripTimeUnitsUseLocalizedAbbreviations() {
        val arabic = NavigationUiStrings.forLanguage(AppLanguage.AR)
        assertEquals("د", arabic.minutesShort)
        assertEquals("س", arabic.hoursShort)

        val persian = NavigationUiStrings.forLanguage(AppLanguage.FA)
        assertEquals("د", persian.minutesShort)
        assertEquals("س", persian.hoursShort)
    }

    @Test
    fun englishTripTimeUnitsRemainEnglish() {
        val english = NavigationUiStrings.forLanguage(AppLanguage.EN)
        assertEquals("min", english.minutesShort)
        assertEquals("h", english.hoursShort)
    }

    @Test
    fun locationAccuracyAndDistanceUnitsAreLocalized() {
        val arabic = NavigationUiStrings.forLanguage(AppLanguage.AR)
        assertEquals("متر", arabic.metersUnit)
        assertEquals("كم", arabic.kilometersUnit)

        val persian = NavigationUiStrings.forLanguage(AppLanguage.FA)
        assertEquals("متر", persian.metersUnit)
        assertEquals("کیلومتر", persian.kilometersUnit)

        val english = NavigationUiStrings.forLanguage(AppLanguage.EN)
        assertEquals("m", english.metersUnit)
        assertEquals("km", english.kilometersUnit)
    }
    @Test
    fun navigationActionsAreLocalizedForAllSupportedLanguages() {
        listOf(AppLanguage.AR, AppLanguage.FA, AppLanguage.EN).forEach { language ->
            val strings = NavigationUiStrings.forLanguage(language)
            listOf(
                strings.selectNavigationApp,
                strings.grantPermissionAction,
                strings.gpsEnableAction,
                strings.renamePlace,
                strings.confirmDeletePlace,
                strings.confirmDeletePlaceMessage,
                strings.pinPlace,
                strings.unpinPlace,
                strings.pinLimitReached,
                strings.pinFailed,
                strings.openDestination,
                strings.destinationOptions
            ).forEach { value ->
                assertEquals(false, value.isBlank())
            }
        }
        assertEquals("فتح الوجهة", NavigationUiStrings.forLanguage(AppLanguage.AR).openDestination)
        assertEquals("Open destination", NavigationUiStrings.forLanguage(AppLanguage.EN).openDestination)
    }

}
