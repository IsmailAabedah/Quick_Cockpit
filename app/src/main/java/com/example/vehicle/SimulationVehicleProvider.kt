package com.example.vehicle

import com.example.model.DataProviderMode
import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.EngineRunningState
import com.example.model.GearPosition
import com.example.model.LightsState
import com.example.model.PepsCandidateSnapshot
import com.example.model.PowerMode
import com.example.model.SeatbeltState
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.SpeedSource
import com.example.model.TpmsState
import com.example.model.TpmsWheelState
import com.example.model.VehicleState
import com.example.model.WheelPosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal fun refreshLiveSimulationTimestamps(state: VehicleState, nowMs: Long): VehicleState {
    fun <T> SignalValue<T>.heartbeat(): SignalValue<T> =
        if (status == SignalStatus.LIVE) copy(updatedAtMs = nowMs) else this

    val doors = if (state.doors.status == SignalStatus.LIVE) {
        state.doors.copy(updatedAtMs = nowMs)
    } else state.doors
    val lights = if (state.lights.status == SignalStatus.LIVE) {
        state.lights.copy(updatedAtMs = nowMs)
    } else state.lights
    val tpms = state.tpms.copy(
        updatedAtMs = if (state.tpms.status == SignalStatus.LIVE) nowMs else state.tpms.updatedAtMs,
        fl = if (state.tpms.fl.status == SignalStatus.LIVE) state.tpms.fl.copy(updatedAtMs = nowMs) else state.tpms.fl,
        fr = if (state.tpms.fr.status == SignalStatus.LIVE) state.tpms.fr.copy(updatedAtMs = nowMs) else state.tpms.fr,
        rl = if (state.tpms.rl.status == SignalStatus.LIVE) state.tpms.rl.copy(updatedAtMs = nowMs) else state.tpms.rl,
        rr = if (state.tpms.rr.status == SignalStatus.LIVE) state.tpms.rr.copy(updatedAtMs = nowMs) else state.tpms.rr
    )
    val hasLiveFrame564 = doors.status == SignalStatus.LIVE ||
        state.driverSeatbelt.status == SignalStatus.LIVE ||
        state.handbrakeEngaged.status == SignalStatus.LIVE
    val peps = if (state.pepsCandidates.updatedAtMs > 0L) {
        state.pepsCandidates.copy(updatedAtMs = nowMs)
    } else state.pepsCandidates

    return state.copy(
        speedKmh = state.speedKmh.heartbeat(),
        gear = state.gear.heartbeat(),
        odometerIcmKm = state.odometerIcmKm.heartbeat(),
        odometerBcmKm = state.odometerBcmKm.heartbeat(),
        powerMode = state.powerMode.heartbeat(),
        engineRunning = state.engineRunning.heartbeat(),
        doors = doors,
        driverSeatbelt = state.driverSeatbelt.heartbeat(),
        frame564UpdatedAtMs = if (hasLiveFrame564 && state.frame564UpdatedAtMs > 0L) nowMs else state.frame564UpdatedAtMs,
        frame722UpdatedAtMs = if (state.driverSeatbelt722Raw != null && state.frame722UpdatedAtMs > 0L) nowMs else state.frame722UpdatedAtMs,
        handbrakeEngaged = state.handbrakeEngaged.heartbeat(),
        brakePedalPressed = state.brakePedalPressed.heartbeat(),
        centralLocked = state.centralLocked.heartbeat(),
        childLockOn = state.childLockOn.heartbeat(),
        winterModeOn = state.winterModeOn.heartbeat(),
        transmissionWarning = state.transmissionWarning.heartbeat(),
        obdWarning = state.obdWarning.heartbeat(),
        acSwitchOn = state.acSwitchOn.heartbeat(),
        overallRatio = state.overallRatio.heartbeat(),
        lights = lights,
        tpms = tpms,
        ambientTempC = state.ambientTempC.heartbeat(),
        pepsCandidates = peps,
        lastCanUpdateMs = if (state.lastCanUpdateMs > 0L) nowMs else state.lastCanUpdateMs
    )
}

enum class SimulationPreset {
    PARKED_READY,
    CITY_DRIVE_D,
    SPORT_DRIVE_S3,
    DOOR_AND_TRUNK_OPEN,
    TPMS_LOW_WARNING,
    REVERSE_GEAR,
    CRANKING_TO_RUN
}

/**
 * Deterministic simulation provider for Android emulator previews, screenshots, and UI testing.
 */
class SimulationVehicleProvider(
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<VehicleState> = _state.asStateFlow()

    private var cruiseLoopJob: Job? = null
    private var autoCruiseEnabled = true

    fun start() {
        if (cruiseLoopJob?.isActive == true) return
        cruiseLoopJob = scope.launch {
            var tick = 0
            while (true) {
                delay(1_000L)
                tick++
                val cur = _state.value
                val now = System.currentTimeMillis()
                var next = refreshLiveSimulationTimestamps(cur, now)
                val baseGear = next.gear.value ?: GearPosition.D
                if (autoCruiseEnabled && (baseGear == GearPosition.D || baseGear == GearPosition.S)) {
                    val nextSpeed = when (baseGear) {
                        GearPosition.S -> 68 + ((tick % 7) * 3)
                        else -> 52 + ((tick % 5) * 2)
                    }
                    val nextOdo = (next.odometerIcmKm.value ?: 35182.4) + (nextSpeed / 3600.0)
                    next = next.copy(
                        speedKmh = SignalValue(nextSpeed, SignalStatus.LIVE, now, "SIM"),
                        odometerIcmKm = SignalValue(nextOdo, SignalStatus.LIVE, now, "SIM"),
                        odometerBcmKm = SignalValue(nextOdo - 0.3, SignalStatus.LIVE, now, "SIM")
                    )
                }
                _state.value = next
            }
        }
    }

    fun stop() {
        cruiseLoopJob?.cancel()
        cruiseLoopJob = null
    }

    fun applyPreset(preset: SimulationPreset) {
        val now = System.currentTimeMillis()
        autoCruiseEnabled = preset == SimulationPreset.CITY_DRIVE_D || preset == SimulationPreset.SPORT_DRIVE_S3
        _state.value = when (preset) {
            SimulationPreset.PARKED_READY -> buildInitialState().copy(
                gear = SignalValue(GearPosition.P, SignalStatus.LIVE, now, "SIM"),
                speedKmh = SignalValue(0, SignalStatus.LIVE, now, "SIM"),
                handbrakeEngaged = SignalValue(true, SignalStatus.LIVE, now, "SIM"),
                brakePedalPressed = SignalValue(true, SignalStatus.LIVE, now, "SIM"),
                isInReverse = false,
                lastCanUpdateMs = now
            )
            SimulationPreset.CITY_DRIVE_D -> buildInitialState().copy(
                gear = SignalValue(GearPosition.D, SignalStatus.LIVE, now, "SIM"),
                sportStep = null,
                speedKmh = SignalValue(58, SignalStatus.LIVE, now, "SIM"),
                handbrakeEngaged = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
                brakePedalPressed = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
                centralLocked = SignalValue(true, SignalStatus.LIVE, now, "SIM"),
                isInReverse = false,
                lastCanUpdateMs = now
            )
            SimulationPreset.SPORT_DRIVE_S3 -> buildInitialState().copy(
                gear = SignalValue(GearPosition.S, SignalStatus.LIVE, now, "SIM"),
                sportStep = 3,
                speedKmh = SignalValue(74, SignalStatus.LIVE, now, "SIM"),
                handbrakeEngaged = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
                brakePedalPressed = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
                centralLocked = SignalValue(true, SignalStatus.LIVE, now, "SIM"),
                lights = buildInitialState().lights.copy(lowBeam = true, positionLamp = true, drl = true),
                isIlluminationOn = true,
                isInReverse = false,
                lastCanUpdateMs = now
            )
            SimulationPreset.DOOR_AND_TRUNK_OPEN -> buildInitialState().copy(
                gear = SignalValue(GearPosition.P, SignalStatus.LIVE, now, "SIM"),
                speedKmh = SignalValue(0, SignalStatus.LIVE, now, "SIM"),
                doors = DoorsState(
                    frontLeft = DoorOpenState.OPEN,
                    frontRight = DoorOpenState.CLOSED,
                    rearLeft = DoorOpenState.CLOSED,
                    rearRight = DoorOpenState.OPEN,
                    trunk = DoorOpenState.OPEN,
                    updatedAtMs = now,
                    status = SignalStatus.LIVE
                ),
                driverSeatbelt = SignalValue(SeatbeltState.UNBUCKLED, SignalStatus.LIVE, now, "SIM"),
                lights = buildInitialState().lights.copy(hazardActive = true, leftIndicatorActive = true, rightIndicatorActive = true),
                lastCanUpdateMs = now
            )
            SimulationPreset.TPMS_LOW_WARNING -> buildInitialState().copy(
                gear = SignalValue(GearPosition.D, SignalStatus.LIVE, now, "SIM"),
                speedKmh = SignalValue(44, SignalStatus.LIVE, now, "SIM"),
                handbrakeEngaged = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
                tpms = TpmsState(
                    systemConfigured = true,
                    fl = TpmsWheelState(WheelPosition.FL, 2.3, 27, 0, 0, isReady = true, selfLocalized = true, systemConfigured = true, status = SignalStatus.LIVE, updatedAtMs = now),
                    fr = TpmsWheelState(WheelPosition.FR, 1.7, 31, 1, 0, airLeakError = true, isReady = true, selfLocalized = true, systemConfigured = true, status = SignalStatus.LIVE, updatedAtMs = now),
                    rl = TpmsWheelState(WheelPosition.RL, 2.2, 26, 0, 0, isReady = true, selfLocalized = true, systemConfigured = true, status = SignalStatus.LIVE, updatedAtMs = now),
                    rr = TpmsWheelState(WheelPosition.RR, 2.3, 27, 0, 0, lowBattery = true, isReady = true, selfLocalized = true, systemConfigured = true, status = SignalStatus.LIVE, updatedAtMs = now),
                    updatedAtMs = now,
                    status = SignalStatus.LIVE
                ),
                lastCanUpdateMs = now
            )
            SimulationPreset.REVERSE_GEAR -> buildInitialState().copy(
                gear = SignalValue(GearPosition.R, SignalStatus.LIVE, now, "SIM"),
                speedKmh = SignalValue(6, SignalStatus.LIVE, now, "SIM"),
                handbrakeEngaged = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
                brakePedalPressed = SignalValue(true, SignalStatus.LIVE, now, "SIM"),
                lights = buildInitialState().lights.copy(reverseLamp = true, brakeLamp = true),
                isInReverse = true,
                lastCanUpdateMs = now
            )
            SimulationPreset.CRANKING_TO_RUN -> buildInitialState().copy(
                powerMode = SignalValue(PowerMode.CRANKING, SignalStatus.LIVE, now, "SIM"),
                engineRunning = SignalValue(EngineRunningState.STOPPED, SignalStatus.LIVE, now, "SIM"),
                gear = SignalValue(GearPosition.P, SignalStatus.LIVE, now, "SIM"),
                speedKmh = SignalValue(0, SignalStatus.LIVE, now, "SIM"),
                lastCanUpdateMs = now
            )
        }
    }

    fun toggleSimulatedDoor(door: String) {
        val cur = _state.value
        val d = cur.doors
        fun flip(s: DoorOpenState) = if (s == DoorOpenState.OPEN) DoorOpenState.CLOSED else DoorOpenState.OPEN
        val updated = when (door) {
            "FL" -> d.copy(frontLeft = flip(d.frontLeft))
            "FR" -> d.copy(frontRight = flip(d.frontRight))
            "RL" -> d.copy(rearLeft = flip(d.rearLeft))
            "RR" -> d.copy(rearRight = flip(d.rearRight))
            "TRUNK" -> d.copy(trunk = flip(d.trunk))
            else -> d
        }
        val now = System.currentTimeMillis()
        _state.value = cur.copy(doors = updated.copy(updatedAtMs = now, status = SignalStatus.LIVE), frame564UpdatedAtMs = now, lastCanUpdateMs = now)
    }

    fun toggleSimulatedLight(light: String) {
        val cur = _state.value
        val l = cur.lights
        val updated = when (light) {
            "LOW" -> l.copy(lowBeam = !l.lowBeam, positionLamp = !l.lowBeam || l.positionLamp)
            "HIGH" -> l.copy(highBeam = !l.highBeam)
            "FOG" -> l.copy(frontFog = !l.frontFog, rearFog = !l.rearFog)
            "LEFT" -> l.copy(leftIndicatorActive = !l.leftIndicatorActive)
            "RIGHT" -> l.copy(rightIndicatorActive = !l.rightIndicatorActive)
            "HAZARD" -> {
                val next = !l.hazardActive
                l.copy(hazardActive = next, leftIndicatorActive = next, rightIndicatorActive = next)
            }
            else -> l
        }
        val now = System.currentTimeMillis()
        _state.value = cur.copy(lights = updated.copy(updatedAtMs = now, status = SignalStatus.LIVE), isIlluminationOn = updated.positionLamp, lastCanUpdateMs = now)
    }

    fun triggerSimulatedRemoteKeyPepsAnomaly(active: Boolean) {
        val cur = _state.value
        _state.value = cur.copy(
            pepsCandidates = cur.pepsCandidates.copy(
                pepsIcmAlarm = if (active) 2 else 0,
                pepsIcmInd = if (active) 1 else 0,
                updatedAtMs = System.currentTimeMillis()
            ),
            remoteKeyLeftWarningActive = active
        )
    }

    fun toggleSimulatedSeatbelt() {
        val cur = _state.value
        val next = if (cur.driverSeatbelt.value == SeatbeltState.BUCKLED) {
            SeatbeltState.UNBUCKLED
        } else {
            SeatbeltState.BUCKLED
        }
        _state.value = cur.copy(
            driverSeatbelt = SignalValue(next, SignalStatus.LIVE, System.currentTimeMillis(), "SIM"),
            frame564UpdatedAtMs = System.currentTimeMillis(),
            lastCanUpdateMs = System.currentTimeMillis()
        )
    }

    private fun buildInitialState(): VehicleState {
        val now = System.currentTimeMillis()
        return VehicleState(
            providerMode = DataProviderMode.SIMULATION,
            speedKmh = SignalValue(64, SignalStatus.LIVE, now, "SIM"),
            speedSource = SpeedSource.CAN,
            gear = SignalValue(GearPosition.D, SignalStatus.LIVE, now, "SIM"),
            sportStep = null,
            odometerIcmKm = SignalValue(35182.4, SignalStatus.LIVE, now, "SIM"),
            odometerBcmKm = SignalValue(35182.1, SignalStatus.LIVE, now, "SIM"),
            odometerMismatch = false,
            powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE, now, "SIM"),
            engineRunning = SignalValue(EngineRunningState.RUNNING, SignalStatus.LIVE, now, "SIM"),
            doors = DoorsState(
                frontLeft = DoorOpenState.CLOSED,
                frontRight = DoorOpenState.CLOSED,
                rearLeft = DoorOpenState.CLOSED,
                rearRight = DoorOpenState.CLOSED,
                trunk = DoorOpenState.CLOSED,
                updatedAtMs = now,
                status = SignalStatus.LIVE
            ),
            driverSeatbelt = SignalValue(SeatbeltState.BUCKLED, SignalStatus.LIVE, now, "SIM"),
            handbrakeEngaged = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
            brakePedalPressed = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
            centralLocked = SignalValue(true, SignalStatus.LIVE, now, "SIM"),
            childLockOn = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
            winterModeOn = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
            transmissionWarning = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
            obdWarning = SignalValue(false, SignalStatus.LIVE, now, "SIM"),
            acSwitchOn = SignalValue(true, SignalStatus.LIVE, now, "SIM"),
            overallRatio = SignalValue(142, SignalStatus.LIVE, now, "SIM"),
            lights = LightsState(
                drl = true,
                positionLamp = true,
                lowBeam = false,
                highBeam = false,
                frontFog = false,
                rearFog = false,
                leftIndicatorActive = false,
                rightIndicatorActive = false,
                hazardActive = false,
                brakeLamp = false,
                reverseLamp = false,
                roofLamp = false,
                rearDefroster = false,
                updatedAtMs = now,
                status = SignalStatus.LIVE
            ),
            tpms = TpmsState(
                systemConfigured = true,
                fl = TpmsWheelState(WheelPosition.FL, 2.3, 26, 0, 0, isReady = true, selfLocalized = true, systemConfigured = true, status = SignalStatus.LIVE, updatedAtMs = now),
                fr = TpmsWheelState(WheelPosition.FR, 2.3, 27, 0, 0, isReady = true, selfLocalized = true, systemConfigured = true, status = SignalStatus.LIVE, updatedAtMs = now),
                rl = TpmsWheelState(WheelPosition.RL, 2.2, 25, 0, 0, isReady = true, selfLocalized = true, systemConfigured = true, status = SignalStatus.LIVE, updatedAtMs = now),
                rr = TpmsWheelState(WheelPosition.RR, 2.2, 25, 0, 0, isReady = true, selfLocalized = true, systemConfigured = true, status = SignalStatus.LIVE, updatedAtMs = now),
                updatedAtMs = now,
                status = SignalStatus.LIVE
            ),
            ambientTempC = SignalValue(23.5, SignalStatus.LIVE, now, "SIM"),
            isInReverse = false,
            isIlluminationOn = false,
            pepsCandidates = PepsCandidateSnapshot(antiTheftIndication = 0, updatedAtMs = now),
            remoteKeyLeftWarningActive = false,
            lastCanUpdateMs = now
        )
    }
}
