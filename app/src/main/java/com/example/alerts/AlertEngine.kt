package com.example.alerts

import com.example.data.AlertHistoryDao
import com.example.data.AlertHistoryEntity
import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AlertType
import com.example.model.BtCallPhase
import com.example.model.DataProviderMode
import com.example.model.DoorOpenState
import com.example.model.EngineRunningState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.PowerMode
import com.example.model.SeatbeltState
import com.example.model.VehicleState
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
    private val audioManager: ArabicAudioManager,
    private val alertHistoryDao: AlertHistoryDao,
    private val scope: CoroutineScope
) {
    private val _activeAlerts = MutableStateFlow<List<ActiveAlert>>(emptyList())
    val activeAlerts: StateFlow<List<ActiveAlert>> = _activeAlerts.asStateFlow()

    private val activeConditionTypes = mutableSetOf<AlertType>()
    private val lastAudioPlayedAtMs = mutableMapOf<AlertType, Long>()
    private var greetingPlayedThisIgnition = false
    private var wasPowerOffOrUnknown = true

    fun evaluate(
        vehicle: VehicleState,
        settings: LauncherSettings,
        btCallPhase: BtCallPhase,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val power = vehicle.powerMode.value ?: PowerMode.UNKNOWN
        val speed = vehicle.speedKmh.value ?: 0
        val gear = vehicle.gear.value ?: GearPosition.UNKNOWN
        val canFresh = vehicle.providerMode == DataProviderMode.SIMULATION ||
            (vehicle.lastCanUpdateMs > 0L && (nowMs - vehicle.lastCanUpdateMs) <= 6_000L)
        val alerts = mutableListOf<ActiveAlert>()

        // Startup greeting once per stabilized ignition session
        if (power == PowerMode.OFF || power == PowerMode.UNKNOWN) {
            wasPowerOffOrUnknown = true
            greetingPlayedThisIgnition = false
        } else if ((power == PowerMode.ACC || power == PowerMode.IGNITION_ON) &&
            wasPowerOffOrUnknown && !greetingPlayedThisIgnition
        ) {
            wasPowerOffOrUnknown = false
            greetingPlayedThisIgnition = true
            if (canPlayVoice(settings, vehicle, btCallPhase) && settings.startupGreetingEnabled) {
                audioManager.playClip(ArabicAudioClip.GREETING_ISMAIL, settings.alertVoiceVolumePercent)
            }
        }

        // Doors & Trunk (standard)
        if (settings.alertDoorEnabled) {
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
        if (settings.alertTrunkEnabled && vehicle.doors.trunk == DoorOpenState.OPEN) {
            alerts.add(ActiveAlert("trunk", AlertType.TRUNK_OPEN, AlertSeverity.WARNING, "trunk", ArabicAudioClip.TRUNK_OPEN.labelAr, nowMs))
        }

        // Dangerous Driving State Monitor (#23) - gated on CAN freshness & per-rule settings
        val inDriveGear = gear == GearPosition.D || gear == GearPosition.S || gear == GearPosition.R
        if (settings.dangerAlertsEnabled && canFresh) {
            if (settings.dangerDoorWhileMovingEnabled && vehicle.doors.anySideDoorOpen && (speed > 4 || (inDriveGear && speed > 1))) {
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
            if (settings.dangerDoorWhileMovingEnabled && vehicle.doors.trunk == DoorOpenState.OPEN && speed > 4) {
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
            if (settings.dangerHandbrakeWhileMovingEnabled && vehicle.handbrakeEngaged.value == true && speed > 5) {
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
            if (settings.dangerSeatbeltWhileMovingEnabled &&
                vehicle.driverSeatbelt.value == SeatbeltState.UNBUCKLED &&
                speed >= 15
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
        } else if (settings.alertHandbrakeEnabled && canFresh && vehicle.handbrakeEngaged.value == true && speed > 5) {
            alerts.add(ActiveAlert("handbrake", AlertType.HANDBRAKE_WHILE_MOVING, AlertSeverity.CRITICAL, "handbrake", ArabicAudioClip.HANDBRAKE.labelAr, nowMs))
        }

        // Driver Seatbelt Indicator / Reminder while engine running (#13)
        if (settings.alertSeatbeltEnabled &&
            canFresh &&
            vehicle.driverSeatbelt.value == SeatbeltState.UNBUCKLED &&
            power == PowerMode.IGNITION_ON &&
            vehicle.engineRunning.value == EngineRunningState.RUNNING &&
            alerts.none { it.type == AlertType.DANGEROUS_SEATBELT_WHILE_MOVING }
        ) {
            alerts.add(
                ActiveAlert(
                    "driver_seatbelt",
                    AlertType.DRIVER_SEATBELT_UNBUCKLED,
                    AlertSeverity.WARNING,
                    "driver_seatbelt",
                    ArabicAudioClip.DRIVER_SEATBELT.labelAr,
                    nowMs
                )
            )
        }

        // Engine running with door open while stationary
        if (settings.alertDoorEnabled &&
            vehicle.engineRunning.value == EngineRunningState.RUNNING &&
            vehicle.doors.anySideDoorOpen &&
            speed <= 4
        ) {
            alerts.add(ActiveAlert("eng_door", AlertType.ENGINE_RUNNING_DOOR_OPEN, AlertSeverity.INFO, "eng_door", "المحرك يعمل وأحد الأبواب مفتوح", nowMs))
        }

        // TPMS warnings (only live/ready wheels trigger active critical alerts, never cached stale zeros)
        if (settings.alertTpmsEnabled && vehicle.tpms.systemConfigured) {
            val anyPressure = vehicle.tpms.wheels.any { it.isReady && (it.pressureStatus in 1..4 || it.airLeakError) }
            val anySensorErr = vehicle.tpms.wheels.any { !it.isCached && (it.sensorError || it.lowBattery) }
            if (anyPressure) {
                alerts.add(ActiveAlert("tpms_p", AlertType.TPMS_LOW_PRESSURE, AlertSeverity.CRITICAL, "tpms_p", ArabicAudioClip.TPMS_PRESSURE.labelAr, nowMs))
            }
            if (anySensorErr) {
                alerts.add(ActiveAlert("tpms_err", AlertType.TPMS_SENSOR_ERROR, AlertSeverity.WARNING, "tpms_err", ArabicAudioClip.TPMS_SENSOR.labelAr, nowMs))
            }
        }

        // Transmission warning persisted beyond startup self-check
        if (vehicle.transmissionWarning.value == true) {
            alerts.add(ActiveAlert("trans_warn", AlertType.TRANSMISSION_WARNING, AlertSeverity.CRITICAL, "trans_warn", "تحذير ناقل الحركة CVT", nowMs))
        }

        // Overspeed warning
        if (settings.alertOverspeedEnabled && speed >= settings.overspeedThresholdKmh) {
            alerts.add(ActiveAlert("overspeed", AlertType.OVERSPEED, AlertSeverity.WARNING, "overspeed", "تجاوز السرعة المحددة (${settings.overspeedThresholdKmh})", nowMs))
        }

        // Lights left on after power off
        if (settings.alertLightsLeftOnEnabled &&
            power == PowerMode.OFF &&
            vehicle.lights.anyExteriorOn
        ) {
            alerts.add(ActiveAlert("lights_on", AlertType.LIGHTS_LEFT_ON, AlertSeverity.WARNING, "lights_on", ArabicAudioClip.LIGHTS_ON.labelAr, nowMs))
        }

        // Experimental remote key left alert
        if (settings.experimentalRemoteKeyAlertEnabled && vehicle.remoteKeyLeftWarningActive) {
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

        val sorted = alerts.sortedBy { it.severity.ordinal }
        _activeAlerts.value = sorted

        // Deduplicate: trigger DB history only for newly entered alert types
        val currentTypes = sorted.map { it.type }.toSet()
        val newlyTriggered = sorted.filter { it.type !in activeConditionTypes }
        activeConditionTypes.clear()
        activeConditionTypes.addAll(currentTypes)

        if (newlyTriggered.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                newlyTriggered.forEach { a ->
                    alertHistoryDao.insert(
                        AlertHistoryEntity(
                            timestampMs = nowMs,
                            alertType = a.type.name,
                            severity = a.severity.name,
                            message = a.message,
                            sourceSignal = if (a.isExperimental) "EXPERIMENTAL" else "CAN"
                        )
                    )
                }
            }
        }

        // Audio playback with anti-spam repeat cooldown for critical hazard alerts
        val cooldownMs = settings.dangerRepeatCooldownSec.coerceIn(5, 120) * 1000L
        val criticalRepeats = sorted.filter {
            it.severity == AlertSeverity.CRITICAL &&
                ArabicAudioClip.forAlertType(it.type) != null &&
                (nowMs - (lastAudioPlayedAtMs[it.type] ?: 0L)) >= cooldownMs
        }
        val audioCandidate = newlyTriggered.firstOrNull { ArabicAudioClip.forAlertType(it.type) != null }
            ?: criticalRepeats.firstOrNull()

        if (audioCandidate != null && canPlayVoice(settings, vehicle, btCallPhase)) {
            ArabicAudioClip.forAlertType(audioCandidate.type)?.let { clip ->
                lastAudioPlayedAtMs[audioCandidate.type] = nowMs
                audioManager.playClip(clip, settings.alertVoiceVolumePercent)
            }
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
