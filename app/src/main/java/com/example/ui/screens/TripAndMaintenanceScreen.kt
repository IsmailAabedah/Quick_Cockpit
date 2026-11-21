package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FuelLogEntity
import com.example.data.MaintenanceEntity
import com.example.data.TripEntity
import com.example.model.FactoryMaintenanceReminder
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.OdometerPreference
import com.example.model.VehicleState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import java.util.Locale

@Composable
fun TripAndMaintenanceScreen(
    vehicleState: VehicleState,
    liveTrip: LiveTripMetrics,
    tripHistory: List<TripEntity>,
    fuelLogs: List<FuelLogEntity>,
    maintenanceItems: List<MaintenanceEntity>,
    factoryReminders: List<FactoryMaintenanceReminder>,
    zeroToHundredMs: Long?,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onStartTrip: () -> Unit,
    onEndTrip: () -> Unit,
    onResetTrip: () -> Unit,
    onArmZeroToHundred: () -> Unit,
    onClearTrips: () -> Unit,
    onAddFuelLog: (Double, Double?, Double, Boolean, String) -> Unit,
    onDeleteFuelLog: (Long) -> Unit,
    onUpdateMaintenance: (MaintenanceEntity) -> Unit,
    onMarkServiced: (MaintenanceEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Trips, 1=Fuel, 2=Maintenance

    val currentOdoKm = when (settings.odometerPreference) {
        OdometerPreference.BCM_ONLY -> vehicleState.odometerBcmKm.value
        OdometerPreference.ICM_ONLY -> vehicleState.odometerIcmKm.value
        OdometerPreference.AUTO_ICM_FIRST -> vehicleState.odometerIcmKm.value ?: vehicleState.odometerBcmKm.value
    }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                label = { Text(strings.tripCurrent) },
                modifier = Modifier.testTag("tab_trips")
            )
            FilterChip(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                label = { Text(strings.fuelLogTitle) },
                modifier = Modifier.testTag("tab_fuel")
            )
            FilterChip(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                label = { Text(strings.maintenanceTitle) },
                modifier = Modifier.testTag("tab_maintenance")
            )
        }

        when (selectedTab) {
            0 -> TripsTab(
                vehicleState = vehicleState,
                liveTrip = liveTrip,
                tripHistory = tripHistory,
                zeroToHundredMs = zeroToHundredMs,
                settings = settings,
                strings = strings,
                onStartTrip = onStartTrip,
                onEndTrip = onEndTrip,
                onResetTrip = onResetTrip,
                onArmZeroToHundred = onArmZeroToHundred,
                onClearTrips = onClearTrips
            )
            1 -> FuelLogTab(
                currentOdoKm = currentOdoKm,
                fuelLogs = fuelLogs,
                settings = settings,
                strings = strings,
                onAddFuelLog = onAddFuelLog,
                onDeleteFuelLog = onDeleteFuelLog
            )
            else -> MaintenanceTab(
                currentOdoKm = currentOdoKm,
                items = maintenanceItems,
                factoryReminders = factoryReminders,
                settings = settings,
                strings = strings,
                onUpdateItem = onUpdateMaintenance,
                onMarkServiced = onMarkServiced
            )
        }
    }
}

@Composable
private fun TripsTab(
    vehicleState: VehicleState,
    liveTrip: LiveTripMetrics,
    tripHistory: List<TripEntity>,
    zeroToHundredMs: Long?,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onStartTrip: () -> Unit,
    onEndTrip: () -> Unit,
    onResetTrip: () -> Unit,
    onArmZeroToHundred: () -> Unit,
    onClearTrips: () -> Unit
) {
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Left: Live trip + 0-100 track test + last parking GPS
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(strings.tripCurrent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TripStat(strings.tripDistance, NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", liveTrip.distanceKm), settings.numeralStyle))
                TripStat(strings.tripAvgSpeed, NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", liveTrip.averageSpeedKmh), settings.numeralStyle))
                TripStat(strings.tripMaxSpeed, NumeralFormatter.formatDigits("${liveTrip.maxSpeedKmh}", settings.numeralStyle))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TripStat(strings.tripIgnitionTime, NumeralFormatter.formatDuration(liveTrip.ignitionElapsedSec, settings.numeralStyle))
                TripStat(strings.tripEngineTime, NumeralFormatter.formatDuration(liveTrip.engineRunningSec, settings.numeralStyle))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!liveTrip.isActive) {
                    Button(onClick = onStartTrip, modifier = Modifier.weight(1f)) { Text("Start") }
                } else {
                    OutlinedButton(onClick = onEndTrip, modifier = Modifier.weight(1f)) { Text("End") }
                }
                OutlinedButton(onClick = onResetTrip, modifier = Modifier.weight(1f)) { Text("Reset") }
            }

            // Optional 0-100 km/h test (private track only, armed only at 0 km/h)
            val isStopped = (vehicleState.speedKmh.value ?: -1) == 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.zeroToHundredTitle, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = zeroToHundredMs?.let {
                            NumeralFormatter.formatDigits(String.format(Locale.US, "%.2f s", it / 1000.0), settings.numeralStyle)
                        } ?: if (isStopped) "Ready at 0 km/h" else "Stop car to arm",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedButton(onClick = onArmZeroToHundred, enabled = isStopped) {
                    Icon(Icons.Filled.Timer, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Arm")
                }
            }

            val parkedTrip = tripHistory.firstOrNull { it.endLat != null && it.endLon != null }
            if (parkedTrip != null) {
                Text(
                    text = "Last Parking GPS: ${String.format(Locale.US, "%.5f, %.5f", parkedTrip.endLat, parkedTrip.endLon)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Right: Trip history
        Column(
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(strings.tripHistory, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (tripHistory.isNotEmpty()) {
                    TextButton(onClick = onClearTrips) { Text("Clear") }
                }
            }
            if (tripHistory.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(strings.unavailable, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(tripHistory, key = { it.id }) { trip ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = NumeralFormatter.formatDate(trip.startTimeMs, settings.calendarType, settings.language, settings.numeralStyle),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${strings.tripIgnitionTime}: ${NumeralFormatter.formatDuration(trip.ignitionDurationSec, settings.numeralStyle)} | ${strings.tripEngineTime}: ${NumeralFormatter.formatDuration(trip.engineRunningDurationSec, settings.numeralStyle)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", trip.distanceKm), settings.numeralStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Max ${NumeralFormatter.formatDigits("${trip.maxSpeedKmh}", settings.numeralStyle)}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TripStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontFamily = DigitalSpeedFontFamily, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FuelLogTab(
    currentOdoKm: Double?,
    fuelLogs: List<FuelLogEntity>,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onAddFuelLog: (Double, Double?, Double, Boolean, String) -> Unit,
    onDeleteFuelLog: (Long) -> Unit
) {
    var litersText by remember { mutableStateOf("") }
    var costText by remember { mutableStateOf("") }
    var odoText by remember(currentOdoKm) {
        mutableStateOf(currentOdoKm?.let { String.format(Locale.US, "%.0f", it) } ?: "")
    }
    var fullTank by remember { mutableStateOf(true) }
    var noteText by remember { mutableStateOf("") }

    // Compute L/100km between consecutive full-tank logs
    val fullSorted = remember(fuelLogs) {
        fuelLogs.filter { it.fullTank }.sortedBy { it.odometerKm }
    }
    val avgLPer100 = remember(fullSorted) {
        if (fullSorted.size >= 2) {
            val first = fullSorted.first()
            val last = fullSorted.last()
            val km = last.odometerKm - first.odometerKm
            val totalLiters = fullSorted.drop(1).sumOf { it.liters }
            if (km > 10.0) (totalLiters / km) * 100.0 else null
        } else null
    }

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(strings.addFuelLog, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = litersText, onValueChange = { litersText = it }, label = { Text("Liters") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = odoText, onValueChange = { odoText = it }, label = { Text("ODO km") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = costText, onValueChange = { costText = it }, label = { Text("Cost (opt)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = noteText, onValueChange = { noteText = it }, label = { Text("Note") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = fullTank, onCheckedChange = { fullTank = it })
                    Text("Full tank")
                }
                Button(
                    onClick = {
                        val l = litersText.toDoubleOrNull()
                        val o = odoText.toDoubleOrNull()
                        if (l != null && l > 0 && o != null && o >= 0) {
                            onAddFuelLog(l, costText.toDoubleOrNull(), o, fullTank, noteText.trim())
                            litersText = ""
                            costText = ""
                            noteText = ""
                        }
                    },
                    modifier = Modifier.testTag("save_fuel_log_btn")
                ) {
                    Icon(Icons.Filled.LocalGasStation, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save")
                }
            }
            avgLPer100?.let { avg ->
                Text(
                    text = "Avg Consumption: ${NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f L/100km", avg), settings.numeralStyle)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CockpitColors.StatusGood
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1.05f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item { Text(strings.fuelLogTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (fuelLogs.isEmpty()) {
                item { Text(strings.unavailable, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(fuelLogs, key = { it.id }) { log ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f L", log.liters), settings.numeralStyle)} @ ${NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f km", log.odometerKm), settings.numeralStyle)}",
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = NumeralFormatter.formatDate(log.timestampMs, settings.calendarType, settings.language, settings.numeralStyle) +
                                    if (log.note.isNotBlank()) " • ${log.note}" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteFuelLog(log.id) }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MaintenanceTab(
    currentOdoKm: Double?,
    items: List<MaintenanceEntity>,
    factoryReminders: List<FactoryMaintenanceReminder>,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onUpdateItem: (MaintenanceEntity) -> Unit,
    onMarkServiced: (MaintenanceEntity) -> Unit
) {
    var editingItem by remember { mutableStateOf<MaintenanceEntity?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Factory Settings.System maintenance reminders
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(strings.factoryRemindersTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                if (factoryReminders.isEmpty()) {
                    Text(
                        text = "No ZhongHong factory reminder keys populated in Settings.System.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    factoryReminders.forEach { r ->
                        val title = strings.maintNames[r.labelKey] ?: r.labelKey
                        val remStr = r.remainingKm?.let { "${it} km remaining" } ?: "Odometer unavailable"
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(title, fontWeight = FontWeight.Medium)
                            Text("Interval ${r.targetIntervalKm} km • $remStr", color = CockpitColors.StatusInfo)
                        }
                    }
                }
            }
        }

        // 26-item Saipa Quick local maintenance book
        items(items, key = { it.id }) { item ->
            val title = item.customTitle.ifBlank { strings.maintNames[item.titleKey] ?: item.titleKey }
            val kmRemaining = if (item.intervalKm != null && item.lastServiceOdoKm != null && currentOdoKm != null) {
                (item.lastServiceOdoKm + item.intervalKm - currentOdoKm).toInt()
            } else null

            val statusColor = when {
                kmRemaining == null && item.intervalKm == null -> CockpitColors.StatusMuted
                kmRemaining != null && kmRemaining <= 0 -> CockpitColors.StatusCritical
                kmRemaining != null && kmRemaining <= 500 -> CockpitColors.StatusWarning
                else -> CockpitColors.StatusGood
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { editingItem = item }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${item.sortOrder}. $title", fontWeight = FontWeight.Bold)
                    val subtitle = buildString {
                        if (item.intervalKm != null) append("Every ${item.intervalKm} km")
                        else append("Tap to configure schedule")
                        if (item.lastServiceOdoKm != null) append(" • Last ${item.lastServiceOdoKm.toInt()} km")
                        if (kmRemaining != null) append(" • Remaining: $kmRemaining km")
                    }
                    Text(subtitle, style = MaterialTheme.typography.labelMedium, color = statusColor)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { editingItem = item }) { Text("Edit") }
                    Button(onClick = { onMarkServiced(item) }) {
                        Icon(Icons.Filled.CheckCircle, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.markServiced)
                    }
                }
            }
        }
    }

    editingItem?.let { target ->
        var intervalKmText by remember(target.id) { mutableStateOf(target.intervalKm?.toString() ?: "") }
        var intervalDaysText by remember(target.id) { mutableStateOf(target.intervalDays?.toString() ?: "") }
        var lastOdoText by remember(target.id) { mutableStateOf(target.lastServiceOdoKm?.toInt()?.toString() ?: "") }
        var notesText by remember(target.id) { mutableStateOf(target.notes) }
        val title = target.customTitle.ifBlank { strings.maintNames[target.titleKey] ?: target.titleKey }

        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = intervalKmText, onValueChange = { intervalKmText = it }, label = { Text("Interval (km)") }, singleLine = true)
                    OutlinedTextField(value = intervalDaysText, onValueChange = { intervalDaysText = it }, label = { Text("Interval (days)") }, singleLine = true)
                    OutlinedTextField(value = lastOdoText, onValueChange = { lastOdoText = it }, label = { Text("Last Service ODO (km)") }, singleLine = true)
                    OutlinedTextField(value = notesText, onValueChange = { notesText = it }, label = { Text("Notes / Part Number") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateItem(
                        target.copy(
                            intervalKm = intervalKmText.toIntOrNull(),
                            intervalDays = intervalDaysText.toIntOrNull(),
                            lastServiceOdoKm = lastOdoText.toDoubleOrNull(),
                            notes = notesText.trim()
                        )
                    )
                    editingItem = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) { Text(strings.cancelPreview) }
            }
        )
    }
}
