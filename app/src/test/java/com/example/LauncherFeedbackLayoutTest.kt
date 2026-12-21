package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.ui.feedback.LauncherFeedbackEvent
import com.example.ui.feedback.LauncherFeedbackHost
import com.example.ui.feedback.LauncherFeedbackKind
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
class LauncherFeedbackLayoutTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun pillFitsTheMessageAndCentersItsRenderedLineInRtlAndLtr() {
        val eventState = mutableStateOf(feedbackEvent(1L, "تم"))
        val languageState = mutableStateOf(AppLanguage.AR)

        composeTestRule.setContent {
            QuickCockpitTheme(settings = LauncherSettings(language = languageState.value)) {
                Box(modifier = Modifier.size(width = 634.dp, height = 400.dp)) {
                    LauncherFeedbackHost(
                        event = eventState.value,
                        onDismiss = {},
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val shortPill = pillBounds()
        val shortMessageBounds = messageBounds()
        assertRenderedLineIsCentered()

        val longMessage = "تم حفظ بيانات الرحلة بعد التأكد من اكتمال العملية بنجاح"
        composeTestRule.runOnUiThread {
            eventState.value = feedbackEvent(2L, longMessage)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(
            "launcher_feedback_message",
            useUnmergedTree = true
        ).assertTextEquals(longMessage)
        val longPill = pillBounds()
        val longMessageBounds = messageBounds()
        val longTextLayout = messageLayout()
        assertTrue(
            "The pill should grow with the longer message. " +
                "Pill widths: short=${shortPill.width}px, long=${longPill.width}px. " +
                "Text widths: short=${shortMessageBounds.width}px, long=${longMessageBounds.width}px. " +
                "Text layout: size=${longTextLayout.size.width}px, max=${longTextLayout.layoutInput.constraints.maxWidth}px.",
            longPill.width > shortPill.width + 30f
        )
        assertRenderedLineIsCentered()

        composeTestRule.runOnUiThread {
            languageState.value = AppLanguage.EN
            eventState.value = feedbackEvent(3L, "Operation completed successfully")
        }
        composeTestRule.waitForIdle()
        assertRenderedLineIsCentered()
    }

    private fun pillBounds() = composeTestRule
        .onNodeWithTag("launcher_feedback_pill")
        .fetchSemanticsNode()
        .boundsInRoot

    private fun messageBounds() = composeTestRule.onNodeWithTag(
        "launcher_feedback_message",
        useUnmergedTree = true
    ).fetchSemanticsNode().boundsInRoot

    private fun messageLayout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule.onNodeWithTag(
            "launcher_feedback_message",
            useUnmergedTree = true
        ).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            getLayout(layouts)
        }
        assertEquals("The feedback message should expose one text layout.", 1, layouts.size)
        return layouts.single()
    }

    private fun assertRenderedLineIsCentered() {
        val pill = pillBounds()
        val message = messageBounds()
        assertEquals(
            "The message composable must be centered on the feedback pill, not offset by its status icon.",
            (pill.left + pill.right) / 2f,
            (message.left + message.right) / 2f,
            1.5f
        )
        assertEquals(
            "Each rendered line must use centered text alignment.",
            TextAlign.Center,
            messageLayout().layoutInput.style.textAlign
        )
    }

    private fun feedbackEvent(id: Long, message: String) = LauncherFeedbackEvent(
        id = id,
        kind = LauncherFeedbackKind.SUCCESS,
        message = message,
        durationMs = 2_100L
    )
}
