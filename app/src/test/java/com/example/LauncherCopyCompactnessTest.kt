package com.example

import com.example.alerts.ArabicAudioClip
import com.example.model.AlertType
import com.example.model.AppLanguage
import com.example.ui.strings.LocalizedStrings
import com.example.ui.strings.NavigationUiStrings
import com.example.ui.strings.appDrawerLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherCopyCompactnessTest {

    @Test
    fun compactHelperCopyRemainsShortInEverySupportedLanguage() {
        listOf(AppLanguage.AR, AppLanguage.EN, AppLanguage.FA).forEach { language ->
            val strings = LocalizedStrings.get(language)
            val settings = LocalizedStrings.settings(language)
            val navigation = NavigationUiStrings.forLanguage(language)
            val drawer = appDrawerLabels(language)

            assertAtMost("Navigation empty state ($language)", strings.navNoAppsHint, 45)
            assertAtMost("Door/trunk driving alert label ($language)", strings.dangerDoorMovingLabel, 45)
            when (language) {
                AppLanguage.AR -> assertTrue(strings.dangerDoorMovingLabel.contains("صندوق"))
                AppLanguage.EN -> assertTrue(strings.dangerDoorMovingLabel.contains("boot"))
                AppLanguage.FA -> assertTrue(strings.dangerDoorMovingLabel.contains("صندوق"))
            }
            assertAtMost("Pinned apps hint ($language)", strings.noPinnedAppsHint, 45)
            assertAtMost("Floating return hint ($language)", strings.floatingReturnHint, 45)
            assertAtMost("TPMS history empty state ($language)", strings.tpmsHistoryEmpty, 55)
            assertAtMost("Launcher reset confirmation ($language)", settings.confirmResetBody, 100)
            assertAtMost("Navigation offline note ($language)", navigation.offlineNote, 90)
            assertAtMost("App search empty state ($language)", drawer.noSearchResultsHint, 35)
            assertAtMost("Favorite apps empty state ($language)", drawer.noFavoriteAppsHint, 35)
            assertAtMost("Recent apps empty state ($language)", drawer.noRecentAppsHint, 35)
            assertAtMost("App category empty state ($language)", drawer.noMatchingAppsHint, 35)
        }
    }

    @Test
    fun settingsCategoryTitlesRemainCompleteAndCompactInEveryLanguage() {
        listOf(AppLanguage.AR, AppLanguage.EN, AppLanguage.FA).forEach { language ->
            val settings = LocalizedStrings.settings(language)
            listOf(
                settings.settingsDisplayAppearance,
                settings.settingsAudioMedia,
                settings.settingsLanguageWeather,
                settings.settingsNavigationApps,
                settings.settingsVehicleSystem
            ).forEach { title ->
                assertTrue("Settings category title is blank ($language)", title.isNotBlank())
                assertTrue("Settings category title contains an ellipsis ($language): $title", !title.contains("…") && !title.contains("..."))
                assertAtMost("Settings category title ($language)", title, 32)
            }
        }
    }

    @Test
    fun recordedAlertClipsKeepBothVoiceResourcesAndSpokenCopy() {
        assertTrue("The voice clip catalog must not be empty", ArabicAudioClip.entries.isNotEmpty())

        ArabicAudioClip.entries.forEach { clip ->
            assertTrue("${clip.name} has no female voice resource", clip.rawResId != 0)
            assertTrue("${clip.name} has no male voice resource", clip.maleRawResId != 0)
            assertTrue("${clip.name} has no spoken Arabic copy", clip.spokenTextAr.isNotBlank())
        }
    }

    @Test
    fun movingDoorAndCombinedDoorAlertsKeepTheirRecordedClipMappings() {
        assertEquals(
            ArabicAudioClip.DANGER_DOOR_MOVING,
            ArabicAudioClip.forAlertType(AlertType.DANGEROUS_DOOR_WHILE_MOVING)
        )
        assertEquals(
            ArabicAudioClip.DOORS_FL_RR,
            ArabicAudioClip.forOpenDoors(setOf("fl", "rr"))
        )
    }

    private fun assertAtMost(label: String, value: String, maximumLength: Int) {
        assertTrue(
            "$label is too long for compact copy (${value.length} > $maximumLength): $value",
            value.length <= maximumLength
        )
    }
}
