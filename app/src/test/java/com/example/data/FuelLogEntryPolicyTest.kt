package com.example.data

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FuelLogEntryPolicyTest {

    @Test
    fun selectedDateReplacesOnlyTheLocalCalendarDateAndKeepsTimeOfDay() {
        val original = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 30)
            set(Calendar.HOUR_OF_DAY, 18)
            set(Calendar.MINUTE, 42)
            set(Calendar.SECOND, 17)
            set(Calendar.MILLISECOND, 500)
        }.timeInMillis

        val selected = FuelLogEntryPolicy.withSelectedLocalDate(
            timestampMs = original,
            year = 2026,
            monthZeroBased = Calendar.DECEMBER,
            dayOfMonth = 27
        )
        val calendar = Calendar.getInstance().apply { timeInMillis = selected }

        assertEquals(2026, calendar.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, calendar.get(Calendar.MONTH))
        assertEquals(27, calendar.get(Calendar.DAY_OF_MONTH))
        assertEquals(18, calendar.get(Calendar.HOUR_OF_DAY))
        assertEquals(42, calendar.get(Calendar.MINUTE))
        assertEquals(17, calendar.get(Calendar.SECOND))
        assertEquals(0, calendar.get(Calendar.MILLISECOND))
    }

    @Test
    fun backdatedRefillIsValidatedBetweenItsChronologicalNeighbourReadings() {
        val logs = listOf(
            fuelLog(id = 1, timestampMs = 1_000L, odometerKm = 45_000.0),
            fuelLog(id = 2, timestampMs = 3_000L, odometerKm = 45_120.0)
        )

        assertNull(
            FuelLogEntryPolicy.odometerOrderIssue(
                logs = logs,
                timestampMs = 2_000L,
                odometerKm = 45_060.0
            )
        )
    }

    @Test
    fun backdatedRefillCannotGoBelowThePreviousReadingOrAboveTheNextReading() {
        val logs = listOf(
            fuelLog(id = 1, timestampMs = 1_000L, odometerKm = 45_000.0),
            fuelLog(id = 2, timestampMs = 3_000L, odometerKm = 45_120.0)
        )

        assertEquals(
            FuelOdometerOrderIssue.LOWER_THAN_PREVIOUS_ENTRY,
            FuelLogEntryPolicy.odometerOrderIssue(logs, 2_000L, 44_990.0)
        )
        assertEquals(
            FuelOdometerOrderIssue.HIGHER_THAN_NEXT_ENTRY,
            FuelLogEntryPolicy.odometerOrderIssue(logs, 2_000L, 45_130.0)
        )
    }

    @Test
    fun newestRefillStillCannotHaveAnOdometerBelowThePreviousEntry() {
        val logs = listOf(fuelLog(id = 1, timestampMs = 1_000L, odometerKm = 45_000.0))
        assertEquals(
            FuelOdometerOrderIssue.LOWER_THAN_PREVIOUS_ENTRY,
            FuelLogEntryPolicy.odometerOrderIssue(logs, 2_000L, 44_990.0)
        )
        assertNull(FuelLogEntryPolicy.odometerOrderIssue(logs, 2_000L, 45_010.0))
    }

    private fun fuelLog(id: Long, timestampMs: Long, odometerKm: Double) = FuelLogEntity(
        id = id,
        timestampMs = timestampMs,
        liters = 10.0,
        cost = null,
        odometerKm = odometerKm,
        fullTank = false,
        note = ""
    )
}
