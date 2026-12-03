package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows
import org.junit.Before
import androidx.lifecycle.ViewModelProvider
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
class ExampleRobolectricTest {
    @Before
    fun disableVisualWelcomeAndAutomaticDriveModeInUiTests() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        composeTestRule.runOnUiThread {
            vm.updateSettings { it.copy(startupWelcomeEnabled = false, autoDriveModeEnabled = false) }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.settings.value.startupWelcomeEnabled
        }
    }



    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appNameMatchesQuickCockpit() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Quick Cockpit", appName)
    }

    @Test
    fun cockpitRendersNavigationSwitchesTabsAndShowsFactoryConfirmDialog() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_home").assertIsDisplayed()

        // Tap labeled Factory Exit button -> must show Arabic confirmation dialog cleanly
        composeTestRule.onNodeWithTag("emergency_exit_rail_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("emergency_exit_rail_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الانتقال إلى واجهة المصنع").assertIsDisplayed()
        composeTestRule.onNodeWithText("إلغاء").performClick()
        composeTestRule.waitForIdle()

        // Navigate across primary tabs on 952x600 landscape head unit layout
        composeTestRule.onNodeWithTag("nav_apps").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_search_input").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_search_input").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_diagnostics").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("diag_sim_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diag_seatbelt_raw_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diag_seatbelt_invert_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diag_export_zip_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diag_export_usb_btn").assertIsDisplayed()
    }
}
