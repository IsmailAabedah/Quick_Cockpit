package com.example.ui.screens

import com.example.ui.touch.rememberTouchFeedbackInteractionSource

import com.example.ui.touch.touchFeedbackClickable
import com.example.ui.components.CockpitFilterChip
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitIconContainer
import com.example.ui.components.CockpitImeAwareDialog
import com.example.ui.components.CockpitPrimaryButton
import com.example.ui.components.CockpitSecondaryButton
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.theme.LocalCockpitSemanticColors

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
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
import androidx.compose.runtime.saveable.rememberSaveable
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
    var dialNumber by rememberSaveable { mutableStateOf("") }
    var contactsQuery by rememberSaveable { mutableStateOf("") }
    var historyQuery by rememberSaveable { mutableStateOf("") }
    var favoriteName by rememberSaveable { mutableStateOf("") }
    var favoriteNumber by rememberSaveable { mutableStateOf("") }
    var editingFavoriteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showFavoriteDialog by rememberSaveable { mutableStateOf(false) }
    var dialOptionsExpanded by remember { mutableStateOf(false) }
    var pendingDialNumber by remember { mutableStateOf<String?>(null) }
    var pendingConfirmedCommand by remember { mutableStateOf<PhoneSerialCommand?>(null) }
    var showAdvancedWarning by remember { mutableStateOf(false) }
    var advancedCommandsAcknowledged by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(PhoneLibraryTab.CONTACTS) }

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

    // The global vehicle-alert banner reduces the route viewport. Compress only
    // decorative spacing and fixed control chrome so the dial actions stay visible.
    val pageHeightDp = LocalCockpitMetrics.current.heightDp
    val compactViewport = pageHeightDp < 340f
    val alertReducedViewport = pageHeightDp < 320f
    // An active call adds a second full-width control bar above the dialer. Tighten
    // the dial pad one additional step in this combined state so Call/Redial remain
    // visible without scrolling or dropping any of the keypad controls.
    val activeCallAlertViewport = alertReducedViewport && confirmedCallActive
    val screenGap = when {
        activeCallAlertViewport -> 2.dp
        alertReducedViewport -> 3.dp
        compactViewport -> 4.dp
        else -> 6.dp
    }
    val panelPadding = when {
        activeCallAlertViewport -> 3.dp
        alertReducedViewport -> 5.dp
        compactViewport -> 6.dp
        else -> 8.dp
    }
    val panelGap = when {
        activeCallAlertViewport -> 2.dp
        alertReducedViewport -> 3.dp
        compactViewport -> 4.dp
        else -> 5.dp
    }
    val dialHeaderHeight = when {
        activeCallAlertViewport -> 18.dp
        alertReducedViewport -> 22.dp
        compactViewport -> 24.dp
        else -> 26.dp
    }
    val numberFieldHeight = when {
        activeCallAlertViewport -> 32.dp
        alertReducedViewport -> 36.dp
        compactViewport -> 39.dp
        else -> 42.dp
    }
    val dialKeyHeight = when {
        activeCallAlertViewport -> 26.dp
        alertReducedViewport -> 30.dp
        compactViewport -> 31.dp
        else -> 32.dp
    }
    val callActionHeight = if (activeCallAlertViewport) 32.dp else 36.dp
    // Active-call tools use less vertical chrome only when the alert has already
    // reduced the viewport; this returns room to the full dial keypad below.
    val activeCallActionHeight = if (activeCallAlertViewport) 24.dp else 40.dp

    Column(
        modifier.fillMaxSize().testTag("phone_screen_content"),
        verticalArrangement = Arrangement.spacedBy(screenGap)
    ) {
        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = 0.dp,
            applyProfileMinimumContentPadding = false
        ) {
            Row(
                Modifier.fillMaxWidth().padding(
                    horizontal = if (alertReducedViewport) 8.dp else 10.dp,
                    vertical = if (alertReducedViewport) 3.dp else if (compactViewport) 5.dp else 6.dp
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier.size(if (alertReducedViewport) 30.dp else 34.dp).clip(CircleShape).background(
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
                IconButton(onClick = onOpenFactoryBtSettings, modifier = Modifier.size(if (alertReducedViewport) 34.dp else 38.dp).testTag("phone_bt_settings"), interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Icon(Icons.Filled.Bluetooth, tr("إعدادات البلوتوث", "Bluetooth settings", "تنظیمات بلوتوث"))
                }
                IconButton(
                    onClick = onOpenFactoryBtDialer,
                    enabled = canControl,
                    modifier = Modifier.size(if (alertReducedViewport) 34.dp else 38.dp).testTag("open_factory_dialer_btn"),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Icon(Icons.Filled.PhoneAndroid, tr("لوحة المصنع", "Factory phone", "شماره‌گیر کارخانه"))
                }
                IconButton(onClick = onLaunchPhoneLink, enabled = phoneConnected && probeSummary.phoneAddressAvailable, modifier = Modifier.size(if (alertReducedViewport) 34.dp else 38.dp).testTag("phone_link_button"), interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Icon(Icons.Filled.SwapHoriz, "Phone Link")
                }
            }
        }

        if (confirmedCallActive) {
            Surface(
                Modifier.fillMaxWidth().testTag("phone_active_call_bar"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            ) {
                CompositionLocalProvider(
                    LocalMinimumInteractiveComponentSize provides
                        if (activeCallAlertViewport) activeCallActionHeight else 48.dp
                ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (alertReducedViewport) 2.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (alertReducedViewport) 3.dp else 5.dp)
                ) {
                    Icon(Icons.Filled.Call, null, tint = MaterialTheme.colorScheme.primary)
                    Text("${tr("مكالمة جارية", "Call in progress", "تماس در حال انجام")} · $formattedCallDuration", Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1)
                    CockpitSecondaryButton(
                        onClick = { onCallCommand(PhoneSerialCommand.MUTE_MICROPHONE) },
                        enabled = canControl,
                        modifier = Modifier.requiredHeight(activeCallActionHeight).testTag("phone_call_mute_button"),
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Filled.MicOff, null, Modifier.size(14.dp))
                        Text(tr("كتم", "Mute", "قطع"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    CockpitSecondaryButton(
                        onClick = { onCallCommand(PhoneSerialCommand.UNMUTE_MICROPHONE) },
                        enabled = canControl,
                        modifier = Modifier.requiredHeight(activeCallActionHeight).testTag("phone_call_unmute_button"),
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Filled.Mic, null, Modifier.size(14.dp))
                        Text(tr("فتح", "Unmute", "وصل"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    CockpitSecondaryButton(
                        onClick = { onCallCommand(PhoneSerialCommand.AUDIO_TO_PHONE) },
                        enabled = canControl,
                        modifier = Modifier.requiredHeight(activeCallActionHeight).testTag("phone_call_audio_phone_button"),
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                    ) {
                        Text(tr("الهاتف", "Phone", "تلفن"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    CockpitSecondaryButton(
                        onClick = { onCallCommand(PhoneSerialCommand.AUDIO_TO_CAR) },
                        enabled = canControl,
                        modifier = Modifier.requiredHeight(activeCallActionHeight).testTag("phone_call_audio_car_button"),
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                    ) {
                        Text(tr("السيارة", "Car", "خودرو"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    val semantic = LocalCockpitSemanticColors.current
                    CockpitPrimaryButton(
                        text = tr("إنهاء", "End", "پایان"),
                        icon = Icons.Filled.CallEnd,
                        onClick = { onCallCommand(PhoneSerialCommand.END_CALL) },
                        enabled = canControl,
                        accentColor = semantic.critical,
                        contentColor = semantic.onCritical,
                        modifier = Modifier.requiredHeight(activeCallActionHeight).testTag("phone_call_end_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    )
                }
                }
            }
        }

        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (alertReducedViewport) 5.dp else 7.dp)) {
            CockpitGlassCard(
                modifier = Modifier.weight(1.02f).fillMaxHeight().testTag("phone_dialpad_panel"),
                contentPadding = panelPadding,
                applyProfileMinimumContentPadding = false
            ) {
                CompositionLocalProvider(
                    LocalMinimumInteractiveComponentSize provides
                        if (activeCallAlertViewport) 0.dp else 48.dp
                ) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(panelGap)) {
                    Row(
                        Modifier.fillMaxWidth().height(dialHeaderHeight),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(Modifier.weight(1f))
                        Box {
                            IconButton(
                                onClick = { dialOptionsExpanded = true },
                                modifier = Modifier.size(27.dp).testTag("phone_dial_options_button"),
                            interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                                    },
                                interactionSource = rememberTouchFeedbackInteractionSource())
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
                                    },
                                interactionSource = rememberTouchFeedbackInteractionSource())
                                if (!advancedCommandsAcknowledged) {
                                    DropdownMenuItem(
                                        text = { Text(tr("خيارات الهاتف المتقدمة…", "Advanced phone options…", "گزینه‌های پیشرفته تلفن…")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            showAdvancedWarning = true
                                        },
                                    interactionSource = rememberTouchFeedbackInteractionSource())
                                } else {
                                    DropdownMenuItem(
                                        text = { Text(tr("رد المكالمة الواردة يدويًا", "Manually answer incoming call", "پاسخ دستی به تماس")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.ANSWER_INCOMING
                                        },
                                    interactionSource = rememberTouchFeedbackInteractionSource())
                                    DropdownMenuItem(
                                        text = { Text(tr("رفض المكالمة الواردة يدويًا", "Manually reject incoming call", "رد دستی تماس")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.REJECT_INCOMING
                                        },
                                    interactionSource = rememberTouchFeedbackInteractionSource())
                                    DropdownMenuItem(
                                        text = { Text(tr("بدء وضع الاقتران", "Start pairing mode", "شروع حالت جفت‌سازی")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.START_PAIRING_MODE
                                        },
                                    interactionSource = rememberTouchFeedbackInteractionSource())
                                    DropdownMenuItem(
                                        text = { Text(tr("إلغاء وضع الاقتران", "Cancel pairing mode", "لغو حالت جفت‌سازی")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.CANCEL_PAIRING_MODE
                                        },
                                    interactionSource = rememberTouchFeedbackInteractionSource())
                                    DropdownMenuItem(
                                        text = { Text(tr("بدء البحث عن جهاز", "Start device search", "شروع جست‌وجوی دستگاه")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.START_DEVICE_SEARCH
                                        },
                                    interactionSource = rememberTouchFeedbackInteractionSource())
                                    DropdownMenuItem(
                                        text = { Text(tr("إيقاف البحث عن جهاز", "Stop device search", "توقف جست‌وجوی دستگاه")) },
                                        onClick = {
                                            dialOptionsExpanded = false
                                            pendingConfirmedCommand = PhoneSerialCommand.STOP_DEVICE_SEARCH
                                        },
                                    interactionSource = rememberTouchFeedbackInteractionSource())
                                }
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().height(numberFieldHeight)
                            .clip(MaterialTheme.shapes.extraSmall)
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
                            modifier = Modifier.size(32.dp).testTag("phone_backspace_button"),
                        interactionSource = rememberTouchFeedbackInteractionSource()) {
                            Icon(Icons.Filled.Backspace, contentDescription = tr("حذف", "Delete", "حذف"), modifier = Modifier.size(17.dp))
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(verticalArrangement = Arrangement.spacedBy(panelGap)) {
                            PHONE_DIAL_PAD_ROWS.forEachIndexed { rowIndex, row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (alertReducedViewport) 5.dp else 7.dp)) {
                                    row.forEachIndexed { columnIndex, key ->
                                        OutlinedButton(
                                            onClick = {
                                                if (key == "⌫") dialNumber = dialNumber.dropLast(1)
                                                else if (dialNumber.length < 24 && (key != "+" || dialNumber.isEmpty())) dialNumber += key
                                            },
                                            enabled = canControl,
                                            modifier = Modifier.weight(1f).requiredHeight(dialKeyHeight).testTag("phone_key_${rowIndex}_${columnIndex}"),
                                            contentPadding = PaddingValues(0.dp),
                                            shape = MaterialTheme.shapes.extraSmall,
                                        interactionSource = rememberTouchFeedbackInteractionSource()) { Text(key, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (alertReducedViewport) 6.dp else 8.dp)) {
                        val semantic = LocalCockpitSemanticColors.current
                        CockpitPrimaryButton(
                            text = tr("اتصال", "Call", "تماس"),
                            icon = Icons.Filled.Call,
                            onClick = { dial(dialNumber) },
                            enabled = canControl && dialNumber.isNotBlank(),
                            accentColor = semantic.good,
                            contentColor = semantic.onGood,
                            modifier = Modifier.weight(1.35f).requiredHeight(callActionHeight).testTag("phone_dial_button"),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        )
                        CockpitSecondaryButton(
                            onClick = { pendingConfirmedCommand = PhoneSerialCommand.REDIAL_LAST },
                            enabled = canControl,
                            modifier = Modifier.weight(1f).requiredHeight(callActionHeight).testTag("phone_redial_button"),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Filled.CallMade, null, Modifier.size(15.dp))
                            Text(tr("إعادة", "Redial", "مجدد"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                }
            }

            CockpitGlassCard(
                modifier = Modifier.weight(1.28f).fillMaxHeight().testTag("phone_library_panel"),
                contentPadding = panelPadding,
                applyProfileMinimumContentPadding = false
            ) {
                val tabHeight = if (alertReducedViewport) 30.dp else 34.dp
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(panelGap)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        CockpitFilterChip(
                            label = tr("الأسماء", "Contacts", "مخاطبین"),
                            selected = tab == PhoneLibraryTab.CONTACTS,
                            onClick = { tab = PhoneLibraryTab.CONTACTS },
                            compact = true,
                            labelStyle = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f).height(tabHeight).testTag("phone_tab_contacts")
                        )
                        CockpitFilterChip(
                            label = tr("السجل", "History", "تماس‌ها"),
                            selected = tab == PhoneLibraryTab.HISTORY,
                            onClick = { tab = PhoneLibraryTab.HISTORY },
                            compact = true,
                            labelStyle = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f).height(tabHeight).testTag("phone_tab_history")
                        )
                        CockpitFilterChip(
                            label = tr("المفضلة", "Favorites", "برگزیده"),
                            selected = tab == PhoneLibraryTab.FAVORITES,
                            onClick = { tab = PhoneLibraryTab.FAVORITES },
                            compact = true,
                            labelStyle = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f).height(tabHeight).testTag("phone_tab_favorites")
                        )
                        IconButton(
                            onClick = onRefreshPhoneData,
                            enabled = phoneConnected && probeSummary.phoneAddressAvailable &&
                                probeSummary.contactsStatus != PhoneDataStatus.LOADING &&
                                probeSummary.callLogStatus != PhoneDataStatus.LOADING,
                            modifier = Modifier.size(tabHeight).testTag("phone_refresh_data"),
                        interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                                        "${favorites.size} جهة",
                                        "${favorites.size} favorites",
                                        "${favorites.size} مخاطب"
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
                                shape = MaterialTheme.shapes.small,
                            interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                            modifier = Modifier.fillMaxWidth().heightIn(min = if (alertReducedViewport) 48.dp else 56.dp).testTag(
                                if (tab == PhoneLibraryTab.CONTACTS) "phone_contacts_search" else "phone_history_search"
                            ),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall,
                            leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(17.dp)) },
                            placeholder = {
                                Text(
                                    if (tab == PhoneLibraryTab.CONTACTS) {
                                        tr("بحث بالاسم أو الرقم", "Search name or number", "جست‌وجو با نام یا شماره")
                                    } else {
                                        tr("بحث في سجل المكالمات", "Search call history", "جست‌وجو در سابقه تماس")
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
                                                    "لا توجد جهات مفضلة.",
                                                    "No favorite contacts.",
                                                    "مخاطب برگزیده‌ای ندارید."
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
                                            "المفضّلات محفوظة على الجهاز، حتى عند انقطاع الهاتف.",
                                            "Favorites stay on this device, even when the phone disconnects.",
                                            "مخاطبان برگزیده روی دستگاه می‌مانند، حتی هنگام قطع اتصال تلفن."
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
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
                                            "بيانات دفتر الهاتف غير متاحة؛ تُعرض المفضّلات المحفوظة.",
                                            "Phonebook unavailable; showing saved favorites.",
                                            "دفتر تلفن در دسترس نیست؛ مخاطبان برگزیده نمایش داده می‌شوند."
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
                                                tr("لا توجد مفضلات مطابقة", "No matching favorites", "مفضّلات مطابقة یافت نشد"),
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
                                    tr("الهاتف غير متصل؛ أعد الاتصال لعرض البيانات.", "Phone disconnected; reconnect to view data.", "تلفن متصل نیست؛ دوباره وصل کنید.")
                                }
                            )
                            tab == PhoneLibraryTab.CONTACTS -> PhoneProviderState(
                                probeSummary.contactsStatus, contacts.size,
                                tr("جارٍ تحميل دفتر الهاتف…", "Loading contacts…", "در حال بارگذاری…"),
                                if (contactsQuery.isBlank()) tr("دفتر الهاتف فارغ أو غير متزامن", "Phonebook is empty or not synced", "دفتر مخاطبین خالی یا همگام نیست") else tr("لا توجد نتائج مطابقة", "No matching contacts", "مخاطبی پیدا نشد"),
                                tr("دفتر الهاتف غير متاح", "Phonebook unavailable", "دفتر مخاطبین در دسترس نیست"),
                                tr("تعذّرت قراءة دفتر الهاتف؛ لم تتغير البيانات.", "Could not read contacts; no data changed.", "خواندن دفتر مخاطبین ناموفق بود.")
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
                                    tr("الهاتف غير متصل؛ أعد الاتصال لعرض البيانات.", "Phone disconnected; reconnect to view data.", "تلفن متصل نیست؛ دوباره وصل کنید.")
                                }
                            )
                            else -> PhoneProviderState(
                                probeSummary.callLogStatus, callLogs.size,
                                tr("جارٍ تحميل سجل المكالمات…", "Loading call history…", "در حال بارگذاری…"),
                                if (historyQuery.isBlank()) tr("لا توجد مكالمات مسجلة.", "No calls recorded.", "تماسی ثبت نشده") else tr("لا توجد نتائج مطابقة", "No matching calls", "تماسی پیدا نشد"),
                                tr("سجل المكالمات غير متاح", "Call history unavailable", "سابقه تماس در دسترس نیست"),
                                tr("تعذّرت قراءة سجل المكالمات؛ لم تتغير البيانات.", "Could not read call history; no data changed.", "خواندن سابقه تماس ناموفق بود")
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
        CockpitImeAwareDialog(onDismissRequest = { dismissFavoriteDialog() }) {
            val tightImeViewport = maxHeight < 230.dp
            val dialogMaxHeight = (maxHeight - if (tightImeViewport) 4.dp else 16.dp).coerceAtLeast(1.dp)
            val formScrollState = rememberScrollState()
            Surface(
                modifier = Modifier
                    .fillMaxWidth(if (tightImeViewport) 0.90f else 0.82f)
                    .widthIn(max = if (tightImeViewport) 460.dp else 430.dp)
                    .heightIn(max = dialogMaxHeight)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        MaterialTheme.shapes.extraLarge
                    )
                    .testTag("phone_favorite_dialog"),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 10.dp
            ) {
                val formFields: @Composable () -> Unit = {
                    OutlinedTextField(
                        value = favoriteName,
                        onValueChange = { favoriteName = it.take(64) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = if (tightImeViewport) 50.dp else 56.dp)
                            .testTag("phone_favorite_name"),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        leadingIcon = {
                            Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(18.dp))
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
                            .heightIn(min = if (tightImeViewport) 50.dp else 56.dp)
                            .testTag("phone_favorite_number"),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                        leadingIcon = {
                            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        isError = favoriteAlreadySaved,
                        supportingText = if (favoriteAlreadySaved) {
                            {
                                Text(
                                    tr(
                                        "هذا الرقم في المفضّلة بالفعل",
                                        "Number already in favorites",
                                        "این شماره از قبل در برگزیده‌هاست"
                                    ),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        } else null,
                        placeholder = {
                            Text(tr("رقم الهاتف", "Phone number", "شماره تلفن"))
                        }
                    )
                }
                val actionRow: @Composable () -> Unit = {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        OutlinedButton(
                            onClick = { dismissFavoriteDialog() },
                            modifier = Modifier.weight(1f).height(if (tightImeViewport) 38.dp else 42.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            shape = MaterialTheme.shapes.small,
                            interactionSource = rememberTouchFeedbackInteractionSource()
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
                            modifier = Modifier.weight(1f).height(if (tightImeViewport) 38.dp else 42.dp).testTag("phone_favorite_add"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            shape = MaterialTheme.shapes.small,
                            interactionSource = rememberTouchFeedbackInteractionSource()
                        ) {
                            Icon(
                                if (editingFavoriteId == null) Icons.Filled.Add else Icons.Filled.Check,
                                null,
                                Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (editingFavoriteId == null) tr("إضافة", "Add", "افزودن") else tr("حفظ", "Save", "ذخیره"))
                        }
                    }
                }

                if (tightImeViewport) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = dialogMaxHeight)
                            .verticalScroll(formScrollState)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                if (editingFavoriteId == null) {
                                    tr("إضافة إلى المفضلة", "Add to favorites", "افزودن به برگزیده‌ها")
                                } else {
                                    tr("تعديل المفضلة", "Edit favorite", "ویرایش مخاطب برگزیده")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { dismissFavoriteDialog() },
                                modifier = Modifier.size(30.dp),
                                interactionSource = rememberTouchFeedbackInteractionSource()
                            ) {
                                Icon(
                                    Icons.Filled.Cancel,
                                    contentDescription = tr("إغلاق", "Close", "بستن"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        formFields()
                        actionRow()
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = dialogMaxHeight)
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(formScrollState),
                            verticalArrangement = Arrangement.spacedBy(11.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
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
                                                "احفظ الاسم والرقم للوصول السريع",
                                                "Save a name and number for quick access",
                                                "نام و شماره را برای دسترسی سریع ذخیره کنید"
                                            )
                                        } else {
                                            tr(
                                                "عدّل اسم أو رقم المفضّلة",
                                                "Edit the saved favorite name or number",
                                                "نام یا شماره مخاطب را ویرایش کنید"
                                            )
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { dismissFavoriteDialog() },
                                    modifier = Modifier.size(32.dp),
                                    interactionSource = rememberTouchFeedbackInteractionSource()
                                ) {
                                    Icon(
                                        Icons.Filled.Cancel,
                                        contentDescription = tr("إغلاق", "Close", "بستن"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            formFields()
                        }
                        actionRow()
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
                    },
                interactionSource = rememberTouchFeedbackInteractionSource()) { Text(tr("اتصال", "Call", "تماس")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDialNumber = null }, interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(tr("إلغاء", "Cancel", "لغو"))
                }
            }
        )
    }

    pendingConfirmedCommand?.let { command ->
        val description = when (command) {
            PhoneSerialCommand.REDIAL_LAST -> tr("إعادة الاتصال بآخر رقم مستخدم؟", "Redial the last number?", "تماس مجدد با آخرین شماره؟")
            PhoneSerialCommand.ANSWER_INCOMING -> tr("الرد على المكالمة الواردة؟", "Answer the incoming call?", "به تماس ورودی پاسخ داده شود؟")
            PhoneSerialCommand.REJECT_INCOMING -> tr("رفض المكالمة الواردة؟", "Reject the incoming call?", "تماس ورودی رد شود؟")
            PhoneSerialCommand.START_PAIRING_MODE -> tr("قد ينقطع البلوتوث أو الصوت مؤقتاً. بدء الاقتران؟", "Bluetooth or audio may pause briefly. Start pairing?", "ممکن است بلوتوث یا صدا موقتاً قطع شود. جفت‌سازی آغاز شود؟")
            PhoneSerialCommand.CANCEL_PAIRING_MODE -> tr("قد ينقطع الاتصال أو الصوت مؤقتاً. إلغاء الاقتران؟", "Connection or audio may pause briefly. Cancel pairing?", "ممکن است اتصال یا صدا موقتاً قطع شود. جفت‌سازی لغو شود؟")
            PhoneSerialCommand.START_DEVICE_SEARCH -> tr("قد ينقطع الصوت أو الاتصال أثناء البحث. متابعة؟", "Audio or connection may pause during search. Continue?", "ممکن است صدا یا اتصال هنگام جست‌وجو قطع شود. ادامه؟")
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
                    },
                interactionSource = rememberTouchFeedbackInteractionSource()) { Text(tr("متابعة", "Continue", "ادامه")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmedCommand = null }, interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                        "قد تقطع أوامر الاقتران والبحث البلوتوث أو الصوت لثوانٍ. سيحتاج كل أمر إلى تأكيد مستقل. هل تريد إظهارها؟",
                        "Pairing and search may interrupt Bluetooth or audio briefly. Each command still needs confirmation. Show these controls?",
                        "فرمان‌های جفت‌سازی و جست‌وجو ممکن است بلوتوث یا صدا را موقتاً قطع کنند. هر فرمان جداگانه تأیید می‌شود. این گزینه‌ها نمایش داده شوند؟"
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        advancedCommandsAcknowledged = true
                        showAdvancedWarning = false
                    },
                interactionSource = rememberTouchFeedbackInteractionSource()) { Text(tr("أفهم، أظهر الأوامر", "I understand, show commands", "متوجه شدم، نمایش فرمان‌ها")) }
            },
            dismissButton = {
                TextButton(onClick = { showAdvancedWarning = false }, interactionSource = rememberTouchFeedbackInteractionSource()) {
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
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f), MaterialTheme.shapes.small)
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
                        .clip(MaterialTheme.shapes.extraSmall)
                        .touchFeedbackClickable(enabled = canDialNumber, role = Role.Button) { onDial(number) }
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
                    CockpitIconContainer(
                        containerSize = 34.dp,
                        highlighted = canDialNumber,
                        contentPadding = 6.dp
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
                        modifier = Modifier.size(38.dp).testTag("phone_contact_favorite_${contact.id}_$index"),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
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
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .touchFeedbackClickable(enabled = canControl, role = Role.Button, onClick = onDial)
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
        CockpitIconContainer(
            containerSize = 34.dp,
            highlighted = true,
            contentPadding = 6.dp
        ) {
            Icon(
                Icons.Filled.Call,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(36.dp).testTag("phone_favorite_edit_${favorite.id}"), interactionSource = rememberTouchFeedbackInteractionSource()) {
            Icon(Icons.Filled.Edit, editDescription, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp).testTag("phone_favorite_delete_${favorite.id}"), interactionSource = rememberTouchFeedbackInteractionSource()) {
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
        Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .touchFeedbackClickable(enabled = canDialEntry, role = Role.Button, onClick = onDial)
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
        CockpitIconContainer(
            containerSize = 34.dp,
            highlighted = canDialEntry,
            contentPadding = 6.dp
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
