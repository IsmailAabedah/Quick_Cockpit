package com.example

import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog
import org.robolectric.annotation.Config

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
    fun fullWidthMaintenanceDialogUsesNothingOnAndroid12AndAbove() {
        openMaintenanceTab()

        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_record_1"))
        composeTestRule.onNodeWithTag("maintenance_record_1").performClick()
        composeTestRule.waitForIdle()

        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("The maintenance form must own a dialog window", dialog)
        assertTrue("The maintenance dialog must remain showing", dialog!!.isShowing)

        val adjustMode = dialog.window!!.attributes.softInputMode and
            WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
        assertEquals(
            "On Android S+, a full-width inset-aware dialog must not force adjustResize",
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING,
            adjustMode
        )
        composeTestRule.onNodeWithTag("maintenance_form_dialog").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [25], qualifiers = "land-hdpi-952x600")
    fun fullWidthMaintenanceDialogUsesResizeOnLegacyAndroid() {
        openMaintenanceTab()

        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_record_1"))
        composeTestRule.onNodeWithTag("maintenance_record_1").performClick()
        composeTestRule.waitForIdle()

        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("The maintenance form must own a dialog window", dialog)
        assertTrue("The maintenance dialog must remain showing", dialog!!.isShowing)

        val adjustMode = dialog.window!!.attributes.softInputMode and
            WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
        assertEquals(
            "Android R and below need resize so the IME can reduce the dialog viewport",
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
            adjustMode
        )
        composeTestRule.onNodeWithTag("maintenance_form_dialog").assertIsDisplayed()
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
    }

    @Test
    fun factoryRemindersCanBeReachedByScrollingTheMaintenanceList() {
        openMaintenanceTab()

        composeTestRule.onNodeWithTag("maintenance_content_list")
            .performScrollToNode(hasTestTag("maintenance_factory_reminders"))
        composeTestRule.onNodeWithTag("maintenance_factory_reminders").assertIsDisplayed()
    }
}
