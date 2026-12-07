package com.example

import com.example.data.FuelAnalyticsCalculator
import com.example.data.FuelLogEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertEquals(7.2, summary.averageConsumptionLPer100Km!!, 0.001)
        assertEquals(7.2, summary.measuredConsumptionLPer100Km!!, 0.001)
        assertNull(summary.estimatedConsumptionLPer100Km)
        assertFalse(summary.consumptionIsEstimated)
        assertEquals(1.07, summary.costPerKm!!, 0.001)
        assertEquals(1_000.0, summary.distanceKm!!, 0.001)
        assertEquals(4, summary.entryCount)
    }

    @Test
    fun estimatesConsumptionFromPartialRefillsAndLabelsItAsEstimated() {
        val logs = listOf(
            FuelLogEntity(id = 1, timestampMs = 1_000L, liters = 12.0, cost = 120.0, odometerKm = 10_000.0, fullTank = false, note = ""),
            FuelLogEntity(id = 2, timestampMs = 2_000L, liters = 16.0, cost = 160.0, odometerKm = 10_250.0, fullTank = false, note = ""),
            FuelLogEntity(id = 3, timestampMs = 3_000L, liters = 18.0, cost = 180.0, odometerKm = 10_500.0, fullTank = false, note = "")
        )

        val summary = FuelAnalyticsCalculator.summarize(logs, periodDays = null, nowMs = 10_000L)

        assertEquals(6.8, summary.averageConsumptionLPer100Km!!, 0.001)
        assertEquals(6.8, summary.estimatedConsumptionLPer100Km!!, 0.001)
        assertNull(summary.measuredConsumptionLPer100Km)
        assertTrue(summary.consumptionIsEstimated)
        assertEquals(1, summary.consumptionTrend.size)
        assertTrue(summary.consumptionTrend.single().isEstimated)
    }

    @Test
    fun estimatesPartialToPartialRunAfterAnOlderFullRefill() {
        val logs = listOf(
            FuelLogEntity(id = 1, timestampMs = 1_000L, liters = 30.0, cost = 300.0, odometerKm = 10_000.0, fullTank = true, note = ""),
            FuelLogEntity(id = 2, timestampMs = 2_000L, liters = 10.0, cost = 100.0, odometerKm = 10_200.0, fullTank = false, note = ""),
            FuelLogEntity(id = 3, timestampMs = 3_000L, liters = 12.0, cost = 120.0, odometerKm = 10_400.0, fullTank = false, note = "")
        )

        val summary = FuelAnalyticsCalculator.summarize(logs, periodDays = null, nowMs = 10_000L)

        assertEquals(6.0, summary.estimatedConsumptionLPer100Km!!, 0.001)
        assertEquals(6.0, summary.averageConsumptionLPer100Km!!, 0.001)
        assertTrue(summary.consumptionIsEstimated)
        assertEquals(1, summary.consumptionTrend.size)
    }

    @Test
    fun fullTankCycleCanUseStartingMarkerOutsideSelectedPeriod() {
        val day = 24L * 60L * 60L * 1_000L
        val now = 40L * day
        val logs = listOf(
            FuelLogEntity(id = 1, timestampMs = 5L * day, liters = 25.0, cost = 250.0, odometerKm = 10_000.0, fullTank = true, note = ""),
            FuelLogEntity(id = 2, timestampMs = 12L * day, liters = 10.0, cost = 100.0, odometerKm = 10_200.0, fullTank = false, note = ""),
            FuelLogEntity(id = 3, timestampMs = 20L * day, liters = 20.0, cost = 200.0, odometerKm = 10_400.0, fullTank = true, note = "")
        )

        val summary = FuelAnalyticsCalculator.summarize(logs, periodDays = 30, nowMs = now)

        assertEquals(7.5, summary.measuredConsumptionLPer100Km!!, 0.001)
        assertEquals(2, summary.entryCount)
        assertEquals(30.0, summary.totalLiters, 0.001)
    }

    @Test
    fun detectsMeaningfulIncreaseAcrossMeasuredIntervals() {
        val logs = listOf(
            FuelLogEntity(id = 1, timestampMs = 1L, liters = 20.0, cost = 200.0, odometerKm = 10_000.0, fullTank = true, note = ""),
            FuelLogEntity(id = 2, timestampMs = 2L, liters = 30.0, cost = 300.0, odometerKm = 10_500.0, fullTank = true, note = ""),
            FuelLogEntity(id = 3, timestampMs = 3L, liters = 30.5, cost = 305.0, odometerKm = 11_000.0, fullTank = true, note = ""),
            FuelLogEntity(id = 4, timestampMs = 4L, liters = 40.0, cost = 400.0, odometerKm = 11_500.0, fullTank = true, note = "")
        )

        val summary = FuelAnalyticsCalculator.summarize(logs, periodDays = null, nowMs = 10L)

        assertEquals(3, summary.consumptionTrend.size)
        assertTrue(summary.consumptionIncreaseDetected)
        assertTrue(summary.previousConsumptionAverageLPer100Km!! < 7.0)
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
        assertNull(summary.averageConsumptionLPer100Km)
    }
}
