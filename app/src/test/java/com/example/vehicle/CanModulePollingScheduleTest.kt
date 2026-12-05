package com.example.vehicle

import org.junit.Assert.assertEquals
import org.junit.Test

class CanModulePollingScheduleTest {

    private fun newSchedule() = CanModulePollingSchedule(
        intervals = listOf(
            CanModulePollInterval(moduleType = 3, intervalMs = 2_000L),
            CanModulePollInterval(moduleType = 1, intervalMs = 2_000L),
            CanModulePollInterval(moduleType = 2, intervalMs = 4_000L),
            CanModulePollInterval(moduleType = 4, intervalMs = 4_000L)
        )
    )

    @Test
    fun firstCycleReadsEveryModuleImmediately() {
        val schedule = newSchedule()

        assertEquals(listOf(3, 1, 2, 4), schedule.dueModules(0L))
        assertEquals(2_000L, schedule.delayUntilNextPoll(0L))
    }

    @Test
    fun carStatusAndCarSetArePolledMoreFrequentlyThanTpmsAndAmbientTemperature() {
        val schedule = newSchedule()

        schedule.dueModules(0L)
        assertEquals(emptyList<Int>(), schedule.dueModules(1_999L))
        assertEquals(listOf(3, 1), schedule.dueModules(2_000L))
        assertEquals(2_000L, schedule.delayUntilNextPoll(2_000L))
        assertEquals(listOf(3, 1, 2, 4), schedule.dueModules(4_000L))
        assertEquals(listOf(3, 1), schedule.dueModules(6_000L))
        assertEquals(listOf(3, 1, 2, 4), schedule.dueModules(8_000L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDuplicateModuleSchedules() {
        CanModulePollingSchedule(
            listOf(
                CanModulePollInterval(moduleType = 3, intervalMs = 2_000L),
                CanModulePollInterval(moduleType = 3, intervalMs = 3_000L)
            )
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveIntervals() {
        CanModulePollingSchedule(
            listOf(CanModulePollInterval(moduleType = 3, intervalMs = 0L))
        )
    }
}
