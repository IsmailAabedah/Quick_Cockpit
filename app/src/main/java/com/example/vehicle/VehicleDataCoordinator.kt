package com.example.vehicle

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.example.model.AdapterHealth
import com.example.model.CapabilityConfidence
import com.example.model.ConnectivityState
import com.example.model.DataProviderMode
import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.LightsState
import com.example.model.OdometerPreference
import com.example.model.PepsCandidateSnapshot
import com.example.model.PowerMode
import com.example.model.SeatbeltState
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.TpmsState
import com.example.model.VehicleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Coordinates RealVehicleProvider (CAN/Logic/MCU/SystemState + Settings.System) and
 * SimulationVehicleProvider (only when explicitly enabled or running on an emulator without ZhongHong).
 */
class VehicleDataCoordinator(
    private val context: Context,
    val canRepository: CanRepository,
    val logicRepository: LogicRepository,
    val mcuRepository: McuRepository,
    val systemStateRepository: SystemStateRepository,
    val simulationProvider: SimulationVehicleProvider,
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope,
    val tpmsCacheStore: TpmsCacheStore = TpmsCacheStore(context)
) {
    private val evaluator = VehicleStateEvaluator()
    private val remoteKeyDetector = ExperimentalRemoteKeyDetector()
    private var loggedMissingSeatbelt = false
    private var lastReverseDiagnosticFingerprint: String? = null

    private val _vehicleState = MutableStateFlow(VehicleState())
    val vehicleState: StateFlow<VehicleState> = _vehicleState.asStateFlow()

    val isEmulatorOrNonHeadUnit: Boolean by lazy {
        val isGenericEmu = Build.FINGERPRINT.contains("generic", true) ||
            Build.FINGERPRINT.contains("sdk_gphone", true) ||
            Build.HARDWARE.contains("ranchu", true) ||
            Build.HARDWARE.contains("goldfish", true) ||
            Build.MODEL.contains("Emulator", true)
        val hasZhongHongCan = try {
            context.packageManager.getPackageInfo("com.zhonghong.can", 0) != null
        } catch (_: Throwable) {
            false
        }
        isGenericEmu || !hasZhongHongCan
    }

    private var currentSettings = LauncherSettings()
    private var currentConnectivity = ConnectivityState()

    fun start() {
        canRepository.start()
        logicRepository.start()
        mcuRepository.start()
        systemStateRepository.start()

        scope.launch {
            combine(
                canRepository.snapshot,
                logicRepository.state,
                systemStateRepository.state,
                simulationProvider.state
            ) { canSnap, logic, broker, sim ->
                Pair(Triple(canSnap, logic, broker), sim)
            }.collect { (realInputs, simState) ->
                val useSim = currentSettings.useSimulationMode ||
                    (isEmulatorOrNonHeadUnit && !canRepository.isBound.value && !realInputs.second.connected)

                if (useSim) {
                    simulationProvider.start()
                    diagnostics.updateAdapter(
                        id = "vehicle_provider",
                        name = "Vehicle Data Provider",
                        activeRoute = "SimulationVehicleProvider",
                        confidence = CapabilityConfidence.EXPERIMENTAL,
                        health = AdapterHealth.SIMULATED,
                        details = if (isEmulatorOrNonHeadUnit) "Emulator/non-ZhongHong environment" else "Developer simulation enabled"
                    )
                    val simulationReverse = SignalValue(
                        value = simState.isInReverse,
                        status = SignalStatus.LIVE,
                        updatedAtMs = simState.gear.updatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        source = "SIMULATION"
                    )
                    _vehicleState.value = simState.copy(
                        providerMode = DataProviderMode.SIMULATION,
                        reverseState = simulationReverse
                    )
                } else {
                    simulationProvider.stop()
                    diagnostics.updateAdapter(
                        id = "vehicle_provider",
                        name = "Vehicle Data Provider",
                        activeRoute = "RealVehicleProvider (CAN + Logic + MCU + Broker)",
                        confidence = CapabilityConfidence.FIELD_CONFIRMED,
                        health = if (canRepository.isBound.value) AdapterHealth.ACTIVE else AdapterHealth.DEGRADED,
                        details = "Live head-unit telemetry"
                    )
                    _vehicleState.value = buildRealVehicleState(
                        realInputs.first,
                        realInputs.second,
                        realInputs.third
                    )
                }
            }
        }

        // Periodic low-rate freshness & snapshot check (no tight polling)
        scope.launch {
            while (true) {
                delay(2_000L)
                if (!currentSettings.useSimulationMode && !isEmulatorOrNonHeadUnit) {
                    _vehicleState.value = buildRealVehicleState(
                        canRepository.snapshot.value,
                        logicRepository.state.value,
                        systemStateRepository.state.value
                    )
                }
            }
        }
    }

    fun updateSettings(settings: LauncherSettings) {
        currentSettings = settings
    }

    fun updateConnectivity(connectivity: ConnectivityState) {
        currentConnectivity = connectivity
    }

    private fun buildRealVehicleState(
        canSnap: CanRepository.CanFrameSnapshot,
        logic: LogicRepository.LogicState,
        broker: SystemStateRepository.BrokerState
    ): VehicleState {
        val now = System.currentTimeMillis()
        val f564Bytes = canSnap.frames[564]?.takeIf { it.size >= CanSignalDecoder.FRAME_HEADER_BYTES + 5 }
        val f722Bytes = canSnap.frames[722]?.takeIf { it.size >= CanSignalDecoder.FRAME_HEADER_BYTES + 3 }
        val f564 = f564Bytes?.let { CanSignalDecoder.decodeFrame564(it) }
        val f577 = canSnap.frames[577]?.let { CanSignalDecoder.decodeFrame577(it) }
        val f722 = f722Bytes?.let { CanSignalDecoder.decodeFrame722(it) }
        val f963 = canSnap.frames[963]?.let { CanSignalDecoder.decodeFrame963(it) }
        val f1218 = canSnap.frames[1218]?.let { CanSignalDecoder.decodeFrame1218(it) }
        val odoIcm = canSnap.frames[1219]?.let { CanSignalDecoder.decodeOdometer32Km(it) }
        val odoBcm = canSnap.frames[800]?.let { CanSignalDecoder.decodeOdometer32Km(it) }
        val ambientRaw = canSnap.frames[695]?.let { CanSignalDecoder.extractIntelBits(it, 0, 0, 8) }
        val ambientC = ambientRaw?.let { CanSignalDecoder.decodeAmbientTempC(it) }

        val t564 = canSnap.frameTimestampsMs[564] ?: 0L
        val t577 = canSnap.frameTimestampsMs[577] ?: 0L
        val t722 = canSnap.frameTimestampsMs[722] ?: 0L
        val t963 = canSnap.frameTimestampsMs[963] ?: 0L
        val t1218 = canSnap.frameTimestampsMs[1218] ?: 0L
        val t1219 = canSnap.frameTimestampsMs[1219] ?: 0L
        val t800 = canSnap.frameTimestampsMs[800] ?: 0L
        val t695 = canSnap.frameTimestampsMs[695] ?: 0L
        val t1042 = canSnap.frameTimestampsMs[1042] ?: 0L
        val t1043 = canSnap.frameTimestampsMs[1043] ?: 0L
        val tTpms = if (t1042 > 0L && t1043 > 0L) minOf(t1042, t1043) else 0L

        val f577Fresh = evaluator.evaluateFreshness(t577, now)
        val powerMode = if (f577 != null && (f577Fresh == SignalStatus.LIVE || logic.accOn != false && broker.acc != false)) {
            evaluator.evaluatePowerMode(f577.powerDistributionStatus, now)
        } else {
            when {
                logic.accOn == true || broker.acc == true -> PowerMode.ACC
                logic.accOn == false || broker.acc == false -> PowerMode.OFF
                else -> PowerMode.UNKNOWN
            }
        }

        val gear = if (f1218 != null) evaluator.evaluateGear(f1218.gear, now) else GearPosition.UNKNOWN
        val gpsSpeedUpdatedAtMs = currentConnectivity.gpsSpeedUpdatedAtMs
        val (speedVal, speedSrc) = evaluator.evaluateSpeed(
            canSpeedKmh = f1218?.vehicleSpeedKmh,
            canUpdatedAtMs = t1218,
            gpsSpeedKmh = currentConnectivity.gpsSpeedKmh,
            nowMs = now,
            gpsSpeedUpdatedAtMs = gpsSpeedUpdatedAtMs
        )
        val speedUpdatedAtMs = when (speedSrc) {
            com.example.model.SpeedSource.CAN -> t1218
            com.example.model.SpeedSource.GPS -> gpsSpeedUpdatedAtMs
            com.example.model.SpeedSource.NONE -> 0L
        }
        val speedStatus = when (speedSrc) {
            com.example.model.SpeedSource.CAN -> evaluator.evaluateFreshness(t1218, now)
            com.example.model.SpeedSource.GPS -> evaluator.evaluateGpsFreshness(gpsSpeedUpdatedAtMs, now)
            com.example.model.SpeedSource.NONE -> SignalStatus.UNKNOWN
        }

        val (leftInd, rightInd, hazardInd) = evaluator.evaluateBlinkingIndicators(
            leftLamp = f963?.leftIndicator == true,
            rightLamp = f963?.rightIndicator == true,
            hazardLed = f963?.hazardLedOutput == true,
            nowMs = now
        )

        val f963Fresh = evaluator.evaluateFreshness(t963, now)
        val lights = if (f963 != null && (f963Fresh != SignalStatus.UNAVAILABLE || f564 == null)) {
            LightsState(
                drl = f963.daylight,
                positionLamp = f963.positionLamp,
                lowBeam = f963.lowBeam,
                highBeam = f963.highBeam,
                frontFog = f963.frontFog,
                rearFog = f963.rearFog,
                leftIndicatorActive = leftInd,
                rightIndicatorActive = rightInd,
                hazardActive = hazardInd,
                brakeLamp = f963.brakeLamp,
                reverseLamp = f963.reversingLamp,
                roofLamp = f963.roofLamp,
                rearDefroster = f963.screenHeaterRelay,
                updatedAtMs = t963,
                status = evaluator.evaluateFreshness(t963, now)
            )
        } else if (f564 != null || logic.illuminationOn == true || broker.headlampState == true) {
            val fallbackPos = (f564?.positionLampSwitch == true) ||
                (logic.illuminationOn == true) ||
                (broker.headlampState == true)
            LightsState(
                positionLamp = fallbackPos,
                lowBeam = (f564?.lowBeamSwitch == true) || (broker.headlampState == true),
                highBeam = f564?.highBeamSwitch == true,
                frontFog = f564?.frontFogSwitch == true,
                rearFog = f564?.rearFogSwitch == true,
                leftIndicatorActive = leftInd,
                rightIndicatorActive = rightInd,
                hazardActive = hazardInd,
                updatedAtMs = t564,
                status = if (t564 > 0L) evaluator.evaluateFreshness(t564, now) else SignalStatus.STALE
            )
        } else {
            LightsState(status = SignalStatus.UNKNOWN)
        }

        val engineState = evaluator.evaluateEngineRunning(
            greenLed = f963?.startStopGreenLed,
            antiTheftInd = f577?.antiTheftIndication,
            powerMode = powerMode,
            exteriorHeadlightsOn = lights.anyHeadlightOn,
            speedKmh = speedVal,
            overallRatio = f1218?.overallRatio
        )
        val tEngine = maxOf(t963, t577)

        val rawBelt564 = f564?.driverSeatbeltSwitchRaw
        val rawBelt722 = f722?.driverSeatbeltRecognition
        val seatbeltState = evaluator.evaluateDriverSeatbelt(
            f564SwitchRaw = rawBelt564,
            f722RecRaw = rawBelt722,
            invertPolarity = currentSettings.invertSeatbeltPolarity
        )
        val tSeatbelt = t564
        if (powerMode == PowerMode.IGNITION_ON && rawBelt564 == null && !loggedMissingSeatbelt && canRepository.isBound.value) {
            loggedMissingSeatbelt = true
            diagnostics.log("VehicleDataCoordinator", "INFO", "Driver seatbelt CAN frame 564 not yet received")
        }

        val doors = if (f564 != null) {
            DoorsState(
                frontLeft = f564.doorFl,
                frontRight = f564.doorFr,
                rearLeft = f564.doorRl,
                rearRight = f564.doorRr,
                trunk = f564.trunk,
                updatedAtMs = t564,
                status = evaluator.evaluateFreshness(t564, now)
            )
        } else {
            DoorsState(status = SignalStatus.UNKNOWN)
        }

        val tpmsFresh = evaluator.evaluateFreshness(tTpms, now)
        val rawTpms = if (tTpms > 0L) {
            CanSignalDecoder.decodeTpms(canSnap.frames[1042], canSnap.frames[1043], tTpms)
        } else {
            TpmsState(status = SignalStatus.UNKNOWN)
        }
        if (tpmsFresh == SignalStatus.LIVE || tpmsFresh == SignalStatus.STALE) {
            tpmsCacheStore.saveIfValid(rawTpms)
        }
        val tpms = tpmsCacheStore.mergeWithCache(rawTpms, tpmsFresh)

        val settingsBackState = runCatching {
            Settings.System.getString(context.contentResolver, "back_state")
                ?.trim()
                ?.let { raw ->
                    when {
                        raw.equals("true", ignoreCase = true) -> true
                        raw.equals("false", ignoreCase = true) -> false
                        else -> null
                    }
                }
        }.getOrNull()
        val reverseState = ReverseStatePolicy.evaluate(
            nowMs = now,
            canGear = f1218?.gear ?: GearPosition.UNKNOWN,
            canUpdatedAtMs = t1218,
            logicConnected = logic.connected,
            logicInReverse = logic.inReverse,
            logicUpdatedAtMs = logic.inReverseUpdatedAtMs,
            brokerBound = broker.bound,
            brokerInReverse = broker.inReverse,
            brokerUpdatedAtMs = broker.inReverseUpdatedAtMs,
            settingsBackState = settingsBackState
        )
        val isInReverse = reverseState.value == true
        val reverseFingerprint = "${reverseState.status}:${reverseState.value}:${reverseState.source}"
        if (reverseFingerprint != lastReverseDiagnosticFingerprint) {
            lastReverseDiagnosticFingerprint = reverseFingerprint
            diagnostics.log(
                "VehicleDataCoordinator",
                "INFO",
                "Reverse state=${reverseState.value ?: "UNKNOWN"} status=${reverseState.status} source=${reverseState.source.ifBlank { "NONE" }} ageMs=${if (reverseState.updatedAtMs > 0L) now - reverseState.updatedAtMs else -1L}"
            )
        }
        val canIllumOn = lights.positionLamp || lights.lowBeam || lights.highBeam || (f564?.positionLampSwitch == true)
        val isIllum = (logic.illuminationOn == true) || canIllumOn || (broker.headlampState == true)

        val peps = if (f577 != null) {
            PepsCandidateSnapshot(
                pepsIcmInd = f577.pepsIcmInd,
                pepsIcmAlarm = f577.pepsIcmAlarm,
                antiTheftIndication = f577.antiTheftIndication,
                igSwitchSteerlockStatus = f577.igSwitchSteerlockStatus,
                pkeRkeLuggageUnlock = f577.pkeRkeLuggageUnlock,
                keyPositionStatus = f577.keyPositionStatus,
                keyInCarAlarmSignal = f577.keyInCarAlarmSignal,
                keyBatteryStatus = f577.keyBatteryStatus,
                updatedAtMs = t577
            )
        } else {
            PepsCandidateSnapshot()
        }

        val remoteKeyAlert = remoteKeyDetector.evaluate(
            enabled = currentSettings.experimentalRemoteKeyAlertEnabled,
            sensitivitySeconds = currentSettings.experimentalRemoteKeySensitivitySec,
            engineState = engineState,
            doors = doors,
            peps = peps,
            nowMs = now
        ) { msg -> diagnostics.log("RemoteKeyDetector", "INFO", msg) }

        val odoMismatch = evaluator.checkOdometerMismatch(odoIcm, odoBcm)
        if (odoMismatch) {
            diagnostics.log("OdometerCheck", "WARN", "BCM/ICM mismatch: ICM=$odoIcm, BCM=$odoBcm")
        }

        val rawTransWarn = f1218?.transmissionWarningLamp == true ||
            f1218?.clutchTempWarning == true ||
            f1218?.transTempWarning == true
        val transWarnPersisted = evaluator.evaluateTransmissionWarning(
            rawTransWarn,
            now
        )

        return VehicleState(
            providerMode = DataProviderMode.REAL,
            speedKmh = SignalValue(
                value = speedVal,
                status = if (speedVal != null) speedStatus else SignalStatus.UNKNOWN,
                updatedAtMs = speedUpdatedAtMs,
                source = speedSrc.name
            ),
            speedSource = speedSrc,
            gear = SignalValue(gear, evaluator.evaluateFreshness(t1218, now), t1218, "CAN1218"),
            sportStep = f1218?.sportStep,
            odometerIcmKm = SignalValue(odoIcm, evaluator.evaluateFreshness(t1219, now), t1219, "ICM1219"),
            odometerBcmKm = SignalValue(odoBcm, evaluator.evaluateFreshness(t800, now), t800, "BCM800"),
            odometerMismatch = odoMismatch,
            powerMode = SignalValue(powerMode, evaluator.evaluateFreshness(t577, now), t577, "CAN577"),
            engineRunning = SignalValue(engineState, evaluator.evaluateFreshness(tEngine, now), tEngine, "CAN963+577+1218"),
            doors = doors,
            driverSeatbelt = SignalValue(
                seatbeltState,
                if (seatbeltState != SeatbeltState.UNKNOWN && tSeatbelt > 0L) evaluator.evaluateFreshness(tSeatbelt, now) else SignalStatus.UNKNOWN,
                tSeatbelt,
                when {
                    rawBelt564 != null && rawBelt722 != null -> "CAN564+722"
                    rawBelt564 != null -> "CAN564"
                    else -> "NONE"
                }
            ),
            driverSeatbelt564Raw = rawBelt564,
            driverSeatbelt722Raw = rawBelt722,
            frame564UpdatedAtMs = t564,
            frame722UpdatedAtMs = t722,
            handbrakeEngaged = SignalValue(f564?.handbrakeEngaged, evaluator.evaluateFreshness(t564, now), t564, "CAN564"),
            brakePedalPressed = SignalValue(f564?.brakePedalPressed, evaluator.evaluateFreshness(t564, now), t564, "CAN564"),
            centralLocked = SignalValue(f564?.flhActuatorLocked, evaluator.evaluateFreshness(t564, now), t564, "CAN564"),
            childLockOn = SignalValue(f963?.childLockLedOutput, evaluator.evaluateFreshness(t963, now), t963, "CAN963"),
            winterModeOn = SignalValue(f1218?.winterMode, evaluator.evaluateFreshness(t1218, now), t1218, "CAN1218"),
            transmissionWarning = SignalValue(transWarnPersisted, evaluator.evaluateFreshness(t1218, now), t1218, "CAN1218"),
            obdWarning = SignalValue(f1218?.obdWarningFlag, evaluator.evaluateFreshness(t1218, now), t1218, "CAN1218"),
            acSwitchOn = SignalValue(f564?.acSwitchOn, evaluator.evaluateFreshness(t564, now), t564, "CAN564"),
            overallRatio = SignalValue(f1218?.overallRatio, evaluator.evaluateFreshness(t1218, now), t1218, "CAN1218"),
            lights = lights,
            tpms = tpms,
            ambientTempC = SignalValue(ambientC, if (ambientC != null) evaluator.evaluateFreshness(t695, now) else SignalStatus.UNAVAILABLE, t695, "CAN695"),
            isInReverse = isInReverse,
            reverseState = reverseState,
            isIlluminationOn = isIllum,
            pepsCandidates = peps,
            remoteKeyLeftWarningActive = remoteKeyAlert,
            lastCanUpdateMs = canSnap.frameTimestampsMs.values.maxOrNull() ?: 0L
        )
    }

    fun refreshTpms() = canRepository.refreshTpmsModule()

    fun refreshOnResume() {
        canRepository.refreshAllModules()
        logicRepository.refreshSnapshot()
        systemStateRepository.readSysBtCallProperty()
    }

    fun stop() {
        simulationProvider.stop()
        canRepository.stop()
        logicRepository.stop()
        mcuRepository.stop()
        systemStateRepository.stop()
    }
}
