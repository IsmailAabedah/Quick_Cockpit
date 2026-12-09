package com.example.alerts

import com.example.data.NotificationEventRepository
import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AlertType
import com.example.model.BtCallPhase
import com.example.model.DoorOpenState
import com.example.model.EngineRunningState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.PowerMode
import com.example.model.SeatbeltState
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.VehicleState
import com.example.model.sortActiveAlertsForDisplay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Evaluates live vehicle signals against standard & dangerous-driving alert rules with
 * CAN freshness gating, deduplication, repeat cooldown, priority suppression (reverse / active call /
 * quiet hours), and startup greeting control. Alert-only: never executes vehicle control commands.
 */
class AlertEngine(
    private val audioManager: AlertAudioOutput,
    private val notificationEvents: NotificationEventRepository,
    private val scope: CoroutineScope
) {
    private val _activeAlerts = MutableStateFlow<List<ActiveAlert>>(emptyList())
    val activeAlerts: StateFlow<List<ActiveAlert>> = _activeAlerts.asStateFlow()

    private val activeConditionTypes = mutableSetOf<AlertType>()
    private val firstSeenConditionAtMs = mutableMapOf<AlertType, Long>()
    private var greetingPlayedThisIgnition = false
    private var lastNotificationSyncAtMs = 0L
    private val notificationSyncIntervalMs = 5_000L
    private var wasPowerOffOrUnknown = true
    private val audioQueue = AlertAudioQueue(audioManager, scope)

    private fun isFresh(signal: SignalValue<*>, nowMs: Long, maxAgeMs: Long = 5_000L): Boolean {
        val updatedAtMs = signal.updatedAtMs
        return signal.value != null &&
            signal.status == SignalStatus.LIVE &&
            updatedAtMs > 0L &&
            nowMs >= updatedAtMs &&
            nowMs - updatedAtMs <= maxAgeMs
    }

    private fun isFresh(status: SignalStatus, updatedAtMs: Long, nowMs: Long, maxAgeMs: Long = 5_000L): Boolean {
        return status == SignalStatus.LIVE &&
            updatedAtMs > 0L &&
            nowMs >= updatedAtMs &&
            nowMs - updatedAtMs <= maxAgeMs
    }

    fun hasPendingHysteresis(): Boolean =
        firstSeenConditionAtMs.keys.any { it !in activeConditionTypes }

    private fun isRecentlyReadable(
        status: SignalStatus,
        updatedAtMs: Long,
        nowMs: Long,
        maxAgeMs: Long
    ): Boolean {
        return (status == SignalStatus.LIVE || status == SignalStatus.STALE) &&
            updatedAtMs > 0L &&
            nowMs >= updatedAtMs &&
            nowMs - updatedAtMs <= maxAgeMs
    }

    private fun openDoorCodes(vehicle: VehicleState): List<String> = buildList {
        if (vehicle.doors.frontLeft == DoorOpenState.OPEN) add("fl")
        if (vehicle.doors.frontRight == DoorOpenState.OPEN) add("fr")
        if (vehicle.doors.rearLeft == DoorOpenState.OPEN) add("rl")
        if (vehicle.doors.rearRight == DoorOpenState.OPEN) add("rr")
    }

    fun evaluate(
        vehicle: VehicleState,
        settings: LauncherSettings,
        btCallPhase: BtCallPhase,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val powerFresh = isFresh(vehicle.powerMode, nowMs)
        val speedFresh = isFresh(vehicle.speedKmh, nowMs)
        val gearFresh = isFresh(vehicle.gear, nowMs)
        val doorsFresh = isFresh(vehicle.doors.status, vehicle.doors.updatedAtMs, nowMs)
        val engineFresh = isFresh(vehicle.engineRunning, nowMs)
        val handbrakeFresh = isFresh(vehicle.handbrakeEngaged, nowMs)
        val seatbeltFresh = isFresh(vehicle.driverSeatbelt, nowMs)
        val transmissionFresh = isFresh(vehicle.transmissionWarning, nowMs)
        val lightsFresh = isFresh(vehicle.lights.status, vehicle.lights.updatedAtMs, nowMs)
        val power = if (powerFresh) vehicle.powerMode.value ?: PowerMode.UNKNOWN else PowerMode.UNKNOWN
        val speed = if (speedFresh) vehicle.speedKmh.value ?: 0 else 0
        val gear = if (gearFresh) vehicle.gear.value ?: GearPosition.UNKNOWN else GearPosition.UNKNOWN
        val alerts = mutableListOf<ActiveAlert>()
        val rawTriggered = mutableSetOf<AlertType>()
        var startupGreetingPending = false

        fun hasHeldLongEnough(type: AlertType, requiredHoldMs: Long): Boolean {
            rawTriggered.add(type)
            if (!settings.smartAlertFilteringEnabled || requiredHoldMs <= 0L) return true
            val firstSeen = firstSeenConditionAtMs.getOrPut(type) { nowMs }
            return (nowMs - firstSeen) >= requiredHoldMs
        }

        // Startup greeting only after a fresh power-state transition is observed.
        if (powerFresh && (power == PowerMode.OFF || power == PowerMode.UNKNOWN)) {
            wasPowerOffOrUnknown = true
            greetingPlayedThisIgnition = false
        } else if (powerFresh &&
            (power == PowerMode.ACC || power == PowerMode.IGNITION_ON) &&
            wasPowerOffOrUnknown && !greetingPlayedThisIgnition
        ) {
            wasPowerOffOrUnknown = false
            greetingPlayedThisIgnition = true
            if (canPlayVoice(settings, vehicle, btCallPhase) && settings.startupGreetingEnabled) {
                startupGreetingPending = true
            }
        }

        // Doors & trunk alerts are suppressed when Frame 564 itself is stale or unavailable.
        if (settings.alertDoorEnabled && doorsFresh) {
            if (vehicle.doors.frontLeft == DoorOpenState.OPEN) {
                alerts.add(ActiveAlert("door_fl", AlertType.DOOR_FL_OPEN, AlertSeverity.WARNING, "door_fl", ArabicAudioClip.DOOR_FL.labelAr, nowMs))
            }
            if (vehicle.doors.frontRight == DoorOpenState.OPEN) {
                alerts.add(ActiveAlert("door_fr", AlertType.DOOR_FR_OPEN, AlertSeverity.WARNING, "door_fr", ArabicAudioClip.DOOR_FR.labelAr, nowMs))
            }
            if (vehicle.doors.rearLeft == DoorOpenState.OPEN) {
                alerts.add(ActiveAlert("door_rl", AlertType.DOOR_RL_OPEN, AlertSeverity.WARNING, "door_rl", ArabicAudioClip.DOOR_RL.labelAr, nowMs))
            }
            if (vehicle.doors.rearRight == DoorOpenState.OPEN) {
                alerts.add(ActiveAlert("door_rr", AlertType.DOOR_RR_OPEN, AlertSeverity.WARNING, "door_rr", ArabicAudioClip.DOOR_RR.labelAr, nowMs))
            }
        }
        if (settings.alertTrunkEnabled && doorsFresh && vehicle.doors.trunk == DoorOpenState.OPEN) {
            alerts.add(ActiveAlert("trunk", AlertType.TRUNK_OPEN, AlertSeverity.WARNING, "trunk", ArabicAudioClip.TRUNK_OPEN.labelAr, nowMs))
        }

        // Dangerous-driving warnings require fresh inputs for the exact signals used by the rule.
        val inDriveGear = gear == GearPosition.D || gear == GearPosition.S || gear == GearPosition.R
        if (settings.dangerAlertsEnabled) {
            if (settings.dangerDoorWhileMovingEnabled && doorsFresh && speedFresh &&
                vehicle.doors.anySideDoorOpen && (speed > 4 || (gearFresh && inDriveGear && speed > 1))
            ) {
                alerts.add(
                    ActiveAlert(
                        "danger_door_moving",
                        AlertType.DANGEROUS_DOOR_WHILE_MOVING,
                        AlertSeverity.CRITICAL,
                        "danger_door_moving",
                        ArabicAudioClip.DANGER_DOOR_MOVING.labelAr,
                        nowMs
                    )
                )
            }
            if (settings.dangerDoorWhileMovingEnabled && doorsFresh && speedFresh &&
                vehicle.doors.trunk == DoorOpenState.OPEN && (speed > 4 || (gearFresh && inDriveGear && speed > 1))
            ) {
                alerts.add(
                    ActiveAlert(
                        "danger_trunk_moving",
                        AlertType.DANGEROUS_TRUNK_WHILE_MOVING,
                        AlertSeverity.CRITICAL,
                        "danger_trunk_moving",
                        ArabicAudioClip.DANGER_TRUNK_MOVING.labelAr,
                        nowMs
                    )
                )
            }
            if (settings.dangerHandbrakeWhileMovingEnabled && handbrakeFresh && speedFresh &&
                vehicle.handbrakeEngaged.value == true && speed > 5
            ) {
                alerts.add(
                    ActiveAlert(
                        "handbrake",
                        AlertType.HANDBRAKE_WHILE_MOVING,
                        AlertSeverity.CRITICAL,
                        "handbrake",
                        ArabicAudioClip.HANDBRAKE.labelAr,
                        nowMs
                    )
                )
            }
            if (settings.dangerSeatbeltWhileMovingEnabled && seatbeltFresh && speedFresh &&
                vehicle.driverSeatbelt.value == SeatbeltState.UNBUCKLED &&
                speed > 5
            ) {
                alerts.add(
                    ActiveAlert(
                        "danger_seatbelt_moving",
                        AlertType.DANGEROUS_SEATBELT_WHILE_MOVING,
                        AlertSeverity.CRITICAL,
                        "danger_seatbelt_moving",
                        ArabicAudioClip.DANGER_SEATBELT_MOVING.labelAr,
                        nowMs
                    )
                )
            }
        }
        if (settings.alertHandbrakeEnabled &&
            handbrakeFresh && speedFresh &&
            vehicle.handbrakeEngaged.value == true &&
            speed > 5 &&
            alerts.none { it.type == AlertType.HANDBRAKE_WHILE_MOVING }
        ) {
            alerts.add(ActiveAlert("handbrake", AlertType.HANDBRAKE_WHILE_MOVING, AlertSeverity.CRITICAL, "handbrake", ArabicAudioClip.HANDBRAKE.labelAr, nowMs))
        }

        // Driver Seatbelt Alert (#7): trigger only when placed in drive/reverse gear (D/S/R) or moving (speed > 0)
        // Stationary P/N/idling continues to display unbuckled status pill without raising an alert.
        if (settings.alertSeatbeltEnabled &&
            seatbeltFresh &&
            vehicle.driverSeatbelt.value == SeatbeltState.UNBUCKLED &&
            ((gearFresh && inDriveGear) || (speedFresh && speed > 0)) &&
            alerts.none { it.type == AlertType.DANGEROUS_SEATBELT_WHILE_MOVING }
        ) {
            val escalateToCritical = speed > 5 && settings.dangerAlertsEnabled && settings.dangerSeatbeltWhileMovingEnabled
            alerts.add(
                ActiveAlert(
                    "driver_seatbelt",
                    if (escalateToCritical) AlertType.DANGEROUS_SEATBELT_WHILE_MOVING else AlertType.DRIVER_SEATBELT_UNBUCKLED,
                    if (escalateToCritical) AlertSeverity.CRITICAL else AlertSeverity.WARNING,
                    "driver_seatbelt",
                    if (escalateToCritical) ArabicAudioClip.DANGER_SEATBELT_MOVING.labelAr else ArabicAudioClip.DRIVER_SEATBELT.labelAr,
                    nowMs
                )
            )
        }

        // Engine running with door open while stationary
        if (settings.alertDoorEnabled &&
            engineFresh && doorsFresh && speedFresh &&
            vehicle.engineRunning.value == EngineRunningState.RUNNING &&
            vehicle.doors.anySideDoorOpen &&
            speed <= 4
        ) {
            alerts.add(ActiveAlert("eng_door", AlertType.ENGINE_RUNNING_DOOR_OPEN, AlertSeverity.INFO, "eng_door", "المحرك يعمل وأحد الأبواب مفتوح", nowMs))
        }

        // TPMS warnings use live/ready wheels and never cached stale zeros.
        if (settings.alertTpmsEnabled && vehicle.tpms.systemConfigured &&
            isFresh(vehicle.tpms.status, vehicle.tpms.updatedAtMs, nowMs)
        ) {
            val liveWheels = vehicle.tpms.wheels.filter {
                !it.isCached && isFresh(it.status, it.updatedAtMs, nowMs)
            }
            val pressureReadyWheels = liveWheels.filter { it.isReady }
            val leakWheels = liveWheels.filter { it.airLeakError }
            val lowPressureWheels = pressureReadyWheels.filter { !it.airLeakError && it.pressureStatus in 1..2 }
            val highPressureWheels = pressureReadyWheels.filter { !it.airLeakError && it.pressureStatus in 3..4 }
            val highTempWheels = pressureReadyWheels.filter { it.tempStatus >= 3 }
            val sensorErrWheels = liveWheels.filter { it.sensorError }
            val lowBatWheels = liveWheels.filter { !it.sensorError && it.lowBattery }

            if (leakWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_leak", AlertType.TPMS_LEAK, AlertSeverity.CRITICAL, "tpms_leak", ArabicAudioClip.TPMS_LEAK.labelAr, nowMs))
            }
            if (lowPressureWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_p", AlertType.TPMS_LOW_PRESSURE, AlertSeverity.CRITICAL, "tpms_p", ArabicAudioClip.TPMS_PRESSURE.labelAr, nowMs))
            }
            if (highPressureWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_hp", AlertType.TPMS_HIGH_PRESSURE, AlertSeverity.WARNING, "tpms_hp", ArabicAudioClip.TPMS_HIGH_PRESSURE.labelAr, nowMs))
            }
            if (highTempWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_temp", AlertType.TPMS_HIGH_TEMP, AlertSeverity.CRITICAL, "tpms_temp", ArabicAudioClip.TPMS_HIGH_TEMP.labelAr, nowMs))
            }
            if (sensorErrWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_err", AlertType.TPMS_SENSOR_ERROR, AlertSeverity.WARNING, "tpms_err", ArabicAudioClip.TPMS_SENSOR.labelAr, nowMs))
            }
            if (lowBatWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_bat", AlertType.TPMS_LOW_BATTERY, AlertSeverity.WARNING, "tpms_bat", ArabicAudioClip.TPMS_LOW_BATTERY.labelAr, nowMs))
            }
        }

        // Transmission warning persisted beyond startup self-check; stale Frame 1218 is ignored.
        if (transmissionFresh && vehicle.transmissionWarning.value == true) {
            alerts.add(ActiveAlert("trans_warn", AlertType.TRANSMISSION_WARNING, AlertSeverity.CRITICAL, "trans_warn", "تحذير ناقل الحركة CVT", nowMs))
        }

        // Overspeed must be based on the selected, timestamped CAN or GPS speed source.
        if (settings.alertOverspeedEnabled && speedFresh && speed >= settings.overspeedThresholdKmh) {
            if (hasHeldLongEnough(AlertType.OVERSPEED, if (settings.smartAlertFilteringEnabled) 1_000L else 0L)) {
                alerts.add(ActiveAlert("overspeed", AlertType.OVERSPEED, AlertSeverity.WARNING, "overspeed", "تجاوز السرعة المحددة (${settings.overspeedThresholdKmh})", nowMs))
            }
        }

        // A fresh OFF/ACC transition may use a recent last-known light frame while the CAN bus powers down.
        val driverDoorOpen = doorsFresh && vehicle.doors.frontLeft == DoorOpenState.OPEN
        val powerOffOrAcc = powerFresh && (power == PowerMode.OFF || power == PowerMode.ACC)
        val lightsRecentlyReadable = lightsFresh ||
            (powerOffOrAcc && isRecentlyReadable(vehicle.lights.status, vehicle.lights.updatedAtMs, nowMs, 15_000L))
        val engineIsOffForLights = powerOffOrAcc ||
            (powerFresh && engineFresh &&
                vehicle.engineRunning.value == EngineRunningState.STOPPED &&
                (power != PowerMode.IGNITION_ON || driverDoorOpen))
        val engineNotReportedRunning = if (engineFresh) {
            vehicle.engineRunning.value != EngineRunningState.RUNNING
        } else {
            powerOffOrAcc
        }
        if (settings.alertLightsLeftOnEnabled &&
            powerFresh && lightsRecentlyReadable &&
            engineIsOffForLights &&
            engineNotReportedRunning &&
            vehicle.lights.anyExteriorOn
        ) {
            val holdMs = if (!settings.smartAlertFilteringEnabled || driverDoorOpen) 0L else 600L
            if (hasHeldLongEnough(AlertType.LIGHTS_LEFT_ON, holdMs)) {
                alerts.add(ActiveAlert("lights_on", AlertType.LIGHTS_LEFT_ON, AlertSeverity.WARNING, "lights_on", ArabicAudioClip.LIGHTS_ON.labelAr, nowMs))
            }
        }

        // Experimental key-left alert is shown only while its engine and PEPS evidence is fresh.
        val pepsFresh = vehicle.pepsCandidates.updatedAtMs > 0L &&
            nowMs >= vehicle.pepsCandidates.updatedAtMs &&
            nowMs - vehicle.pepsCandidates.updatedAtMs <= 5_000L
        if (settings.experimentalRemoteKeyAlertEnabled && engineFresh && pepsFresh &&
            vehicle.remoteKeyLeftWarningActive
        ) {
            alerts.add(
                ActiveAlert(
                    "remote_key",
                    AlertType.REMOTE_KEY_LEFT_EXPERIMENTAL,
                    AlertSeverity.CRITICAL,
                    "remote_key",
                    ArabicAudioClip.REMOTE_KEY.labelAr,
                    nowMs,
                    isExperimental = true
                )
            )
        }

        // Clean expired hysteresis entries
        firstSeenConditionAtMs.keys.retainAll(rawTriggered)

        val sorted = sortActiveAlertsForDisplay(alerts)
        _activeAlerts.value = sorted

        // Persist inbox events separately from the live alert/audio pipeline.
        val currentTypes = sorted.map { it.type }.toSet()
        val previousTypes = activeConditionTypes.toSet()
        val newlyTriggered = sorted.filter { it.type !in previousTypes }
        activeConditionTypes.clear()
        activeConditionTypes.addAll(currentTypes)

        val resolvableTypes = mutableSetOf<AlertType>()
        val cancelledTypes = mutableSetOf<AlertType>()

        val doorTypes = setOf(
            AlertType.DOOR_FL_OPEN, AlertType.DOOR_FR_OPEN,
            AlertType.DOOR_RL_OPEN, AlertType.DOOR_RR_OPEN
        )
        val sideDoorStatesKnown = doorsFresh &&
            vehicle.doors.frontLeft != DoorOpenState.UNKNOWN &&
            vehicle.doors.frontRight != DoorOpenState.UNKNOWN &&
            vehicle.doors.rearLeft != DoorOpenState.UNKNOWN &&
            vehicle.doors.rearRight != DoorOpenState.UNKNOWN

        if (!settings.alertDoorEnabled) {
            cancelledTypes.addAll(doorTypes)
            cancelledTypes.add(AlertType.ENGINE_RUNNING_DOOR_OPEN)
        } else if (doorsFresh) {
            if (vehicle.doors.frontLeft != DoorOpenState.UNKNOWN) resolvableTypes.add(AlertType.DOOR_FL_OPEN)
            if (vehicle.doors.frontRight != DoorOpenState.UNKNOWN) resolvableTypes.add(AlertType.DOOR_FR_OPEN)
            if (vehicle.doors.rearLeft != DoorOpenState.UNKNOWN) resolvableTypes.add(AlertType.DOOR_RL_OPEN)
            if (vehicle.doors.rearRight != DoorOpenState.UNKNOWN) resolvableTypes.add(AlertType.DOOR_RR_OPEN)
            if (sideDoorStatesKnown && engineFresh && speedFresh) {
                resolvableTypes.add(AlertType.ENGINE_RUNNING_DOOR_OPEN)
            }
        }

        if (!settings.alertTrunkEnabled) {
            cancelledTypes.add(AlertType.TRUNK_OPEN)
        } else if (doorsFresh && vehicle.doors.trunk != DoorOpenState.UNKNOWN) {
            resolvableTypes.add(AlertType.TRUNK_OPEN)
        }

        val dangerousDoorTypes = setOf(
            AlertType.DANGEROUS_DOOR_WHILE_MOVING,
            AlertType.DANGEROUS_TRUNK_WHILE_MOVING
        )
        if (!settings.dangerAlertsEnabled || !settings.dangerDoorWhileMovingEnabled) {
            cancelledTypes.addAll(dangerousDoorTypes)
        } else if (doorsFresh && speedFresh) {
            val movementRiskCanBeExcluded = speed <= 1 ||
                (speed <= 4 && gearFresh && !inDriveGear)
            if (sideDoorStatesKnown && (!vehicle.doors.anySideDoorOpen || movementRiskCanBeExcluded)) {
                resolvableTypes.add(AlertType.DANGEROUS_DOOR_WHILE_MOVING)
            }
            if (vehicle.doors.trunk != DoorOpenState.UNKNOWN &&
                (vehicle.doors.trunk != DoorOpenState.OPEN || movementRiskCanBeExcluded)
            ) {
                resolvableTypes.add(AlertType.DANGEROUS_TRUNK_WHILE_MOVING)
            }
        }

        if (!settings.alertHandbrakeEnabled &&
            (!settings.dangerAlertsEnabled || !settings.dangerHandbrakeWhileMovingEnabled)
        ) {
            cancelledTypes.add(AlertType.HANDBRAKE_WHILE_MOVING)
        } else if (handbrakeFresh && speedFresh &&
            (vehicle.handbrakeEngaged.value == false || speed <= 5)
        ) {
            resolvableTypes.add(AlertType.HANDBRAKE_WHILE_MOVING)
        }

        if (!settings.alertSeatbeltEnabled) {
            cancelledTypes.add(AlertType.DRIVER_SEATBELT_UNBUCKLED)
        }
        if (!settings.dangerAlertsEnabled || !settings.dangerSeatbeltWhileMovingEnabled) {
            cancelledTypes.add(AlertType.DANGEROUS_SEATBELT_WHILE_MOVING)
        } else if (seatbeltFresh && speedFresh &&
            (vehicle.driverSeatbelt.value == SeatbeltState.BUCKLED || speed <= 5)
        ) {
            resolvableTypes.add(AlertType.DANGEROUS_SEATBELT_WHILE_MOVING)
        }
        if (settings.alertSeatbeltEnabled && seatbeltFresh &&
            (vehicle.driverSeatbelt.value == SeatbeltState.BUCKLED ||
                (speedFresh && speed <= 0 && gearFresh && !inDriveGear))
        ) {
            resolvableTypes.add(AlertType.DRIVER_SEATBELT_UNBUCKLED)
        }

        val tpmsPressureTypes = setOf(
            AlertType.TPMS_LOW_PRESSURE,
            AlertType.TPMS_HIGH_PRESSURE,
            AlertType.TPMS_HIGH_TEMP
        )
        val tpmsSensorTypes = setOf(
            AlertType.TPMS_SENSOR_ERROR,
            AlertType.TPMS_LEAK,
            AlertType.TPMS_LOW_BATTERY
        )
        if (!settings.alertTpmsEnabled) {
            cancelledTypes.addAll(tpmsPressureTypes + tpmsSensorTypes)
        } else if (
            vehicle.tpms.systemConfigured &&
            isFresh(vehicle.tpms.status, vehicle.tpms.updatedAtMs, nowMs) &&
            vehicle.tpms.wheels.size == 4
        ) {
            val allWheelSignalsFresh = vehicle.tpms.wheels.all {
                !it.isCached && isFresh(it.status, it.updatedAtMs, nowMs)
            }
            if (allWheelSignalsFresh) {
                // Sensor faults, leaks, and battery warnings can be cleared from fresh sensor
                // state even when the pressure measurement is not yet ready.
                resolvableTypes.addAll(tpmsSensorTypes)
                if (vehicle.tpms.wheels.all { it.isReady }) {
                    resolvableTypes.addAll(tpmsPressureTypes)
                }
            }
        }

        if (transmissionFresh && vehicle.transmissionWarning.value == false) {
            resolvableTypes.add(AlertType.TRANSMISSION_WARNING)
        }

        if (!settings.alertOverspeedEnabled) {
            cancelledTypes.add(AlertType.OVERSPEED)
        } else if (speedFresh && speed < settings.overspeedThresholdKmh &&
            AlertType.OVERSPEED !in rawTriggered
        ) {
            resolvableTypes.add(AlertType.OVERSPEED)
        }

        if (!settings.alertLightsLeftOnEnabled) {
            cancelledTypes.add(AlertType.LIGHTS_LEFT_ON)
        } else if (powerFresh && lightsFresh && engineFresh &&
            AlertType.LIGHTS_LEFT_ON !in rawTriggered
        ) {
            resolvableTypes.add(AlertType.LIGHTS_LEFT_ON)
        }

        if (!settings.experimentalRemoteKeyAlertEnabled) {
            cancelledTypes.add(AlertType.REMOTE_KEY_LEFT_EXPERIMENTAL)
        } else if (engineFresh && pepsFresh && !vehicle.remoteKeyLeftWarningActive) {
            resolvableTypes.add(AlertType.REMOTE_KEY_LEFT_EXPERIMENTAL)
        }

        val removedTypes = previousTypes - currentTypes
        val shouldSyncEvents = lastNotificationSyncAtMs == 0L ||
            nowMs - lastNotificationSyncAtMs >= notificationSyncIntervalMs ||
            newlyTriggered.isNotEmpty() ||
            removedTypes.any { it in resolvableTypes || it in cancelledTypes }

        if (shouldSyncEvents) {
            lastNotificationSyncAtMs = nowMs
            scope.launch(Dispatchers.IO) {
                try {
                    notificationEvents.syncVehicleAlerts(
                        alerts = sorted,
                        resolvableTypes = resolvableTypes,
                        cancelledTypes = cancelledTypes,
                        vehicle = vehicle,
                        nowMs = nowMs
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Notification persistence must never interfere with live alert/audio delivery.
                }
            }
        }

        // Build a live audio snapshot. The queue handles ordering, deduplication, and stale removal.
        val voiceCandidates = mutableListOf<AlertAudioCandidate>()
        val voiceAllowed = canPlayVoice(settings, vehicle, btCallPhase)
        val cooldownMs = settings.dangerRepeatCooldownSec.coerceIn(4, 120) * 1_000L

        if (voiceAllowed) {
            val openDoors = if (doorsFresh) openDoorCodes(vehicle) else emptyList()
            val dangerousDoorMoving = sorted.any { it.type == AlertType.DANGEROUS_DOOR_WHILE_MOVING }
            if (settings.alertDoorEnabled && openDoors.isNotEmpty() && !dangerousDoorMoving) {
                ArabicAudioClip.forOpenDoors(openDoors)?.let { clip ->
                    voiceCandidates.add(
                        AlertAudioCandidate(
                            key = "doors",
                            signature = openDoors.joinToString("_"),
                            severity = AlertSeverity.WARNING,
                            clip = clip,
                            volumePercent = settings.alertVoiceVolumePercent,
                            speechRate = settings.alertSpeechRate,
                            voicePersona = settings.alertVoicePersona,
                            coalesceDelayMs = 350L
                        )
                    )
                }
            }

            val individualDoorTypes = setOf(
                AlertType.DOOR_FL_OPEN,
                AlertType.DOOR_FR_OPEN,
                AlertType.DOOR_RL_OPEN,
                AlertType.DOOR_RR_OPEN
            )
            sorted.forEach { alert ->
                if (alert.type in individualDoorTypes || alert.type == AlertType.ENGINE_RUNNING_DOOR_OPEN) {
                    return@forEach
                }
                if (alert.type == AlertType.OVERSPEED && !settings.alertOverspeedVoiceEnabled) {
                    return@forEach
                }
                val clip = ArabicAudioClip.forAlertType(alert.type) ?: return@forEach
                val signature = when (alert.type) {
                    AlertType.DANGEROUS_DOOR_WHILE_MOVING ->
                        "doors:${openDoors.joinToString("_").ifBlank { "open" }}"
                    else -> alert.type.name
                }
                val isSeatbeltAlert = alert.type == AlertType.DRIVER_SEATBELT_UNBUCKLED ||
                    alert.type == AlertType.DANGEROUS_SEATBELT_WHILE_MOVING
                voiceCandidates.add(
                    AlertAudioCandidate(
                        key = if (isSeatbeltAlert) "alert:seatbelt" else "alert:${alert.type.name}",
                        signature = signature,
                        severity = alert.severity,
                        clip = clip,
                        volumePercent = settings.alertVoiceVolumePercent,
                        speechRate = settings.alertSpeechRate,
                        voicePersona = settings.alertVoicePersona,
                        repeatCooldownMs = if (isSeatbeltAlert || alert.severity == AlertSeverity.CRITICAL) cooldownMs else 0L
                    )
                )
            }
        }

        audioQueue.updateActive(voiceCandidates, nowMs)
        if (startupGreetingPending && voiceAllowed) {
            audioQueue.enqueueOneShot(
                AlertAudioCandidate(
                    key = "startup-greeting:$nowMs",
                    signature = "startup",
                    severity = AlertSeverity.INFO,
                    clip = ArabicAudioClip.GREETING_ISMAIL,
                    volumePercent = settings.alertVoiceVolumePercent,
                    speechRate = settings.alertSpeechRate,
                    voicePersona = settings.alertVoicePersona
                )
            )
        }
    }

    private fun canPlayVoice(
        settings: LauncherSettings,
        vehicle: VehicleState,
        btCallPhase: BtCallPhase
    ): Boolean {
        if (!settings.voiceAlertsEnabled) return false
        if (vehicle.isInReverse) return false
        if (btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE) return false
        if (settings.quietHoursEnabled) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val start = settings.quietStartHour
            val end = settings.quietEndHour
            val inQuiet = if (start <= end) hour in start until end else (hour >= start || hour < end)
            if (inQuiet) return false
        }
        return true
    }
}
