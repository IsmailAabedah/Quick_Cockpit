package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRevisionPolicyTest {

    @Test
    fun nextRevisionNeverResetsToZeroAcrossUpdatesAndDefaultsReset() {
        var sequence = 0L
        repeat(5) {
            sequence = nextSettingsWriteSequence(sequence)
            assertEquals((it + 1).toLong(), sequence)
        }

        // Reset is another committed settings snapshot and must advance the same sequence.
        sequence = nextSettingsWriteSequence(sequence)
        assertEquals(6L, sequence)
    }

    @Test
    fun staleSnapshotCannotReplaceNewerCachedSnapshot() {
        assertFalse(shouldPublishSettingsSnapshot(incomingSequence = 8L, cachedSequence = 9L))
        assertTrue(shouldPublishSettingsSnapshot(incomingSequence = 9L, cachedSequence = 9L))
        assertTrue(shouldPublishSettingsSnapshot(incomingSequence = 10L, cachedSequence = 9L))
    }
}
