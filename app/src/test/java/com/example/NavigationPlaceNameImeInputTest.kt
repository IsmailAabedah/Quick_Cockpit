package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.LauncherSettings
import com.example.ui.components.CockpitModalHostState
import com.example.ui.components.CockpitModalOverlayHost
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.LocalCockpitModalHost
import com.example.ui.screens.NavigationScreen
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
class NavigationPlaceNameImeInputTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private fun assertEditableText(fieldTag: String, expected: String) {
        val actual = composeTestRule.onNodeWithTag(fieldTag)
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text
        assertEquals("Editable text must match the exact input", expected, actual)
    }

    @Test
    fun savePlaceNamePreservesSequentialInputAcrossImeResizeForAllSupportedScripts() {
        var language by mutableStateOf(AppLanguage.AR)
        var viewportHeight by mutableStateOf(400.dp)
        val savedNames = mutableListOf<String>()
        val connectivity = ConnectivityState(
            gpsEnabled = true,
            gpsHasFix = true,
            gpsLatitude = 35.7001,
            gpsLongitude = 51.4001,
            gpsAccuracyM = 4.5f
        )

        composeTestRule.activity.setContent {
            val settings = LauncherSettings(language = language)
            QuickCockpitTheme(settings = settings) {
                val modalHost = remember { CockpitModalHostState() }
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 634f,
                        heightDp = viewportHeight.value
                    ),
                    LocalCockpitModalHost provides modalHost
                ) {
                    Box(
                        Modifier
                            .width(634.dp)
                            .height(viewportHeight)
                    ) {
                        NavigationScreen(
                            navApps = emptyList(),
                            savedDestinations = emptyList(),
                            connectivity = connectivity,
                            hasGpsPermission = true,
                            settings = settings,
                            strings = LocalizedStrings.get(language),
                            loadAppIcon = { _, _ -> null },
                            onLaunchPreferredNav = {},
                            onSelectPreferredNav = {},
                            onOpenGpsSettings = {},
                            onRequestGpsPermission = {},
                            onLaunchSearch = { _, _, _ -> },
                            onLaunchCurrentLocation = {},
                            onLaunchSavedDestination = { _, _, _ -> },
                            onSaveCurrentDestination = { name, _, _ ->
                                savedNames += name
                                true
                            },
                            onRenameSavedDestination = { _, _ -> true },
                            onSetDestinationPinned = { _, _ -> true },
                            onDeleteSavedDestination = {},
                            modifier = Modifier.fillMaxSize()
                        )
                        CockpitModalOverlayHost(
                            state = modalHost,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        val samples = listOf(
            AppLanguage.AR to "سراج",
            AppLanguage.FA to "چراغ",
            AppLanguage.EN to "Garage"
        )

        samples.forEach { (sampleLanguage, expected) ->
            composeTestRule.runOnIdle {
                language = sampleLanguage
                viewportHeight = 400.dp
            }
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("nav_save_current_location")
                .assertIsDisplayed()
                .performClick()

            val field = composeTestRule.onNodeWithTag("nav_save_place_name")
            field.assertIsDisplayed()
            field.performClick()
            field.performTextClearance()
            field.assertIsFocused()

            // Type the first part, then simulate the Activity viewport shrinking
            // while this exact editor remains focused, as it does when the IME opens.
            val initialPart = expected.substring(0, 2)
            initialPart.forEach { character ->
                field.performTextInput(character.toString())
            }
            assertEditableText("nav_save_place_name", initialPart)

            composeTestRule.runOnIdle {
                viewportHeight = 220.dp
            }
            composeTestRule.waitForIdle()
            field.assertIsDisplayed()
            field.assertIsFocused()

            expected.drop(2).forEach { character ->
                field.performTextInput(character.toString())
            }
            assertEditableText("nav_save_place_name", expected)

            composeTestRule.runOnIdle {
                viewportHeight = 400.dp
            }
            composeTestRule.waitForIdle()
            field.assertIsFocused()
            assertEditableText("nav_save_place_name", expected)

            composeTestRule.onNodeWithTag("nav_save_place_confirm")
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()
            assertEquals(
                "The saved destination name must match the exact sequentially entered text",
                expected,
                savedNames.last()
            )
        }
    }
}
