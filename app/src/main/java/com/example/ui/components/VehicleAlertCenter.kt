package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.window.Dialog
import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.VehicleState
import com.example.model.sortActiveAlertsForDisplay
import com.example.ui.alerts.AlertPresentation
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
    onOpenAlert: (ActiveAlert) -> Unit,
    modifier: Modifier = Modifier
) {
    var dialogVisible by rememberSaveable { mutableStateOf(false) }
    val orderedAlerts = remember(activeAlerts) { sortActiveAlertsForDisplay(activeAlerts) }
    val topAlert = orderedAlerts.firstOrNull()

    AnimatedVisibility(
        visible = topAlert != null,
        modifier = modifier.fillMaxWidth(),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        val alert = topAlert ?: return@AnimatedVisibility
        val tint = alertSeverityColor(alert.severity)
        val presentation = remember(alert, vehicleState, settings, strings) {
            presentVehicleAlert(alert, vehicleState, settings, strings)
        }
        val count = NumeralFormatter.formatDigits(orderedAlerts.size.toString(), settings.numeralStyle)
        val spokenLabel = "${severityLabel(alert.severity, settings.language)}: ${presentation.title}. ${orderedAlerts.size}"

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vehicle_alert_global_banner")
                .semantics {
                    role = Role.Button
                    contentDescription = spokenLabel
                }
                .clickable { dialogVisible = true },
            shape = RoundedCornerShape(11.dp),
            color = tint.copy(alpha = 0.13f),
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .border(1.dp, tint.copy(alpha = 0.48f), RoundedCornerShape(11.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = severityLabel(alert.severity, settings.language),
                        style = MaterialTheme.typography.labelSmall,
                        color = tint,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = presentation.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (orderedAlerts.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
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

    if (dialogVisible) {
        VehicleAlertCenterDialog(
            alerts = orderedAlerts,
            vehicleState = vehicleState,
            settings = settings,
            strings = strings,
            onDismiss = { dialogVisible = false },
            onOpenAlert = { alert ->
                dialogVisible = false
                onOpenAlert(alert)
            }
        )
    }
}

@Composable
private fun VehicleAlertCenterDialog(
    alerts: List<ActiveAlert>,
    vehicleState: VehicleState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onDismiss: () -> Unit,
    onOpenAlert: (ActiveAlert) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp)
                .testTag("vehicle_alert_center_dialog"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = strings.activeAlertsTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = alertCountSummary(alerts.size, settings.language, settings.numeralStyle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = closeLabel(settings.language),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (alerts.isEmpty()) {
                    Text(
                        text = strings.noActiveAlerts,
                        modifier = Modifier.padding(vertical = 18.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    alerts.forEach { alert ->
                        val presentation = remember(alert, vehicleState, settings, strings) {
                            presentVehicleAlert(alert, vehicleState, settings, strings)
                        }
                        AlertCenterItem(
                            alert = alert,
                            presentation = presentation,
                            language = settings.language,
                            onClick = { onOpenAlert(alert) }
                        )
                    }
                }

                Text(
                    text = centerHint(settings.language),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun AlertCenterItem(
    alert: ActiveAlert,
    presentation: AlertPresentation,
    language: AppLanguage,
    onClick: () -> Unit
) {
    val tint = alertSeverityColor(alert.severity)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vehicle_alert_item_${alert.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tint)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = presentation.title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = severityLabel(alert.severity, language),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = tint,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                Text(
                    text = presentation.guidance,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                presentation.affectedWheels?.let { detail ->
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tint
                    )
                }
                presentation.experimentalNotice?.let { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
            Text(
                text = "›",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 22.sp,
                lineHeight = 22.sp
            )
        }
    }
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

private fun alertCountSummary(count: Int, language: AppLanguage, numeralStyle: com.example.model.NumeralStyle): String {
    val formatted = NumeralFormatter.formatDigits(count.toString(), numeralStyle)
    return when (language) {
        AppLanguage.AR -> "$formatted تنبيه نشط"
        AppLanguage.EN -> "$formatted active alert(s)"
        AppLanguage.FA -> "$formatted هشدار فعال"
    }
}

private fun closeLabel(language: AppLanguage): String = when (language) {
    AppLanguage.AR -> "إغلاق"
    AppLanguage.EN -> "Close"
    AppLanguage.FA -> "بستن"
}

private fun centerHint(language: AppLanguage): String = when (language) {
    AppLanguage.AR -> "اضغط على أي تنبيه لفتح صفحة التفاصيل المرتبطة به."
    AppLanguage.EN -> "Select an alert to open the related vehicle details."
    AppLanguage.FA -> "برای مشاهده جزئیات مرتبط، هشدار را انتخاب کنید."
}
