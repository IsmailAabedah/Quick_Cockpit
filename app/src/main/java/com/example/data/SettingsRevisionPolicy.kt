package com.example.data

/**
 * Returns the next monotonic revision for a committed settings snapshot.
 *
 * This policy is intentionally platform-independent so it can be covered by fast JVM tests.
 */
internal fun nextSettingsWriteSequence(
    currentSequence: Long,
    cachedSequence: Long = 0L
): Long = maxOf(currentSequence, cachedSequence) + 1L

/**
 * Older asynchronous publications must never replace a snapshot with a newer cached revision.
 */
internal fun shouldPublishSettingsSnapshot(
    incomingSequence: Long,
    cachedSequence: Long
): Boolean = incomingSequence >= cachedSequence
