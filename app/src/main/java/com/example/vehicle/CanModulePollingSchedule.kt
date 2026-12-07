package com.example.vehicle

/**
 * Monotonic, platform-independent schedule for read-only CAN module polling.
 * Each module has its own deadline so fast vehicle-state reads do not force expensive
 * TPMS/ambient queries to run at the same frequency.
 */
internal data class CanModulePollInterval(
    val moduleType: Int,
    val intervalMs: Long
)

internal class CanModulePollingSchedule(
    private val intervals: List<CanModulePollInterval>
) {
    init {
        require(intervals.isNotEmpty()) { "At least one CAN module interval is required" }
        require(intervals.all { it.intervalMs > 0L }) { "CAN poll intervals must be positive" }
        require(intervals.map { it.moduleType }.distinct().size == intervals.size) {
            "Each CAN module may have only one polling interval"
        }
    }

    private val nextPollAtMs = intervals.associate { it.moduleType to 0L }.toMutableMap()

    fun dueModules(nowMs: Long): List<Int> = intervals.mapNotNull { interval ->
        val nextPollAt = nextPollAtMs.getValue(interval.moduleType)
        if (nowMs < nextPollAt) {
            null
        } else {
            nextPollAtMs[interval.moduleType] = nowMs + interval.intervalMs
            interval.moduleType
        }
    }

    fun delayUntilNextPoll(nowMs: Long): Long {
        val nextDeadline = nextPollAtMs.values.minOrNull() ?: return 1_000L
        return (nextDeadline - nowMs).coerceAtLeast(1L)
    }
}
