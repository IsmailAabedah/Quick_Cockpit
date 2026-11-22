package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ManualContactEntity
import com.example.media.PhoneProbeSummary
import com.example.model.AppLanguage
import com.example.model.BtCallPhase
import com.example.model.ConnectivityState
import com.example.model.LauncherSettings
import com.example.model.MediaState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors

@Composable
fun PhoneScreen(
    mediaState: MediaState,
    connectivity: ConnectivityState,
    probeSummary: PhoneProbeSummary,
    manualContacts: List<ManualContactEntity>,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onOpenFactoryBtDialer: () -> Unit,
    onOpenFactoryBtSettings: () -> Unit,
    onLaunchPhoneLink: () -> Unit,
    onExperimentalCallControl: () -> Unit,
    onAddManualContact: (String, String) -> Unit,
    onDeleteManualContact: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val lang = settings.language
    var nameInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }

    fun dialOrFactory(number: String) {
        try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(ctx.packageManager) != null) {
                ctx.startActivity(intent)
                return
            }
        } catch (_: Throwable) {
        }
        onOpenFactoryBtDialer()
    }

    val btConnectedNow = connectivity.bluetoothConnected || mediaState.btConnected
    val callPhaseText = when (mediaState.btCallPhase) {
        BtCallPhase.OUTGOING_OR_ACTIVE -> when (lang) {
            AppLanguage.AR -> "مكالمة نشطة"
            AppLanguage.EN -> "Active Call"
            AppLanguage.FA -> "تماس فعال"
        }
        BtCallPhase.ENDED -> when (lang) {
            AppLanguage.AR -> "انتهت المكالمة"
            AppLanguage.EN -> "Call Ended"
            AppLanguage.FA -> "تماس پایان یافت"
        }
        BtCallPhase.IDLE, BtCallPhase.UNKNOWN -> when (lang) {
            AppLanguage.AR -> "خامل"
            AppLanguage.EN -> "Idle"
            AppLanguage.FA -> "آماده"
        }
    }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val callColor = when (mediaState.btCallPhase) {
                    BtCallPhase.OUTGOING_OR_ACTIVE -> CockpitColors.StatusGood
                    BtCallPhase.ENDED -> CockpitColors.StatusWarning
                    BtCallPhase.IDLE, BtCallPhase.UNKNOWN -> CockpitColors.StatusMuted
                }
                val connLabel = if (btConnectedNow) {
                    when (lang) { AppLanguage.AR -> "متصل"; AppLanguage.EN -> "Connected"; AppLanguage.FA -> "متصل" }
                } else {
                    when (lang) { AppLanguage.AR -> "غير متصل"; AppLanguage.EN -> "Disconnected"; AppLanguage.FA -> "قطع" }
                }
                Text(
                    text = "${strings.mediaBt}: $connLabel • $callPhaseText",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = callColor
                )
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "جهات الاتصال: ${probeSummary.contactsSource} | السجل: ${probeSummary.callLogSource}"
                        AppLanguage.EN -> "Contacts: ${probeSummary.contactsSource} | Call Log: ${probeSummary.callLogSource}"
                        AppLanguage.FA -> "مخاطبین: ${probeSummary.contactsSource} | سابقه: ${probeSummary.callLogSource}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenFactoryBtDialer, modifier = Modifier.testTag("open_factory_dialer_btn")) {
                    Icon(Icons.Filled.Call, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.dialerBtn)
                }
                OutlinedButton(onClick = onOpenFactoryBtSettings) {
                    Icon(Icons.Filled.Bluetooth, contentDescription = strings.btSettingsBtn, modifier = Modifier.size(16.dp))
                }
                OutlinedButton(onClick = onLaunchPhoneLink) {
                    Icon(Icons.Filled.PhoneAndroid, contentDescription = strings.phoneLinkLaunch, modifier = Modifier.size(16.dp))
                }
                if (settings.experimentalCallControlEnabled) {
                    OutlinedButton(onClick = onExperimentalCallControl) {
                        Text(strings.answerEndCallBtn)
                    }
                }
            }
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "جهات الاتصال والمكالمات الأخيرة"
                            AppLanguage.EN -> "Discovered Contacts & Recent Calls"
                            AppLanguage.FA -> "مخاطبین و تماس‌های اخیر"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (probeSummary.contacts.isEmpty() && probeSummary.callLogs.isEmpty()) {
                    item {
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "لا يوفر النظام سجل جهات اتصال بلوتوث مباشرة على هذا الرأس. استخدم لوحة اتصال المصنع أو أضف أرقام الاتصال السريع."
                                AppLanguage.EN -> "No contacts/call logs exposed by GOC/Android providers on this unit. Use Factory BT Dialer or add quick-dial favorites."
                                AppLanguage.FA -> "سرویس بلوتوث لیست مخاطبین را در دسترس قرار نداده است. از شماره‌گیر کارخانه یا لیست سریع استفاده کنید."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(probeSummary.contacts) { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .clickable { if (c.number.isNotBlank()) dialOrFactory(c.number) }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(c.name.ifBlank { c.number }, fontWeight = FontWeight.Bold)
                                Text("${c.number} (${c.source})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Filled.Call, contentDescription = strings.dialerBtn, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    items(probeSummary.callLogs) { log ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                                .clickable { if (log.number.isNotBlank()) dialOrFactory(log.number) }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(log.name.ifBlank { log.number }, fontWeight = FontWeight.Medium)
                                Text("${log.number} (${log.source})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Filled.OpenInNew, contentDescription = null)
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "الاتصال السريع (محلي)"
                        AppLanguage.EN -> "Quick-Dial Favorites (Local)"
                        AppLanguage.FA -> "شماره‌گیری سریع (محلی)"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text(strings.contactNameHint) }, singleLine = true, modifier = Modifier.weight(0.45f))
                    OutlinedTextField(value = phoneInput, onValueChange = { phoneInput = it }, label = { Text(strings.phoneNumberHint) }, singleLine = true, modifier = Modifier.weight(0.55f))
                    IconButton(
                        onClick = {
                            if (nameInput.isNotBlank() && phoneInput.isNotBlank()) {
                                onAddManualContact(nameInput.trim(), phoneInput.trim())
                                nameInput = ""
                                phoneInput = ""
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = strings.addContactBtn)
                    }
                }
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(manualContacts, key = { it.id }) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .clickable { dialOrFactory(contact.phoneNumber) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.name, fontWeight = FontWeight.Bold)
                                Text(contact.phoneNumber, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row {
                                IconButton(onClick = { dialOrFactory(contact.phoneNumber) }, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Filled.Call, contentDescription = strings.dialerBtn, tint = CockpitColors.StatusGood)
                                }
                                IconButton(onClick = { onDeleteManualContact(contact.id) }, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Filled.Delete, contentDescription = strings.uninstallLabel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
