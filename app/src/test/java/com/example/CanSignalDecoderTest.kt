package com.example

import com.example.model.DoorOpenState
import com.example.model.GearPosition
import com.example.model.PowerMode
import com.example.vehicle.CanSignalDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanSignalDecoderTest {

    private fun makeFrame(vararg dataBytes: Int): ByteArray {
        val bytes = ByteArray(3 + 8)
        // 3 header bytes
        bytes[0] = 0x00
        bytes[1] = 0x00
        bytes[2] = 0x00
        for (i in dataBytes.indices) {
            if (i < 8) bytes[3 + i] = dataBytes[i].toByte()
        }
        return bytes
    }

    @Test
    fun `extractIntelBits handles multi-bit fields within a byte`() {
        val frame = makeFrame(0, 0b00110000, 0, 0, 0, 0, 0, 0) // byte1 bits 2..5 = 12 (D)
        val rawGear = CanSignalDecoder.extractIntelBits(frame, 1, 2, 4)
        assertEquals(12, rawGear)
    }

    @Test
    fun `decodeOdometer32Km decodes little endian 32-bit meters to km`() {
        // 5E D0 15 02 = 0x0215D05E = 34,984,030 meters = 34984.03 km
        val frame = makeFrame(0x5E, 0xD0, 0x15, 0x02, 0, 0, 0, 0)
        val km = CanSignalDecoder.decodeOdometer32Km(frame)!!
        assertEquals(34984.03, km, 0.001)
    }

    @Test
    fun `decodeGear maps P R N D S S1-S6 and unknown`() {
        assertEquals(GearPosition.P to null, CanSignalDecoder.decodeGear(9))
        assertEquals(GearPosition.R to null, CanSignalDecoder.decodeGear(10))
        assertEquals(GearPosition.N to null, CanSignalDecoder.decodeGear(11))
        assertEquals(GearPosition.D to null, CanSignalDecoder.decodeGear(12))
        assertEquals(GearPosition.S to null, CanSignalDecoder.decodeGear(13))
        for (step in 1..6) {
            assertEquals(GearPosition.S to step, CanSignalDecoder.decodeGear(step))
        }
        assertEquals(GearPosition.UNKNOWN to null, CanSignalDecoder.decodeGear(0))
        assertEquals(GearPosition.UNKNOWN to null, CanSignalDecoder.decodeGear(15))
    }

    @Test
    fun `decodeFrame564 handles inverted 0-open door and trunk bits plus brake handbrake lock`() {
        // Byte1: bit0=0(FL open), bit1=1(FR closed), bit2=1(RL closed), bit3=0(RR open), bit4=0(trunk open) => 0b00000110 = 0x06
        // Byte4: bit1=1(brake), bit2=1(handbrake), bit3=1(reverse) => 0b00001110 = 0x0E
        // Byte5: bit4=1(FLH locked) => 0x10
        val frame = makeFrame(0, 0x06, 0, 0, 0x0E, 0x10, 0, 0)
        val d = CanSignalDecoder.decodeFrame564(frame)
        assertEquals(DoorOpenState.OPEN, d.doorFl)
        assertEquals(DoorOpenState.CLOSED, d.doorFr)
        assertEquals(DoorOpenState.CLOSED, d.doorRl)
        assertEquals(DoorOpenState.OPEN, d.doorRr)
        assertEquals(DoorOpenState.OPEN, d.trunk)
        assertTrue(d.brakePedalPressed)
        assertTrue(d.handbrakeEngaged)
        assertTrue(d.reverseSwitch)
        assertTrue(d.flhActuatorLocked)
    }

    @Test
    fun `decodeFrame577 parses power distribution and anti-theft`() {
        // Byte0 bits0..1 = 2 (IGNITION_ON)
        // Byte4 bits2..3 = 1 (antiTheftIndication = 1) -> 0x04
        val frame = makeFrame(2, 0, 0, 0, 0x04, 0, 0, 0)
        val d = CanSignalDecoder.decodeFrame577(frame)
        assertEquals(PowerMode.IGNITION_ON, d.powerMode)
        assertEquals(1, d.antiTheftIndication)
    }

    @Test
    fun `decodeFrame963 parses lights and start-stop green LED`() {
        // Byte0: leftIndicator(0b01), position(0b01 shl 4), lowBeam(0b01 shl 6) => 0b01010001 = 0x51
        // Byte1: startStopGreenLed(bit6=1) => 0x40
        val frame = makeFrame(0x51, 0x40, 0, 0, 0, 0, 0, 0)
        val d = CanSignalDecoder.decodeFrame963(frame)
        assertTrue(d.leftIndicator)
        assertFalse(d.rightIndicator)
        assertTrue(d.positionLamp)
        assertTrue(d.lowBeam)
        assertEquals(1, d.startStopGreenLed)
    }

    @Test
    fun `TPMS formula and localization readiness gating`() {
        assertEquals(2.30, CanSignalDecoder.decodeTpmsPressureBar(94), 0.001)
        assertEquals(1.96, CanSignalDecoder.decodeTpmsPressureBar(69), 0.001)
        assertEquals(25, CanSignalDecoder.decodeTpmsTempC(65))

        val frame1042 = makeFrame(94, 69, 94, 94, 65, 65, 65, 65)
        // sysConfig=1 (byte5 bit0..1 = 1), FL & FR localized (byte4 bits0..1=1, bits2..3=1 => 0x05), RL/RR unlocalized
        val frame1043 = makeFrame(0, 0, 0, 0, 0x05, 0x01, 0, 0)
        val tpms = CanSignalDecoder.decodeTpms(frame1042, frame1043, 1000L)
        assertTrue(tpms.systemConfigured)
        assertTrue(tpms.fl.isReady)
        assertEquals(2.30, tpms.fl.pressureBar!!, 0.001)
        assertTrue(tpms.fr.isReady)
        assertEquals(1.96, tpms.fr.pressureBar!!, 0.001)
        assertFalse(tpms.rl.isReady)
        assertNull(tpms.rl.pressureBar)
    }

    @Test
    fun `ambient temperature formula and unavailable threshold`() {
        assertEquals(20.0, CanSignalDecoder.decodeAmbientTempC(120)!!, 0.01)
        assertNull(CanSignalDecoder.decodeAmbientTempC(254))
        assertNull(CanSignalDecoder.decodeAmbientTempC(255))
    }

    @Test
    fun `signal dictionary contains all 159 signals`() {
        assertEquals(159, CanSignalDecoder.ALL_SIGNAL_DEFINITIONS.size)
    }
}
