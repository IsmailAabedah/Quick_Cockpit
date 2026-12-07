package com.example

import com.example.data.TpmsHistoryEntity
import com.example.data.TpmsHistoryPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TpmsHistoryPolicyTest {

    @Test
    fun firstReadingIsAlwaysRecorded() {
        assertTrue(TpmsHistoryPolicy.shouldRecord(null, sample(at = 1_000L)))
    }

    @Test
    fun repeatedReadingBeforeChangeGuardIsSkipped() {
        val last = sample(at = 1_000L, fl = 2.30)
        val next = sample(at = 1_000L + 60_000L, fl = 2.30)
        assertFalse(TpmsHistoryPolicy.shouldRecord(last, next))
    }

    @Test
    fun significantPressureChangeIsRecordedAfterGuardInterval() {
        val last = sample(at = 1_000L, fl = 2.30)
        val next = sample(at = 1_000L + TpmsHistoryPolicy.CHANGE_SAMPLE_INTERVAL_MS, fl = 2.20)
        assertTrue(TpmsHistoryPolicy.shouldRecord(last, next))
    }

    @Test
    fun smallPressureChangeDoesNotCreateExtraSample() {
        val last = sample(at = 1_000L, fl = 2.30)
        val next = sample(at = 1_000L + TpmsHistoryPolicy.CHANGE_SAMPLE_INTERVAL_MS, fl = 2.25)
        assertFalse(TpmsHistoryPolicy.shouldRecord(last, next))
    }

    @Test
    fun scheduledSampleIsRecordedAfterFifteenMinutes() {
        val last = sample(at = 1_000L, fl = 2.30)
        val next = sample(at = 1_000L + TpmsHistoryPolicy.MIN_SAMPLE_INTERVAL_MS, fl = 2.30)
        assertTrue(TpmsHistoryPolicy.shouldRecord(last, next))
    }

    @Test
    fun olderOrDuplicateTimestampIsRejected() {
        val last = sample(at = 10_000L)
        assertFalse(TpmsHistoryPolicy.shouldRecord(last, sample(at = 10_000L)))
        assertFalse(TpmsHistoryPolicy.shouldRecord(last, sample(at = 9_000L)))
    }

    private fun sample(at: Long, fl: Double? = 2.30) = TpmsHistoryEntity(
        recordedAtMs = at,
        odometerKm = null,
        flPressureBar = fl,
        frPressureBar = null,
        rlPressureBar = null,
        rrPressureBar = null,
        flTempC = null,
        frTempC = null,
        rlTempC = null,
        rrTempC = null
    )
}
