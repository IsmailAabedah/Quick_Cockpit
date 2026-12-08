package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.os.SystemClock
import kotlinx.coroutines.delay
import java.util.Locale
import com.example.media.DiscoveredCallLogEntry
import com.example.media.DiscoveredContact
import com.example.media.PhoneDataStatus
import com.example.media.PhoneFavorite
import com.example.media.PhoneProbeSummary
import com.example.model.BluetoothConnectionStatus
import com.example.media.PhoneSerialCommand
import com.example.media.PhoneNumberPolicy
import com.example.model.AppLanguage
import com.example.model.BtCallPhase
import com.example.model.LauncherSettings
import com.example.model.MediaState

private enum class PhoneLibraryTab { CONTACTS, HISTORY, FAVORITES }

@Composable
fun PhoneScreen(
    mediaState: MediaState,
    probeSummary: PhoneProbeSummary,
    favorites: List<PhoneFavorite>,
    settings: LauncherSettings,
    directControlAvailable: Boolean,
    directControlProbeComplete: Boolean,
    replaceLeadingPlusWith00: Boolean,
    callStartedAtElapsedMs: Long?,
    onPlusModeChange: (Boolean) -> Unit,
    onOpenFactoryBtDialer: () -> Unit,
    onOpenFactoryBtSettings: () -> Unit,
    onLaunchPhoneLink: () -> Unit,
    onDialNumber: (String, Boolean) -> Unit,
    onCallCommand: (PhoneSerialCommand) -> Unit,
    onAddFavorite: (String, String) -> Unit,
    onUpdateFavorite: (Long, String, String) -> Unit,
    onDeleteFavorite: (Long) -> Unit,
    onRefreshPhoneData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val arabic = settings.language == AppLanguage.AR
    val persian = settings.language == AppLanguage.FA
    val phoneConnected = probeSummary.connectionStatus == BluetoothConnectionStatus.CONNECTED
    val phoneDisconnected = probeSummary.connectionStatus == BluetoothConnectionStatus.DISCONNECTED
    val phoneConnectionUnknown = probeSummary.connectionStatus == BluetoothConnectionStatus.UNKNOWN
    val canControl = phoneConnected && probeSummary.phoneAddressAvailable &&
        directControlProbeComplete && directControlAvailable
    val confirmedCallActive = mediaState.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE && phoneConnected
    val callDurationMs by produceState(initialValue = 0L, confirmedCallActive, callStartedAtElapsedMs) {
        if (confirmedCallActive && callStartedAtElapsedMs != null) {
            while (true) {
                value = (SystemClock.elapsedRealtime() - callStartedAtElapsedMs).coerceAtLeast(0L)
                delay(1_000L)
            }
        } else {
            value = 0L
        }
    }
    val totalCallSeconds = callDurationMs / 1_000L
    val formattedCallDuration = String.format(
        Locale.US,
        "%02d:%02d",
        totalCallSeconds / 60L,
        totalCallSeconds % 60L
    )
    var dialNumber by remember { mutableStateOf("") }
    var contactsQuery by remember { mutableStateOf("") }
    var historyQuery by remember { mutableStateOf("") }
    var favoriteName by remember { mutableStateOf("") }
    var favoriteNumber by remember { mutableStateOf("") }
    var editingFavoriteId by remember { mutableStateOf<Long?>(null) }
    var showFavoriteDialog by remember { mutableStateOf(false) }
    var dialOptionsExpanded by remember { mutableStateOf(false) }
    var pendingDialNumber by remember { mutableStateOf<String?>(null) }
    var pendingConfirmedCommand by remember { mutableStateOf<PhoneSerialCommand?>(null) }
    var showAdvancedWarning by remember { mutableStateOf(false) }
    var advancedCommandsAcknowledged by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(PhoneLibraryTab.CONTACTS) }

    fun tr(ar: String, en: String, fa: String) = when {
        arabic -> ar
        persian -> fa
        else -> en
    }

    fun dial(number: String) {
        if (canControl && number.isNotBlank()) pendingDialNumber = number
    }

    fun dismissFavoriteDialog() {
        showFavoriteDialog = false
        favoriteName = ""
        favoriteNumber = ""
        editingFavoriteId = null
    }

    val contacts = remember(probeSummary.contacts, contactsQuery) {
        filterPhoneContacts(probeSummary.contacts, contactsQuery)
    }
    val callLogs = remember(probeSummary.callLogs, historyQuery) {
        filterPhoneCallLogs(probeSummary.callLogs, historyQuery)
    }
    val favoriteNumbers = remember(favorites) {
        favorites.mapNotNull { PhoneNumberPolicy.normalize(it.number) }.toSet()
    }
    val normalizedFavoriteNumber = PhoneNumberPolicy.normalize(favoriteNumber)
    val favoriteAlreadySaved = isPhoneFavoriteNumberDuplicate(favorites, favoriteNumber, editingFavoriteId)
    val fallbackFavorites = remember(favorites, contactsQuery) {
        val term = contactsQuery.trim()
        if (term.isEmpty()) favorites else favorites.filter {
            it.name.contains(term, ignoreCase = true) || it.number.contains(term, ignoreCase = true)
        }
    }

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(15.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
            tonalElevation = 2.dp
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(
                        when {
                            phoneConnected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            phoneDisconnected -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)
                        }
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Bluetooth, null,
                        tint = when {
                            phoneConnected -> MaterialTheme.colorScheme.primary
                            phoneDisconnected -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        when {
                            phoneConnected -> tr("الهاتف متصل", "Phone connected", "تلفن متصل است")
                            phoneDisconnected -> tr("الهاتف غير متصل", "Phone disconnected", "تلفن متصل نیست")
                            else -> tr("جارٍ التحقق من الاتصال", "Checking connection", "در حال بررسی اتصال")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            phoneConnected -> MaterialTheme.colorScheme.primary
                            phoneDisconnected -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
                if (phoneConnected) {
                    probeSummary.signalLevel?.let { level ->
                        PhoneSignalIndicator(
                            level = level,
                            description = tr(
                                "قوة إشارة الهاتف: $level من 5",
                                "Phone signal strength: $level of 5",
                                "قدرت آنتن تلفن: $level از ۵"
                            )
                        )
                    }
                    probeSummary.batteryLevel?.let { level ->
                        PhoneBatteryIndicator(
                            level = level,
                            description = tr(
                                "مستوى بطارية الهاتف: $level من 5",
                                "Phone battery level: $level of 5",
                                "سطح باتری تلفن: $level از ۵"
                            )
                        )
                    }
                }
                // This recovery shortcut remains enabled so a disconnected phone can be reconnected.
                IconButton(onClick = onOpenFactoryBtSettings, modifier = Modifier.size(38.dp).testTag("phone_bt_settings")) {
                    Icon(Icons.Filled.Bluetooth, tr("إعدادات البلوتوث", "Bluetooth settings", "تنظیمات بلوتوث"))
                }
                IconButton(
                    onClick = onOpenFactoryBtDialer,
                    enabled = canControl,
                    modifier = Modifier.size(38.dp).testTag("open_factory_dialer_btn")
                ) {
                    Icon(Icons.Filled.PhoneAndroid, tr("لوحة المصنع", "Factory phone", "شماره‌گیر کارخانه"))
                }
                IconButton(onClick = onLaunchPhoneLink, enabled = phoneConnected && probeSummary.phoneAddressAvailable, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.SwapHoriz, "Phone Link")
                }
            }
        }

        if (confirmedCallActive) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(13.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Filled.Call, null, tint = MaterialTheme.colorScheme.primary)
                    Text("${tr("مكالمة جارية", "Call in progress", "تماس در حال انجام")} · $formattedCallDuration", Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1)
                    OutlinedButton(onClick = { onCallCommand(PhoneSerialCommand.MUTE_MICROPHONE) }, enabled = canControl, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Icon(Icons.Filled.MicOff, null, Modifier.size(14.dp)); Text(tr("كتم", "Mute", "قطع"))
                    }
                    OutlinedButton(onClick = { onCallCommand(PhoneSerialCommand.UNMUTE_MICROPHONE) }, enabled = canControl, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Icon(Icons.Filled.Mic, null, Modifier.size(14.dp)); Text(tr("فتح", "Unmute", "وصل"))
                    }
                    OutlinedButton(onClick = { onCallCommand(PhoneSerialCommand.AUDIO_TO_PHONE) }, enabled = canControl, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Text(tr("الهاتف", "Phone", "تلفن"))
                    }
                    OutlinedButton(onClick = { onCallCommand(PhoneSerialCommand.AUDIO_TO_CAR) }, enabled = canControl, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Text(tr("السيارة", "Car", "خودرو"))
                    }
                    Button(onClick = { onCallCommand(PhoneSerialCommand.END_CALL) }, enabled = canControl, contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)) {
                        Icon(Icons.Filled.CallEnd, null, Modifier.size(14.dp)); Text(tr("إنهاء", "End", "پایان"))
                    }
                }
            }
        }

        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Surface(
                Modifier.weight(1.02f).fillMaxHeight(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                tonalElevation = 1.dp
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        Modifier.fillMaxWidth().height(26.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(Modifier.weight(1f))
                        Box {
                            IconButton(
                                onClick = { dialOptionsExpanded = true },
                                modifier = Modifier.size(27.dp)
                            ) {
                                Icon(Icons.Filled.MoreVert, tr("خيارات الاتصال", "Dial options", "گزینه‌های شماره‌گیری"), modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(
                                expanded = dialOptionsExpanded,
                                onDismissRequest = { dialOptionsExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (!replaceLeadingPlusWith00) "✓ " + tr("إرسال + كما هي", "Send + as-is", "ارسال + بدون تغییر")
                                            else tr("إرسال + كما هي", "Send + as-is", "ارسال + بدون تغییر")
                                        )
                                    },
                                    onClick = {
                                        onPlusModeChange(false)
                                        dialOptionsExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (replaceLeadingPlusWith00) "✓ " + tr("تحويل + إلى 00", "Convert + to 00", "تبدیل + به 00")
                                            else tr("تحويل + إلى 00", "Convert + to 00", "تبدیل + به 00")
                                        )
                                    },
                                    onClick = {
                                        onPlusModeChange(true)
                                        dialOptionsExpanded = false
                                    }
                                )
                                if (!advancedCommandsAcknowledged) {
                                    DropdownMenuItem(
                                        text = { Text(tr("خيارات الهاتف المتقدمة…", "Advanced phone options…", "گزینه‌های پیشرفته تلفن…")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            showAdvancedWarning = true
                                        }
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text(tr("رد المكالمة الواردة يدويًا", "Manually answer incoming call", "پاسخ دستی به تماس")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.ANSWER_INCOMING
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("رفض المكالمة الواردة يدويًا", "Manually reject incoming call", "رد دستی تماس")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.REJECT_INCOMING
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("بدء وضع الاقتران", "Start pairing mode", "شروع حالت جفت‌سازی")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.START_PAIRING_MODE
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("إلغاء وضع الاقتران", "Cancel pairing mode", "لغو حالت جفت‌سازی")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.CANCEL_PAIRING_MODE
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("بدء البحث عن جهاز", "Start device search", "شروع جست‌وجوی دستگاه")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.START_DEVICE_SEARCH
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("إيقاف البحث عن جهاز", "Stop device search", "توقف جست‌وجوی دستگاه")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.STOP_DEVICE_SEARCH
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().height(42.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f))
                            .padding(start = 9.dp, end = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = dialNumber,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                textDirection = TextDirection.Ltr
                            ),
                            modifier = Modifier.weight(1f).testTag("phone_number_display"),
                            decorationBox = { inner ->
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    if (dialNumber.isEmpty()) {
                                        Text(
                                            tr("أدخل الرقم", "Enter number", "شماره را وارد کنید"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    inner()
                                }
                            }
                        )
                        IconButton(
                            onClick = { dialNumber = dialNumber.dropLast(1) },
                            enabled = canControl && dialNumber.isNotEmpty(),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Filled.Backspace, contentDescription = tr("حذف", "Delete", "حذف"), modifier = Modifier.size(17.dp))
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            PHONE_DIAL_PAD_ROWS.forEachIndexed { rowIndex, row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    row.forEachIndexed { columnIndex, key ->
                                        OutlinedButton(
                                            onClick = {
                                                if (key == "⌫") dialNumber = dialNumber.dropLast(1)
                                                else if (dialNumber.length < 24 && (key != "+" || dialNumber.isEmpty())) dialNumber += key
                                            },
                                            enabled = canControl,
                                            modifier = Modifier.weight(1f).height(32.dp).testTag("phone_key_${rowIndex}_${columnIndex}"),
                                            contentPadding = PaddingValues(0.dp),
                                            shape = RoundedCornerShape(9.dp)
                                        ) { Text(key, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { dial(dialNumber) },
                            enabled = canControl && dialNumber.isNotBlank(),
                            modifier = Modifier.weight(1.35f).height(36.dp).testTag("phone_dial_button"),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Filled.Call, null, Modifier.size(16.dp)); Spacer(Modifier.width(3.dp))
                            Text(tr("اتصال", "Call", "تماس"))
                        }
                        OutlinedButton(
                            onClick = { pendingConfirmedCommand = PhoneSerialCommand.REDIAL_LAST },
                            enabled = canControl,
                            modifier = Modifier.weight(1f).height(36.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Filled.CallMade, null, Modifier.size(15.dp)); Text(tr("إعادة", "Redial", "مجدد"))
                        }
                    }
                }
            }

            Surface(
                Modifier.weight(1.28f).fillMaxHeight(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                tonalElevation = 1.dp
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(tab == PhoneLibraryTab.CONTACTS, { tab = PhoneLibraryTab.CONTACTS }, label = { Text(tr("الأسماء", "Contacts", "مخاطبین"), maxLines = 1) }, modifier = Modifier.weight(1f))
                        FilterChip(tab == PhoneLibraryTab.HISTORY, { tab = PhoneLibraryTab.HISTORY }, label = { Text(tr("السجل", "History", "تماس‌ها"), maxLines = 1) }, modifier = Modifier.weight(1f))
                        FilterChip(tab == PhoneLibraryTab.FAVORITES, { tab = PhoneLibraryTab.FAVORITES }, label = { Text(tr("المفضلة", "Favorites", "برگزیده"), maxLines = 1) }, modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = onRefreshPhoneData,
                            enabled = phoneConnected && probeSummary.phoneAddressAvailable &&
                                probeSummary.contactsStatus != PhoneDataStatus.LOADING &&
                                probeSummary.callLogStatus != PhoneDataStatus.LOADING,
                            modifier = Modifier.size(34.dp).testTag("phone_refresh_data")
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = tr("تحديث الأسماء والسجل", "Refresh contacts and call history", "به‌روزرسانی مخاطبین و سابقه تماس"),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (tab == PhoneLibraryTab.FAVORITES) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    tr("جهات الاتصال المفضلة", "Favorite contacts", "مخاطبین برگزیده"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    tr(
                                        "${favorites.size} جهة محفوظة على الجهاز",
                                        "${favorites.size} saved on this device",
                                        "${favorites.size} مخاطب ذخیره‌شده در دستگاه"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = {
                                    editingFavoriteId = null
                                    favoriteName = ""
                                    favoriteNumber = ""
                                    showFavoriteDialog = true
                                },
                                modifier = Modifier.height(38.dp).testTag("phone_favorite_open_add"),
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(11.dp)
                            ) {
                                Icon(Icons.Filled.Add, null, Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("إضافة", "Add", "افزودن"))
                            }
                        }
                    } else {
                        val activeQuery = if (tab == PhoneLibraryTab.CONTACTS) contactsQuery else historyQuery
                        OutlinedTextField(
                            activeQuery,
                            { value ->
                                if (tab == PhoneLibraryTab.CONTACTS) contactsQuery = value else historyQuery = value
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(
                                if (tab == PhoneLibraryTab.CONTACTS) "phone_contacts_search" else "phone_history_search"
                            ),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall,
                            leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(17.dp)) },
                            placeholder = {
                                Text(
                                    if (tab == PhoneLibraryTab.CONTACTS) {
                                        tr("بحث في دفتر الأسماء بالاسم أو الرقم", "Search contacts by name or number", "جست‌وجوی مخاطبین با نام یا شماره")
                                    } else {
                                        tr("بحث في سجل المكالمات بالاسم أو الرقم", "Search call history by name or number", "جست‌وجو در سابقه تماس با نام یا شماره")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        )
                    }

                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            tab == PhoneLibraryTab.FAVORITES -> {
                                Column(Modifier.fillMaxSize()) {
                                    if (favorites.isEmpty()) {
                                        Box(
                                            Modifier.weight(1f).fillMaxWidth(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                tr(
                                                    "لا توجد جهات مفضلة بعد. استخدم زر «إضافة» لإدخال الاسم والرقم، أو أضف جهة من دفتر الأسماء.",
                                                    "No favorites yet. Use Add to enter a name and number, or add someone from Contacts.",
                                                    "هنوز مخاطب برگزیده‌ای ندارید. از «افزودن» استفاده کنید یا مخاطبی را از دفتر تلفن بیفزایید."
                                                ),
                                                textAlign = TextAlign.Center,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            items(favorites, key = { it.id }) { favorite ->
                                                PhoneFavoriteRow(
                                                    favorite = favorite,
                                                    canControl = canControl,
                                                    onDial = { dial(favorite.number) },
                                                    onEdit = {
                                                        editingFavoriteId = favorite.id
                                                        favoriteName = favorite.name
                                                        favoriteNumber = favorite.number
                                                        showFavoriteDialog = true
                                                    },
                                                    onDelete = { onDeleteFavorite(favorite.id) },
                                                    editDescription = tr(
                                                        "تعديل جهة الاتصال المفضلة",
                                                        "Edit favorite",
                                                        "ویرایش مخاطب برگزیده"
                                                    ),
                                                    removeDescription = tr(
                                                        "حذف من المفضلة",
                                                        "Remove favorite",
                                                        "حذف از برگزیده‌ها"
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        tr(
                                            "تُحفظ المفضلة محلياً على هذا الجهاز، ولا تتأثر باتصال الهاتف أو مزامنة دفتر الأسماء.",
                                            "Favorites are saved locally on this device and do not depend on phone connectivity or phonebook sync.",
                                            "مخاطبین برگزیده به‌صورت محلی ذخیره می‌شوند و به اتصال تلفن یا همگام‌سازی دفتر تلفن وابسته نیستند."
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            tab == PhoneLibraryTab.CONTACTS &&
                                probeSummary.contactsStatus != PhoneDataStatus.AVAILABLE &&
                                favorites.isNotEmpty() -> {
                                Column(Modifier.fillMaxSize()) {
                                    Text(
                                        tr(
                                            "بيانات دفتر الهاتف غير متاحة حالياً؛ نعرض مفضلاتك المحفوظة محلياً.",
                                            "Phonebook entries are not currently available; showing your locally saved favorites.",
                                            "اطلاعات دفتر تلفن اکنون در دسترس نیست؛ مخاطبین برگزیده ذخیره‌شده محلی نمایش داده می‌شوند."
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (fallbackFavorites.isEmpty()) {
                                        Box(
                                            Modifier.weight(1f).fillMaxWidth(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                tr("لا توجد مفضلات مطابقة", "No matching saved favorites", "مخاطب برگزیده‌ای پیدا نشد"),
                                                textAlign = TextAlign.Center,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            items(fallbackFavorites, key = { it.id }) { favorite ->
                                                PhoneFavoriteRow(
                                                    favorite = favorite,
                                                    canControl = canControl,
                                                    onDial = { dial(favorite.number) },
                                                    onEdit = {
                                                        editingFavoriteId = favorite.id
                                                        favoriteName = favorite.name
                                                        favoriteNumber = favorite.number
                                                        showFavoriteDialog = true
                                                    },
                                                    onDelete = { onDeleteFavorite(favorite.id) },
                                                    editDescription = tr(
                                                        "تعديل جهة الاتصال المفضلة",
                                                        "Edit favorite",
                                                        "ویرایش مخاطب برگزیده"
                                                    ),
                                                    removeDescription = tr(
                                                        "حذف من المفضلة",
                                                        "Remove favorite",
                                                        "حذف از برگزیده‌ها"
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            tab == PhoneLibraryTab.CONTACTS && !phoneConnected -> PhoneEmptyState(
                                if (phoneConnectionUnknown) {
                                    tr("جارٍ التحقق من اتصال الهاتف…", "Checking phone connection…", "در حال بررسی اتصال تلفن…")
                                } else {
                                    tr("الهاتف غير متصل. أعد الاتصال لعرض البيانات.", "Phone disconnected. Reconnect to view data.", "تلفن متصل نیست.")
                                }
                            )
                            tab == PhoneLibraryTab.CONTACTS -> PhoneProviderState(
                                probeSummary.contactsStatus, contacts.size,
                                tr("جارٍ تحميل دفتر الهاتف…", "Loading contacts…", "در حال بارگذاری…"),
                                if (contactsQuery.isBlank()) tr("دفتر الهاتف فارغ أو لم تتم مزامنته بعد", "Contacts are empty or not synchronized yet", "دفتر مخاطبین خالی یا همگام نشده") else tr("لا توجد نتائج مطابقة", "No matching contacts", "مخاطبی پیدا نشد"),
                                tr("مزوّد دفتر الهاتف غير متاح", "Phonebook provider is unavailable", "ارائه‌دهنده دفتر مخاطبین در دسترس نیست"),
                                tr("تعذّرت قراءة دفتر الهاتف. لم تتغير أي بيانات.", "Could not read contacts. No data was changed.", "خواندن مخاطبین ناموفق بود")
                            ) {
                                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    items(contacts, key = { it.id }) { contact ->
                                        PhoneContactRow(
                                            contact = contact,
                                            enabled = canControl,
                                            favoriteNumbers = favoriteNumbers,
                                            favoriteAddedDescription = tr(
                                                "موجود في المفضلة",
                                                "Already a favorite",
                                                "از قبل در برگزیده‌هاست"
                                            ),
                                            addFavoriteDescription = tr(
                                                "إضافة إلى المفضلة",
                                                "Add to favorites",
                                                "افزودن به برگزیده‌ها"
                                            ),
                                            onAddFavorite = { number ->
                                                onAddFavorite(contact.name.ifBlank { number }, number)
                                            },
                                            onDial = { dial(it) }
                                        )
                                    }
                                }
                            }
                            !phoneConnected -> PhoneEmptyState(
                                if (phoneConnectionUnknown) {
                                    tr("جارٍ التحقق من اتصال الهاتف…", "Checking phone connection…", "در حال بررسی اتصال تلفن…")
                                } else {
                                    tr("الهاتف غير متصل. أعد الاتصال لعرض البيانات.", "Phone disconnected. Reconnect to view data.", "تلفن متصل نیست.")
                                }
                            )
                            else -> PhoneProviderState(
                                probeSummary.callLogStatus, callLogs.size,
                                tr("جارٍ تحميل سجل المكالمات…", "Loading call history…", "در حال بارگذاری…"),
                                if (historyQuery.isBlank()) tr("لا توجد مكالمات مسجلة لهذا الهاتف", "No calls are recorded for this phone", "تماسی ثبت نشده") else tr("لا توجد نتائج مطابقة", "No matching calls", "تماسی پیدا نشد"),
                                tr("مزوّد سجل المكالمات غير متاح", "Call-history provider is unavailable", "ارائه‌دهنده سابقه تماس در دسترس نیست"),
                                tr("تعذّرت قراءة سجل المكالمات. لم تتغير أي بيانات.", "Could not read call history. No data was changed.", "خواندن سابقه تماس ناموفق بود")
                            ) {
                                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    items(callLogs, key = { it.id }) { entry ->
                                        PhoneCallRow(
                                            entry,
                                            canControl,
                                            { dial(entry.number) },
                                            tr("واردة", "Incoming", "دریافتی"),
                                            tr("صادرة", "Outgoing", "خروجی"),
                                            tr("فائتة", "Missed", "از دست‌رفته"),
                                            tr("رقم غير محفوظ", "Unknown caller", "تماس‌گیرنده ناشناس")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }


    if (showFavoriteDialog) {
        Dialog(
            onDismissRequest = { dismissFavoriteDialog() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.82f)
                    .widthIn(max = 430.dp)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        RoundedCornerShape(22.dp)
                    ),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 10.dp
            ) {
                Column(
                    Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(
                                Modifier.size(42.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (editingFavoriteId == null) Icons.Filled.Star else Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                if (editingFavoriteId == null) {
                                    tr("إضافة إلى المفضلة", "Add to favorites", "افزودن به برگزیده‌ها")
                                } else {
                                    tr("تعديل المفضلة", "Edit favorite", "ویرایش مخاطب برگزیده")
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (editingFavoriteId == null) {
                                    tr(
                                        "احفظ الاسم والرقم للوصول السريع لاحقاً",
                                        "Save a name and number for quick access",
                                        "نام و شماره را برای دسترسی سریع ذخیره کنید"
                                    )
                                } else {
                                    tr(
                                        "حدّث الاسم أو الرقم المحفوظ في المفضلة",
                                        "Update the saved favorite name or number",
                                        "نام یا شماره مخاطب برگزیده را به‌روزرسانی کنید"
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { dismissFavoriteDialog() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Filled.Cancel,
                                contentDescription = tr("إغلاق", "Close", "بستن"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = favoriteName,
                        onValueChange = { favoriteName = it.take(64) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("phone_favorite_name"),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        textStyle = MaterialTheme.typography.bodyMedium,
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Person,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        placeholder = {
                            Text(tr("اسم جهة الاتصال", "Contact name", "نام مخاطب"))
                        }
                    )

                    OutlinedTextField(
                        value = favoriteNumber,
                        onValueChange = { favoriteNumber = it.take(32) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("phone_favorite_number"),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Call,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        isError = favoriteAlreadySaved,
                        supportingText = if (favoriteAlreadySaved) {
                            {
                                Text(
                                    tr(
                                        "هذا الرقم موجود بالفعل في المفضلة",
                                        "This number is already in favorites",
                                        "این شماره از قبل در برگزیده‌ها ثبت شده است"
                                    ),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        } else {
                            null
                        },
                        placeholder = {
                            Text(tr("رقم الهاتف", "Phone number", "شماره تلفن"))
                        }
                    )

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        OutlinedButton(
                            onClick = { dismissFavoriteDialog() },
                            modifier = Modifier.weight(1f).height(42.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(11.dp)
                        ) {
                            Text(tr("إلغاء", "Cancel", "لغو"))
                        }
                        Button(
                            onClick = {
                                normalizedFavoriteNumber?.let { number ->
                                    val editingId = editingFavoriteId
                                    if (editingId == null) {
                                        onAddFavorite(favoriteName.trim(), number)
                                    } else {
                                        onUpdateFavorite(editingId, favoriteName.trim(), number)
                                    }
                                    dismissFavoriteDialog()
                                }
                            },
                            enabled = favoriteName.isNotBlank() &&
                                normalizedFavoriteNumber != null &&
                                !favoriteAlreadySaved,
                            modifier = Modifier.weight(1f).height(42.dp).testTag("phone_favorite_add"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(11.dp)
                        ) {
                            Icon(
                                if (editingFavoriteId == null) Icons.Filled.Add else Icons.Filled.Check,
                                null,
                                Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (editingFavoriteId == null) {
                                    tr("إضافة", "Add", "افزودن")
                                } else {
                                    tr("حفظ", "Save", "ذخیره")
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDialNumber?.let { number ->
        AlertDialog(
            onDismissRequest = { pendingDialNumber = null },
            title = { Text(tr("تأكيد الاتصال", "Confirm call", "تأیید تماس")) },
            text = { Text("${tr("هل تريد الاتصال بهذا الرقم؟", "Call this number?", "با این شماره تماس گرفته شود؟")}\n$number") },
            confirmButton = {
                TextButton(
                    enabled = canControl,
                    onClick = {
                        onDialNumber(number, replaceLeadingPlusWith00)
                        pendingDialNumber = null
                    }
                ) { Text(tr("اتصال", "Call", "تماس")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDialNumber = null }) {
                    Text(tr("إلغاء", "Cancel", "لغو"))
                }
            }
        )
    }

    pendingConfirmedCommand?.let { command ->
        val description = when (command) {
            PhoneSerialCommand.REDIAL_LAST -> tr("إعادة الاتصال بآخر رقم مستخدم؟", "Redial the last number?", "تماس مجدد با آخرین شماره؟")
            PhoneSerialCommand.ANSWER_INCOMING -> tr("إرسال أمر الرد على المكالمة الواردة؟", "Send the manual answer command?", "فرمان پاسخ دستی ارسال شود؟")
            PhoneSerialCommand.REJECT_INCOMING -> tr("إرسال أمر رفض المكالمة الواردة؟", "Send the manual reject command?", "فرمان رد تماس ارسال شود؟")
            PhoneSerialCommand.START_PAIRING_MODE -> tr("قد يوقف هذا الأمر اتصال البلوتوث أو الصوت مؤقتًا. هل تريد بدء وضع الاقتران؟", "This may temporarily interrupt Bluetooth/audio. Start pairing mode?", "این کار ممکن است بلوتوث یا صدا را موقتاً قطع کند. حالت جفت‌سازی آغاز شود؟")
            PhoneSerialCommand.CANCEL_PAIRING_MODE -> tr("قد يوقف هذا الأمر الاتصال أو الصوت مؤقتًا. هل تريد إلغاء وضع الاقتران؟", "This may temporarily interrupt Bluetooth/audio. Cancel pairing mode?", "این کار ممکن است اتصال یا صدا را موقتاً قطع کند. حالت جفت‌سازی لغو شود؟")
            PhoneSerialCommand.START_DEVICE_SEARCH -> tr("قد ينقطع الصوت أو الاتصال مؤقتًا أثناء البحث. هل تريد المتابعة؟", "Audio or connection may pause during search. Continue?", "ممکن است صدا یا اتصال هنگام جست‌وجو موقتاً قطع شود. ادامه می‌دهید؟")
            PhoneSerialCommand.STOP_DEVICE_SEARCH -> tr("إيقاف البحث عن الأجهزة الآن؟", "Stop device search now?", "جست‌وجوی دستگاه متوقف شود؟")
            else -> ""
        }
        AlertDialog(
            onDismissRequest = { pendingConfirmedCommand = null },
            title = { Text(tr("تأكيد الأمر", "Confirm command", "تأیید فرمان")) },
            text = { Text(description) },
            confirmButton = {
                TextButton(
                    enabled = canControl,
                    onClick = {
                        onCallCommand(command)
                        pendingConfirmedCommand = null
                    }
                ) { Text(tr("متابعة", "Continue", "ادامه")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmedCommand = null }) {
                    Text(tr("إلغاء", "Cancel", "لغو"))
                }
            }
        )
    }

    if (showAdvancedWarning) {
        AlertDialog(
            onDismissRequest = { showAdvancedWarning = false },
            title = { Text(tr("أوامر هاتف متقدمة", "Advanced phone commands", "فرمان‌های پیشرفته تلفن")) },
            text = {
                Text(
                    tr(
                        "قد تؤدي أوامر الاقتران والبحث إلى قطع اتصال البلوتوث أو إيقاف الصوت لبضع ثوانٍ. لن يُرسل أي أمر قبل تأكيده مرة أخرى. هل فهمت المخاطر وتريد إظهار هذه الأوامر؟",
                        "Pairing and device-search commands may interrupt Bluetooth or audio for a few seconds. Each command will still require its own confirmation. Do you understand and want to reveal these controls?",
                        "فرمان‌های جفت‌سازی و جست‌وجو ممکن است بلوتوث یا صدا را چند ثانیه قطع کنند. هر فرمان همچنان جداگانه تأیید می‌شود. آیا متوجه خطر هستید و می‌خواهید این گزینه‌ها نمایش داده شوند؟"
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        advancedCommandsAcknowledged = true
                        showAdvancedWarning = false
                    }
                ) { Text(tr("أفهم، أظهر الأوامر", "I understand, show commands", "متوجه شدم، نمایش فرمان‌ها")) }
            },
            dismissButton = {
                TextButton(onClick = { showAdvancedWarning = false }) {
                    Text(tr("إلغاء", "Cancel", "لغو"))
                }
            }
        )
    }
}

@Composable
private fun PhoneSignalIndicator(level: Int, description: String) {
    val activeBars = resolvePhoneSignalSegments(level)
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.24f)

    Canvas(
        modifier = Modifier
            .size(width = 23.dp, height = 16.dp)
            .semantics { contentDescription = description }
    ) {
        val heights = listOf(4.dp, 6.5.dp, 9.dp, 11.5.dp, 14.dp).map { it.toPx() }
        val gap = 1.6.dp.toPx()
        val barWidth = ((size.width - gap * 4f) / 5f).coerceAtLeast(1f)
        heights.forEachIndexed { index, barHeight ->
            drawRoundRect(
                color = if (index < activeBars) activeColor else inactiveColor,
                topLeft = Offset(
                    x = index * (barWidth + gap),
                    y = size.height - barHeight
                ),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth * 0.35f)
            )
        }
    }
}

@Composable
private fun PhoneBatteryIndicator(level: Int, description: String) {
    val visual = resolvePhoneBatteryVisual(level)
    val tint = when (visual.band) {
        PhoneBatteryBand.GREEN -> Color(0xFF20B66A)
        PhoneBatteryBand.LIME -> Color(0xFF82B84A)
        PhoneBatteryBand.YELLOW -> Color(0xFFD2B83C)
        PhoneBatteryBand.ORANGE -> Color(0xFFE39835)
        PhoneBatteryBand.RED -> Color(0xFFD9534F)
    }

    Canvas(
        modifier = Modifier
            .size(width = 27.dp, height = 16.dp)
            .semantics { contentDescription = description }
    ) {
        val inset = 1.dp.toPx()
        val terminalWidth = 2.5.dp.toPx()
        val bodyWidth = size.width - terminalWidth - inset
        val bodyHeight = size.height - inset * 2f
        val borderWidth = 1.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(inset, inset),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(width = borderWidth)
        )

        val innerLeft = inset + borderWidth + 1.dp.toPx()
        val innerTop = inset + borderWidth + 0.5.dp.toPx()
        val innerWidth = (bodyWidth - innerLeft - 1.dp.toPx()).coerceAtLeast(0f)
        val innerHeight = (bodyHeight - borderWidth * 2f - 1.dp.toPx()).coerceAtLeast(0f)
        if (visual.fraction > 0f && innerWidth > 0f) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(innerLeft, innerTop),
                size = Size(innerWidth * visual.fraction, innerHeight),
                cornerRadius = CornerRadius(1.dp.toPx())
            )
        }
        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyWidth + inset, size.height * 0.34f),
            size = Size(terminalWidth * 0.75f, size.height * 0.32f),
            cornerRadius = CornerRadius(1.dp.toPx())
        )
    }
}

@Composable
private fun PhoneEmptyState(message: String) {
    Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
        Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PhoneProviderState(
    status: PhoneDataStatus,
    count: Int,
    loading: String,
    empty: String,
    unavailable: String,
    error: String,
    content: @Composable () -> Unit
) {
    when (status) {
        PhoneDataStatus.LOADING -> PhoneEmptyState(loading)
        PhoneDataStatus.EMPTY -> PhoneEmptyState(empty)
        PhoneDataStatus.UNAVAILABLE -> PhoneEmptyState(unavailable)
        PhoneDataStatus.ERROR -> PhoneEmptyState(error)
        PhoneDataStatus.DISCONNECTED -> PhoneEmptyState(empty)
        PhoneDataStatus.AVAILABLE -> if (count == 0) PhoneEmptyState(empty) else Box(Modifier.fillMaxSize()) { content() }
    }
}

@Composable
private fun PhoneContactRow(
    contact: DiscoveredContact,
    enabled: Boolean,
    favoriteNumbers: Set<String> = emptySet(),
    favoriteAddedDescription: String = "Already a favorite",
    addFavoriteDescription: String = "Add to favorites",
    onAddFavorite: ((String) -> Unit)? = null,
    onDial: (String) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        phoneContactDisplayName(contact)?.let { displayName ->
            Text(
                displayName,
                Modifier.padding(bottom = 1.dp),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        contact.numbers.forEachIndexed { index, number ->
            val normalizedNumber = PhoneNumberPolicy.normalize(number)
            val isFavorite = normalizedNumber != null && normalizedNumber in favoriteNumbers
            val canDialNumber = enabled && normalizedNumber != null
            Row(
                Modifier.fillMaxWidth().heightIn(min = 42.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The number and call affordance share the dial hit area; the star is a
                // separate sibling so adding a favorite can never accidentally place a call.
                Row(
                    Modifier.weight(1f).heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = canDialNumber, role = Role.Button) { onDial(number) }
                        .testTag("phone_contact_number_${contact.id}_$index")
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        number,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        Modifier.size(34.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Call,
                            contentDescription = null,
                            tint = if (canDialNumber) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                if (onAddFavorite != null) {
                    IconButton(
                        onClick = { onAddFavorite(number) },
                        enabled = !isFavorite,
                        modifier = Modifier.size(38.dp).testTag("phone_contact_favorite_${contact.id}_$index")
                    ) {
                        Icon(
                            if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                            contentDescription = if (isFavorite) favoriteAddedDescription else addFavoriteDescription,
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneFavoriteRow(
    favorite: PhoneFavorite,
    canControl: Boolean,
    onDial: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    editDescription: String,
    removeDescription: String
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .clickable(enabled = canControl, role = Role.Button, onClick = onDial)
            .testTag("phone_favorite_row_${favorite.id}")
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                favorite.name,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                favorite.number,
                style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Call,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(36.dp).testTag("phone_favorite_edit_${favorite.id}")) {
            Icon(Icons.Filled.Edit, editDescription, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp).testTag("phone_favorite_delete_${favorite.id}")) {
            Icon(Icons.Filled.Delete, removeDescription, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun PhoneCallRow(
    entry: DiscoveredCallLogEntry,
    enabled: Boolean,
    onDial: () -> Unit,
    incoming: String,
    outgoing: String,
    missed: String,
    unknownName: String
) {
    val isMissed = entry.type == 5
    val canDialEntry = enabled && PhoneNumberPolicy.normalize(entry.number) != null
    val label = when (entry.type) { 5 -> missed; 6 -> incoming; 7 -> outgoing; else -> "" }
    val icon = when (entry.type) {
        6 -> Icons.Filled.CallReceived
        7 -> Icons.Filled.CallMade
        else -> Icons.Filled.CallEnd
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .clickable(enabled = canDialEntry, role = Role.Button, onClick = onDial)
            .testTag("phone_call_log_row_${entry.id}")
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            null,
            Modifier.size(19.dp),
            tint = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(Modifier.weight(1f).padding(start = 7.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                entry.name.ifBlank { unknownName },
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    entry.number,
                    style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Call,
                contentDescription = null,
                tint = if (canDialEntry) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
