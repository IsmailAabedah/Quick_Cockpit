package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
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
                    BoxWithConstraints(
                        modifier = Modifier.width(634.dp).fillMaxHeight()
                            .testTag("phone_theme_test_viewport")
                    ) {
                        CockpitPageViewport(modifier = Modifier.fillMaxSize()) {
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
            composeTestRule.onNodeWithTag("phone_link_button").assertIsDisplayed()
            assertEquals(
                "Bluetooth recovery shortcut must remain active for $palette",
                1,
                bluetoothSettingsOpenCount
            )

            composeTestRule.onNodeWithTag("phone_tab_favorites").performClick()
            composeTestRule.waitForIdle()
            // The redundant favorite heading/helper are gone. Add and count share a
            // stable footer anchored to opposite physical corners in Arabic RTL.
            composeTestRule.onNodeWithTag("phone_favorite_row_71").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_footer").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_open_add").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_count")
                .assertTextContains("1 جهة", substring = true)
            assertTrue(
                "The old favorite heading must not consume panel height",
                composeTestRule.onAllNodesWithText("جهات الاتصال المفضلة").fetchSemanticsNodes().isEmpty()
            )
            assertTrue(
                "The old saved-on-device helper line must be removed",
                composeTestRule.onAllNodesWithText("المفضّلات محفوظة على الجهاز، حتى عند انقطاع الهاتف.")
                    .fetchSemanticsNodes().isEmpty()
            )
            val favoriteAddBounds = composeTestRule.onNodeWithTag("phone_favorite_open_add")
                .fetchSemanticsNode().boundsInRoot
            val favoriteCountBounds = composeTestRule.onNodeWithTag("phone_favorite_count")
                .fetchSemanticsNode().boundsInRoot
            val favoritePanelBounds = composeTestRule.onNodeWithTag("phone_library_panel")
                .fetchSemanticsNode().boundsInRoot
            val favoriteFooterBounds = composeTestRule.onNodeWithTag("phone_favorite_footer")
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "The favorite count must retain enough width to remain legible",
                favoriteCountBounds.width >= 60f
            )
            val favoriteAddLeftInset = favoriteAddBounds.left - favoritePanelBounds.left
            val favoriteCountRightInset = favoritePanelBounds.right - favoriteCountBounds.right
            assertTrue(
                "Add and count must be anchored to opposite inner corners",
                kotlin.math.abs(favoriteAddLeftInset - favoriteCountRightInset) <= 2f
            )
            assertTrue(
                "Add favorite must sit physically left of the count in all themes",
                favoriteAddBounds.center.x < favoriteCountBounds.center.x
            )
            assertTrue(
                "Favorite footer must stay near the bottom of the library panel",
                favoritePanelBounds.bottom - favoriteFooterBounds.bottom in 5f..12f
            )
            composeTestRule.onNodeWithTag("phone_favorite_open_add").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("phone_favorite_name").performTextInput("Test Contact")
            composeTestRule.onNodeWithTag("phone_favorite_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_name").assertTextContains("Test Contact")
            composeTestRule.onNodeWithTag("phone_favorite_number").performTextInput("۰۹۱۲۳۴۵۶۷۸۹")
            composeTestRule.onNodeWithTag("phone_favorite_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_number").assertTextContains("۰۹۱۲۳۴۵۶۷۸۹")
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
            composeTestRule.onNodeWithTag("phone_favorite_number").performTextInput("٠٩٨٧٦٥٤٣٢١٠")
            composeTestRule.onNodeWithTag("phone_favorite_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("phone_favorite_number").assertTextContains("٠٩٨٧٦٥٤٣٢١٠")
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

            composeTestRule.onNodeWithTag("phone_search_editor").performClick()
            val themeSearchEditor = composeTestRule.onNodeWithTag("phone_search_editor")
            themeSearchEditor.assertIsDisplayed()
            themeSearchEditor.performTextInput("Theme")
            themeSearchEditor.assertTextContains("Theme")
            themeSearchEditor.performTextClearance()
            composeTestRule.onNodeWithTag("phone_search_close").performClick()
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
                BoxWithConstraints(
                    modifier = Modifier.width(634.dp).fillMaxHeight()
                        .testTag("phone_status_contact_test_root")
                ) {
                    CockpitPageViewport(modifier = Modifier.fillMaxSize()) {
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
                    val secondTabBounds = composeTestRule.onNodeWithTag("phone_tab_history")
                        .fetchSemanticsNode().boundsInRoot
                    val thirdTabBounds = composeTestRule.onNodeWithTag("phone_tab_favorites")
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
                        "phone_search_editor",
                        "phone_search_field_frame"
                    )
                    val measuredBounds = measuredTags.joinToString("; ") { measuredTag ->
                        val bounds = composeTestRule.onNodeWithTag(measuredTag)
                            .fetchSemanticsNode().boundsInRoot
                        "$measuredTag=${bounds.left}..${bounds.right}, ${bounds.top}..${bounds.bottom}"
                    }

                    fun unclippedBounds(tag: String): androidx.compose.ui.geometry.Rect {
                        val node = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode()
                        val position = node.positionInRoot
                        val size = node.size
                        return androidx.compose.ui.geometry.Rect(
                            left = position.x,
                            top = position.y,
                            right = position.x + size.width.toFloat(),
                            bottom = position.y + size.height.toFloat()
                        )
                    }

                    fun assertInside(
                        tag: String,
                        parent: androidx.compose.ui.geometry.Rect,
                        useUnmergedTree: Boolean = false
                    ) {
                        val node = composeTestRule.onNodeWithTag(tag, useUnmergedTree = useUnmergedTree)
                        val bounds = node.fetchSemanticsNode().boundsInRoot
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
                        node.assertIsDisplayed()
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
                    val firstDialRowBounds = composeTestRule.onNodeWithTag("phone_number_entry_row")
                        .fetchSemanticsNode().boundsInRoot
                    val libraryTabsBounds = composeTestRule.onNodeWithTag("phone_library_tabs_row")
                        .fetchSemanticsNode().boundsInRoot
                    val numberRowTopInset = firstDialRowBounds.top - dialPanelBounds.top
                    val numberRowLeftInset = firstDialRowBounds.left - dialPanelBounds.left
                    val numberRowRightInset = dialPanelBounds.right - firstDialRowBounds.right
                    val numberRowSideInset = minOf(numberRowLeftInset, numberRowRightInset)
                    val libraryTabsTopInset = libraryTabsBounds.top - libraryPanelBounds.top
                    val libraryTabsLeftInset = libraryTabsBounds.left - libraryPanelBounds.left
                    val libraryTabsRightInset = libraryPanelBounds.right - libraryTabsBounds.right
                    val libraryTabsSideInset = minOf(libraryTabsLeftInset, libraryTabsRightInset)
                    assertTrue(
                        "The number row top inset must equal both side insets; top=$numberRowTopInset, left=$numberRowLeftInset, right=$numberRowRightInset, theme=$palette, connected=$phoneConnected, alert=$alertVisible",
                        kotlin.math.abs(numberRowTopInset - numberRowSideInset) <= 1.5f &&
                            kotlin.math.abs(numberRowLeftInset - numberRowRightInset) <= 1.5f
                    )
                    assertTrue(
                        "The library tabs must keep a measurable inset from the card border on every side",
                        libraryTabsTopInset >= 6f &&
                            libraryTabsLeftInset >= 6f &&
                            libraryTabsRightInset >= 6f &&
                            kotlin.math.abs(libraryTabsTopInset - libraryTabsSideInset) <= 1.5f &&
                            kotlin.math.abs(libraryTabsLeftInset - libraryTabsRightInset) <= 1.5f
                    )
                    assertTrue(
                        "Library tab controls receive a deliberate additional inset beyond the dial panel baseline",
                        libraryTabsTopInset >= numberRowTopInset + 3f
                    )
                    assertTrue(
                        "Refresh must be wider than its previous compact square but narrower than the equal-width tabs",
                        refreshBounds.width >= 38f &&
                            kotlin.math.abs(refreshBounds.height - firstTabBounds.height) <= 1f &&
                            kotlin.math.abs(firstTabBounds.width - secondTabBounds.width) <= 1f &&
                            kotlin.math.abs(firstTabBounds.width - thirdTabBounds.width) <= 1f &&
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
                    val searchBounds = composeTestRule.onNodeWithTag("phone_search_editor")
                        .fetchSemanticsNode().boundsInRoot
                    val searchFrameBounds = unclippedBounds("phone_search_field_frame")
                    val stockSearchFrameHeightPx = with(composeTestRule.density) { 56.dp.toPx() }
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
                        "The complete visual outline must retain the 56dp height after compact scaling; " +
                            "frame=$searchFrameBounds density=${composeTestRule.density.density}",
                        searchFrameBounds.height >= stockSearchFrameHeightPx * 0.88f - 1f &&
                            searchFrameBounds.height <= stockSearchFrameHeightPx + 1f
                    )
                    assertTrue(
                        "The visual search frame must have clear vertical separation from the tabs",
                        searchFrameBounds.top - tabsBounds.bottom >= 5f
                    )
                    assertTrue(
                        "The single editor must align inside its reserved inline slot; " +
                            "frame=$searchFrameBounds editor=$searchBounds",
                        searchBounds.left >= searchFrameBounds.left - 1f &&
                            searchBounds.right <= searchFrameBounds.right + 1f &&
                            searchBounds.top >= searchFrameBounds.top - 1f &&
                            searchBounds.bottom <= searchFrameBounds.bottom + 1f
                    )
                    assertTrue(
                        "The visual search frame must be inset from both edges of the library card",
                        searchFrameBounds.left - libraryPanelBounds.left >= 6f &&
                            libraryPanelBounds.right - searchFrameBounds.right >= 6f
                    )

                    val firstKey = composeTestRule.onNodeWithTag("phone_key_0_0")
                        .fetchSemanticsNode().boundsInRoot
                    val firstKeyLabel = composeTestRule.onNodeWithTag(
                        "phone_key_label_0_0",
                        useUnmergedTree = true
                    ).fetchSemanticsNode().boundsInRoot
                    val secondRowKey = composeTestRule.onNodeWithTag("phone_key_1_0")
                        .fetchSemanticsNode().boundsInRoot
                    val keypadBounds = composeTestRule.onNodeWithTag(
                        "phone_keypad_rows",
                        useUnmergedTree = true
                    ).fetchSemanticsNode().boundsInRoot
                    val keypadRowBounds = (0..3).map { row ->
                        composeTestRule.onNodeWithTag(
                            "phone_keypad_row_$row",
                            useUnmergedTree = true
                        ).fetchSemanticsNode().boundsInRoot
                    }
                    val actionRowBounds = composeTestRule.onNodeWithTag(
                        "phone_dial_actions_row",
                        useUnmergedTree = true
                    ).fetchSemanticsNode().boundsInRoot
                    assertTrue(
                        "The number-entry row must be tall enough for readable digits",
                        firstDialRowBounds.height >= 37f
                    )
                    assertTrue(
                        "Weighted keypad rows must remain legible after reserving the full action target",
                        firstKey.height >= if (alertVisible) 27f else 34f
                    )
                    assertTrue(
                        "Key labels must remain readable and within their key bounds",
                        firstKeyLabel.height >= 18f &&
                            firstKeyLabel.top >= firstKey.top - 1f &&
                            firstKeyLabel.bottom <= firstKey.bottom + 1f
                    )
                    assertTrue(
                        "Keypad rows must keep a compact visible gap",
                        secondRowKey.top - firstKey.bottom >= 3f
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
                    assertTrue(
                        "The four keypad rows must receive equal weighted heights",
                        keypadRowBounds.all { kotlin.math.abs(it.height - keypadRowBounds.first().height) <= 1.5f }
                    )
                    assertTrue(
                        "All keypad rows must stay inside their measured container",
                        keypadRowBounds.all {
                            it.top >= keypadBounds.top - 1f && it.bottom <= keypadBounds.bottom + 1f
                        }
                    )
                    assertTrue(
                        "The full Call/Redial row must contain each interactive child target",
                        actionRowBounds.height >= dialBounds.height &&
                            actionRowBounds.height >= redialBounds.height &&
                            dialBounds.top >= actionRowBounds.top - 1f &&
                            dialBounds.bottom <= actionRowBounds.bottom + 1f &&
                            redialBounds.top >= actionRowBounds.top - 1f &&
                            redialBounds.bottom <= actionRowBounds.bottom + 1f
                    )
                    val keypadActionGap = actionRowBounds.top - keypadBounds.bottom
                    assertTrue(
                        "Only a compact section gap may separate the keypad from Call/Redial",
                        keypadActionGap in 1f..10f
                    )
                    val cardContentBottomInset = dialPanelBounds.bottom - dialContentBounds.bottom
                    val dialLeftInset = firstDialRowBounds.left - dialPanelBounds.left
                    val dialRightInset = dialPanelBounds.right - firstDialRowBounds.right
                    val dialSideInset = minOf(dialLeftInset, dialRightInset)
                    val actionContentBottomGap = dialContentBounds.bottom - actionRowBounds.bottom
                    assertTrue(
                        "The dial content bottom inset must match the shared horizontal card inset",
                        kotlin.math.abs(cardContentBottomInset - dialSideInset) <= 1.5f &&
                            kotlin.math.abs(dialLeftInset - dialRightInset) <= 1.5f
                    )
                    assertTrue(
                        "The reserved Call/Redial parent row must finish at the bottom of the dial content area; " +
                            "contentGap=$actionContentBottomGap actionRow=$actionRowBounds content=$dialContentBounds",
                        kotlin.math.abs(actionContentBottomGap) <= 1.5f
                    )

                    assertTrue(
                        "The factory call window owns call controls; the launcher must not render a duplicate call bar",
                        composeTestRule.onAllNodesWithTag("phone_active_call_bar").fetchSemanticsNodes().isEmpty()
                    )

                    listOf(
                        "phone_number_entry_row",
                        "phone_number_display",
                        "phone_backspace_button",
                        "phone_dial_options_button",
                        "phone_dial_button",
                        "phone_redial_button"
                    ).forEach { assertInside(it, dialPanelBounds) }
                    assertInside("phone_dial_actions_row", dialPanelBounds, useUnmergedTree = true)
                    assertInside("phone_keypad_rows", dialPanelBounds, useUnmergedTree = true)
                    for (row in 0..3) {
                        assertInside("phone_keypad_row_$row", dialPanelBounds, useUnmergedTree = true)
                    }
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
                    assertInside("phone_search_field_frame", libraryPanelBounds)
                    assertInside("phone_search_editor", libraryPanelBounds)
                    listOf(
                        "phone_bt_settings",
                        "phone_link_button"
                    ).forEach { assertInside(it, screenBounds) }
                }
            }
        }
    }

}
