package com.example

import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class MaintenanceScreenLayoutTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private fun openMaintenanceTab() {
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("nav_trip").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("nav_trip").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("tab_maintenance").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("tab_maintenance").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("maintenance_add_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun maintenanceToolbarAndAddDialogFitHeadUnitLayout() {
        openMaintenanceTab()

        composeTestRule.onNodeWithTag("maintenance_schedule_header").assertIsDisplayed()
        val dueBounds = composeTestRule.onNodeWithTag("maintenance_due_status")
            .assertIsDisplayed()
            .getBoundsInRoot()
        val addBounds = composeTestRule.onNodeWithTag("maintenance_add_button")
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "Maintenance due status and Add button must have separate horizontal space",
            dueBounds.right <= addBounds.left || addBounds.right <= dueBounds.left
        )



        composeTestRule.onNodeWithTag("maintenance_add_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("maintenance_form_dialog").assertIsDisplayed()

        val titleBounds = composeTestRule.onNodeWithTag("maintenance_add_title")
            .assertIsDisplayed()
            .getBoundsInRoot()
        val kmBounds = composeTestRule.onNodeWithTag("maintenance_add_interval_km")
            .assertIsDisplayed()
            .getBoundsInRoot()
        val daysBounds = composeTestRule.onNodeWithTag("maintenance_add_interval_days")
            .assertIsDisplayed()
            .getBoundsInRoot()

        assertTrue("The title field must be above the interval fields", titleBounds.bottom <= kmBounds.top)
        assertTrue(
            "Kilometer and day fields must not overlap",
            kmBounds.right <= daysBounds.left || daysBounds.right <= kmBounds.left
        )
    }

    @Test
    fun maintenanceScheduleShowsPendingBaselineAndRequiresExplicitClearConfirmation() {
        openMaintenanceTab()

        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_edit_1"))
        composeTestRule.onNodeWithTag("maintenance_edit_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("maintenance_edit_interval_km")
            .performTextInput("5000")
        composeTestRule.onNodeWithText("حفظ").performClick()

        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithText("سجّل الصيانة").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("سجّل الصيانة").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_status_1").assertIsDisplayed()

        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_edit_1"))
        composeTestRule.onNodeWithTag("maintenance_edit_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("maintenance_edit_interval_km").performTextClearance()
        composeTestRule.onNodeWithText("حفظ").assertIsNotEnabled()
        val dialogBounds = composeTestRule.onNodeWithTag("maintenance_form_dialog")
            .assertIsDisplayed()
            .getBoundsInRoot()
        val clearAction = composeTestRule.onNodeWithTag("maintenance_edit_clear_schedule")
            .performScrollTo()
            .assertIsDisplayed()
        val clearBounds = clearAction.getBoundsInRoot()
        assertTrue(
            "Clear action must remain inside the compact maintenance form width",
            clearBounds.left >= dialogBounds.left && clearBounds.right <= dialogBounds.right
        )
        clearAction.performClick()
        composeTestRule.onNodeWithTag("maintenance_edit_clear_warning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_edit_clear_confirm").performScrollTo().performClick()

        fun clearedScheduleStatusIsVisible(): Boolean {
            val statusNode = composeTestRule.onNodeWithTag(
                "maintenance_status_1",
                useUnmergedTree = true
            ).fetchSemanticsNode()
            return statusNode.children.any { child ->
                child.config.getOrNull(SemanticsProperties.Text)
                    ?.any { it.text == "غير مضبوط" } == true
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            clearedScheduleStatusIsVisible()
        }
        assertTrue(
            "The selected maintenance item must show its cleared schedule state",
            clearedScheduleStatusIsVisible()
        )
        composeTestRule.onNodeWithTag("maintenance_status_1").assertIsDisplayed()
    }

    @Test
    fun serviceRecordFormIncludesScheduleAndAllowsOptionalOdometer() {
        openMaintenanceTab()

        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_record_1"))
        composeTestRule.onNodeWithTag("maintenance_record_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("maintenance_service_date").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_service_odo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_service_interval_km").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_service_interval_days").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_service_workshop").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_service_notes").assertIsDisplayed()
    }

    @Test
    fun maintenanceFormRunsInsideMainActivityWindowOnAndroid12AndAbove() {
        openMaintenanceTab()
        val dialogsBefore = ShadowDialog.getShownDialogs().size

        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_record_1"))
        composeTestRule.onNodeWithTag("maintenance_record_1").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            "In-app entry forms inside MainActivity must not spawn a separate OS Dialog window",
            dialogsBefore,
            ShadowDialog.getShownDialogs().size
        )
        composeTestRule.onNodeWithTag("maintenance_form_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_service_workshop").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [25], qualifiers = "land-hdpi-952x600")
    fun maintenanceFormRunsInsideMainActivityWindowOnLegacyAndroid() {
        openMaintenanceTab()
        val dialogsBefore = ShadowDialog.getShownDialogs().size

        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_record_1"))
        composeTestRule.onNodeWithTag("maintenance_record_1").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            "In-app entry forms inside MainActivity must stay in the Activity window on API 25",
            dialogsBefore,
            ShadowDialog.getShownDialogs().size
        )
        composeTestRule.onNodeWithTag("maintenance_form_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_service_workshop").assertIsDisplayed()
    }

    @Test
    fun standaloneDialogFallbackUsesNothingOnAndroid12AndAbove() {
        composeTestRule.activity.setContent {
            com.example.ui.theme.QuickCockpitTheme(
                settings = com.example.model.LauncherSettings()
            ) {
                com.example.ui.components.CockpitImeAwareDialog(onDismissRequest = {}) {
                    androidx.compose.material3.Text(
                        "Standalone",
                        modifier = androidx.compose.ui.Modifier.testTag("standalone_ime_fallback")
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("Standalone fallback without modal host must own a dialog window", dialog)
        assertTrue("Standalone dialog must remain showing", dialog!!.isShowing)
        val adjustMode = dialog.window!!.attributes.softInputMode and
            WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
        assertEquals(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING, adjustMode)
        composeTestRule.onNodeWithTag("standalone_ime_fallback").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [25], qualifiers = "land-hdpi-952x600")
    fun standaloneDialogFallbackUsesResizeOnLegacyAndroid() {
        composeTestRule.activity.setContent {
            com.example.ui.theme.QuickCockpitTheme(
                settings = com.example.model.LauncherSettings()
            ) {
                com.example.ui.components.CockpitImeAwareDialog(onDismissRequest = {}) {
                    androidx.compose.material3.Text(
                        "Standalone",
                        modifier = androidx.compose.ui.Modifier.testTag("standalone_ime_fallback")
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("Standalone fallback without modal host must own a dialog window", dialog)
        assertTrue("Standalone dialog must remain showing", dialog!!.isShowing)
        val adjustMode = dialog.window!!.attributes.softInputMode and
            WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
        assertEquals(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE, adjustMode)
        composeTestRule.onNodeWithTag("standalone_ime_fallback").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [25, 36])
    fun phoneFavoriteFormRetainsFocusWhenKeyboardShrinksViewport() {
        val modalViewportHeight = androidx.compose.runtime.mutableStateOf(320.dp)
        composeTestRule.activity.setContent {
            val modalHost = androidx.compose.runtime.remember { com.example.ui.components.CockpitModalHostState() }
            com.example.ui.theme.QuickCockpitTheme(
                settings = com.example.model.LauncherSettings(language = com.example.model.AppLanguage.AR)
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalCockpitModalHost provides modalHost,
                    com.example.ui.components.LocalCockpitMetrics provides
                        com.example.ui.components.CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier.size(width = 634.dp, height = 400.dp)
                    ) {
                        com.example.ui.screens.PhoneScreen(
                            probeSummary = com.example.media.PhoneProbeSummary(),
                            favorites = listOf(
                                com.example.media.PhoneFavorite(id = 71L, name = "Home", number = "09111111111")
                            ),
                            settings = com.example.model.LauncherSettings(language = com.example.model.AppLanguage.AR),
                            directControlAvailable = false,
                            directControlProbeComplete = true,
                            replaceLeadingPlusWith00 = false,
                            onPlusModeChange = {},
                            onOpenFactoryBtSettings = {},
                            onLaunchPhoneLink = {},
                            onDialNumber = { _, _ -> },
                            onCallCommand = {},
                            onAddFavorite = { _, _ -> },
                            onUpdateFavorite = { _, _, _ -> },
                            onDeleteFavorite = {},
                            onRefreshPhoneData = {}
                        )
                        com.example.ui.components.CockpitModalOverlayHost(
                            state = modalHost,
                            modifier = androidx.compose.ui.Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(modalViewportHeight.value)
                                .consumeWindowInsets(WindowInsets.safeDrawing)
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("phone_tab_favorites").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("phone_favorite_edit_71").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("phone_favorite_dialog").assertIsDisplayed()
        val phoneNameField = composeTestRule.onNodeWithTag("phone_favorite_name")
        phoneNameField.performScrollTo().assertIsDisplayed()
        phoneNameField.performTouchInput { click() }
        phoneNameField.assertIsFocused()
        composeTestRule.runOnIdle { modalViewportHeight.value = 124.dp }
        composeTestRule.waitForIdle()
        phoneNameField.assertIsFocused()
        phoneNameField.performScrollTo().assertIsDisplayed()
        val phoneNameBounds = phoneNameField.getBoundsInRoot()
        assertTrue(
            "Phone favorite name field must not collapse under large IME; bounds=$phoneNameBounds",
            (phoneNameBounds.bottom - phoneNameBounds.top) >= 44.dp
        )
        composeTestRule.onNodeWithTag("phone_favorite_name").performTextClearance()
        composeTestRule.onNodeWithTag("phone_favorite_name").performTextInput("Ali ۱۲")
        composeTestRule.onNodeWithTag("phone_favorite_name").assertTextContains("Ali ۱۲")
        val phoneNumberField = composeTestRule.onNodeWithTag("phone_favorite_number")
        phoneNumberField.performScrollTo().assertIsDisplayed()
        phoneNumberField.performTextClearance()
        phoneNumberField.performTextInput("۰۹۱۲۳۴۵۶۷۸۹")
        phoneNumberField.assertTextContains("۰۹۱۲۳۴۵۶۷۸۹")
        composeTestRule.onNodeWithTag("phone_favorite_add").assertExists()
    }

    @Test
    @Config(sdk = [25, 36])
    fun navigationSavePlaceFormRetainsFocusWhenKeyboardShrinksViewport() {
        val modalViewportHeight = androidx.compose.runtime.mutableStateOf(320.dp)
        composeTestRule.activity.setContent {
            val modalHost = androidx.compose.runtime.remember { com.example.ui.components.CockpitModalHostState() }
            com.example.ui.theme.QuickCockpitTheme(
                settings = com.example.model.LauncherSettings(language = com.example.model.AppLanguage.AR)
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalCockpitModalHost provides modalHost,
                    com.example.ui.components.LocalCockpitMetrics provides
                        com.example.ui.components.CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier.size(width = 634.dp, height = 400.dp)
                    ) {
                        com.example.ui.screens.NavigationScreen(
                            navApps = emptyList(),
                            savedDestinations = emptyList(),
                            connectivity = com.example.model.ConnectivityState(
                                gpsEnabled = true,
                                gpsHasFix = true,
                                gpsLatitude = 33.3152,
                                gpsLongitude = 44.3661
                            ),
                            hasGpsPermission = true,
                            settings = com.example.model.LauncherSettings(language = com.example.model.AppLanguage.AR),
                            strings = com.example.ui.strings.LocalizedStrings.get(com.example.model.AppLanguage.AR),
                            loadAppIcon = { _, _ -> null },
                            onLaunchPreferredNav = {},
                            onSelectPreferredNav = {},
                            onOpenGpsSettings = {},
                            onRequestGpsPermission = {},
                            onLaunchSearch = { _, _, _ -> },
                            onLaunchCurrentLocation = {},
                            onLaunchSavedDestination = { _, _, _ -> },
                            onSaveCurrentDestination = { _, _, _ -> true },
                            onRenameSavedDestination = { _, _ -> true },
                            onSetDestinationPinned = { _, _ -> true },
                            onDeleteSavedDestination = {}
                        )
                        com.example.ui.components.CockpitModalOverlayHost(
                            state = modalHost,
                            modifier = androidx.compose.ui.Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(modalViewportHeight.value)
                                .consumeWindowInsets(WindowInsets.safeDrawing)
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_save_current_location").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_save_place_dialog").assertIsDisplayed()
        val navNameField = composeTestRule.onNodeWithTag("nav_save_place_name")
        navNameField.performScrollTo().assertIsDisplayed()
        navNameField.performTouchInput { click() }
        navNameField.assertIsFocused()
        composeTestRule.runOnIdle { modalViewportHeight.value = 124.dp }
        composeTestRule.waitForIdle()
        navNameField.assertIsFocused()
        navNameField.performScrollTo().assertIsDisplayed()
        val navNameBounds = navNameField.getBoundsInRoot()
        assertTrue(
            "Navigation save place field must not collapse under large IME; bounds=$navNameBounds",
            (navNameBounds.bottom - navNameBounds.top) >= 44.dp
        )
        composeTestRule.onNodeWithTag("nav_save_place_name").performTextInput("Garage ۱۲")
        composeTestRule.onNodeWithTag("nav_save_place_name").assertTextContains("Garage ۱۲")
    }

    @Test
    @Config(sdk = [25, 36])
    fun maintenanceServiceFormRetainsFocusWhenKeyboardShrinksViewport() {
        val modalViewportHeight = androidx.compose.runtime.mutableStateOf(320.dp)
        composeTestRule.activity.setContent {
            val modalHost = androidx.compose.runtime.remember { com.example.ui.components.CockpitModalHostState() }
            com.example.ui.theme.QuickCockpitTheme(
                settings = com.example.model.LauncherSettings(language = com.example.model.AppLanguage.AR)
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalCockpitModalHost provides modalHost,
                    com.example.ui.components.LocalCockpitMetrics provides
                        com.example.ui.components.CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier.size(width = 634.dp, height = 400.dp)
                    ) {
                        com.example.ui.screens.TripAndMaintenanceScreen(
                            vehicleState = com.example.model.VehicleState(
                                odometerIcmKm = com.example.model.SignalValue(
                                    value = 45000.0,
                                    status = com.example.model.SignalStatus.LIVE
                                )
                            ),
                            liveTrip = com.example.model.LiveTripMetrics(),
                            tripHistory = emptyList(),
                            tpmsHistory = emptyList(),
                            fuelLogs = emptyList(),
                            maintenanceItems = listOf(
                                com.example.data.MaintenanceEntity(
                                    id = 1L,
                                    sortOrder = 1,
                                    titleKey = "engine_oil",
                                    intervalKm = 10000,
                                    intervalDays = 180,
                                    lastServiceOdoKm = null,
                                    lastServiceDateMs = null
                                )
                            ),
                            maintenanceHistory = emptyList(),
                            notificationsPermissionGranted = true,
                            onRequestNotificationPermission = {},
                            factoryReminders = emptyList(),
                            zeroToHundredMs = null,
                            zeroToHundredState = com.example.data.ZeroToHundredState.IDLE,
                            settings = com.example.model.LauncherSettings(language = com.example.model.AppLanguage.AR),
                            strings = com.example.ui.strings.LocalizedStrings.get(com.example.model.AppLanguage.AR),
                            onStartTrip = {},
                            onEndTrip = {},
                            onNewTrip = {},
                            onArmZeroToHundred = {},
                            onCancelZeroToHundred = {},
                            onClearTrips = {},
                            onDeleteTrip = {},
                            onAddFuelLog = { _, _, _, _, _ -> },
                            onDeleteFuelLog = {},
                            onUpdateMaintenance = {},
                            onToggleMaintenanceNotifications = {},
                            onRecordMaintenanceService = { _, _, _, _, _, _ -> },
                            onUpdateMaintenanceServiceRecord = { _, _, _, _, _, _ -> },
                            onAddCustomMaintenance = { _, _, _ -> }
                        )
                        com.example.ui.components.CockpitModalOverlayHost(
                            state = modalHost,
                            modifier = androidx.compose.ui.Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(modalViewportHeight.value)
                                .consumeWindowInsets(WindowInsets.safeDrawing)
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_maintenance").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_record_1"))
        composeTestRule.onNodeWithTag("maintenance_record_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("maintenance_form_dialog").assertIsDisplayed()
        val workshopField = composeTestRule.onNodeWithTag("maintenance_service_workshop")
        workshopField.performScrollTo().assertIsDisplayed()
        workshopField.performTouchInput { click() }
        workshopField.assertIsFocused()
        composeTestRule.runOnIdle { modalViewportHeight.value = 124.dp }
        composeTestRule.waitForIdle()
        workshopField.assertIsFocused()
        workshopField.performScrollTo().assertIsDisplayed()
        val workshopBounds = workshopField.getBoundsInRoot()
        assertTrue(
            "Maintenance service field must not collapse under large IME; bounds=$workshopBounds",
            (workshopBounds.bottom - workshopBounds.top) >= 44.dp
        )
        composeTestRule.onNodeWithTag("maintenance_service_workshop").performTextInput("Center")
        composeTestRule.onNodeWithTag("maintenance_service_workshop").assertTextContains("Center")
    }

    @Test
    fun maintenanceServiceFormStaysOpenAndRetainsInputAfterTextEntry() {
        openMaintenanceTab()

        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_record_1"))
        composeTestRule.onNodeWithTag("maintenance_record_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("maintenance_service_workshop")
            .performTextInput("Test Workshop")
        composeTestRule.onNodeWithTag("maintenance_form_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_service_workshop")
            .assertIsDisplayed()
            .assertTextContains("Test Workshop")

        composeTestRule.onNodeWithTag("maintenance_service_notes")
            .performTextInput("Oil and filter")
        composeTestRule.onNodeWithTag("maintenance_form_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_service_notes")
            .assertTextContains("Oil and filter")

        val odometerField = composeTestRule.onNodeWithTag("maintenance_service_odo")
        odometerField.performScrollTo().assertIsDisplayed()
        odometerField.performTextClearance()
        odometerField.performTextInput("٤٥٠٠٠")
        odometerField.assertTextContains("٤٥٠٠٠")

        val costField = composeTestRule.onNodeWithTag("maintenance_service_cost")
        costField.performScrollTo().assertIsDisplayed()
        costField.performTextClearance()
        costField.performTextInput("۱۲٫۵")
        costField.assertTextContains("۱۲٫۵")
    }

    @Test
    fun factoryRemindersCanBeReachedByScrollingTheMaintenanceList() {
        openMaintenanceTab()

        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_factory_reminders"))
        composeTestRule.onNodeWithTag("maintenance_factory_reminders").assertIsDisplayed()
    }
}
