package com.example

import com.example.model.AppLanguage
import com.example.ui.feedback.LauncherFeedbackMessage
import com.example.ui.feedback.LauncherFeedbackText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherFeedbackTextTest {
    @Test
    fun newTripFeedbackClearlyConfirmsThePreviousTripWasSaved() {
        assertTrue(
            LauncherFeedbackText.resolve(LauncherFeedbackMessage.TRIP_NEW_STARTED, AppLanguage.AR)
                .contains("حفظ الرحلة السابقة")
        )
        assertTrue(
            LauncherFeedbackText.resolve(LauncherFeedbackMessage.TRIP_NEW_STARTED, AppLanguage.EN)
                .contains("Previous trip saved")
        )
        assertTrue(
            LauncherFeedbackText.resolve(LauncherFeedbackMessage.TRIP_NEW_STARTED, AppLanguage.FA)
                .contains("سفر قبلی ذخیره شد")
        )
    }

    @Test
    fun everyFeedbackMessageHasTextInAllSupportedLanguages() {
        LauncherFeedbackMessage.entries.forEach { message ->
            val arabic = LauncherFeedbackText.resolve(message, AppLanguage.AR)
            val english = LauncherFeedbackText.resolve(message, AppLanguage.EN)
            val persian = LauncherFeedbackText.resolve(message, AppLanguage.FA)
            assertTrue("Arabic text missing for $message", arabic.isNotBlank())
            assertTrue("English text missing for $message", english.isNotBlank())
            assertTrue("Persian text missing for $message", persian.isNotBlank())
            assertFalse("Unresolved key leaked for $message", arabic == message.name)
            assertNotEquals("Language mapping is incomplete for $message", english, arabic)
        }
    }
}
