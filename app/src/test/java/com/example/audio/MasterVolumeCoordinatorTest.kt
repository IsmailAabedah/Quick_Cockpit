package com.example.audio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MasterVolumeCoordinatorTest {

    @Test
    fun changedSliderValueUsesOnlyStreamMusicAndWaitsForFactoryMcuMirror() = runTest {
        val broker = MutableStateFlow<Int?>(7)
        val mcu = FakeMcu(initialVolume = 7)
        val stream = FakeStream(initialVolume = 7).apply {
            onSetVolume = { value ->
                mcu.volume = value
                broker.value = value
            }
        }
        val coordinator = coordinator(stream, mcu, broker)

        val result = async { coordinator.setMasterVolume(10) }
        runCurrent()
        advanceTimeBy(220L)
        runCurrent()

        assertTrue(result.await())
        assertEquals(10, stream.currentValue)
        assertEquals(listOf(10), stream.writes)
        assertEquals(10, mcu.volume)
        assertTrue("Changed stream path must not direct-write SYS_VOL", mcu.directWrites.isEmpty())
    }

    @Test
    fun alreadySynchronizedNoOpDoesNotIssueAnMcuWrite() = runTest {
        val broker = MutableStateFlow<Int?>(null)
        val mcu = FakeMcu(initialVolume = 10)
        val stream = FakeStream(initialVolume = 10)
        val coordinator = coordinator(stream, mcu, broker)

        assertTrue(coordinator.setMasterVolume(10))

        assertTrue(stream.writes.isEmpty())
        assertTrue(mcu.directWrites.isEmpty())
        assertEquals(1, mcu.readCount)
    }

    @Test
    fun requestAboveStreamMaximumFailsWithoutChangingEitherSide() = runTest {
        val broker = MutableStateFlow<Int?>(null)
        val mcu = FakeMcu(initialVolume = 7)
        val stream = FakeStream(initialVolume = 7, maximum = 12)
        val coordinator = coordinator(stream, mcu, broker)

        assertFalse(coordinator.setMasterVolume(25))

        assertTrue(stream.writes.isEmpty())
        assertTrue(mcu.directWrites.isEmpty())
        assertEquals(7, mcu.volume)
    }

    @Test
    fun unchangedStreamUsesConfirmedMcuReconciliationOnlyWhenValuesDiffer() = runTest {
        val broker = MutableStateFlow<Int?>(null)
        val mcu = FakeMcu(initialVolume = 8)
        val stream = FakeStream(initialVolume = 10)
        val coordinator = coordinator(stream, mcu, broker)

        assertTrue(coordinator.setMasterVolume(10))

        assertEquals(emptyList<Int>(), stream.writes)
        assertEquals(listOf(10), mcu.directWrites)
        assertEquals(10, mcu.volume)
    }

    @Test
    fun unchangedStreamDoesNotBlindlyWriteWhenMcuReadIsUnavailable() = runTest {
        val broker = MutableStateFlow<Int?>(null)
        val mcu = FakeMcu(initialVolume = null)
        val stream = FakeStream(initialVolume = 10)
        val coordinator = coordinator(stream, mcu, broker)

        assertFalse(coordinator.setMasterVolume(10))

        assertTrue(stream.writes.isEmpty())
        assertTrue(mcu.directWrites.isEmpty())
    }

    @Test
    fun failedFactoryMirrorIsNotHiddenByDirectMcuFallback() = runTest {
        val broker = MutableStateFlow<Int?>(7)
        val mcu = FakeMcu(initialVolume = 7)
        val stream = FakeStream(initialVolume = 7)
        val coordinator = coordinator(stream, mcu, broker)

        val result = async { coordinator.setMasterVolume(11) }
        runCurrent()
        advanceTimeBy(1_100L)
        runCurrent()

        assertFalse(result.await())
        assertEquals(11, stream.currentValue)
        assertEquals(7, mcu.volume)
        assertTrue(mcu.directWrites.isEmpty())
    }

    @Test
    fun platformRejectingStreamChangeDoesNotWriteMcuOrReportSuccess() = runTest {
        val broker = MutableStateFlow<Int?>(null)
        val mcu = FakeMcu(initialVolume = 7)
        val stream = FakeStream(initialVolume = 7).apply {
            setFailure = SecurityException("permission denied")
        }
        val diagnostics = mutableListOf<String>()
        val coordinator = MasterVolumeCoordinator(
            stream = stream,
            mcu = mcu,
            brokerVolume = broker,
            scope = backgroundScope,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            onDiagnostic = { _, message -> diagnostics += message }
        )

        val result = async { coordinator.setMasterVolume(12) }
        runCurrent()

        assertFalse(result.await())
        assertEquals(7, stream.currentValue)
        assertTrue(stream.writes.isEmpty())
        assertEquals(7, mcu.volume)
        assertTrue("A rejected stream change must not write MCU SYS_VOL directly", mcu.directWrites.isEmpty())
        assertTrue(diagnostics.any { it.contains("Unable to set STREAM_MUSIC master volume") })
    }

    @Test
    fun physicalVolumeBrokerEventDebouncesAndRefreshesMcuInsteadOfWritingBrokerValue() = runTest {
        val broker = MutableStateFlow<Int?>(null)
        val mcu = FakeMcu(initialVolume = 14)
        val stream = FakeStream(initialVolume = 14)
        val coordinator = coordinator(stream, mcu, broker)
        coordinator.start()
        runCurrent()

        broker.value = 15
        mcu.volume = 15
        runCurrent()
        advanceTimeBy(600L)
        runCurrent()

        assertEquals(15, mcu.volume)
        assertEquals(1, mcu.readCount)
        assertTrue(mcu.directWrites.isEmpty())
        assertTrue(stream.writes.isEmpty())
    }

    @Test
    fun restoringMcuVolumeAlignsStreamMusicBeforeTheNextHardwareKeyPress() = runTest {
        val broker = MutableStateFlow<Int?>(null)
        val mcu = FakeMcu(initialVolume = 6)
        val stream = FakeStream(initialVolume = 12).apply {
            onSetVolume = { value -> mcu.volume = value }
        }
        val coordinator = coordinator(stream, mcu, broker)

        val result = async { coordinator.synchronizeStreamWithMcu() }
        runCurrent()
        advanceTimeBy(220L)
        runCurrent()

        assertTrue(result.await())
        assertEquals(6, stream.currentValue)
        assertEquals(listOf(6), stream.writes)
        assertEquals(6, mcu.volume)
        assertTrue(mcu.directWrites.isEmpty())
    }

    @Test
    fun masterVolumeRequestsAreClampedToZeroThroughThirty() = runTest {
        val broker = MutableStateFlow<Int?>(null)
        val mcu = FakeMcu(initialVolume = 7)
        val stream = FakeStream(initialVolume = 7).apply {
            onSetVolume = { mcu.volume = it }
        }
        val coordinator = coordinator(stream, mcu, broker)

        val lower = async { coordinator.setMasterVolume(-4) }
        runCurrent()
        advanceTimeBy(220L)
        runCurrent()
        assertTrue(lower.await())
        assertEquals(0, stream.currentValue)

        val upper = async { coordinator.setMasterVolume(50) }
        runCurrent()
        advanceTimeBy(220L)
        runCurrent()
        assertTrue(upper.await())
        assertEquals(30, stream.currentValue)
        assertTrue(mcu.directWrites.isEmpty())
    }

    private fun TestScope.coordinator(
        stream: FakeStream,
        mcu: FakeMcu,
        broker: MutableStateFlow<Int?>
    ) = MasterVolumeCoordinator(
        stream = stream,
        mcu = mcu,
        brokerVolume = broker,
        scope = backgroundScope,
        ioDispatcher = StandardTestDispatcher(testScheduler)
    )

    private class FakeStream(
        initialVolume: Int,
        var maximum: Int = 30
    ) : MasterVolumeStream {
        var currentValue: Int = initialVolume
        val writes = mutableListOf<Int>()
        var onSetVolume: ((Int) -> Unit)? = null
        var setFailure: Exception? = null

        override fun currentVolume(): Int = currentValue
        override fun maximumVolume(): Int = maximum
        override fun setVolume(value: Int) {
            setFailure?.let { throw it }
            writes += value
            currentValue = value
            onSetVolume?.invoke(value)
        }
    }

    private class FakeMcu(
        initialVolume: Int?
    ) : MasterVolumeMcuPort {
        var volume: Int? = initialVolume
        val directWrites = mutableListOf<Int>()
        var readCount = 0

        override fun readMasterVolume(): Int? {
            readCount++
            return volume
        }

        override suspend fun writeMasterVolumeConfirmed(value: Int): Boolean {
            directWrites += value
            volume = value
            return true
        }
    }
}
