package com.example

import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.ui.components.CockpitModalHostState
import com.example.ui.components.CockpitModalOverlayHost
import com.example.ui.components.LocalCockpitModalHost
import com.example.ui.screens.SettingsSystemConfirmation
import com.example.ui.screens.SettingsSystemConfirmationDialog
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
class SettingsConfirmationDirectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun confirmationButtonsAreRtlOnTheFirstFrameAndStayRtlFor500ms() {
        val modalHost = CockpitModalHostState()
        val confirmation = mutableStateOf(SettingsSystemConfirmation.CLEAR_TRIP_HISTORY)
        val settings = LauncherSettings(language = AppLanguage.AR)
        val strings = LocalizedStrings.get(AppLanguage.AR)

        composeTestRule.setContent {
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(LocalCockpitModalHost provides modalHost) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsSystemConfirmationDialog(
                            confirmation = confirmation.value,
                            settings = settings,
                            strings = strings,
                            onDismiss = {},
                            onConfirm = {}
                        )
                        CockpitModalOverlayHost(state = modalHost)
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        assertRtlOrderForHalfSecond(
            confirmTag = "settings_clear_trips_confirm_action",
            cancelTag = "settings_clear_trips_cancel_action"
        )

        listOf(
            Triple(
                SettingsSystemConfirmation.RESET_SETTINGS,
                "settings_reset_confirm_action",
                "settings_reset_cancel_action"
            ),
            Triple(
                SettingsSystemConfirmation.CLEAR_ALERT_ARCHIVE,
                "settings_clear_alerts_confirm_action",
                "settings_clear_alerts_cancel_action"
            )
        ).forEach { next ->
            composeTestRule.runOnUiThread {
                confirmation.value = next.first
            }
            composeTestRule.mainClock.advanceTimeBy(16L)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            assertRtlOrderForHalfSecond(
                confirmTag = next.second,
                cancelTag = next.third
            )
        }
    }

    private fun assertRtlOrderForHalfSecond(
        confirmTag: String,
        cancelTag: String
    ) {
        repeat(32) { frame ->
            val dialogCount = composeTestRule.onAllNodesWithTag(
                "settings_system_confirmation_dialog",
                useUnmergedTree = true
            ).fetchSemanticsNodes().size
            assertEquals("Exactly one in-window confirmation surface must exist at frame $frame", 1, dialogCount)

            val confirm = composeTestRule.onNodeWithTag(confirmTag)
                .fetchSemanticsNode().boundsInRoot
            val cancel = composeTestRule.onNodeWithTag(cancelTag)
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Confirm must be on the physical right on every first-frame sample; frame=$frame confirm=$confirm cancel=$cancel",
                confirm.center.x > cancel.center.x
            )
            composeTestRule.mainClock.advanceTimeBy(16L)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
        }
    }
}
