package com.example

import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AlertType
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.sortActiveAlertsForDisplay
import com.example.model.VehicleState
import com.example.ui.alerts.presentVehicleAlert
import com.example.ui.strings.LocalizedStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPresentationTest {

    @Test
    fun everyAlertTypeHasCompleteCopyInAllSupportedLanguages() {
        val languages = listOf(AppLanguage.AR, AppLanguage.EN, AppLanguage.FA)
        languages.forEach { language ->
            val strings = LocalizedStrings.get(language)
            val settings = LauncherSettings(language = language)
            AlertType.values().forEachIndexed { index, type ->
                val alert = ActiveAlert(
                    id = "alert_$index",
                    type = type,
                    severity = AlertSeverity.WARNING,
                    titleKey = type.name,
                    message = type.name,
                    triggeredAtMs = 1_000L
                )
                val presentation = presentVehicleAlert(alert, VehicleState(), settings, strings)
                assertTrue("$language $type title is blank", presentation.title.isNotBlank())
                assertTrue("$language $type guidance is blank", presentation.guidance.isNotBlank())
            }
        }
    }


    @Test
    fun dangerousMovingDoorGuidanceIsCorrectInAllSupportedLanguages() {
        val alert = alert("moving_door", AlertType.DANGEROUS_DOOR_WHILE_MOVING, AlertSeverity.CRITICAL, 1_000L)
        val expected = mapOf(
            AppLanguage.AR to "خفّف السرعة وتوقف في مكان آمن ثم أغلق الباب.",
            AppLanguage.EN to "Slow down, stop safely, and close the door.",
            AppLanguage.FA to "سرعت را کم کنید، در محل امن توقف کنید و در را ببندید."
        )

        expected.forEach { (language, guidance) ->
            val presentation = presentVehicleAlert(
                alert,
                VehicleState(),
                LauncherSettings(language = language),
                LocalizedStrings.get(language)
            )
            assertEquals("$language moving-door guidance", guidance, presentation.guidance)
        }
    }

    @Test
    fun sortingUsesSeverityThenSemanticUrgencyThenStableAge() {
        val door = alert("door", AlertType.DOOR_FL_OPEN, AlertSeverity.WARNING, 10L)
        val speeding = alert("speed", AlertType.OVERSPEED, AlertSeverity.WARNING, 30L)
        val seatbelt = alert("belt", AlertType.DANGEROUS_SEATBELT_WHILE_MOVING, AlertSeverity.CRITICAL, 30L)
        val transmission = alert("cvt", AlertType.TRANSMISSION_WARNING, AlertSeverity.CRITICAL, 40L)
        val result = sortActiveAlertsForDisplay(listOf(door, transmission, speeding, seatbelt))

        assertEquals(listOf(transmission, seatbelt, speeding, door), result)
    }

    @Test
    fun tpmsDetailsNameAffectedWheelAndRespectPressureUnit() {
        val strings = LocalizedStrings.get(AppLanguage.AR)
        val settings = LauncherSettings(language = AppLanguage.AR)
        val vehicle = VehicleState(
            tpms = com.example.model.TpmsState(
                systemConfigured = true,
                fl = com.example.model.TpmsWheelState(
                    position = com.example.model.WheelPosition.FL,
                    pressureBar = 1.7,
                    pressureStatus = 1,
                    isReady = true,
                    status = com.example.model.SignalStatus.LIVE,
                    updatedAtMs = 1_000L
                )
            )
        )
        val presentation = presentVehicleAlert(
            alert("tpms", AlertType.TPMS_LOW_PRESSURE, AlertSeverity.CRITICAL, 1_000L),
            vehicle,
            settings,
            strings
        )

        assertNotNull(presentation.affectedWheels)
        assertTrue(presentation.affectedWheels!!.contains("الأمامي الأيسر"))
        assertTrue(presentation.affectedWheels!!.contains("1.7"))

        val psiPresentation = presentVehicleAlert(
            alert("tpms_psi", AlertType.TPMS_LOW_PRESSURE, AlertSeverity.CRITICAL, 1_000L),
            vehicle,
            settings.copy(pressureUnit = com.example.model.PressureUnit.PSI),
            strings
        )
        assertTrue(psiPresentation.affectedWheels!!.contains("24.7"))
        assertTrue(psiPresentation.affectedWheels!!.contains("psi"))
    }

    private fun alert(
        id: String,
        type: AlertType,
        severity: AlertSeverity,
        triggeredAtMs: Long
    ) = ActiveAlert(
        id = id,
        type = type,
        severity = severity,
        titleKey = type.name,
        message = type.name,
        triggeredAtMs = triggeredAtMs
    )
}
