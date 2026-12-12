package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.alerts.VehicleNotificationAlertPolicy
import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.VehicleState
import com.example.model.sortActiveAlertsForDisplay
import com.example.ui.alerts.presentVehicleAlert
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.NumeralFormatter

@Composable
fun VehicleAlertCenterHost(
    activeAlerts: List<ActiveAlert>,
    vehicleState: VehicleState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onOpenNotificationCenter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val orderedAlerts = remember(activeAlerts) { sortActiveAlertsForDisplay(activeAlerts) }
    val topAlert = orderedAlerts.firstOrNull()

    AnimatedVisibility(
        visible = topAlert != null,
        modifier = modifier.fillMaxWidth(),
        // Fade only: changing the banner's height over animation frames repeatedly
        // remeasures every route and causes nested weighted layouts to jump or clip.
        // The page viewport receives one definitive size change when the banner appears.
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        val alert = topAlert ?: return@AnimatedVisibility
        val tint = alertSeverityColor(alert.severity)
        val presentation = remember(alert, vehicleState, settings, strings) {
            presentVehicleAlert(alert, vehicleState, settings, strings)
        }
        val notificationCount = remember(orderedAlerts) {
            VehicleNotificationAlertPolicy.countForBanner(orderedAlerts)
        }
        val count = NumeralFormatter.formatDigits(notificationCount.toString(), settings.numeralStyle)
        val spokenLabel = "${severityLabel(alert.severity, settings.language)}: ${presentation.title}. $notificationCount"

        CockpitGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vehicle_alert_global_banner")
                .semantics {
                    role = Role.Button
                    contentDescription = spokenLabel
                }
                .clickable { onOpenNotificationCenter() },
            accentColor = tint,
            highlighted = alert.severity != AlertSeverity.INFO,
            contentPadding = 0.dp,
            applyProfileMinimumContentPadding = false
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tint.copy(alpha = 0.13f))
                    // CockpitGlassCard owns the only outer frame; do not draw a second one here.
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = alertSeverityIcon(alert.severity),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp).testTag("vehicle_alert_severity_icon")
                )
                Text(
                    text = presentation.title,
                    modifier = Modifier.weight(1f).testTag("vehicle_alert_message"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (notificationCount > 1) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tint.copy(alpha = 0.18f))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = count,
                            color = tint,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = "›",
                    color = tint,
                    fontSize = 25.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Light
                )
            }
        }
    }
}

private fun alertSeverityIcon(severity: AlertSeverity) = when (severity) {
    AlertSeverity.CRITICAL -> Icons.Filled.Error
    AlertSeverity.WARNING -> Icons.Filled.Warning
    AlertSeverity.INFO -> Icons.Filled.Info
}

private fun alertSeverityColor(severity: AlertSeverity): Color = when (severity) {
    AlertSeverity.CRITICAL -> CockpitColors.StatusCritical
    AlertSeverity.WARNING -> CockpitColors.StatusWarning
    AlertSeverity.INFO -> CockpitColors.StatusInfo
}

private fun severityLabel(severity: AlertSeverity, language: AppLanguage): String = when (language) {
    AppLanguage.AR -> when (severity) {
        AlertSeverity.CRITICAL -> "خطر عاجل"
        AlertSeverity.WARNING -> "تحذير"
        AlertSeverity.INFO -> "معلومة"
    }
    AppLanguage.EN -> when (severity) {
        AlertSeverity.CRITICAL -> "Critical"
        AlertSeverity.WARNING -> "Warning"
        AlertSeverity.INFO -> "Notice"
    }
    AppLanguage.FA -> when (severity) {
        AlertSeverity.CRITICAL -> "خطر فوری"
        AlertSeverity.WARNING -> "هشدار"
        AlertSeverity.INFO -> "اطلاع"
    }
}
