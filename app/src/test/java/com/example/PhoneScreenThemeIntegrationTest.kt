package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.unit.dp
import com.example.media.DiscoveredContact
import com.example.media.PhoneDataStatus
import com.example.media.PhoneFavorite
import com.example.media.PhoneProbeSummary
import com.example.model.AppLanguage
import com.example.model.BluetoothConnectionStatus
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.ui.components.CockpitPageViewport
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.screens.PhoneScreen
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class PhoneScreenThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    @Test
    fun phoneDialerAndFavoriteEditorRemainUsableAcrossAllThemes() {
        palettes.forEach { palette ->
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette
            )
            var bluetoothSettingsOpenCount = 0
            val addedFavorites = mutableListOf<Pair<String, String>>()
            val updatedFavorites = mutableListOf<Triple<Long, String, String>>()
            val probe = PhoneProbeSummary(
                phoneConnected = false,
                connectionStatus = BluetoothConnectionStatus.DISCONNECTED,
                phoneAddressAvailable = false,
                contactsStatus = PhoneDataStatus.DISCONNECTED,
                callLogStatus = PhoneDataStatus.DISCONNECTED
            )

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(
                            widthDp = 634f,
                            heightDp = 400f
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 634.dp, height = 400.dp)
                                .testTag("phone_theme_test_viewport")
                        ) {
                            PhoneScreen(
                                probeSummary = probe,
                                favorites = listOf(
                                    PhoneFavorite(
                                        id = 71L,
                                        name = "Test Favorite",
                                        number = "09998887766"
                                    )
                                ),
                                settings = settings,
                                directControlAvailable = false,
                                directControlProbeComplete = false,
                                replaceLeadingPlusWith00 = false,
                                onPlusModeChange = {},
                                onOpenFactoryBtSettings = { bluetoothSettingsOpenCount++ },
                                onLaunchPhoneLink = {},
                                onDialNumber = { _, _ -> },
                                onCallCommand = {},
                                onAddFavorite = { name, number -> addedFavorites += name to number },
                                onUpdateFavorite = { id, name, number ->
                                    updatedFavorites += Triple(id, name, number)
                                },
                                onDeleteFavorite = { _ -> },
                                onRefreshPhoneData = {},
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("phone_theme_test_viewport").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_number_display").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_key_0_0").assertIsNotEnabled()

            composeTestRule.onNodeWithTag("phone_bt_settings").assertIsDisplayed()
            assertTrue(
                "Only one factory Bluetooth/phone window shortcut should be rendered",
                composeTestRule.onAllNodesWithTag("open_factory_dialer_btn").fetchSemanticsNodes().isEmpty()
            )
            composeTestRule.onNodeWithTag("phone_bt_settings").performClick()
            assertEquals(
                "Bluetooth recovery shortcut must remain active for $palette",
                1,
                bluetoothSettingsOpenCount
            )

            composeTestRule.onNodeWithTag("phone_tab_favorites").performClick()
            composeTestRule.waitForIdle()
            // The seeded favorite renders the profile-aware call icon container on every theme.
            composeTestRule.onNodeWithTag("phone_favorite_row_71").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_open_add").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_open_add").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("phone_favorite_name").performTextInput("Test Contact")
            composeTestRule.onNodeWithTag("phone_favorite_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_name").assertTextContains("Test Contact")
            composeTestRule.onNodeWithTag("phone_favorite_number").performTextInput("09123456789")
            composeTestRule.onNodeWithTag("phone_favorite_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_number").assertTextContains("09123456789")
            composeTestRule.onNodeWithTag("phone_favorite_add").performClick()
            composeTestRule.waitForIdle()

            assertEquals(
                "Favorite save callback must remain connected for $palette",
                listOf("Test Contact" to "09123456789"),
                addedFavorites
            )

            // Editing an existing favorite uses the same IME-aware dialog and must
            // preserve both fields while the keyboard is requested.
            composeTestRule.onNodeWithTag("phone_favorite_edit_71").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("phone_favorite_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_name").performTextClearance()
            composeTestRule.onNodeWithTag("phone_favorite_name").performTextInput("Edited Favorite")
            composeTestRule.onNodeWithTag("phone_favorite_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_name").assertTextContains("Edited Favorite")
            composeTestRule.onNodeWithTag("phone_favorite_number").performTextClearance()
            composeTestRule.onNodeWithTag("phone_favorite_number").performTextInput("09876543210")
            composeTestRule.onNodeWithTag("phone_favorite_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_number").assertTextContains("09876543210")
            composeTestRule.onNodeWithTag("phone_favorite_add").performClick()
            composeTestRule.waitForIdle()
            assertEquals(
                "Existing favorite edit callback must preserve the row ID and edited values for $palette",
                listOf(Triple(71L, "Edited Favorite", "09876543210")),
                updatedFavorites
            )

            // PhoneScreen retains its selected library tab across setContent calls.
            // Restore the default tab so each palette is exercised from the same state.
            composeTestRule.onNodeWithTag("phone_tab_contacts").performClick()
            composeTestRule.waitForIdle()
        }
    }

    @Test
    fun phoneStatusAndContactRowsKeepTheirRtlAlignment() {
        val settings = LauncherSettings(language = AppLanguage.AR, palette = ThemePalette.MIDNIGHT_LUXURY)
        val probe = PhoneProbeSummary(
            phoneConnected = true,
            connectionStatus = BluetoothConnectionStatus.CONNECTED,
            phoneAddressAvailable = true,
            batteryLevel = 3,
            signalLevel = 4,
            contactsStatus = PhoneDataStatus.AVAILABLE,
            callLogStatus = PhoneDataStatus.EMPTY,
            contacts = listOf(
                DiscoveredContact(
                    id = "contact-1",
                    name = "جهة اتصال اختبار",
                    numbers = listOf("09123456789")
                )
            )
        )

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 634f,
                        heightDp = 400f
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 634.dp, height = 400.dp)
                            .testTag("phone_status_contact_test_root")
                    ) {
                        PhoneScreen(
                            probeSummary = probe,
                            favorites = emptyList(),
                            settings = settings,
                            directControlAvailable = true,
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
                            onRefreshPhoneData = {},
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("phone_status_contact_test_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("phone_tab_contacts").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("phone_bt_settings").assertIsDisplayed()
        composeTestRule.onNodeWithTag("phone_link_button").assertIsDisplayed()
        assertTrue(
            "The duplicate factory dialer shortcut must stay removed",
            composeTestRule.onAllNodesWithTag("open_factory_dialer_btn").fetchSemanticsNodes().isEmpty()
        )

        val connectionIcon = composeTestRule.onNodeWithTag("phone_connection_bluetooth_icon")
            .fetchSemanticsNode().boundsInRoot
        val connectionLabel = composeTestRule.onNodeWithTag("phone_connected_label")
            .fetchSemanticsNode().boundsInRoot
        val signal = composeTestRule.onNodeWithTag("phone_signal_indicator")
            .fetchSemanticsNode().boundsInRoot
        val divider = composeTestRule.onNodeWithTag("phone_status_divider")
            .fetchSemanticsNode().boundsInRoot
        val battery = composeTestRule.onNodeWithTag("phone_battery_indicator")
            .fetchSemanticsNode().boundsInRoot
        val settingsButton = composeTestRule.onNodeWithTag("phone_bt_settings")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Bluetooth icon is to the right of the connection text", connectionIcon.center.x > connectionLabel.center.x)
        assertTrue("Battery appears before the separator in RTL", battery.center.x < divider.center.x)
        assertTrue("The separator sits between battery and signal in RTL", divider.center.x < signal.center.x)
        assertTrue("Signal is next to the right-side connection label", signal.center.x < connectionLabel.center.x)
        assertTrue("The factory shortcut remains to the left of the status cluster", settingsButton.center.x < battery.center.x)

        composeTestRule.onNodeWithTag("phone_contact_name_contact-1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("phone_contact_number_text_contact-1_0", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("phone_contact_call_contact-1_0", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("phone_contact_favorite_contact-1_0").assertIsDisplayed()
        val numberText = composeTestRule.onNodeWithTag("phone_contact_number_text_contact-1_0", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val callAction = composeTestRule.onNodeWithTag("phone_contact_call_contact-1_0", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val favoriteAction = composeTestRule.onNodeWithTag("phone_contact_favorite_contact-1_0")
            .fetchSemanticsNode().boundsInRoot
        val nameText = composeTestRule.onNodeWithTag("phone_contact_name_contact-1")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("The number occupies the right side above the call affordance", numberText.center.x > callAction.center.x)
        assertTrue("Call and favorite actions remain to the left of the number", callAction.center.x > favoriteAction.center.x)
        assertTrue("The number remains below its contact name", numberText.center.y > nameText.center.y)
    }

    @Test
    fun phoneLayoutKeepsIntentionalSpacingAndFitsWithAndWithoutGlobalAlertBanner() {
        palettes.forEach { palette ->
            listOf(false, true).forEach { phoneConnected ->
                listOf(false, true).forEach { alertVisible ->
                    val settings = LauncherSettings(language = AppLanguage.AR, palette = palette)
                    val probe = PhoneProbeSummary(
                        phoneConnected = phoneConnected,
                        connectionStatus = if (phoneConnected) {
                            BluetoothConnectionStatus.CONNECTED
                        } else {
                            BluetoothConnectionStatus.DISCONNECTED
                        },
                        phoneAddressAvailable = phoneConnected,
                        contactsStatus = PhoneDataStatus.DISCONNECTED,
                        callLogStatus = PhoneDataStatus.DISCONNECTED
                    )

                    composeTestRule.activity.setContent {
                        QuickCockpitTheme(settings = settings) {
                            Box(
                                modifier = Modifier
                                    .size(width = 634.67.dp, height = 400.dp)
                                    .testTag("phone_alert_test_root")
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Spacer(Modifier.fillMaxWidth().height(44.dp))
                                    if (alertVisible) {
                                        Spacer(
                                            Modifier.fillMaxWidth()
                                                .height(32.dp)
                                                .testTag("phone_test_global_alert_banner")
                                        )
                                    }
                                    CockpitPageViewport(
                                        modifier = Modifier.weight(1f).fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Spacer(Modifier.width(54.dp).fillMaxHeight())
                                            PhoneScreen(
                                                probeSummary = probe,
                                                favorites = emptyList(),
                                                settings = settings,
                                                directControlAvailable = phoneConnected,
                                                directControlProbeComplete = phoneConnected,
                                                replaceLeadingPlusWith00 = false,
                                                onPlusModeChange = {},
                                                onOpenFactoryBtSettings = {},
                                                onLaunchPhoneLink = {},
                                                onDialNumber = { _, _ -> },
                                                onCallCommand = {},
                                                onAddFavorite = { _, _ -> },
                                                onUpdateFavorite = { _, _, _ -> },
                                                onDeleteFavorite = {},
                                                onRefreshPhoneData = {},
                                                modifier = Modifier.weight(1f).fillMaxHeight()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    composeTestRule.waitForIdle()
                    if (alertVisible) {
                        composeTestRule.onNodeWithTag("phone_test_global_alert_banner").assertIsDisplayed()
                    } else {
                        assertTrue(
                            "No global alert banner should be composed in the clear state",
                            composeTestRule.onAllNodesWithTag("phone_test_global_alert_banner").fetchSemanticsNodes().isEmpty()
                        )
                    }
                    composeTestRule.onNodeWithTag("phone_screen_content").assertIsDisplayed()
                    composeTestRule.onNodeWithTag("phone_factory_app_icon", useUnmergedTree = true)
                        .assertIsDisplayed()

                    val rootBounds = composeTestRule.onNodeWithTag("phone_alert_test_root")
                        .fetchSemanticsNode().boundsInRoot
                    val screenBounds = composeTestRule.onNodeWithTag("phone_screen_content")
                        .fetchSemanticsNode().boundsInRoot
                    val toolbarBounds = composeTestRule.onNodeWithTag("phone_toolbar_panel")
                        .fetchSemanticsNode().boundsInRoot
                    val dialPanelBounds = composeTestRule.onNodeWithTag(
                        "phone_dialpad_panel",
                        useUnmergedTree = true
                    ).fetchSemanticsNode().boundsInRoot
                    val dialContentBounds = composeTestRule.onNodeWithTag(
                        "phone_dialpad_content",
                        useUnmergedTree = true
                    ).fetchSemanticsNode().boundsInRoot
                    val libraryPanelBounds = composeTestRule.onNodeWithTag("phone_library_panel")
                        .fetchSemanticsNode().boundsInRoot
                    val refreshBounds = composeTestRule.onNodeWithTag("phone_refresh_data")
                        .fetchSemanticsNode().boundsInRoot
                    val firstTabBounds = composeTestRule.onNodeWithTag("phone_tab_contacts")
                        .fetchSemanticsNode().boundsInRoot

                    val measuredTags = listOf(
                        "phone_number_entry_row",
                        "phone_number_display",
                        "phone_backspace_button",
                        "phone_dial_options_button",
                        "phone_key_0_0",
                        "phone_key_1_0",
                        "phone_key_2_0",
                        "phone_key_3_0",
                        "phone_dial_button",
                        "phone_redial_button",
                        "phone_contacts_search"
                    )
                    val measuredBounds = measuredTags.joinToString("; ") { measuredTag ->
                        val bounds = composeTestRule.onNodeWithTag(measuredTag)
                            .fetchSemanticsNode().boundsInRoot
                        "$measuredTag=${bounds.left}..${bounds.right}, ${bounds.top}..${bounds.bottom}"
                    }

                    fun assertInside(tag: String, parent: androidx.compose.ui.geometry.Rect) {
                        val bounds = composeTestRule.onNodeWithTag(tag)
                            .fetchSemanticsNode().boundsInRoot
                        assertTrue(
                            "$tag must remain inside its parent for $palette, phoneConnected=$phoneConnected, alertVisible=$alertVisible; " +
                                "item=${bounds.left},${bounds.top}..${bounds.right},${bounds.bottom}; " +
                                "parent=$parent; screen=$screenBounds; root=$rootBounds; measurements=$measuredBounds",
                            bounds.left >= parent.left - 1f &&
                                bounds.right <= parent.right + 1f &&
                                bounds.top >= parent.top - 1f &&
                                bounds.bottom <= parent.bottom + 1f
                        )
                        assertTrue(
                            "$tag must stay within the measured phone viewport",
                            bounds.left >= screenBounds.left - 1f &&
                                bounds.right <= screenBounds.right + 1f &&
                                bounds.top >= screenBounds.top - 1f &&
                                bounds.bottom <= screenBounds.bottom + 1f
                        )
                        composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
                    }

                    assertTrue(
                        "The toolbar must have a deliberate gap before the content panels",
                        dialPanelBounds.top - toolbarBounds.bottom >= 7f
                    )
                    assertTrue(
                        "The two main panels must remain aligned on one row",
                        kotlin.math.abs(dialPanelBounds.top - libraryPanelBounds.top) <= 1f &&
                            kotlin.math.abs(dialPanelBounds.bottom - libraryPanelBounds.bottom) <= 1f
                    )
                    val numberRowTopInset = composeTestRule.onNodeWithTag("phone_number_entry_row")
                        .fetchSemanticsNode().boundsInRoot.top - dialPanelBounds.top
                    val libraryTabsTopInset = composeTestRule.onNodeWithTag("phone_library_tabs_row")
                        .fetchSemanticsNode().boundsInRoot.top - libraryPanelBounds.top
                    assertTrue(
                        "The first dial row must have a visible top inset from the card frame",
                        numberRowTopInset >= 8f
                    )
                    assertTrue(
                        "The library tabs must have a visible top inset from the card frame",
                        libraryTabsTopInset >= 8f
                    )
                    assertTrue(
                        "Refresh control frame must match neighboring tab height and remain narrower",
                        kotlin.math.abs(refreshBounds.height - firstTabBounds.height) <= 1f &&
                            refreshBounds.width < firstTabBounds.width
                    )

                    val numberRowBounds = composeTestRule.onNodeWithTag("phone_number_entry_row")
                        .fetchSemanticsNode().boundsInRoot
                    val numberBounds = composeTestRule.onNodeWithTag("phone_number_display")
                        .fetchSemanticsNode().boundsInRoot
                    val deleteBounds = composeTestRule.onNodeWithTag("phone_backspace_button")
                        .fetchSemanticsNode().boundsInRoot
                    val optionsBounds = composeTestRule.onNodeWithTag("phone_dial_options_button")
                        .fetchSemanticsNode().boundsInRoot
                    assertTrue(
                        "In Arabic RTL, advanced options must be visually to the left of Delete",
                        optionsBounds.center.x < deleteBounds.center.x
                    )
                    assertTrue(
                        "Advanced options and Delete must share the number-entry row",
                        kotlin.math.abs(optionsBounds.center.y - deleteBounds.center.y) <= 2f &&
                            optionsBounds.top >= numberRowBounds.top - 1f &&
                            optionsBounds.bottom <= numberRowBounds.bottom + 1f &&
                            deleteBounds.top >= numberRowBounds.top - 1f &&
                            deleteBounds.bottom <= numberRowBounds.bottom + 1f &&
                            numberBounds.center.y in numberRowBounds.top..numberRowBounds.bottom
                    )

                    val tabsBounds = composeTestRule.onNodeWithTag("phone_library_tabs_row")
                        .fetchSemanticsNode().boundsInRoot
                    val searchBounds = composeTestRule.onNodeWithTag("phone_contacts_search")
                        .fetchSemanticsNode().boundsInRoot
                    val searchPlaceholderBounds = composeTestRule.onNodeWithTag(
                        "phone_contacts_search_placeholder",
                        useUnmergedTree = true
                    ).fetchSemanticsNode().boundsInRoot
                    assertTrue(
                        "The Arabic search placeholder must remain fully inside the reduced search field",
                        searchPlaceholderBounds.top >= searchBounds.top - 1f &&
                            searchPlaceholderBounds.bottom <= searchBounds.bottom + 1f &&
                            searchPlaceholderBounds.left >= searchBounds.left - 1f &&
                            searchPlaceholderBounds.right <= searchBounds.right + 1f
                    )
                    assertTrue(
                        "The search field must have clear vertical separation from the tabs",
                        searchBounds.top - tabsBounds.bottom >= 5f
                    )
                    assertTrue(
                        "The search field must remain below Material's stock 56dp field height",
                        searchBounds.height < 84f
                    )
                    assertTrue(
                        "The search field must be inset from both edges of the library card",
                        searchBounds.left - libraryPanelBounds.left >= 6f &&
                            libraryPanelBounds.right - searchBounds.right >= 6f
                    )

                    val firstKey = composeTestRule.onNodeWithTag("phone_key_0_0")
                        .fetchSemanticsNode().boundsInRoot
                    val secondRowKey = composeTestRule.onNodeWithTag("phone_key_1_0")
                        .fetchSemanticsNode().boundsInRoot
                    assertTrue(
                        "Keypad rows must have a visible gap",
                        secondRowKey.top - firstKey.bottom >= 4f
                    )
                    val dialBounds = composeTestRule.onNodeWithTag("phone_dial_button")
                        .fetchSemanticsNode().boundsInRoot
                    val redialBounds = composeTestRule.onNodeWithTag("phone_redial_button")
                        .fetchSemanticsNode().boundsInRoot
                    assertTrue(
                        "Call and Redial must be separated and retain their RTL order",
                        dialBounds.center.x > redialBounds.center.x &&
                            dialBounds.left - redialBounds.right >= 8f
                    )
                    val cardContentBottomInset = dialPanelBounds.bottom - dialContentBounds.bottom
                    val actionContentBottomGap = dialContentBounds.bottom - maxOf(dialBounds.bottom, redialBounds.bottom)
                    assertTrue(
                        "The dial panel must keep a deliberate internal bottom inset while filling the card; " +
                            "contentBottomInset=$cardContentBottomInset panel=$dialPanelBounds content=$dialContentBounds",
                        cardContentBottomInset in 6f..22f
                    )
                    assertTrue(
                        "Call and Redial must finish at the bottom of the dial content area instead of leaving a blank footer; " +
                            "contentGap=$actionContentBottomGap content=$dialContentBounds call=$dialBounds redial=$redialBounds",
                        actionContentBottomGap in -1f..2f
                    )

                    assertTrue(
                        "The factory call window owns call controls; the launcher must not render a duplicate call bar",
                        composeTestRule.onAllNodesWithTag("phone_active_call_bar").fetchSemanticsNodes().isEmpty()
                    )

                    listOf(
                        "phone_number_display",
                        "phone_backspace_button",
                        "phone_dial_options_button",
                        "phone_dial_button",
                        "phone_redial_button"
                    ).forEach { assertInside(it, dialPanelBounds) }
                    for (row in 0..3) {
                        for (column in 0..2) {
                            assertInside("phone_key_${row}_${column}", dialPanelBounds)
                        }
                    }
                    listOf(
                        "phone_refresh_data",
                        "phone_tab_contacts",
                        "phone_tab_history",
                        "phone_tab_favorites"
                    ).forEach { assertInside(it, libraryPanelBounds) }
                    assertInside("phone_contacts_search", libraryPanelBounds)
                    listOf(
                        "phone_bt_settings",
                        "phone_link_button"
                    ).forEach { assertInside(it, screenBounds) }
                }
            }
        }
    }

}
