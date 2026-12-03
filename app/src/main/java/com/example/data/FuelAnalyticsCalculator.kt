package com.example.data

data class FuelAnalyticsSummary(
    val entryCount: Int,
    val totalLiters: Double,
    val totalCost: Double?,
    val averageConsumptionLPer100Km: Double?,
    val costPerKm: Double?,
    val distanceKm: Double?
)

object FuelAnalyticsCalculator {
    /**
     * Uses full-tank to full-tank intervals for consumption, and logged refill costs
     * for spending. Cost/km is only shown when there is a measurable odometer span.
     */
    fun summarize(
        logs: List<FuelLogEntity>,
        periodDays: Int?,
        nowMs: Long = System.currentTimeMillis()
    ): FuelAnalyticsSummary {
        val cutoff = periodDays?.let { nowMs - it.coerceAtLeast(1) * 24L * 60L * 60L * 1_000L } ?: Long.MIN_VALUE
        val periodLogs = logs.filter { it.timestampMs >= cutoff }
        val totalLiters = periodLogs.sumOf { it.liters.coerceAtLeast(0.0) }
        val totalCost = periodLogs
            .takeIf { entries -> entries.isNotEmpty() && entries.all { entry -> entry.cost?.let { it.isFinite() && it >= 0.0 } == true } }
            ?.sumOf { it.cost!! }

        val byOdometer = periodLogs.sortedBy { it.odometerKm }
        val firstOdo = byOdometer.firstOrNull()?.odometerKm
        val lastOdo = byOdometer.lastOrNull()?.odometerKm
        val distance = if (firstOdo != null && lastOdo != null && lastOdo > firstOdo) {
            lastOdo - firstOdo
        } else null
        val costPerKm = if (totalCost != null && distance != null && distance > 0.0) {
            totalCost / distance
        } else null

        val fullTanks = periodLogs.filter { it.fullTank }.sortedBy { it.odometerKm }
        var measuredDistance = 0.0
        var measuredLiters = 0.0
        fullTanks.zipWithNext().forEach { (previous, current) ->
            val intervalKm = current.odometerKm - previous.odometerKm
            val intervalLiters = periodLogs
                .filter { it.odometerKm > previous.odometerKm && it.odometerKm <= current.odometerKm }
                .sumOf { it.liters.coerceAtLeast(0.0) }
            if (intervalKm > 10.0 && intervalLiters > 0.0) {
                measuredDistance += intervalKm
                measuredLiters += intervalLiters
            }
        }
        val averageConsumption = if (measuredDistance > 0.0) {
            measuredLiters * 100.0 / measuredDistance
        } else null

        return FuelAnalyticsSummary(
            entryCount = periodLogs.size,
            totalLiters = totalLiters,
            totalCost = totalCost,
            averageConsumptionLPer100Km = averageConsumption,
            costPerKm = costPerKm,
            distanceKm = distance
        )
    }
}
