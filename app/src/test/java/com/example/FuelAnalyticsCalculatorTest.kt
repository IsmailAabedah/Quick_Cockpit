package com.example

import com.example.data.FuelAnalyticsCalculator
import com.example.data.FuelLogEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FuelAnalyticsCalculatorTest {
    @Test
    fun calculatesSpendConsumptionAndCostPerKmFromFullTankEntries() {
        val logs = listOf(
            FuelLogEntity(id = 1, timestampMs = 1_000L, liters = 35.0, cost = 350.0, odometerKm = 10_000.0, fullTank = true, note = ""),
            FuelLogEntity(id = 2, timestampMs = 2_000L, liters = 32.0, cost = 320.0, odometerKm = 10_500.0, fullTank = true, note = ""),
            FuelLogEntity(id = 3, timestampMs = 3_000L, liters = 10.0, cost = 100.0, odometerKm = 10_600.0, fullTank = false, note = ""),
            FuelLogEntity(id = 4, timestampMs = 4_000L, liters = 30.0, cost = 300.0, odometerKm = 11_000.0, fullTank = true, note = "")
        )

        val summary = FuelAnalyticsCalculator.summarize(logs, periodDays = null, nowMs = 10_000L)

        assertEquals(107.0, summary.totalLiters, 0.001)
        assertEquals(1_070.0, summary.totalCost!!, 0.001)
        assertEquals(10.0, summary.averageConsumptionLPer100Km!!, 0.001)
        assertEquals(1.07, summary.costPerKm!!, 0.001)
        assertEquals(1_000.0, summary.distanceKm!!, 0.001)
        assertEquals(4, summary.entryCount)
    }

    @Test
    fun emptyAndInsufficientLogsDoNotInventConsumptionOrCostRate() {
        val logs = listOf(
            FuelLogEntity(id = 1, timestampMs = 1_000L, liters = 20.0, cost = null, odometerKm = 4_000.0, fullTank = true, note = "")
        )
        val summary = FuelAnalyticsCalculator.summarize(logs, periodDays = null, nowMs = 2_000L)

        assertEquals(20.0, summary.totalLiters, 0.001)
        assertNull(summary.totalCost)
        assertNull(summary.averageConsumptionLPer100Km)
        assertNull(summary.costPerKm)
        assertNull(summary.distanceKm)
    }

    @Test
    fun filtersEntriesOutsideSelectedPeriod() {
        val logs = listOf(
            FuelLogEntity(id = 1, timestampMs = 1_000L, liters = 20.0, cost = 200.0, odometerKm = 1_000.0, fullTank = true, note = ""),
            FuelLogEntity(id = 2, timestampMs = 2_000L, liters = 30.0, cost = 300.0, odometerKm = 1_500.0, fullTank = true, note = "")
        )
        val summary = FuelAnalyticsCalculator.summarize(logs, periodDays = 30, nowMs = 31L * 24L * 60L * 60L * 1_000L)

        assertEquals(0, summary.entryCount)
        assertEquals(0.0, summary.totalLiters, 0.001)
        assertNull(summary.totalCost)
    }
}
