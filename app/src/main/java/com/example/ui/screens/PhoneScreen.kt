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
import com.example.ui.theme.LocalCockpitDesignTokens
import com.example.ui.theme.LocalCockpitSemanticColors

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.media.DiscoveredCallLogEntry
import com.example.media.DiscoveredContact
import com.example.media.PhoneDataStatus
import com.example.media.PhoneFavorite
import com.example.media.PhoneProbeSummary
import com.example.model.BluetoothConnectionStatus
import com.example.media.PhoneSerialCommand
import com.example.media.PhoneNumberPolicy
import com.example.model.AppLanguage
import com.example.model.LauncherSettings

private enum class PhoneLibraryTab { CONTACTS, HISTORY, FAVORITES }

internal data class PhoneSearchSurfacePalette(
    val panel: Color,
    val field: Color
)

@Composable
internal fun phoneSearchSurfacePalette() = PhoneSearchSurfacePalette(
    panel = MaterialTheme.colorScheme.surfaceVariant,
    field = MaterialTheme.colorScheme.surface
)

@Composable
fun PhoneScreen(
    probeSummary: PhoneProbeSummary,
    favorites: List<PhoneFavorite>,
    settings: LauncherSettings,
    directControlAvailable: Boolean,
    directControlProbeComplete: Boolean,
    replaceLeadingPlusWith00: Boolean,
    onPlusModeChange: (Boolean) -> Unit,
    onOpenFactoryBtSettings: () -> Unit,
    onLaunchPhoneLink: () -> Unit,
    onDialNumber: (String, Boolean) -> Unit,
    onCallCommand: (PhoneSerialCommand) -> Unit,
    onAddFavorite: (String, String) -> Unit,
    onUpdateFavorite: (Long, String, String) -> Unit,
    onDeleteFavorite: (Long) -> Unit,
    onRefreshPhoneData: () -> Unit,
    imeVisible: Boolean = false,
    modifier: Modifier = Modifier
) {
    val arabic = settings.language == AppLanguage.AR
    val persian = settings.language == AppLanguage.FA
    val phoneConnected = probeSummary.connectionStatus == BluetoothConnectionStatus.CONNECTED
    val phoneDisconnected = probeSummary.connectionStatus == BluetoothConnectionStatus.DISCONNECTED
    val phoneConnectionUnknown = probeSummary.connectionStatus == BluetoothConnectionStatus.UNKNOWN
    val canControl = phoneConnected && probeSummary.phoneAddressAvailable &&
        directControlProbeComplete && directControlAvailable
    var dialNumber by rememberSaveable { mutableStateOf("") }
    var contactsQuery by rememberSaveable { mutableStateOf("") }
    var historyQuery by rememberSaveable { mutableStateOf("") }
    var favoriteName by rememberSaveable { mutableStateOf("") }
    var favoriteNumber by rememberSaveable { mutableStateOf("") }
    var editingFavoriteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showFavoriteDialog by rememberSaveable { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    var phoneRootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var searchAnchorPositionInRoot by remember { mutableStateOf(Offset.Zero) }
    var searchAnchorSizePx by remember { mutableStateOf(IntSize.Zero) }
    var searchAnchorReady by remember { mutableStateOf(false) }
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
    val hasSearchField = tab != PhoneLibraryTab.FAVORITES
    // The single search editor is drawn in a Phone-root overlay. Its measured anchor
    // reserves the inline slot without becoming a second input or moving page chrome.
    val ultraCompactViewport = pageHeightDp < 220f && !imeVisible
    val panelPadding = when {
        ultraCompactViewport -> 0.dp
        alertReducedViewport -> 2.dp
        compactViewport -> 6.dp
        else -> 8.dp
    }
    // Preserve the established toolbar-to-panels separation. The Phone route uses
    // its actual reduced constraints; the Activity root remains the IME measurement owner.
    val headerPanelGap = when {
        ultraCompactViewport -> 0.dp
        alertReducedViewport -> 8.dp
        compactViewport -> 9.dp
        else -> 10.dp
    }
    val panelHorizontalGap = if (alertReducedViewport) 7.dp else if (compactViewport) 8.dp else 10.dp
    val dialKeyGap = if (alertReducedViewport) 3.dp else if (compactViewport) 4.dp else 5.dp
    val dialKeyHorizontalGap = if (alertReducedViewport) 7.dp else if (compactViewport) 8.dp else 9.dp
    val callButtonGap = if (alertReducedViewport) 10.dp else if (compactViewport) 12.dp else 14.dp
    val libraryPanelGap = when {
        ultraCompactViewport -> 4.dp
        alertReducedViewport -> 7.dp
        compactViewport -> 8.dp
        else -> 9.dp
    }
    // Keep the single moving search editor at its native 56dp height in both positions.
    val searchFieldHeight = 56.dp


    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .testTag("phone_screen_viewport")
            .onGloballyPositioned { coordinates ->
                phoneRootCoordinates = coordinates
            },
        contentAlignment = Alignment.TopStart
    ) {
        Column(
            Modifier.fillMaxSize()
                .testTag("phone_screen_content")
        ) {
        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth()
                .then(if (ultraCompactViewport) Modifier.height(0.dp) else Modifier)
                .testTag("phone_toolbar_panel"),
            contentPadding = 0.dp,
            applyProfileMinimumContentPadding = false
        ) {
            if (!ultraCompactViewport) {
                Row(
                    Modifier.fillMaxWidth().padding(
                    horizontal = if (alertReducedViewport) 8.dp else 10.dp,
                    vertical = when {
                        ultraCompactViewport -> 0.dp
                        alertReducedViewport -> 3.dp
                        compactViewport -> 5.dp
                        else -> 6.dp
                    }
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier.size(
                        when {
                            ultraCompactViewport -> 26.dp
                            alertReducedViewport -> 30.dp
                            else -> 34.dp
                        }
                    ).clip(CircleShape).background(
                        when {
                            phoneConnected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            phoneDisconnected -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)
                        }
                    ).testTag("phone_connection_bluetooth_icon"),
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
                Row(
                    modifier = Modifier.testTag("phone_status_group"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        when {
                            phoneConnected -> tr("الهاتف متصل", "Phone connected", "تلفن متصل است")
                            phoneDisconnected -> tr("الهاتف غير متصل", "Phone disconnected", "تلفن متصل نیست")
                            else -> tr("جارٍ التحقق من الاتصال", "Checking connection", "در حال بررسی اتصال")
                        },
                        modifier = Modifier.testTag("phone_connected_label"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            phoneConnected -> MaterialTheme.colorScheme.primary
                            phoneDisconnected -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                    if (phoneConnected) {
                        val signalLevel = probeSummary.signalLevel
                        val batteryLevel = probeSummary.batteryLevel
                        signalLevel?.let { level ->
                            PhoneSignalIndicator(
                                level = level,
                                description = tr(
                                    "قوة إشارة الهاتف: $level من 5",
                                    "Phone signal strength: $level of 5",
                                    "قدرت آنتن تلفن: $level از ۵"
                                )
                            )
                        }
                        if (signalLevel != null && batteryLevel != null) {
                            Box(
                                Modifier.size(width = 1.dp, height = 14.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f))
                                    .testTag("phone_status_divider")
                            )
                        }
                        batteryLevel?.let { level ->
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
                }
                Spacer(Modifier.weight(1f))
                // This recovery shortcut remains enabled so a disconnected phone can be reconnected.
                CockpitSecondaryButton(
                    onClick = onOpenFactoryBtSettings,
                    modifier = Modifier.size(if (alertReducedViewport) 34.dp else 38.dp)
                        .testTag("phone_bt_settings"),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = tr("فتح تطبيق المصنع", "Open factory app", "باز کردن برنامه کارخانه"),
                        modifier = Modifier.size(if (ultraCompactViewport) 18.dp else 20.dp)
                            .testTag("phone_factory_app_icon")
                    )
                }
                CockpitSecondaryButton(
                    onClick = onLaunchPhoneLink,
                    enabled = phoneConnected && probeSummary.phoneAddressAvailable,
                    modifier = Modifier.size(if (alertReducedViewport) 34.dp else 38.dp)
                        .testTag("phone_link_button"),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        Icons.Filled.ScreenShare,
                        contentDescription = tr("انعكاس شاشة الهاتف", "Phone screen mirroring", "نمایش صفحه تلفن"),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            }
        }

        Spacer(Modifier.height(headerPanelGap))

        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(
                if (ultraCompactViewport) 0.dp else panelHorizontalGap
            )
        ) {
            CockpitGlassCard(
                modifier = Modifier
                    .then(
                        if (ultraCompactViewport) Modifier.width(0.dp)
                        else Modifier.weight(1.02f)
                    )
                    .fillMaxHeight()
                    .testTag("phone_dialpad_panel"),
                contentPadding = panelPadding,
                applyProfileMinimumContentPadding = false
            ) {
                // Allocate the keypad from the card's measured inner height. This uses all
                // available space in the clear state and naturally contracts with the alert.
                BoxWithConstraints(
                    Modifier.fillMaxSize().testTag("phone_dialpad_content")
                ) {
                    val numberFieldHeight = (maxHeight * 0.17f).coerceIn(
                        if (alertReducedViewport) 34.dp else 38.dp,
                        if (alertReducedViewport) 40.dp else 46.dp
                    )
                    // Custom cockpit controls are visually sized by their theme token, while
                    // their complete interaction area is reserved by the parent 48dp action row.
                    val callActionVisualHeight = maxOf(
                        (maxHeight * 0.14f).coerceIn(32.dp, 40.dp),
                        LocalCockpitDesignTokens.current.controlHeight
                    )
                    val callActionHitTargetHeight = 48.dp
                    val dialSectionGap = if (alertReducedViewport) 3.dp else 4.dp
                    val dialKeyTextStyle = if (alertReducedViewport) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MaterialTheme.typography.titleLarge
                    }

                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(dialSectionGap)
                    ) {
                        CompositionLocalProvider(
                            LocalMinimumInteractiveComponentSize provides minOf(48.dp, numberFieldHeight)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().height(numberFieldHeight)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f))
                                    .testTag("phone_number_entry_row")
                                    .padding(start = 9.dp, end = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicTextField(
                                    value = dialNumber,
                                    onValueChange = {},
                                    readOnly = true,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.titleLarge.copy(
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
                                    modifier = Modifier.size(34.dp).testTag("phone_backspace_button"),
                                    interactionSource = rememberTouchFeedbackInteractionSource()
                                ) {
                                    Icon(
                                        Icons.Filled.Backspace,
                                        contentDescription = tr("حذف", "Delete", "حذف"),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = { dialOptionsExpanded = true },
                                        modifier = Modifier.size(34.dp).testTag("phone_dial_options_button"),
                                        interactionSource = rememberTouchFeedbackInteractionSource()
                                    ) {
                                        Icon(
                                            Icons.Filled.MoreVert,
                                            contentDescription = tr("خيارات الاتصال", "Dial options", "گزینه‌های شماره‌گیری"),
                                            modifier = Modifier.size(19.dp)
                                        )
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
                                            interactionSource = rememberTouchFeedbackInteractionSource()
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
                                            },
                                            interactionSource = rememberTouchFeedbackInteractionSource()
                                        )
                                        if (!advancedCommandsAcknowledged) {
                                            DropdownMenuItem(
                                                text = { Text(tr("خيارات الهاتف المتقدمة…", "Advanced phone options…", "گزینه‌های پیشرفته تلفن…")) },
                                                onClick = {
                                                    dialOptionsExpanded = false
                                                    showAdvancedWarning = true
                                                },
                                                interactionSource = rememberTouchFeedbackInteractionSource()
                                            )
                                        } else {
                                            DropdownMenuItem(
                                                text = { Text(tr("رد المكالمة الواردة يدويًا", "Manually answer incoming call", "پاسخ دستی به تماس")) },
                                                onClick = {
                                                    dialOptionsExpanded = false
                                                    pendingConfirmedCommand = PhoneSerialCommand.ANSWER_INCOMING
                                                },
                                                interactionSource = rememberTouchFeedbackInteractionSource()
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("رفض المكالمة الواردة يدويًا", "Manually reject incoming call", "رد دستی تماس")) },
                                                onClick = {
                                                    dialOptionsExpanded = false
                                                    pendingConfirmedCommand = PhoneSerialCommand.REJECT_INCOMING
                                                },
                                                interactionSource = rememberTouchFeedbackInteractionSource()
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("بدء وضع الاقتران", "Start pairing mode", "شروع حالت جفت‌سازی")) },
                                                onClick = {
                                                    dialOptionsExpanded = false
                                                    pendingConfirmedCommand = PhoneSerialCommand.START_PAIRING_MODE
                                                },
                                                interactionSource = rememberTouchFeedbackInteractionSource()
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("إلغاء وضع الاقتران", "Cancel pairing mode", "لغو حالت جفت‌سازی")) },
                                                onClick = {
                                                    dialOptionsExpanded = false
                                                    pendingConfirmedCommand = PhoneSerialCommand.CANCEL_PAIRING_MODE
                                                },
                                                interactionSource = rememberTouchFeedbackInteractionSource()
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("بدء البحث عن جهاز", "Start device search", "شروع جست‌وجوی دستگاه")) },
                                                onClick = {
                                                    dialOptionsExpanded = false
                                                    pendingConfirmedCommand = PhoneSerialCommand.START_DEVICE_SEARCH
                                                },
                                                interactionSource = rememberTouchFeedbackInteractionSource()
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("إيقاف البحث عن جهاز", "Stop device search", "توقف جست‌وجوی دستگاه")) },
                                                onClick = {
                                                    dialOptionsExpanded = false
                                                    pendingConfirmedCommand = PhoneSerialCommand.STOP_DEVICE_SEARCH
                                                },
                                                interactionSource = rememberTouchFeedbackInteractionSource()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        // The keypad receives the exact remaining height after the number
                        // row and full-height Call/Redial hit-target row have been reserved.
                        // Four equal weighted rows adapt to the alert-reduced viewport without
                        // a fixed-height floor that could push controls outside this card.
                        val keypadRowsModifier = Modifier.weight(1f)
                            .fillMaxWidth()
                            .testTag("phone_keypad_rows")
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(
                                modifier = keypadRowsModifier,
                                verticalArrangement = Arrangement.spacedBy(dialKeyGap)
                            ) {
                                PHONE_DIAL_PAD_ROWS.forEachIndexed { rowIndex, row ->
                                    Row(
                                        Modifier.weight(1f)
                                            .fillMaxWidth()
                                            .testTag("phone_keypad_row_${rowIndex}"),
                                        horizontalArrangement = Arrangement.spacedBy(dialKeyHorizontalGap)
                                    ) {
                                        row.forEachIndexed { columnIndex, key ->
                                            val keyShape = MaterialTheme.shapes.extraSmall
                                            Box(
                                                modifier = Modifier.weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(keyShape)
                                                    .background(
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
                                                    )
                                                    .border(
                                                        1.dp,
                                                        MaterialTheme.colorScheme.outlineVariant.copy(
                                                            alpha = if (canControl) 1f else 0.45f
                                                        ),
                                                        keyShape
                                                    )
                                                    .touchFeedbackClickable(
                                                        enabled = canControl,
                                                        role = Role.Button
                                                    ) {
                                                        if (key == "⌫") dialNumber = dialNumber.dropLast(1)
                                                        else if (dialNumber.length < 24 && (key != "+" || dialNumber.isEmpty())) {
                                                            dialNumber += key
                                                        }
                                                    }
                                                    .testTag("phone_key_${rowIndex}_${columnIndex}"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    key,
                                                    modifier = Modifier.testTag("phone_key_label_${rowIndex}_${columnIndex}"),
                                                    style = dialKeyTextStyle,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(
                                                        alpha = if (canControl) 1f else 0.38f
                                                    ),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        CompositionLocalProvider(
                            LocalMinimumInteractiveComponentSize provides callActionHitTargetHeight
                        ) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .height(callActionHitTargetHeight)
                                    .testTag("phone_dial_actions_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(callButtonGap)
                            ) {
                                val semantic = LocalCockpitSemanticColors.current
                                CockpitPrimaryButton(
                                    text = tr("اتصال", "Call", "تماس"),
                                    icon = Icons.Filled.Call,
                                    onClick = { dial(dialNumber) },
                                    enabled = canControl && dialNumber.isNotBlank(),
                                    accentColor = semantic.good,
                                    contentColor = semantic.onGood,
                                    modifier = Modifier.weight(1.35f)
                                        .height(callActionVisualHeight)
                                        .testTag("phone_dial_button"),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                )
                                CockpitSecondaryButton(
                                    onClick = { pendingConfirmedCommand = PhoneSerialCommand.REDIAL_LAST },
                                    enabled = canControl,
                                    modifier = Modifier.weight(1f)
                                        .height(callActionVisualHeight)
                                        .testTag("phone_redial_button"),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Filled.CallMade, null, Modifier.size(15.dp))
                                    Text(
                                        tr("إعادة", "Redial", "مجدد"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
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
                val refreshWidth = if (alertReducedViewport) 38.dp else if (compactViewport) 40.dp else 42.dp
                Column(
                    Modifier.fillMaxSize().testTag("phone_library_content"),
                    verticalArrangement = Arrangement.spacedBy(libraryPanelGap)
                ) {
                    // The four library actions always occupy the same first row.
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("phone_library_tabs_row"),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                        CockpitSecondaryButton(
                            onClick = onRefreshPhoneData,
                            enabled = phoneConnected && probeSummary.phoneAddressAvailable &&
                                probeSummary.contactsStatus != PhoneDataStatus.LOADING &&
                                probeSummary.callLogStatus != PhoneDataStatus.LOADING,
                            modifier = Modifier.width(refreshWidth).height(tabHeight).testTag("phone_refresh_data"),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = tr("تحديث الأسماء والسجل", "Refresh contacts and call history", "به‌روزرسانی مخاطبین و سابقه تماس"),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    if (hasSearchField) {
                        // This empty slot reserves the normal field position in the library layout.
                        // The single editable field is drawn in the Phone root overlay and measured
                        // against this anchor, so it can move without being reparented or duplicated.
                        Box(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = 5.dp)
                                .height(searchFieldHeight)
                                .testTag("phone_search_field_frame")
                        ) {
                            Box(
                                Modifier.fillMaxSize()
                                    .onGloballyPositioned { coordinates ->
                                        // Convert directly into the Phone root's local coordinate space.
                                        // Global screen coordinates already include route transforms;
                                        // reapplying them as local offsets would double-scale the field.
                                        val rootCoordinates = phoneRootCoordinates
                                        if (rootCoordinates != null) {
                                            val localPosition = rootCoordinates.localPositionOf(
                                                coordinates,
                                                Offset.Zero
                                            )
                                            if (localPosition != searchAnchorPositionInRoot) {
                                                searchAnchorPositionInRoot = localPosition
                                            }
                                            if (coordinates.size != searchAnchorSizePx) {
                                                searchAnchorSizePx = coordinates.size
                                            }
                                            searchAnchorReady = true
                                        }
                                    }
                                    .testTag("phone_search_anchor")
                            )
                        }
                    }

                    Box(
                        Modifier.weight(1f).fillMaxWidth()
                            .testTag("phone_library_results_viewport")
                    ) {
                        when {
                            tab == PhoneLibraryTab.FAVORITES -> {
                                Column(
                                    Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(libraryPanelGap)
                                ) {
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
                                    CompositionLocalProvider(
                                        LocalLayoutDirection provides LayoutDirection.Ltr
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().testTag("phone_favorite_footer"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CockpitPrimaryButton(
                                                text = tr("إضافة", "Add", "افزودن"),
                                                onClick = {
                                                    editingFavoriteId = null
                                                    favoriteName = ""
                                                    favoriteNumber = ""
                                                    showFavoriteDialog = true
                                                },
                                                modifier = Modifier.height(38.dp)
                                                    .testTag("phone_favorite_open_add"),
                                                icon = Icons.Filled.Add,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                            )
                                            Spacer(Modifier.weight(1f))
                                            Text(
                                                tr(
                                                    "${favorites.size} جهة",
                                                    "${favorites.size} favorites",
                                                    "${favorites.size} مخاطب"
                                                ),
                                                modifier = Modifier.widthIn(min = 60.dp)
                                                    .testTag("phone_favorite_count"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                textAlign = TextAlign.End
                                            )
                                        }
                                    }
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

        val contactsTabSelected = tab == PhoneLibraryTab.CONTACTS
        val activeQuery = if (contactsTabSelected) contactsQuery else historyQuery
        val searchHint = if (contactsTabSelected) {
            tr("بحث بالاسم أو الرقم", "Search name or number", "جست‌وجو با نام یا شماره")
        } else {
            tr("بحث في سجل المكالمات", "Search call history", "جست‌وجو در سابقه تماس")
        }
        val searchTitle = if (contactsTabSelected) {
            tr("البحث في الأسماء", "Search contacts", "جست‌وجو در مخاطبین")
        } else {
            tr("البحث في سجل المكالمات", "Search call history", "جست‌وجو در سابقه تماس")
        }
        val searchSubtitle = tr(
            "اكتب الاسم أو الرقم لتصفية النتائج",
            "Enter a name or number to filter results",
            "برای فیلتر نتایج، نام یا شماره را وارد کنید"
        )
        val focusRequester = remember { FocusRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        val dismissSearch = {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            searchExpanded = false
        }

        BackHandler(enabled = searchExpanded) {
            dismissSearch()
        }

        LaunchedEffect(searchExpanded) {
            if (searchExpanded) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        }

        LaunchedEffect(hasSearchField) {
            if (!hasSearchField) {
                if (searchExpanded) dismissSearch()
                // Favorites has no search anchor. Require a fresh measurement when
                // returning to Contacts/History after any route or viewport movement.
                searchAnchorReady = false
            }
        }

        val density = LocalDensity.current
        val anchorX = with(density) { searchAnchorPositionInRoot.x.toDp() }
        val anchorY = with(density) { searchAnchorPositionInRoot.y.toDp() }
        val anchorWidth = with(density) { searchAnchorSizePx.width.toDp() }

        val veryShortSearchViewport = maxHeight < 124.dp
        val shortSearchViewport = maxHeight < 180.dp
        val panelHorizontalPadding = when {
            // With the header and vertical chrome removed, the opaque TextField must own
            // the complete visible bounds; otherwise this inset leaves a pale band outside its outline.
            veryShortSearchViewport -> 0.dp
            shortSearchViewport -> 12.dp
            else -> 16.dp
        }
        val panelVerticalPadding = when {
            veryShortSearchViewport -> 0.dp
            shortSearchViewport -> 6.dp
            else -> 12.dp
        }
        val panelHeaderHeight = when {
            veryShortSearchViewport -> 0.dp
            shortSearchViewport -> 48.dp
            else -> 48.dp
        }
        val panelFieldGap = when {
            veryShortSearchViewport -> 0.dp
            shortSearchViewport -> 5.dp
            else -> 9.dp
        }
        // Keep the Material text field at its native 56dp height. Only its surrounding
        // panel chrome becomes denser when the keyboard leaves a short route viewport.
        val panelHeight = panelVerticalPadding * 2 + panelHeaderHeight + panelFieldGap + searchFieldHeight
        val panelWidth = minOf((maxWidth - 20.dp).coerceAtLeast(1.dp), 480.dp)
        val panelLeft = ((maxWidth - panelWidth) / 2).coerceAtLeast(0.dp)
        val panelTop = ((maxHeight - panelHeight) / 2).coerceAtLeast(0.dp)
        val expandedFieldWidth = (panelWidth - panelHorizontalPadding * 2).coerceAtLeast(1.dp)
        val expandedFieldLeft = panelLeft + panelHorizontalPadding
        val expandedFieldTop = panelTop + panelVerticalPadding + panelHeaderHeight + panelFieldGap

        val fieldX by animateDpAsState(
            targetValue = if (searchExpanded) expandedFieldLeft else anchorX,
            animationSpec = tween(durationMillis = 220),
            label = "phone-search-field-x"
        )
        val fieldY by animateDpAsState(
            targetValue = if (searchExpanded) expandedFieldTop else anchorY,
            animationSpec = tween(durationMillis = 220),
            label = "phone-search-field-y"
        )
        val fieldWidth by animateDpAsState(
            targetValue = if (searchExpanded) expandedFieldWidth else anchorWidth,
            animationSpec = tween(durationMillis = 220),
            label = "phone-search-field-width"
        )

        val searchContentLayoutDirection = LocalLayoutDirection.current
        val searchSurfacePalette = phoneSearchSurfacePalette()
        if (hasSearchField && phoneRootCoordinates != null && searchAnchorReady) {
            // Box aligns TopStart logically: in an RTL Phone route that is the physical right.
            // Use LTR only for this positioning container; restore page direction for its content.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(
                    Modifier.fillMaxSize()
                        .testTag("phone_search_overlay_layer"),
                    contentAlignment = Alignment.TopStart
                ) {
                    if (searchExpanded) {
                        Box(
                            Modifier.fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.56f))
                                .clickable(onClick = dismissSearch)
                                .testTag("phone_search_scrim")
                        )

                        CompositionLocalProvider(
                            LocalLayoutDirection provides searchContentLayoutDirection
                        ) {
                            Surface(
                                modifier = Modifier.absoluteOffset(x = panelLeft, y = panelTop)
                                    .width(panelWidth)
                                    .height(panelHeight)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                        MaterialTheme.shapes.extraLarge
                                    )
                                    .testTag("phone_search_panel"),
                                shape = MaterialTheme.shapes.extraLarge,
                                // Keep the surrounding card distinct from the opaque field surface.
                                // OutlinedTextField is transparent by default in Material 3.
                                color = searchSurfacePalette.panel,
                                tonalElevation = 12.dp
                            ) {
                                Box(Modifier.fillMaxSize()) {
                                    // Eat taps on blank panel space without placing a pointer handler
                                    // above the close button or the moving TextField sibling.
                                    Box(
                                        Modifier.fillMaxSize()
                                            .pointerInput(Unit) { detectTapGestures { } }
                                    )
                                    Column(
                                        Modifier.fillMaxSize().padding(
                                            horizontal = panelHorizontalPadding,
                                            vertical = panelVerticalPadding
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(panelFieldGap)
                                    ) {
                                        if (!veryShortSearchViewport) {
                                            Row(
                                                Modifier.fillMaxWidth().height(panelHeaderHeight),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(
                                                    Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Text(
                                                        searchTitle,
                                                        modifier = Modifier.testTag("phone_search_panel_title"),
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (!shortSearchViewport) {
                                                        Text(
                                                            searchSubtitle,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = dismissSearch,
                                                    modifier = Modifier.size(36.dp)
                                                        .testTag("phone_search_close")
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Close,
                                                        contentDescription = tr(
                                                            "إغلاق البحث",
                                                            "Close search",
                                                            "بستن جست‌وجو"
                                                        ),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    CompositionLocalProvider(
                        LocalLayoutDirection provides searchContentLayoutDirection
                    ) {
                        OutlinedTextField(
                            value = activeQuery,
                            onValueChange = { value ->
                                if (contactsTabSelected) contactsQuery = value else historyQuery = value
                            },
                            modifier = Modifier.absoluteOffset(x = fieldX, y = fieldY)
                                .width(fieldWidth)
                                .height(searchFieldHeight)
                                .focusRequester(focusRequester)
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused && !searchExpanded) {
                                        searchExpanded = true
                                    }
                                }
                                .testTag("phone_search_editor"),
                            readOnly = !searchExpanded,
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = searchSurfacePalette.field,
                                unfocusedContainerColor = searchSurfacePalette.field,
                                disabledContainerColor = searchSurfacePalette.field,
                                errorContainerColor = searchSurfacePalette.field
                            ),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                textDirection = TextDirection.Content
                            ),
                            leadingIcon = {
                                Icon(Icons.Filled.Search, null, Modifier.size(17.dp))
                            },
                            trailingIcon = if (activeQuery.isNotBlank()) {
                                {
                                    IconButton(
                                        onClick = {
                                            if (contactsTabSelected) {
                                                contactsQuery = ""
                                            } else {
                                                historyQuery = ""
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = tr(
                                                "مسح البحث",
                                                "Clear search",
                                                "پاک‌کردن جست‌وجو"
                                            ),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            } else null,
                            placeholder = {
                                Text(
                                    searchHint,
                                    modifier = Modifier.testTag(
                                        if (contactsTabSelected) {
                                            "phone_contacts_search_placeholder"
                                        } else {
                                            "phone_history_search_placeholder"
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                imeAction = androidx.compose.ui.text.input.ImeAction.Search
                            ),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                onSearch = { dismissSearch() }
                            )
                        )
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

                // The same header, fields and actions remain in the tree at every height.
                // Only spacing and dimensions adapt; the focused TextFields are never reparented.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = dialogMaxHeight)
                        .fillMaxHeight()
                        .verticalScroll(formScrollState)
                        .padding(
                            horizontal = if (tightImeViewport) 12.dp else 18.dp,
                            vertical = if (tightImeViewport) 10.dp else 16.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (tightImeViewport) 8.dp else 11.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (tightImeViewport) 8.dp else 10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(if (tightImeViewport) 32.dp else 42.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(
                                Modifier.size(if (tightImeViewport) 32.dp else 42.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (editingFavoriteId == null) Icons.Filled.Star else Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(if (tightImeViewport) 18.dp else 22.dp)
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
                                style = if (tightImeViewport) MaterialTheme.typography.titleSmall
                                    else MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { dismissFavoriteDialog() },
                            modifier = Modifier.size(if (tightImeViewport) 30.dp else 32.dp),
                            interactionSource = rememberTouchFeedbackInteractionSource()
                        ) {
                            Icon(
                                Icons.Filled.Cancel,
                                contentDescription = tr("إغلاق", "Close", "بستن"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(if (tightImeViewport) 18.dp else 19.dp)
                            )
                        }
                    }
                    formFields()
                    actionRow()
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
            .testTag("phone_signal_indicator")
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
            .testTag("phone_battery_indicator")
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
                Modifier.padding(bottom = 1.dp).testTag("phone_contact_name_${contact.id}"),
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
                        Modifier.weight(1f).testTag("phone_contact_number_text_${contact.id}_$index"),
                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        Modifier.size(34.dp).testTag("phone_contact_call_${contact.id}_$index"),
                        contentAlignment = Alignment.Center
                    ) {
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
