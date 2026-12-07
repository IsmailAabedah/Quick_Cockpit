package com.example.vehicle

import android.os.Parcel
import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.GearPosition
import com.example.model.PepsCandidateSnapshot
import com.example.model.PowerMode
import com.example.model.SignalStatus
import com.example.model.TpmsState
import com.example.model.TpmsWheelState
import com.example.model.WheelPosition
import kotlin.math.ceil

/**
 * Pure, testable CAN frame and signal decoder for ZhongHong CanService (Saipa Quick Automatic Full Plus).
 * Follows Intel/little-endian bit numbering with 3 header bytes + 8 data bytes per frame.
 */
object CanSignalDecoder {

    const val FRAME_HEADER_BYTES = 3

    data class CanSignalDef(
        val frameId: Int,
        val name: String,
        val byteIndex: Int,
        val startBit: Int,
        val length: Int
    )

    data class DecodedFrame564(
        val lhIndicatorSwitch: Int,
        val rhIndicatorSwitch: Int,
        val startSwitchStatus: Int,
        val acSwitchOn: Boolean,
        val doorFl: DoorOpenState,
        val doorFr: DoorOpenState,
        val doorRl: DoorOpenState,
        val doorRr: DoorOpenState,
        val trunk: DoorOpenState,
        val brakePedalPressed: Boolean,
        val handbrakeEngaged: Boolean,
        val reverseSwitch: Boolean,
        val flhActuatorLocked: Boolean,
        val hazardSwitch: Boolean,
        val driverSeatbeltSwitchRaw: Int = 0,
        val positionLampSwitch: Boolean = false,
        val lowBeamSwitch: Boolean = false,
        val highBeamSwitch: Boolean = false,
        val frontFogSwitch: Boolean = false,
        val rearFogSwitch: Boolean = false
    )

    data class DecodedFrame722(
        val driverSeatbeltRecognition: Int,
        val passengerSeatbeltRecognition: Int,
        val airbagLiveCounter: Int,
        val airbagErrorFlag: Boolean
    )

    data class DecodedFrame577(
        val powerDistributionStatus: Int,
        val powerMode: PowerMode,
        val pkeRkeUnlock: Int,
        val pkeRkeLock: Int,
        val pkeRkeLuggageUnlock: Int,
        val keyInCarAlarmSignal: Int,
        val keyBatteryStatus: Int,
        val keyPositionStatus: Int,
        val antiTheftIndication: Int,
        val igSwitchSteerlockStatus: Int,
        val pepsIcmAlarm: Int,
        val pepsIcmInd: Int,
        val accRelay: Boolean,
        val ig1Relay: Boolean,
        val ig2Relay: Boolean,
        val startRelay: Boolean
    )

    data class DecodedFrame963(
        val leftIndicator: Boolean,
        val rightIndicator: Boolean,
        val positionLamp: Boolean,
        val lowBeam: Boolean,
        val highBeam: Boolean,
        val frontFog: Boolean,
        val rearFog: Boolean,
        val daylight: Boolean,
        val roofLamp: Boolean,
        val brakeLamp: Boolean,
        val reversingLamp: Boolean,
        val screenHeaterRelay: Boolean,
        val doorLockOutputPulse: Int,
        val hazardLedOutput: Boolean,
        val childLockLedOutput: Boolean,
        val startStopGreenLed: Int
    )

    data class DecodedFrame1218(
        val gear: GearPosition,
        val sportStep: Int?,
        val winterMode: Boolean,
        val transmissionWarningLamp: Boolean,
        val obdWarningFlag: Boolean,
        val clutchTempWarning: Boolean,
        val transTempWarning: Boolean,
        val overallRatio: Int,
        val vehicleSpeedKmh: Int
    )

    /**
     * Extracts up to 31 bits using Intel/little-endian convention.
     * Absolute array bit position = (headerOffset + dataByteIndex) * 8 + startBit + bitOffset.
     */
    fun extractIntelBits(
        frameBytes: ByteArray,
        dataByteIndex: Int,
        startBit: Int,
        length: Int,
        headerOffset: Int = FRAME_HEADER_BYTES
    ): Int {
        if (length <= 0 || length > 31 || dataByteIndex < 0 || startBit < 0) return 0
        var result = 0
        for (bitOffset in 0 until length) {
            val absBit = (headerOffset + dataByteIndex) * 8 + startBit + bitOffset
            val bytePos = absBit / 8
            val bitInByte = absBit % 8
            if (bytePos >= frameBytes.size) break
            val bit = (frameBytes[bytePos].toInt() ushr bitInByte) and 1
            result = result or (bit shl bitOffset)
        }
        return result
    }

    /**
     * Verified 32-bit odometer decode (1 count = 1 metre), converted to km.
     */
    fun decodeOdometer32Km(
        frameBytes: ByteArray,
        headerOffset: Int = FRAME_HEADER_BYTES
    ): Double? {
        if (frameBytes.size < headerOffset + 4) return null
        val b0 = frameBytes[headerOffset].toLong() and 0xFFL
        val b1 = frameBytes[headerOffset + 1].toLong() and 0xFFL
        val b2 = frameBytes[headerOffset + 2].toLong() and 0xFFL
        val b3 = frameBytes[headerOffset + 3].toLong() and 0xFFL
        val meters = b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
        return meters / 1000.0
    }

    /**
     * Gear mapping (frame 1218 byte 1 bit 2 len 4):
     * 9=P, 10=R, 11=N, 12=D, 13=S (entry), 1..6=S1..S6 stepped ratios.
     */
    fun decodeGear(raw: Int): Pair<GearPosition, Int?> = when (raw) {
        9 -> GearPosition.P to null
        10 -> GearPosition.R to null
        11 -> GearPosition.N to null
        12 -> GearPosition.D to null
        13 -> GearPosition.S to null
        in 1..6 -> GearPosition.S to raw
        else -> GearPosition.UNKNOWN to null
    }

    fun decodePowerMode(raw: Int): PowerMode = when (raw) {
        0 -> PowerMode.OFF
        1 -> PowerMode.ACC
        2 -> PowerMode.IGNITION_ON
        3 -> PowerMode.CRANKING
        else -> PowerMode.UNKNOWN
    }

    /**
     * TPMS pressure: ceil(raw * 1.378 + 100) / 100.0 (bar)
     */
    fun decodeTpmsPressureBar(raw: Int): Double {
        return ceil(raw * 1.378 + 100.0) / 100.0
    }

    /**
     * TPMS temperature: raw - 40 (Celsius)
     */
    fun decodeTpmsTempC(raw: Int): Int = raw - 40

    /**
     * Ambient temperature (frame 695 byte 0): raw * 0.5 - 40, >= 254 unavailable.
     */
    fun decodeAmbientTempC(raw: Int): Double? {
        if (raw >= 254 || raw < 0) return null
        return raw * 0.5 - 40.0
    }

    fun decodeFrame564(bytes: ByteArray): DecodedFrame564 {
        fun doorState(bitVal: Int): DoorOpenState =
            if (bitVal == 0) DoorOpenState.OPEN else DoorOpenState.CLOSED

        return DecodedFrame564(
            lhIndicatorSwitch = extractIntelBits(bytes, 0, 0, 1),
            rhIndicatorSwitch = extractIntelBits(bytes, 0, 1, 1),
            startSwitchStatus = extractIntelBits(bytes, 3, 0, 2),
            acSwitchOn = extractIntelBits(bytes, 3, 2, 1) == 1,
            doorFl = doorState(extractIntelBits(bytes, 1, 0, 1)),
            doorFr = doorState(extractIntelBits(bytes, 1, 1, 1)),
            doorRl = doorState(extractIntelBits(bytes, 1, 2, 1)),
            doorRr = doorState(extractIntelBits(bytes, 1, 3, 1)),
            trunk = doorState(extractIntelBits(bytes, 1, 4, 1)),
            brakePedalPressed = extractIntelBits(bytes, 4, 1, 1) == 1,
            handbrakeEngaged = extractIntelBits(bytes, 4, 2, 1) == 1,
            reverseSwitch = extractIntelBits(bytes, 4, 3, 1) == 1,
            flhActuatorLocked = extractIntelBits(bytes, 5, 4, 1) == 0,
            hazardSwitch = extractIntelBits(bytes, 7, 0, 1) == 1,
            driverSeatbeltSwitchRaw = extractIntelBits(bytes, 4, 4, 1),
            positionLampSwitch = extractIntelBits(bytes, 0, 2, 1) == 1,
            lowBeamSwitch = extractIntelBits(bytes, 0, 3, 1) == 1,
            highBeamSwitch = extractIntelBits(bytes, 0, 4, 1) == 1,
            frontFogSwitch = extractIntelBits(bytes, 0, 5, 1) == 1,
            rearFogSwitch = extractIntelBits(bytes, 0, 6, 1) == 1
        )
    }

    fun decodeFrame722(bytes: ByteArray): DecodedFrame722 {
        return DecodedFrame722(
            driverSeatbeltRecognition = extractIntelBits(bytes, 2, 0, 2),
            passengerSeatbeltRecognition = extractIntelBits(bytes, 2, 2, 2),
            airbagLiveCounter = extractIntelBits(bytes, 4, 4, 4),
            airbagErrorFlag = extractIntelBits(bytes, 5, 1, 1) == 1
        )
    }

    fun decodeFrame577(bytes: ByteArray): DecodedFrame577 {
        val powerDist = extractIntelBits(bytes, 0, 0, 2)
        return DecodedFrame577(
            powerDistributionStatus = powerDist,
            powerMode = decodePowerMode(powerDist),
            pkeRkeUnlock = extractIntelBits(bytes, 0, 2, 2),
            pkeRkeLock = extractIntelBits(bytes, 0, 4, 2),
            pkeRkeLuggageUnlock = extractIntelBits(bytes, 0, 6, 2),
            keyInCarAlarmSignal = extractIntelBits(bytes, 1, 5, 1),
            keyBatteryStatus = extractIntelBits(bytes, 1, 6, 1),
            keyPositionStatus = extractIntelBits(bytes, 2, 4, 3),
            antiTheftIndication = extractIntelBits(bytes, 4, 2, 2),
            igSwitchSteerlockStatus = extractIntelBits(bytes, 4, 6, 2),
            pepsIcmAlarm = extractIntelBits(bytes, 6, 0, 4),
            pepsIcmInd = extractIntelBits(bytes, 6, 4, 4),
            accRelay = extractIntelBits(bytes, 7, 0, 1) == 1,
            ig1Relay = extractIntelBits(bytes, 7, 1, 1) == 1,
            ig2Relay = extractIntelBits(bytes, 7, 2, 1) == 1,
            startRelay = extractIntelBits(bytes, 7, 3, 1) == 1
        )
    }

    fun decodeFrame963(bytes: ByteArray): DecodedFrame963 {
        return DecodedFrame963(
            leftIndicator = extractIntelBits(bytes, 0, 0, 2) == 1,
            rightIndicator = extractIntelBits(bytes, 0, 2, 2) == 1,
            positionLamp = extractIntelBits(bytes, 0, 4, 2) == 1,
            lowBeam = extractIntelBits(bytes, 0, 6, 2) == 1,
            highBeam = extractIntelBits(bytes, 1, 0, 2) == 1,
            frontFog = extractIntelBits(bytes, 1, 2, 2) == 1,
            rearFog = extractIntelBits(bytes, 1, 4, 2) == 1,
            daylight = extractIntelBits(bytes, 1, 6, 2) == 1,
            roofLamp = extractIntelBits(bytes, 2, 0, 2) == 1,
            brakeLamp = extractIntelBits(bytes, 2, 2, 2) == 1,
            reversingLamp = extractIntelBits(bytes, 2, 4, 2) == 1,
            screenHeaterRelay = extractIntelBits(bytes, 5, 2, 2) == 1,
            doorLockOutputPulse = extractIntelBits(bytes, 6, 0, 2),
            hazardLedOutput = extractIntelBits(bytes, 7, 1, 1) == 1,
            childLockLedOutput = extractIntelBits(bytes, 7, 3, 1) == 1,
            startStopGreenLed = extractIntelBits(bytes, 1, 6, 1) // Frame 963 byte1 bit6 len1 per Appendix B
        )
    }

    fun decodeFrame1218(bytes: ByteArray): DecodedFrame1218 {
        val rawGear = extractIntelBits(bytes, 1, 2, 4)
        val (gear, step) = decodeGear(rawGear)
        return DecodedFrame1218(
            gear = gear,
            sportStep = step,
            winterMode = extractIntelBits(bytes, 1, 6, 1) == 1,
            transmissionWarningLamp = extractIntelBits(bytes, 2, 0, 1) == 1,
            obdWarningFlag = extractIntelBits(bytes, 2, 1, 1) == 1,
            clutchTempWarning = extractIntelBits(bytes, 2, 2, 1) == 1,
            transTempWarning = extractIntelBits(bytes, 2, 3, 1) == 1,
            overallRatio = extractIntelBits(bytes, 3, 0, 16),
            vehicleSpeedKmh = extractIntelBits(bytes, 5, 0, 8)
        )
    }

    fun decodeTpms(frame1042: ByteArray?, frame1043: ByteArray?, timestampMs: Long): TpmsState {
        if (frame1042 == null || frame1043 == null) {
            return TpmsState(status = SignalStatus.UNAVAILABLE)
        }
        val sysConfig = extractIntelBits(frame1043, 5, 0, 2) == 1

        fun wheel(
            pos: WheelPosition,
            pressureByte: Int,
            tempByte: Int,
            statusByte: Int,
            locBit: Int,
            batBit: Int
        ): TpmsWheelState {
            val rawP = extractIntelBits(frame1042, pressureByte, 0, 8)
            val rawT = extractIntelBits(frame1042, tempByte, 0, 8)
            val pStatus = extractIntelBits(frame1043, statusByte, 0, 3)
            val tStatus = extractIntelBits(frame1043, statusByte, 3, 3)
            val tpmsError = extractIntelBits(frame1043, statusByte, 6, 1) == 1
            val airLeak = extractIntelBits(frame1043, statusByte, 7, 1) == 1
            val localized = extractIntelBits(frame1043, 4, locBit, 2) == 1
            val lowBat = extractIntelBits(frame1043, 5, batBit, 1) == 1
            val validRawPressure = rawP in 1..254
            val validRawTemp = rawT in 0..254
            val ready = sysConfig && localized && !tpmsError && validRawPressure

            return TpmsWheelState(
                position = pos,
                pressureBar = if (ready) decodeTpmsPressureBar(rawP) else null,
                temperatureC = if (ready && validRawTemp) decodeTpmsTempC(rawT) else null,
                pressureStatus = pStatus,
                tempStatus = tStatus,
                sensorError = tpmsError,
                airLeakError = airLeak,
                lowBattery = lowBat,
                selfLocalized = localized,
                systemConfigured = sysConfig,
                isReady = ready,
                isCached = false,
                status = SignalStatus.LIVE,
                updatedAtMs = timestampMs
            )
        }

        return TpmsState(
            systemConfigured = sysConfig,
            fl = wheel(WheelPosition.FL, 0, 4, 0, 0, 2),
            fr = wheel(WheelPosition.FR, 1, 5, 1, 2, 3),
            rl = wheel(WheelPosition.RL, 2, 6, 2, 4, 4),
            rr = wheel(WheelPosition.RR, 3, 7, 3, 6, 5),
            updatedAtMs = timestampMs,
            status = SignalStatus.LIVE
        )
    }

    /**
     * Parses ZhongHong ElementData Parcel after reply.readException().
     * Layout: int hasValue; if nonzero: int size; for each: int frameId, byte len, byte[len].
     */
    fun parseElementDataParcel(reply: Parcel): Map<Int, ByteArray> {
        val hasValue = reply.readInt()
        if (hasValue == 0) return emptyMap()
        val count = reply.readInt().coerceIn(0, 128)
        val result = LinkedHashMap<Int, ByteArray>(count)
        for (i in 0 until count) {
            val frameId = reply.readInt()
            val len = reply.readByte().toInt() and 0xFF
            val data = if (len > 0) {
                ByteArray(len).also { reply.readByteArray(it) }
            } else {
                ByteArray(0)
            }
            result[frameId] = data
        }
        return result
    }

    /**
     * Complete 159-signal dictionary from Appendix B for diagnostic inspection.
     */
    val ALL_SIGNAL_DEFINITIONS: List<CanSignalDef> by lazy {
        listOf(
            // Frame 564
            CanSignalDef(564, "LH_Indicator_Switch_Status", 0, 0, 1),
            CanSignalDef(564, "RH_Indicator_Switch_Status", 0, 1, 1),
            CanSignalDef(564, "Position_Lamp_Switch_Status", 0, 2, 1),
            CanSignalDef(564, "Low_Beam_Switch_Status", 0, 3, 1),
            CanSignalDef(564, "High_Beam_Lamp_Switch_Status", 0, 4, 1),
            CanSignalDef(564, "Front_Fog_Lamp_Switch_Status", 0, 5, 1),
            CanSignalDef(564, "Rear_Fog_Lamp_Switch_Status", 0, 6, 1),
            CanSignalDef(564, "Horn_Switch_Status", 0, 7, 1),
            CanSignalDef(564, "Front_LH_Door_Switch_Status", 1, 0, 1),
            CanSignalDef(564, "Front_RH_Door_Switch_Status", 1, 1, 1),
            CanSignalDef(564, "Rear_LH_Door_Switch_Status", 1, 2, 1),
            CanSignalDef(564, "Rear_RH_Door_Switch_Status", 1, 3, 1),
            CanSignalDef(564, "Trunk_Lid_Switch_Status", 1, 4, 1),
            CanSignalDef(564, "Bonnet_Switch_Status", 1, 5, 1),
            CanSignalDef(564, "Wash_Pump_Switch_Status", 2, 0, 1),
            CanSignalDef(564, "Wiper_INT_Switch_Status", 2, 1, 1),
            CanSignalDef(564, "Wiper_Low_Speed_Switch_Status", 2, 2, 1),
            CanSignalDef(564, "Wiper_High_Speed_Switch_Status", 2, 3, 1),
            CanSignalDef(564, "Wiper_Auto_Switch_Status", 2, 4, 1),
            CanSignalDef(564, "Rear_Wiper_Switch_Status", 2, 5, 1),
            CanSignalDef(564, "Rear_Wash_Pump_Switch_Status", 2, 6, 1),
            CanSignalDef(564, "Front_Wiper_Return_Switch_Status", 2, 7, 1),
            CanSignalDef(564, "Start_Switch_Status", 3, 0, 2),
            CanSignalDef(564, "AC_Switch_Status", 3, 2, 1),
            CanSignalDef(564, "Screen_Heater_Switch_Status", 4, 0, 1),
            CanSignalDef(564, "Brake_Pedal_Switch_Status", 4, 1, 1),
            CanSignalDef(564, "Hand_Brake_Switch_Status", 4, 2, 1),
            CanSignalDef(564, "Reverse_Gear_Switch_Status", 4, 3, 1),
            CanSignalDef(564, "Driver_Seat_Belt_Switch_Status", 4, 4, 1),
            CanSignalDef(564, "Passanger_Seat_Belt_Switch_Status", 4, 5, 1),
            CanSignalDef(564, "Passanger_Load_Cell_Switch_Status", 4, 6, 1),
            CanSignalDef(564, "Remote_Status", 5, 0, 2),
            CanSignalDef(564, "Global_Lock_Unlock_Status", 5, 2, 2),
            CanSignalDef(564, "FLH_Actuator_Switch_Status", 5, 4, 1),
            CanSignalDef(564, "FRH_Actuator_Switch_Status", 5, 5, 1),
            CanSignalDef(564, "Master_Lock_Switch_Status", 5, 6, 1),
            CanSignalDef(564, "Anti_theft_Status", 5, 7, 1),
            CanSignalDef(564, "LH_Window_Switch_Status", 6, 0, 2),
            CanSignalDef(564, "RH_Window_Switch_Status", 6, 2, 2),
            CanSignalDef(564, "Hazard_Switch_Status", 7, 0, 1),
            CanSignalDef(564, "Trunk_Lid_Command_Switch_Status", 7, 1, 1),
            CanSignalDef(564, "Indicator_Lamps_Command", 7, 2, 2),
            CanSignalDef(564, "Shock_Sensor_Command", 7, 4, 1),
            CanSignalDef(564, "Resons_For_Lock_change_status", 7, 5, 2),
            // Frame 577
            CanSignalDef(577, "PowerDistributionStatus", 0, 0, 2),
            CanSignalDef(577, "PKE_RKE_UnlockSignal", 0, 2, 2),
            CanSignalDef(577, "PKE_RKE_LockSignal", 0, 4, 2),
            CanSignalDef(577, "PKE_RKE_LuggageUnlockSignal", 0, 6, 2),
            CanSignalDef(577, "BrakePedalStatus", 1, 0, 2),
            CanSignalDef(577, "RemoteWindowUpSignal", 1, 2, 1),
            CanSignalDef(577, "RemoteWindowDownSignal", 1, 3, 1),
            CanSignalDef(577, "SearchCarSignal", 1, 4, 1),
            CanSignalDef(577, "KeyInCarAlarmSignal", 1, 5, 1),
            CanSignalDef(577, "KeyBatteryStatus", 1, 6, 1),
            CanSignalDef(577, "RemoteAlarmCommand", 2, 0, 4),
            CanSignalDef(577, "KeyPositionStatus", 2, 4, 3),
            CanSignalDef(577, "Key_Position_Light_Command", 3, 0, 3),
            CanSignalDef(577, "UnlockModeTransitionSignal", 3, 3, 1),
            CanSignalDef(577, "UnallowStartupSignal", 3, 4, 4),
            CanSignalDef(577, "PERequestButtonSignal", 4, 0, 2),
            CanSignalDef(577, "Anti_theft_status_indication", 4, 2, 2),
            CanSignalDef(577, "PEPS_Fail_Status", 4, 4, 1),
            CanSignalDef(577, "PEPS_Anti_theft_Command", 4, 5, 1),
            CanSignalDef(577, "IGSwitchSteerlockStatus", 4, 6, 2),
            CanSignalDef(577, "IGSwitchSteerlockFaultBit", 5, 0, 1),
            CanSignalDef(577, "ESCLLock_UnlockFailIndication", 5, 1, 2),
            CanSignalDef(577, "PEPS_AlarmStatus", 5, 3, 2),
            CanSignalDef(577, "PEPS_ICMAlarm", 6, 0, 4),
            CanSignalDef(577, "PEPS_ICMInd", 6, 4, 4),
            CanSignalDef(577, "ACCRelaySt", 7, 0, 1),
            CanSignalDef(577, "IG1RelaySt", 7, 1, 1),
            CanSignalDef(577, "IG2RelaySt", 7, 2, 1),
            CanSignalDef(577, "StartRelaySt", 7, 3, 1),
            // Frame 963
            CanSignalDef(963, "Left_Indicator_Lamp_Status", 0, 0, 2),
            CanSignalDef(963, "Right_Indicator_Lamp_Status", 0, 2, 2),
            CanSignalDef(963, "Position_Lamp_Status", 0, 4, 2),
            CanSignalDef(963, "Low_Beam_Status", 0, 6, 2),
            CanSignalDef(963, "High_Beam_Status", 1, 0, 2),
            CanSignalDef(963, "Front_Fog_Lamp_Status", 1, 2, 2),
            CanSignalDef(963, "Rear_Fog_Lamp_Status", 1, 4, 2),
            CanSignalDef(963, "Daylight_Status", 1, 6, 2),
            CanSignalDef(963, "Roof_Lamp_Status", 2, 0, 2),
            CanSignalDef(963, "Brake_Lamp_Status", 2, 2, 2),
            CanSignalDef(963, "Reversing_Lamp_Status", 2, 4, 2),
            CanSignalDef(963, "Left_Corner_Lamp_Status", 2, 6, 2),
            CanSignalDef(963, "Right_Corner_Lamp_Status", 3, 0, 2),
            CanSignalDef(963, "Vehicle_Type", 3, 2, 4),
            CanSignalDef(963, "Front_Wiper_Output_Status", 4, 0, 3),
            CanSignalDef(963, "Rear_Wiper_Output_Status", 4, 3, 2),
            CanSignalDef(963, "Wash_Output_Status", 4, 5, 2),
            CanSignalDef(963, "Horn_Relay__Status", 5, 0, 2),
            CanSignalDef(963, "Screen_Heater_Relay__Status", 5, 2, 2),
            CanSignalDef(963, "Isolator_Relay__Status", 5, 4, 2),
            CanSignalDef(963, "Veco_Relay__Status", 5, 6, 2),
            CanSignalDef(963, "Door_Lock_Output__Status", 6, 0, 2),
            CanSignalDef(963, "Trunk_Output__Status", 6, 2, 2),
            CanSignalDef(963, "Buzzer_Output__Status", 6, 4, 2),
            CanSignalDef(963, "Reaview_Mirror_Output__Status", 6, 6, 2),
            CanSignalDef(963, "Hazard_LED_Output_Status", 7, 1, 1),
            CanSignalDef(963, "Master_Lock_LED_Output_Status", 7, 2, 1),
            CanSignalDef(963, "Child_Lock_LED_Indicator_Output_Status", 7, 3, 1),
            CanSignalDef(963, "Anti_theft_Indicator_Output_Status", 1, 4, 1),
            CanSignalDef(963, "Start_Stop_Amber_LED_Output_Status", 1, 5, 1),
            CanSignalDef(963, "Start_Stop_Green_LED_Output_Status", 1, 6, 1),
            // Frame 800, 722, 1219, 1218
            CanSignalDef(800, "ODO_calculated_By_BCM", 0, 0, 16),
            CanSignalDef(722, "Checksum_of_message_Airbag_1", 0, 0, 8),
            CanSignalDef(722, "The_crash_intensity", 1, 0, 3),
            CanSignalDef(722, "Driver_seatbelt_lock_recognition", 2, 0, 2),
            CanSignalDef(722, "Passenger_seatbelt_lock_recognition", 2, 2, 2),
            CanSignalDef(722, "Airbag_counter_for_live_check", 4, 4, 4),
            CanSignalDef(722, "Error_flag_of_the_airbag_ECU", 5, 1, 1),
            CanSignalDef(722, "Passenger_airbag_cut_off_status", 5, 2, 1),
            CanSignalDef(1219, "ODO_calculated_By_ICM", 0, 0, 16),
            CanSignalDef(1218, "Torque_Reserve_Request", 0, 0, 8),
            CanSignalDef(1218, "Transmission_EOL_Status", 1, 0, 8),
            CanSignalDef(1218, "Fuel_Cut_Off_Assist_Flag", 1, 1, 1),
            CanSignalDef(1218, "Shifter_Lever_Signals", 1, 2, 4),
            CanSignalDef(1218, "Winter_Mode_Status", 1, 6, 1),
            CanSignalDef(1218, "Transmission_Warning_Lamp", 2, 0, 1),
            CanSignalDef(1218, "OBD_Warning_Flag_Request", 2, 1, 1),
            CanSignalDef(1218, "Clutch_Temperature_Warning", 2, 2, 1),
            CanSignalDef(1218, "Transmision_Temperature_Warning", 2, 3, 1),
            CanSignalDef(1218, "Overal_Ratio", 3, 0, 16),
            CanSignalDef(1218, "Vehicle_Speed", 5, 0, 8),
            // Frame 1042, 1043, 695
            CanSignalDef(1042, "FLTyrePressureValue", 0, 0, 8),
            CanSignalDef(1042, "FRTyrePressureValue", 1, 0, 8),
            CanSignalDef(1042, "RLTyrePressureValue", 2, 0, 8),
            CanSignalDef(1042, "RRTyrePressureValue", 3, 0, 8),
            CanSignalDef(1042, "FLTyreTemperatureValue", 4, 0, 8),
            CanSignalDef(1042, "FRTyreTemperatureValue", 5, 0, 8),
            CanSignalDef(1042, "RLtyreTemperatureValue", 6, 0, 8),
            CanSignalDef(1042, "RRTyreTemperatureValue", 7, 0, 8),
            CanSignalDef(1043, "FLtyrePressureStatus", 0, 0, 3),
            CanSignalDef(1043, "FLtyreTemperatureStauts", 0, 3, 3),
            CanSignalDef(1043, "FLTPMSError", 0, 6, 1),
            CanSignalDef(1043, "FLAirLeakError", 0, 7, 1),
            CanSignalDef(1043, "FRTyrePressureStatus", 1, 0, 3),
            CanSignalDef(1043, "FRTyreTemperatureStauts", 1, 3, 3),
            CanSignalDef(1043, "FRTPMSError", 1, 6, 1),
            CanSignalDef(1043, "FRAirLeakError", 1, 7, 1),
            CanSignalDef(1043, "RLTyrePressureStatus", 2, 0, 3),
            CanSignalDef(1043, "RLTyreTemperatureStauts", 2, 3, 3),
            CanSignalDef(1043, "RLTPMSError", 2, 6, 1),
            CanSignalDef(1043, "RLAirLeakError", 2, 7, 1),
            CanSignalDef(1043, "RRtyrePressureStatus", 3, 0, 3),
            CanSignalDef(1043, "RRTyreTemperatureStauts", 3, 3, 3),
            CanSignalDef(1043, "RRTPMSError", 3, 6, 1),
            CanSignalDef(1043, "RRAirLeakError", 3, 7, 1),
            CanSignalDef(1043, "FLTyreSelfLocalizationStatus", 4, 0, 2),
            CanSignalDef(1043, "FRTyreSelfLocalizationStatus", 4, 2, 2),
            CanSignalDef(1043, "RLTyreSelfLocalizationStatus", 4, 4, 2),
            CanSignalDef(1043, "RRTyreSelfLocalizationStatus", 4, 6, 2),
            CanSignalDef(1043, "PEPS_TPMSSystemConfiguration", 5, 0, 2),
            CanSignalDef(1043, "FLSensorLowBattery", 5, 2, 1),
            CanSignalDef(1043, "FRSensorLowBattery", 5, 3, 1),
            CanSignalDef(1043, "RLSensorLowBattery", 5, 4, 1),
            CanSignalDef(1043, "RRSensorLowBattery", 5, 5, 1),
            CanSignalDef(1043, "is413CanValid", 8, 0, 8),
            CanSignalDef(695, "AmbientTemp", 0, 0, 8)
        )
    }
}
