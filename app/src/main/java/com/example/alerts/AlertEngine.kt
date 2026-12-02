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
import com.example.model.SignalStatus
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
    private val firstSeenConditionAtMs = mutableMapOf<AlertType, Long>()
    private val lastAudioPlayedAtMs = mutableMapOf<AlertType, Long>()
    private var lastSeatbeltAudioAtMs: Long? = null
    private var lastAudioTriggerAtMs: Long? = null
    private var lastPlayedSeverity: AlertSeverity? = null
    private var lastTpmsWarningFingerprint: String? = null
    private var greetingPlayedThisIgnition = false
    private var wasPowerOffOrUnknown = true

    fun hasPendingHysteresis(): Boolean =
        firstSeenConditionAtMs.keys.any { it !in activeConditionTypes }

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
        val rawTriggered = mutableSetOf<AlertType>()

        fun hasHeldLongEnough(type: AlertType, requiredHoldMs: Long): Boolean {
            rawTriggered.add(type)
            if (!settings.smartAlertFilteringEnabled || requiredHoldMs <= 0L) return true
            val firstSeen = firstSeenConditionAtMs.getOrPut(type) { nowMs }
            return (nowMs - firstSeen) >= requiredHoldMs
        }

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
                audioManager.playClip(
                    clip = ArabicAudioClip.GREETING_ISMAIL,
                    volumePercent = settings.alertVoiceVolumePercent,
                    speechRate = settings.alertSpeechRate,
                    voicePersona = settings.alertVoicePersona
                )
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
            if (settings.dangerDoorWhileMovingEnabled && vehicle.doors.trunk == DoorOpenState.OPEN && (speed > 4 || (inDriveGear && speed > 1))) {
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
            canFresh &&
            vehicle.handbrakeEngaged.value == true &&
            speed > 5 &&
            alerts.none { it.type == AlertType.HANDBRAKE_WHILE_MOVING }
        ) {
            alerts.add(ActiveAlert("handbrake", AlertType.HANDBRAKE_WHILE_MOVING, AlertSeverity.CRITICAL, "handbrake", ArabicAudioClip.HANDBRAKE.labelAr, nowMs))
        }

        // Driver Seatbelt Alert (#7): trigger only when placed in drive/reverse gear (D/S/R) or moving (speed > 0)
        // Stationary P/N/idling continues to display unbuckled status pill without raising an alert.
        if (settings.alertSeatbeltEnabled &&
            canFresh &&
            vehicle.driverSeatbelt.value == SeatbeltState.UNBUCKLED &&
            (inDriveGear || speed > 0) &&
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
            vehicle.engineRunning.value == EngineRunningState.RUNNING &&
            vehicle.doors.anySideDoorOpen &&
            speed <= 4
        ) {
            alerts.add(ActiveAlert("eng_door", AlertType.ENGINE_RUNNING_DOOR_OPEN, AlertSeverity.INFO, "eng_door", "المحرك يعمل وأحد الأبواب مفتوح", nowMs))
        }

        // TPMS warnings (live/ready wheels & live leaks/errors trigger active alerts, never cached stale zeros)
        var tpmsFingerprint: String? = null
        if (settings.alertTpmsEnabled && vehicle.tpms.systemConfigured) {
            val liveWheels = vehicle.tpms.wheels.filter { !it.isCached && (it.isReady || it.status == SignalStatus.LIVE) }
            val leakWheels = liveWheels.filter { it.airLeakError }
            val lowPressureWheels = liveWheels.filter { !it.airLeakError && it.pressureStatus in 1..2 }
            val highPressureWheels = liveWheels.filter { !it.airLeakError && it.pressureStatus in 3..4 }
            val highTempWheels = liveWheels.filter { it.tempStatus >= 3 }
            val sensorErrWheels = vehicle.tpms.wheels.filter { !it.isCached && it.sensorError }
            val lowBatWheels = vehicle.tpms.wheels.filter { !it.isCached && !it.sensorError && it.lowBattery }

            if (leakWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_leak", AlertType.TPMS_LEAK, AlertSeverity.CRITICAL, "tpms_leak", "تحذير، تسرب هواء سريع في أحد الإطارات", nowMs))
            }
            if (lowPressureWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_p", AlertType.TPMS_LOW_PRESSURE, AlertSeverity.CRITICAL, "tpms_p", ArabicAudioClip.TPMS_PRESSURE.labelAr, nowMs))
            }
            if (highPressureWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_hp", AlertType.TPMS_HIGH_PRESSURE, AlertSeverity.WARNING, "tpms_hp", "انتبه، ضغط أحد الإطارات مرتفع", nowMs))
            }
            if (highTempWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_temp", AlertType.TPMS_HIGH_TEMP, AlertSeverity.CRITICAL, "tpms_temp", "تحذير، حرارة أحد الإطارات مرتفعة", nowMs))
            }
            if (sensorErrWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_err", AlertType.TPMS_SENSOR_ERROR, AlertSeverity.WARNING, "tpms_err", ArabicAudioClip.TPMS_SENSOR.labelAr, nowMs))
            }
            if (lowBatWheels.isNotEmpty()) {
                alerts.add(ActiveAlert("tpms_bat", AlertType.TPMS_LOW_BATTERY, AlertSeverity.WARNING, "tpms_bat", "انتبه، بطارية حساس ضغط الإطارات منخفضة", nowMs))
            }
            if (leakWheels.isNotEmpty() || lowPressureWheels.isNotEmpty() || highPressureWheels.isNotEmpty() ||
                highTempWheels.isNotEmpty() || sensorErrWheels.isNotEmpty() || lowBatWheels.isNotEmpty()
            ) {
                tpmsFingerprint = vehicle.tpms.wheels
                    .filter { !it.isCached && (it.pressureStatus in 1..4 || it.tempStatus >= 3 || it.airLeakError || it.sensorError || it.lowBattery) }
                    .joinToString("|") { "${it.position}:${it.pressureStatus}:${it.tempStatus}:${it.airLeakError}:${it.sensorError}:${it.lowBattery}" }
            }
        }
        val tpmsChangedSignificantly = tpmsFingerprint != null && tpmsFingerprint != lastTpmsWarningFingerprint
        if (tpmsFingerprint == null) {
            lastTpmsWarningFingerprint = null
        }

        // Transmission warning persisted beyond startup self-check
        if (vehicle.transmissionWarning.value == true) {
            alerts.add(ActiveAlert("trans_warn", AlertType.TRANSMISSION_WARNING, AlertSeverity.CRITICAL, "trans_warn", "تحذير ناقل الحركة CVT", nowMs))
        }

        // Overspeed warning (with optional voice nagging control & smart hysteresis)
        if (settings.alertOverspeedEnabled && speed >= settings.overspeedThresholdKmh) {
            if (hasHeldLongEnough(AlertType.OVERSPEED, if (settings.smartAlertFilteringEnabled) 1_000L else 0L)) {
                alerts.add(ActiveAlert("overspeed", AlertType.OVERSPEED, AlertSeverity.WARNING, "overspeed", "تجاوز السرعة المحددة (${settings.overspeedThresholdKmh})", nowMs))
            }
        }

        // Lights left on while engine is off (Power OFF, Power ACC, or engine explicitly STOPPED with driver door open)
        val engineIsOffForLights = (power == PowerMode.OFF || power == PowerMode.ACC) ||
            (vehicle.engineRunning.value == EngineRunningState.STOPPED &&
                (power != PowerMode.IGNITION_ON || vehicle.doors.frontLeft == DoorOpenState.OPEN))
        if (settings.alertLightsLeftOnEnabled &&
            engineIsOffForLights &&
            vehicle.engineRunning.value != EngineRunningState.RUNNING &&
            vehicle.lights.anyExteriorOn
        ) {
            val holdMs = if (!settings.smartAlertFilteringEnabled || vehicle.doors.frontLeft == DoorOpenState.OPEN) 0L else 600L
            if (hasHeldLongEnough(AlertType.LIGHTS_LEFT_ON, holdMs)) {
                alerts.add(ActiveAlert("lights_on", AlertType.LIGHTS_LEFT_ON, AlertSeverity.WARNING, "lights_on", ArabicAudioClip.LIGHTS_ON.labelAr, nowMs))
            }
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

        // Clean expired hysteresis entries
        firstSeenConditionAtMs.keys.retainAll(rawTriggered)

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

        // Audio playback with anti-spam repeat cooldown, severity prioritization, and meaningful-change support
        val cooldownMs = settings.dangerRepeatCooldownSec.coerceIn(4, 120) * 1000L
        fun isSeatbeltType(t: AlertType) =
            t == AlertType.DRIVER_SEATBELT_UNBUCKLED || t == AlertType.DANGEROUS_SEATBELT_WHILE_MOVING

        fun isVoiceAllowedForType(t: AlertType): Boolean {
            if (t == AlertType.OVERSPEED && !settings.alertOverspeedVoiceEnabled) return false
            return ArabicAudioClip.forAlertType(t) != null
        }

        fun canPlayAlertType(type: AlertType): Boolean {
            if (!isVoiceAllowedForType(type)) return false
            if (isSeatbeltType(type)) {
                val lastBelt = lastSeatbeltAudioAtMs
                if (lastBelt != null && (nowMs - lastBelt) < cooldownMs) return false
            }
            val lastType = lastAudioPlayedAtMs[type]
            return lastType == null || (nowMs - lastType) >= cooldownMs
        }

        fun isTpmsType(t: AlertType) =
            t == AlertType.TPMS_LOW_PRESSURE ||
                t == AlertType.TPMS_HIGH_PRESSURE ||
                t == AlertType.TPMS_HIGH_TEMP ||
                t == AlertType.TPMS_LEAK ||
                t == AlertType.TPMS_SENSOR_ERROR ||
                t == AlertType.TPMS_LOW_BATTERY

        val criticalOngoing = lastPlayedSeverity == AlertSeverity.CRITICAL &&
            lastAudioTriggerAtMs != null &&
            (nowMs - lastAudioTriggerAtMs!!) in 0L until minOf(2_800L, cooldownMs - 1L) &&
            audioManager.isPlaybackActive()

        val criticalRepeats = sorted
            .filter { it.severity == AlertSeverity.CRITICAL && canPlayAlertType(it.type) }
            .sortedBy { lastAudioPlayedAtMs[it.type] ?: 0L }

        val audioCandidate = newlyTriggered.firstOrNull {
            canPlayAlertType(it.type) && (!criticalOngoing || it.severity == AlertSeverity.CRITICAL)
        }
            ?: if (tpmsChangedSignificantly && !criticalOngoing) {
                sorted.firstOrNull { isTpmsType(it.type) && canPlayAlertType(it.type) }
            } else {
                null
            }
            ?: if (!criticalOngoing) criticalRepeats.firstOrNull() else null

        if (audioCandidate != null && canPlayVoice(settings, vehicle, btCallPhase)) {
            ArabicAudioClip.forAlertType(audioCandidate.type)?.let { clip ->
                lastAudioPlayedAtMs[audioCandidate.type] = nowMs
                lastAudioTriggerAtMs = nowMs
                lastPlayedSeverity = audioCandidate.severity
                if (isSeatbeltType(audioCandidate.type)) {
                    lastSeatbeltAudioAtMs = nowMs
                }
                if (tpmsFingerprint != null && isTpmsType(audioCandidate.type)) {
                    lastTpmsWarningFingerprint = tpmsFingerprint
                }
                audioManager.playClip(
                    clip = clip,
                    volumePercent = settings.alertVoiceVolumePercent,
                    speechRate = settings.alertSpeechRate,
                    voicePersona = settings.alertVoicePersona
                )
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
