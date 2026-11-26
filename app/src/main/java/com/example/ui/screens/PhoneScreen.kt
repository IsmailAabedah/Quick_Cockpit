package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ManualContactEntity
import com.example.media.PhoneProbeSummary
import com.example.model.AppLanguage
import com.example.model.BtCallPhase
import com.example.model.ConnectivityState
import com.example.model.LauncherSettings
import com.example.model.MediaState
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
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
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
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

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth(),
            accentColor = primary,
            highlighted = btConnectedNow,
            contentPadding = if (compact) 8.dp else 12.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CockpitStatusPill(
                            label = "${strings.mediaBt}: $connLabel",
                            color = if (btConnectedNow) CockpitColors.StatusGood else CockpitColors.StatusMuted
                        )
                        CockpitStatusPill(label = callPhaseText, color = callColor)
                    }
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "جهات الاتصال: ${probeSummary.contactsSource} | السجل: ${probeSummary.callLogSource}"
                            AppLanguage.EN -> "Contacts: ${probeSummary.contactsSource} | Call Log: ${probeSummary.callLogSource}"
                            AppLanguage.FA -> "مخاطبین: ${probeSummary.contactsSource} | سابقه: ${probeSummary.callLogSource}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val btnHeight = if (compact) 38.dp else 42.dp
                    Button(
                        onClick = onOpenFactoryBtDialer,
                        contentPadding = PaddingValues(horizontal = if (compact) 10.dp else 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(btnHeight).testTag("open_factory_dialer_btn")
                    ) {
                        Icon(Icons.Filled.Call, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.dialerBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(onClick = onOpenFactoryBtSettings, modifier = Modifier.height(btnHeight), contentPadding = PaddingValues(horizontal = 10.dp)) {
                        Icon(Icons.Filled.Bluetooth, contentDescription = strings.btSettingsBtn, modifier = Modifier.size(16.dp))
                    }
                    OutlinedButton(onClick = onLaunchPhoneLink, modifier = Modifier.height(btnHeight), contentPadding = PaddingValues(horizontal = 10.dp)) {
                        Icon(Icons.Filled.PhoneAndroid, contentDescription = strings.phoneLinkLaunch, modifier = Modifier.size(16.dp))
                    }
                    if (settings.experimentalCallControlEnabled) {
                        OutlinedButton(onClick = onExperimentalCallControl, modifier = Modifier.height(btnHeight), contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Text(strings.answerEndCallBtn, maxLines = 1)
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
            CockpitGlassCard(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = metrics.cardPadding
            ) {
                CockpitSectionHeader(
                    title = when (lang) {
                        AppLanguage.AR -> "جهات الاتصال والمكالمات الأخيرة"
                        AppLanguage.EN -> "Contacts & Recent Calls"
                        AppLanguage.FA -> "مخاطبین و تماس‌های اخیر"
                    },
                    badge = "${probeSummary.contacts.size + probeSummary.callLogs.size}"
                )
                Spacer(Modifier.height(6.dp))
                if (probeSummary.contacts.isEmpty() && probeSummary.callLogs.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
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
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(probeSummary.contacts) { c ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                                    .clickable { if (c.number.isNotBlank()) dialOrFactory(c.number) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(c.name.ifBlank { c.number }, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${c.number} (${c.source})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Filled.Call, contentDescription = strings.dialerBtn, tint = primary)
                            }
                        }
                        items(probeSummary.callLogs) { log ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
                                    .clickable { if (log.number.isNotBlank()) dialOrFactory(log.number) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(log.name.ifBlank { log.number }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${log.number} (${log.source})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Filled.OpenInNew, contentDescription = null)
                            }
                        }
                    }
                }
            }

            CockpitGlassCard(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = metrics.cardPadding
            ) {
                CockpitSectionHeader(
                    title = when (lang) {
                        AppLanguage.AR -> "الاتصال السريع (محلي)"
                        AppLanguage.EN -> "Quick-Dial Favorites"
                        AppLanguage.FA -> "شماره‌گیری سریع"
                    },
                    badge = "${manualContacts.size}"
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text(strings.contactNameHint, maxLines = 1) }, singleLine = true, modifier = Modifier.weight(0.45f))
                    OutlinedTextField(value = phoneInput, onValueChange = { phoneInput = it }, label = { Text(strings.phoneNumberHint, maxLines = 1) }, singleLine = true, modifier = Modifier.weight(0.55f))
                    IconButton(
                        onClick = {
                            if (nameInput.isNotBlank() && phoneInput.isNotBlank()) {
                                onAddManualContact(nameInput.trim(), phoneInput.trim())
                                nameInput = ""
                                phoneInput = ""
                            }
                        },
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(primary.copy(alpha = 0.18f))
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = strings.addContactBtn, tint = primary)
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (manualContacts.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "أضف أرقام الطوارئ أو العائلة للاتصال السريع بنقرة واحدة"
                                AppLanguage.EN -> "Add family or quick-dial numbers above for one-tap calling"
                                AppLanguage.FA -> "شماره‌های ضروری را برای تماس تک‌لمسی اضافه کنید"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(manualContacts, key = { it.id }) { contact ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .clickable { dialOrFactory(contact.phoneNumber) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(contact.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(contact.phoneNumber, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row {
                                    IconButton(onClick = { dialOrFactory(contact.phoneNumber) }, modifier = Modifier.size(40.dp)) {
                                        Icon(Icons.Filled.Call, contentDescription = strings.dialerBtn, tint = CockpitColors.StatusGood)
                                    }
                                    IconButton(onClick = { onDeleteManualContact(contact.id) }, modifier = Modifier.size(40.dp)) {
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
}
