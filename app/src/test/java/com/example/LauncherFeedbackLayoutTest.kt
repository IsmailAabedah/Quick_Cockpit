package com.example

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
import org.junit.Assert.assertFalse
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
                Box(
                    modifier = Modifier
                        .size(width = 634.dp, height = 400.dp)
                        .testTag("launcher_feedback_test_root")
                ) {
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
        assertPillKeepsHorizontalMargins()
        assertRenderedLineIsCentered()

        val longArabicMessage = "تم حفظ بيانات الرحلة بعد التأكد من اكتمال العملية بنجاح"
        composeTestRule.runOnUiThread {
            eventState.value = feedbackEvent(2L, longArabicMessage)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(
            "launcher_feedback_message",
            useUnmergedTree = true
        ).assertTextEquals(longArabicMessage)
        val longArabicPill = pillBounds()
        val longArabicLayout = messageLayout()
        assertTrue(
            "The pill should grow with the longer Arabic message. " +
                "Short pill=${shortPill.width}px, long pill=${longArabicPill.width}px, " +
                "text layout=${longArabicLayout.size.width}px, " +
                "text max=${longArabicLayout.layoutInput.constraints.maxWidth}px, " +
                "line width=${longArabicLayout.getLineRight(0) - longArabicLayout.getLineLeft(0)}px, " +
                "overflow=${longArabicLayout.hasVisualOverflow}.",
            longArabicPill.width > shortPill.width + 30f
        )
        assertEquals("The Arabic feedback must remain on one line.", 1, longArabicLayout.lineCount)
        assertCompleteSingleLine(longArabicLayout, longArabicMessage)
        assertPillKeepsHorizontalMargins()
        assertRenderedLineIsCentered()

        val longEnglishMessage = "The operation was completed successfully and all changes were saved"
        composeTestRule.runOnUiThread {
            languageState.value = AppLanguage.EN
            eventState.value = feedbackEvent(3L, longEnglishMessage)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(
            "launcher_feedback_message",
            useUnmergedTree = true
        ).assertTextEquals(longEnglishMessage)
        val longEnglishPill = pillBounds()
        assertCompleteSingleLine(messageLayout(), longEnglishMessage)
        assertTrue(
            "The pill should also grow with a longer English message.",
            longEnglishPill.width > shortPill.width + 30f
        )
        assertPillKeepsHorizontalMargins()
        assertRenderedLineIsCentered()

        val overLimitMessage =
            "Destination could not be saved; it may be a duplicate or the list may be full. ".repeat(3)
        composeTestRule.runOnUiThread {
            eventState.value = feedbackEvent(4L, overLimitMessage)
        }
        composeTestRule.waitForIdle()

        val overLimitNode = composeTestRule.onNodeWithTag(
            "launcher_feedback_message",
            useUnmergedTree = true
        ).fetchSemanticsNode()
        val visibleOverLimitText = overLimitNode.config[SemanticsProperties.Text]
            .joinToString(separator = "") { it.text }
        assertTrue(
            "A message that exceeds the 420dp text cap must end with a visible ellipsis.",
            visibleOverLimitText.endsWith("…")
        )
        assertTrue(
            "The visible one-line message must be shorter than its full source.",
            visibleOverLimitText.length < overLimitMessage.length
        )
        assertEquals(
            "Accessibility must retain the complete original operation message.",
            listOf(overLimitMessage),
            overLimitNode.config[SemanticsProperties.ContentDescription]
        )
        assertCompleteSingleLine(messageLayout(), visibleOverLimitText)
        assertPillKeepsHorizontalMargins()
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

    private fun rootBounds() = composeTestRule
        .onNodeWithTag("launcher_feedback_test_root")
        .fetchSemanticsNode()
        .boundsInRoot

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

    private fun assertPillKeepsHorizontalMargins() {
        val root = rootBounds()
        val pill = pillBounds()
        assertTrue(
            "The pill must keep at least 8dp of outer horizontal margin on the left.",
            pill.left >= root.left + 12f
        )
        assertTrue(
            "The pill must keep at least 8dp of outer horizontal margin on the right.",
            pill.right <= root.right - 12f
        )
    }

    private fun assertRenderedLineIsCentered() {
        val pill = pillBounds()
        val message = messageBounds()
        val layout = messageLayout()
        val pillCenter = (pill.left + pill.right) / 2f

        assertEquals(
            "The message composable must be centered on the feedback pill, not offset by its status icon.",
            pillCenter,
            (message.left + message.right) / 2f,
            1.5f
        )
        assertEquals(
            "Each rendered line must use centered text alignment.",
            TextAlign.Center,
            layout.layoutInput.style.textAlign
        )
        // Robolectric's API 25 text stack returns a zero-width Arabic line for the long
        // RTL fixture (left == right == half the Text width). Do not treat those invalid
        // glyph bounds as a production centring result. The Text container geometry is
        // still asserted above; API 36 verifies the actual rendered glyph-line centre.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val lineLeft = message.left + minOf(layout.getLineLeft(0), layout.getLineRight(0))
        val lineRight = message.left + maxOf(layout.getLineLeft(0), layout.getLineRight(0))
        assertEquals(
            "The visible text line itself must be centered, not only its Text container.",
            pillCenter,
            (lineLeft + lineRight) / 2f,
            1.5f
        )
    }

    private fun assertCompleteSingleLine(layout: TextLayoutResult, message: String) {
        assertEquals(
            "Compose must retain the complete source message.",
            message,
            layout.layoutInput.text.text
        )
        assertEquals("The feedback must be laid out as one line.", 1, layout.lineCount)
        assertFalse(
            "The measured text box must not overflow horizontally.",
            layout.didOverflowWidth
        )

        // On API 25 Robolectric, the same Arabic paragraph is reported as a 498x27px
        // Text layout with a 444px max height, yet didOverflowHeight=true, zero glyph
        // bounds (249..249), and visibleEnd=0. API 36 lays out and reports that exact
        // message normally. Keep API 25 assertions on source text, one-line structure,
        // horizontal fit, pill geometry and Text-container centring; use API 36 for
        // glyph visibility and rendered-line-centre assertions.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val visibleEnd = layout.getLineEnd(0, visibleEnd = true)
        assertFalse(
            "The complete message must be visible without horizontal or vertical overflow.",
            layout.hasVisualOverflow
        )
        assertEquals(
            "The complete message must fit on the rendered line.",
            message.length,
            visibleEnd
        )
    }

    private fun feedbackEvent(id: Long, message: String) = LauncherFeedbackEvent(
        id = id,
        kind = LauncherFeedbackKind.SUCCESS,
        message = message,
        durationMs = 2_100L
    )
}
