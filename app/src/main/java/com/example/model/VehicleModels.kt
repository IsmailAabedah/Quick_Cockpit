package com.example.model

enum class SignalStatus {
    LIVE,
    STALE,
    UNKNOWN,
    UNAVAILABLE
}

enum class DataProviderMode {
    REAL,
    SIMULATION
}

enum class SpeedSource {
    CAN,
    GPS,
    NONE
}

enum class PowerMode {
    OFF,
    ACC,
    IGNITION_ON,
    CRANKING,
    UNKNOWN
}

enum class GearPosition {
    P,
    R,
    N,
    D,
    S,
    UNKNOWN
}

enum class DoorOpenState {
    OPEN,
    CLOSED,
    UNKNOWN
}

enum class SeatbeltState {
    BUCKLED,
    UNBUCKLED,
    UNKNOWN
}

enum class EngineRunningState {
    RUNNING,
    STOPPED,
    UNKNOWN
}

enum class WheelPosition {
    FL,
    FR,
    RL,
    RR
}

data class SignalValue<T>(
    val value: T? = null,
    val status: SignalStatus = SignalStatus.UNKNOWN,
    val updatedAtMs: Long = 0L,
    val source: String = ""
) {
    val isLive: Boolean get() = status == SignalStatus.LIVE && value != null
    val isUsable: Boolean get() = (status == SignalStatus.LIVE || status == SignalStatus.STALE) && value != null
}

data class DoorsState(
    val frontLeft: DoorOpenState = DoorOpenState.UNKNOWN,
    val frontRight: DoorOpenState = DoorOpenState.UNKNOWN,
    val rearLeft: DoorOpenState = DoorOpenState.UNKNOWN,
    val rearRight: DoorOpenState = DoorOpenState.UNKNOWN,
    val trunk: DoorOpenState = DoorOpenState.UNKNOWN,
    val updatedAtMs: Long = 0L,
    val status: SignalStatus = SignalStatus.UNKNOWN
) {
    val anySideDoorOpen: Boolean
        get() = frontLeft == DoorOpenState.OPEN ||
            frontRight == DoorOpenState.OPEN ||
            rearLeft == DoorOpenState.OPEN ||
            rearRight == DoorOpenState.OPEN

    val anyOpenIncludingTrunk: Boolean
        get() = anySideDoorOpen || trunk == DoorOpenState.OPEN
}

data class LightsState(
    val drl: Boolean = false,
    val positionLamp: Boolean = false,
    val lowBeam: Boolean = false,
    val highBeam: Boolean = false,
    val frontFog: Boolean = false,
    val rearFog: Boolean = false,
    val leftIndicatorActive: Boolean = false,
    val rightIndicatorActive: Boolean = false,
    val hazardActive: Boolean = false,
    val brakeLamp: Boolean = false,
    val reverseLamp: Boolean = false,
    val roofLamp: Boolean = false,
    val rearDefroster: Boolean = false,
    val updatedAtMs: Long = 0L,
    val status: SignalStatus = SignalStatus.UNKNOWN
) {
    val anyExteriorOn: Boolean
        get() = positionLamp || lowBeam || highBeam || frontFog || rearFog

    val anyHeadlightOn: Boolean
        get() = positionLamp || lowBeam || highBeam
}

data class TpmsWheelState(
    val position: WheelPosition,
    val pressureBar: Double? = null,
    val temperatureC: Int? = null,
    val pressureStatus: Int = 0, // 0 normal, 1 very low, 2 slightly low, 3 slightly high, 4 very high
    val tempStatus: Int = 0,     // 0 normal, 3 slightly high, 4 very high
    val sensorError: Boolean = false,
    val airLeakError: Boolean = false,
    val lowBattery: Boolean = false,
    val selfLocalized: Boolean = false,
    val systemConfigured: Boolean = false,
    val isReady: Boolean = false,
    val isCached: Boolean = false,
    val status: SignalStatus = SignalStatus.UNKNOWN,
    val updatedAtMs: Long = 0L
) {
    val hasWarning: Boolean
        get() = (isReady || isCached) && (pressureStatus != 0 || tempStatus >= 3 || sensorError || airLeakError || lowBattery)
}

data class TpmsState(
    val systemConfigured: Boolean = false,
    val fl: TpmsWheelState = TpmsWheelState(WheelPosition.FL),
    val fr: TpmsWheelState = TpmsWheelState(WheelPosition.FR),
    val rl: TpmsWheelState = TpmsWheelState(WheelPosition.RL),
    val rr: TpmsWheelState = TpmsWheelState(WheelPosition.RR),
    val updatedAtMs: Long = 0L,
    val status: SignalStatus = SignalStatus.UNKNOWN
) {
    val wheels: List<TpmsWheelState> get() = listOf(fl, fr, rl, rr)
    val anyWarning: Boolean get() = wheels.any { it.hasWarning }
    val hasAnyReadablePressure: Boolean get() = wheels.any { it.pressureBar != null }
}

data class PepsCandidateSnapshot(
    val pepsIcmInd: Int = 0,
    val pepsIcmAlarm: Int = 0,
    val antiTheftIndication: Int = 0,
    val igSwitchSteerlockStatus: Int = 0,
    val pkeRkeLuggageUnlock: Int = 0,
    val keyPositionStatus: Int = 0,
    val keyInCarAlarmSignal: Int = 0,
    val keyBatteryStatus: Int = 0,
    val updatedAtMs: Long = 0L
)

data class VehicleState(
    val providerMode: DataProviderMode = DataProviderMode.REAL,
    val speedKmh: SignalValue<Int> = SignalValue(status = SignalStatus.UNKNOWN),
    val speedSource: SpeedSource = SpeedSource.NONE,
    val gear: SignalValue<GearPosition> = SignalValue(status = SignalStatus.UNKNOWN),
    val sportStep: Int? = null,
    val odometerIcmKm: SignalValue<Double> = SignalValue(status = SignalStatus.UNKNOWN),
    val odometerBcmKm: SignalValue<Double> = SignalValue(status = SignalStatus.UNKNOWN),
    val odometerMismatch: Boolean = false,
    val powerMode: SignalValue<PowerMode> = SignalValue(status = SignalStatus.UNKNOWN),
    val engineRunning: SignalValue<EngineRunningState> = SignalValue(status = SignalStatus.UNKNOWN),
    val doors: DoorsState = DoorsState(),
    val driverSeatbelt: SignalValue<SeatbeltState> = SignalValue(status = SignalStatus.UNKNOWN),
    val driverSeatbelt564Raw: Int? = null,
    val driverSeatbelt722Raw: Int? = null,
    val frame564UpdatedAtMs: Long = 0L,
    val frame722UpdatedAtMs: Long = 0L,
    val handbrakeEngaged: SignalValue<Boolean> = SignalValue(status = SignalStatus.UNKNOWN),
    val brakePedalPressed: SignalValue<Boolean> = SignalValue(status = SignalStatus.UNKNOWN),
    val centralLocked: SignalValue<Boolean> = SignalValue(status = SignalStatus.UNKNOWN),
    val childLockOn: SignalValue<Boolean> = SignalValue(status = SignalStatus.UNKNOWN),
    val winterModeOn: SignalValue<Boolean> = SignalValue(status = SignalStatus.UNKNOWN),
    val transmissionWarning: SignalValue<Boolean> = SignalValue(status = SignalStatus.UNKNOWN),
    val obdWarning: SignalValue<Boolean> = SignalValue(status = SignalStatus.UNKNOWN),
    val acSwitchOn: SignalValue<Boolean> = SignalStatus.UNKNOWN.let { SignalValue(status = it) },
    val overallRatio: SignalValue<Int> = SignalValue(status = SignalStatus.UNKNOWN),
    val lights: LightsState = LightsState(),
    val tpms: TpmsState = TpmsState(),
    val ambientTempC: SignalValue<Double> = SignalValue(status = SignalStatus.UNKNOWN),
    val isInReverse: Boolean = false,
    val isIlluminationOn: Boolean = false,
    val pepsCandidates: PepsCandidateSnapshot = PepsCandidateSnapshot(),
    val remoteKeyLeftWarningActive: Boolean = false,
    val lastCanUpdateMs: Long = 0L,
    val reverseState: SignalValue<Boolean> = SignalValue(status = SignalStatus.UNKNOWN)
)
