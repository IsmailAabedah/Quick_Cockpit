package com.example.data

data class FuelConsumptionReading(
    val startTimestampMs: Long,
    val endTimestampMs: Long,
    val startOdometerKm: Double,
    val endOdometerKm: Double,
    val liters: Double,
    val consumptionLPer100Km: Double,
    val refillCount: Int,
    val isEstimated: Boolean
)

data class FuelAnalyticsSummary(
    val entryCount: Int,
    val totalLiters: Double,
    val totalCost: Double?,
    val averageConsumptionLPer100Km: Double?,
    val costPerKm: Double?,
    val distanceKm: Double?,
    val measuredConsumptionLPer100Km: Double? = null,
    val estimatedConsumptionLPer100Km: Double? = null,
    val consumptionTrend: List<FuelConsumptionReading> = emptyList(),
    val consumptionIsEstimated: Boolean = false,
    val consumptionIncreaseDetected: Boolean = false,
    val previousConsumptionAverageLPer100Km: Double? = null
)

object FuelAnalyticsCalculator {
    /**
     * Full-to-full intervals are measured readings. Every partial refill between the two
     * full markers is included, and the first full refill is treated as the starting point,
     * not as fuel consumed during the interval.
     *
     * When a selected period has no complete full-to-full interval, a clearly-labelled
     * estimate is available only when the first and last recorded tank states are both
     * partial fills. It assumes the remaining fuel level at those two points is broadly
     * similar, so it must never be presented as a precise measurement.
     */
    fun summarize(
        logs: List<FuelLogEntity>,
        periodDays: Int?,
        nowMs: Long = System.currentTimeMillis()
    ): FuelAnalyticsSummary {
        val cutoff = periodDays?.let {
            nowMs - it.coerceAtLeast(1) * 24L * 60L * 60L * 1_000L
        } ?: Long.MIN_VALUE

        val chronologicalLogs = logs
            .filter {
                it.liters.isFinite() && it.liters > 0.0 &&
                    it.odometerKm.isFinite() && it.odometerKm >= 0.0
            }
            .sortedWith(compareBy<FuelLogEntity> { it.timestampMs }.thenBy { it.id })

        val periodLogs = chronologicalLogs.filter { it.timestampMs >= cutoff }
        val totalLiters = periodLogs.sumOf { it.liters }
        val totalCost = periodLogs
            .takeIf { entries ->
                entries.isNotEmpty() && entries.all {
                    it.cost?.let { cost -> cost.isFinite() && cost >= 0.0 } == true
                }
            }
            ?.sumOf { it.cost!! }

        val firstLog = periodLogs.firstOrNull()
        val lastLog = periodLogs.lastOrNull()
        val distance = if (
            firstLog != null && lastLog != null &&
            lastLog.odometerKm > firstLog.odometerKm
        ) {
            lastLog.odometerKm - firstLog.odometerKm
        } else null
        val costPerKm = if (totalCost != null && distance != null && distance > 0.0) {
            totalCost / distance
        } else null

        // Build complete fuel cycles from the full history, not only the filtered period.
        // This preserves the previous full-tank marker when it predates the selected range.
        val fullTankIndices = chronologicalLogs.indices.filter { chronologicalLogs[it].fullTank }
        val measuredReadings = mutableListOf<FuelConsumptionReading>()
        fullTankIndices.zipWithNext().forEach { (startIndex, endIndex) ->
            val start = chronologicalLogs[startIndex]
            val end = chronologicalLogs[endIndex]
            val intervalKm = end.odometerKm - start.odometerKm
            if (intervalKm > 10.0 && end.timestampMs >= cutoff) {
                val refills = chronologicalLogs.subList(startIndex + 1, endIndex + 1)
                val intervalLiters = refills.sumOf { it.liters }
                if (intervalLiters > 0.0) {
                    measuredReadings += FuelConsumptionReading(
                        startTimestampMs = start.timestampMs,
                        endTimestampMs = end.timestampMs,
                        startOdometerKm = start.odometerKm,
                        endOdometerKm = end.odometerKm,
                        liters = intervalLiters,
                        consumptionLPer100Km = intervalLiters * 100.0 / intervalKm,
                        refillCount = refills.size,
                        isEstimated = false
                    )
                }
            }
        }

        val measuredDistance = measuredReadings.sumOf {
            it.endOdometerKm - it.startOdometerKm
        }
        val measuredLiters = measuredReadings.sumOf { it.liters }
        val measuredAverage = if (measuredDistance > 0.0) {
            measuredLiters * 100.0 / measuredDistance
        } else null

        // Estimate only across uninterrupted runs of partial entries. A full-tank
        // entry breaks the run; later partial-to-partial comparisons can still be useful
        // even when the oldest entry in the selected period was a full refill.
        val partialRuns = mutableListOf<List<FuelLogEntity>>()
        var currentPartialRun = mutableListOf<FuelLogEntity>()
        chronologicalLogs.forEach { log ->
            if (log.fullTank) {
                if (currentPartialRun.isNotEmpty()) partialRuns += currentPartialRun.toList()
                currentPartialRun = mutableListOf()
            } else {
                currentPartialRun += log
            }
        }
        if (currentPartialRun.isNotEmpty()) partialRuns += currentPartialRun.toList()

        val estimatedIntervals = partialRuns.mapNotNull(::estimateReading)
            .filter { it.startTimestampMs >= cutoff && it.endTimestampMs >= cutoff }
        val estimatedDistance = estimatedIntervals.sumOf {
            it.endOdometerKm - it.startOdometerKm
        }
        val estimatedLiters = estimatedIntervals.sumOf { it.liters }
        val estimatedAverage = if (estimatedDistance > 0.0) {
            (estimatedLiters * 100.0 / estimatedDistance).takeIf {
                it.isFinite() && it > 0.0
            }
        } else null

        val estimatedTrend = partialRuns.flatMap { run ->
            if (run.size == 2) {
                listOfNotNull(estimateReading(run))
            } else if (run.size >= 3) {
                run.windowed(size = 3, step = 1).mapNotNull(::estimateReading)
            } else {
                emptyList()
            }
        }.filter { it.endTimestampMs >= cutoff }

        val trend = (if (measuredReadings.isNotEmpty()) measuredReadings else estimatedTrend)
            .takeLast(8)
        val previousAverage = if (trend.size >= 3) {
            trend.dropLast(1).takeLast(3).map { it.consumptionLPer100Km }.average()
        } else null
        val latestReading = trend.lastOrNull()?.consumptionLPer100Km
        val increaseDetected = previousAverage != null && latestReading != null &&
            latestReading > previousAverage * 1.15 &&
            latestReading - previousAverage >= 0.8

        val preferredAverage = measuredAverage ?: estimatedAverage

        return FuelAnalyticsSummary(
            entryCount = periodLogs.size,
            totalLiters = totalLiters,
            totalCost = totalCost,
            averageConsumptionLPer100Km = preferredAverage,
            costPerKm = costPerKm,
            distanceKm = distance,
            measuredConsumptionLPer100Km = measuredAverage,
            estimatedConsumptionLPer100Km = estimatedAverage,
            consumptionTrend = trend,
            consumptionIsEstimated = measuredAverage == null && estimatedAverage != null,
            consumptionIncreaseDetected = increaseDetected,
            previousConsumptionAverageLPer100Km = previousAverage
        )
    }

    private fun estimateReading(logs: List<FuelLogEntity>): FuelConsumptionReading? {
        val first = logs.firstOrNull() ?: return null
        val last = logs.lastOrNull() ?: return null
        if (first.fullTank || last.fullTank) return null

        val distanceKm = last.odometerKm - first.odometerKm
        if (!distanceKm.isFinite() || distanceKm < 50.0) return null

        val liters = logs.drop(1).sumOf { it.liters }
        if (!liters.isFinite() || liters <= 0.0) return null

        return FuelConsumptionReading(
            startTimestampMs = first.timestampMs,
            endTimestampMs = last.timestampMs,
            startOdometerKm = first.odometerKm,
            endOdometerKm = last.odometerKm,
            liters = liters,
            consumptionLPer100Km = liters * 100.0 / distanceKm,
            refillCount = logs.size - 1,
            isEstimated = true
        )
    }
}
