package com.example

import android.Manifest
import android.content.BroadcastReceiver
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.MediaSourceType
import com.example.model.BtCallPhase
import com.example.model.DataProviderMode
import com.example.ui.feedback.LauncherFeedbackHost
import com.example.ui.components.CockpitAmbientBackdrop
import com.example.ui.components.CockpitAnimatedContent
import com.example.ui.components.CockpitModalHostState
import com.example.ui.components.CockpitModalOverlayHost
import com.example.ui.components.CockpitNavRail
import com.example.ui.components.CockpitPageViewport
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.cockpitViewportReferenceHeight
import com.example.ui.components.resolveEffectiveImeBottomInsetDp
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.LocalCockpitModalHost
import com.example.ui.components.TopStatusStrip
import com.example.ui.components.VehicleAlertCenterHost
import com.example.ui.screens.AppDrawerScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.MediaHubScreen
import com.example.ui.screens.NavigationScreen
import com.example.ui.screens.NotificationCenterPolicy
import com.example.ui.screens.NotificationCenterScreen
import com.example.ui.screens.NotificationFilter
import com.example.ui.screens.PhoneScreen
import com.example.ui.screens.ScreensaverOverlay
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TripAndMaintenanceScreen
import com.example.ui.screens.VehicleDetailsScreen
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import com.example.ui.touch.LocalTouchFeedbackController
import kotlinx.coroutines.delay
import java.util.Calendar

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_USB_MEDIA = "com.example.extra.OPEN_USB_MEDIA"
        const val EXTRA_OPEN_MAINTENANCE = "com.example.extra.OPEN_MAINTENANCE"
        const val EXTRA_MAINTENANCE_ITEM_ID = "com.example.extra.MAINTENANCE_ITEM_ID"
        const val EXTRA_NOTIFICATION_EVENT_KEY = "com.example.extra.NOTIFICATION_EVENT_KEY"
    }

    // SavedStateViewModelFactory delegates AndroidViewModel creation to the process-wide
    // AndroidViewModelFactory.getInstance(application) singleton. Robolectric can create a new
    // Application for each Activity while that singleton survives in the test process, causing
    // a later Activity's ViewModel to retain an earlier Application and its repository graph.
    // CockpitViewModel has no SavedStateHandle dependency, so bind its factory directly to this
    // Activity's Application instead of using the global singleton.
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory by lazy(
        LazyThreadSafetyMode.NONE
    ) {
        ViewModelProvider.AndroidViewModelFactory(application)
    }

    private val viewModel: CockpitViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleUsbMediaInsertionIntent(intent)
        handleMaintenanceNotificationIntent(intent)
        enableEdgeToEdge()
        setContent {
            CockpitRoot(viewModel = viewModel)
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setLauncherForeground(true)
    }

    override fun onResume() {
        super.onResume()
        (application as? QuickCockpitApplication)?.usbEjectGuardPolicy?.onActivityResumed()
        viewModel.onResume()
        applyWindowBrightnessLock(
            win = window,
            preventAutoDim = viewModel.settings.value.preventAutoBrightnessDim,
            lockedBrightness = viewModel.lockedBrightnessOverride.value,
            screensaverVisible = viewModel.screensaverVisible.value
        )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        viewModel.setLauncherWindowFocused(hasFocus)
        if (hasFocus) {
            applyWindowBrightnessLock(
                win = window,
                preventAutoDim = viewModel.settings.value.preventAutoBrightnessDim,
                lockedBrightness = viewModel.lockedBrightnessOverride.value,
                screensaverVisible = viewModel.screensaverVisible.value
            )
        }
    }

    override fun onPause() {
        viewModel.onLauncherPaused()
        (application as? QuickCockpitApplication)?.usbEjectGuardPolicy?.onActivityPaused()
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        viewModel.setLauncherForeground(false)
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        viewModel.onUserInteraction()
        return super.dispatchTouchEvent(ev)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        viewModel.onUserInteraction()
        if (viewModel.onAndroidKeyDown(keyCode)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleUsbMediaInsertionIntent(intent)
        handleMaintenanceNotificationIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            viewModel.navigateTo(CockpitRoute.DASHBOARD)
        }
    }

    private fun handleUsbMediaInsertionIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_USB_MEDIA, false) == true) {
            intent.removeExtra(EXTRA_OPEN_USB_MEDIA)
            viewModel.openUsbMediaAfterInsertion()
        }
    }

    private fun handleMaintenanceNotificationIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_MAINTENANCE, false) == true) {
            intent.removeExtra(EXTRA_OPEN_MAINTENANCE)
            val itemId = intent.getLongExtra(EXTRA_MAINTENANCE_ITEM_ID, -1L)
            val eventKey = intent.getStringExtra(EXTRA_NOTIFICATION_EVENT_KEY)
            intent.removeExtra(EXTRA_MAINTENANCE_ITEM_ID)
            intent.removeExtra(EXTRA_NOTIFICATION_EVENT_KEY)
            if (itemId > 0L) {
                viewModel.openExternalNotificationTarget(
                    route = CockpitRoute.TRIP_MAINTENANCE,
                    entityId = itemId.toString(),
                    subId = "maintenance_item",
                    eventKey = eventKey
                )
            } else {
                viewModel.navigateTo(CockpitRoute.TRIP_MAINTENANCE)
            }
        }
    }
}

@Composable
fun CockpitRoot(viewModel: CockpitViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val accessibilityServiceConnected by viewModel.accessibilityServiceConnected.collectAsStateWithLifecycle()
    val permissionContext = LocalContext.current
    var hasGpsPermission by remember {
        androidx.compose.runtime.mutableStateOf(
            ContextCompat.checkSelfPermission(permissionContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasNotificationPermission by remember {
        androidx.compose.runtime.mutableStateOf(
            android.os.Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(permissionContext, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }
    val gpsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasGpsPermission = granted
        viewModel.refreshGpsTracking()
    }
    var hasUsbStoragePermission by remember {
        androidx.compose.runtime.mutableStateOf(
            ContextCompat.checkSelfPermission(
                permissionContext,
                if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                else Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var pendingUsbSelection by remember {
        mutableStateOf<Pair<com.example.model.UsbTrackItem, List<com.example.model.UsbTrackItem>>?>(null)
    }
    var pendingUsbLibraryAction by remember { mutableStateOf<String?>(null) }
    var pendingUsbFolderPath by remember { mutableStateOf<String?>(null) }
    val usbStoragePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasUsbStoragePermission = granted
        if (granted) {
            when (pendingUsbLibraryAction) {
                "dashboard" -> viewModel.selectMediaSource(MediaSourceType.USB_MUSIC)
                "open" -> viewModel.openUsbPage(pendingUsbFolderPath)
                "folder" -> pendingUsbFolderPath?.let(viewModel::playUsbFolder)
                "all" -> viewModel.playAllUsbTracks()
                "refresh" -> viewModel.refreshUsbLibrary()
                else -> {
                    viewModel.refreshUsbLibrary()
                    pendingUsbSelection?.let { (track, queue) -> viewModel.selectUsbTrack(track, queue) }
                }
            }
        }
        pendingUsbSelection = null
        pendingUsbLibraryAction = null
        pendingUsbFolderPath = null
    }
    val vehicleState by viewModel.vehicleState.collectAsStateWithLifecycle()
    val tpmsHistory by viewModel.tpmsHistory.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val mcuAudio by viewModel.mcuAudio.collectAsStateWithLifecycle()
    val connectivity by viewModel.connectivity.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val navApps by viewModel.navApps.collectAsStateWithLifecycle()
    val savedNavigationDestinations by viewModel.savedNavigationDestinations.collectAsStateWithLifecycle()
    val liveTrip by viewModel.liveTrip.collectAsStateWithLifecycle()
    val tripHistory by viewModel.tripHistory.collectAsStateWithLifecycle()
    val fuelLogs by viewModel.fuelLogs.collectAsStateWithLifecycle()
    val zeroToHundredMs by viewModel.zeroToHundredMs.collectAsStateWithLifecycle()
    val zeroToHundredState by viewModel.zeroToHundredState.collectAsStateWithLifecycle()
    val maintenanceItems by viewModel.maintenanceItems.collectAsStateWithLifecycle()
    val maintenanceHistory by viewModel.maintenanceHistory.collectAsStateWithLifecycle()
    val backupUiState by viewModel.backupUiState.collectAsStateWithLifecycle()
    val factoryReminders by viewModel.factoryReminders.collectAsStateWithLifecycle()
    val activeAlerts by viewModel.activeAlerts.collectAsStateWithLifecycle()
    val notificationEvents by viewModel.notificationEvents.collectAsStateWithLifecycle()
    val notificationTarget by viewModel.notificationTarget.collectAsStateWithLifecycle()
    val radioFavorites by viewModel.radioFavorites.collectAsStateWithLifecycle()
    val phoneFavorites by viewModel.phoneFavorites.collectAsStateWithLifecycle()
    val phonePlusAs00 by viewModel.phonePlusAs00.collectAsStateWithLifecycle()
    val phoneProbeSummary by viewModel.phoneProbeSummary.collectAsStateWithLifecycle()
    val adaptersMap by viewModel.adapters.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val rawFramesMap by viewModel.rawFrames.collectAsStateWithLifecycle()
    val logFileStats by viewModel.logFileStats.collectAsStateWithLifecycle()
    val ttsStatus by viewModel.arabicTtsStatus.collectAsStateWithLifecycle()

    val currentRoute by viewModel.currentRoute.collectAsStateWithLifecycle()
    val feedbackEvent by viewModel.feedbackEvent.collectAsStateWithLifecycle()
    var notificationFilter by rememberSaveable { mutableStateOf(NotificationFilter.ALL) }
    var previousNotificationFilter by rememberSaveable { mutableStateOf(NotificationFilter.ALL) }
    var notificationAnchorEventId by rememberSaveable { mutableStateOf<Long?>(null) }
    var notificationAnchorScrollOffset by rememberSaveable { mutableIntStateOf(0) }
    var notificationScrollRequestId by rememberSaveable { mutableIntStateOf(0) }
    val notificationListState = rememberLazyListState()
    LaunchedEffect(notificationFilter) {
        if (previousNotificationFilter != notificationFilter) {
            notificationListState.scrollToItem(0)
            previousNotificationFilter = notificationFilter
        }
    }
    val forceUsbMediaTab by viewModel.forceUsbMediaTab.collectAsStateWithLifecycle()
    val previewLayout by viewModel.previewLayout.collectAsStateWithLifecycle()
    val screensaverVisible by viewModel.screensaverVisible.collectAsStateWithLifecycle()

    LaunchedEffect(screensaverVisible, activeAlerts.isNotEmpty()) {
        if (screensaverVisible && activeAlerts.isNotEmpty()) {
            viewModel.dismissScreensaver()
        }
    }
    val lockedBrightness by viewModel.lockedBrightnessOverride.collectAsStateWithLifecycle()
    val currentBrightness by viewModel.currentBrightness.collectAsStateWithLifecycle()

    val activity = androidx.activity.compose.LocalActivity.current
    LaunchedEffect(
        lockedBrightness,
        settings.preventAutoBrightnessDim,
        settings.lockedBrightnessLevel,
        screensaverVisible
    ) {
        applyWindowBrightnessLock(
            win = activity?.window,
            preventAutoDim = settings.preventAutoBrightnessDim,
            lockedBrightness = lockedBrightness,
            screensaverVisible = screensaverVisible
        )
    }

    val strings = remember(settings.language) { LocalizedStrings.get(settings.language) }
    val preferredNavApp = remember(navApps, settings.preferredNavPackage) {
        navApps.firstOrNull { it.packageName == settings.preferredNavPackage } ?: navApps.firstOrNull()
    }
    val adaptersList = remember(adaptersMap) { adaptersMap.values.sortedBy { it.name } }
    val rawFramesList = remember(rawFramesMap) { rawFramesMap.values.sortedBy { it.frameId } }

    var currentHourOfDay by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var pendingBackupModuleIds by remember { mutableStateOf(setOf<String>()) }
    val appContext = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(appContext, lifecycleOwner) {
        val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                currentHourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            }
        }
        val timeFilter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_TICK)
        }
        runCatching {
            ContextCompat.registerReceiver(appContext, timeReceiver, timeFilter, ContextCompat.RECEIVER_EXPORTED)
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentHourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { appContext.unregisterReceiver(timeReceiver) }
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000L)
            currentHourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            viewModel.checkScreensaverIdleTimeout(System.currentTimeMillis())
            viewModel.enforceBrightnessLockTick()
        }
    }

    val centralBackupCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) viewModel.createCentralBackup(uri, pendingBackupModuleIds)
    }
    val centralBackupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.previewCentralRestore(uri)
    }
    val centralBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.configureCentralBackupFolder(uri)
    }

    BackHandler(enabled = screensaverVisible || currentRoute != CockpitRoute.DASHBOARD) {
        viewModel.navigateBack()
    }

    val hasLiveIlluminationSignal = vehicleState.lights.updatedAtMs > 0L ||
        vehicleState.isIlluminationOn ||
        vehicleState.providerMode == DataProviderMode.SIMULATION

    val touchFeedbackController = remember(appContext) {
        (appContext.applicationContext as? QuickCockpitApplication)?.touchFeedbackController
    }
    val modalHostState = remember { CockpitModalHostState() }
    // Phone and Navigation both host focused text-entry forms while adjustResize contracts
    // the real viewport. Keep responsive shell/density metrics tied to the pre-IME height.
    val keepImeStableRouteMetrics = currentRoute == CockpitRoute.PHONE ||
        currentRoute == CockpitRoute.NAVIGATION

    QuickCockpitTheme(
        settings = settings,
        hourOfDay = currentHourOfDay
    ) {
        SideEffect {
            touchFeedbackController?.updatePolicy(
                enabled = settings.touchFeedbackEnabled,
                volumePercent = settings.touchFeedbackVolumePercent,
                suppressedByUi = vehicleState.isInReverse ||
                    mediaState.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE ||
                    screensaverVisible
            )
        }
        CompositionLocalProvider(
            LocalTouchFeedbackController provides touchFeedbackController,
            LocalCockpitModalHost provides modalHostState
        ) {
        Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background
        ) { innerPadding ->
            CockpitAmbientBackdrop(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    // The Phone route uses the Activity's full content-height delta as a
                    // fallback when a legacy/OEM IME inset is missing or approximate. The
                    // notification banner is a descendant of this root, so its compression
                    // never contaminates this baseline.
                    val configuration = LocalConfiguration.current
                    var preImeRootHeightDp by remember(
                        configuration.screenWidthDp,
                        configuration.screenHeightDp,
                        configuration.densityDpi,
                        configuration.orientation
                    ) { mutableStateOf<Float?>(null) }
                    val reportedImeBottomInsetDp = with(LocalDensity.current) {
                        WindowInsets.ime.getBottom(this).toDp().value
                    }
                    val effectiveImeBottomInsetDp = if (currentRoute == CockpitRoute.PHONE) {
                        resolveEffectiveImeBottomInsetDp(
                            currentRootHeightDp = maxHeight.value,
                            preImeRootHeightDp = preImeRootHeightDp,
                            reportedImeBottomInsetDp = reportedImeBottomInsetDp
                        )
                    } else {
                        reportedImeBottomInsetDp.coerceAtLeast(0f)
                    }
                    SideEffect {
                        // Refresh only while the IME is reported hidden and the root is
                        // at least as tall as the previous baseline. Keep the larger
                        // baseline through adjustResize when a legacy IME reports zero.
                        if (reportedImeBottomInsetDp <= 1f &&
                            (preImeRootHeightDp == null ||
                                maxHeight.value >= (preImeRootHeightDp ?: 0f) - 1f)
                        ) {
                            preImeRootHeightDp = maxHeight.value
                        }
                    }
                    val effectiveImeBottomInset = effectiveImeBottomInsetDp.dp
                    // The IME reduces the real viewport, but must not reclassify the
                    // Phone display geometry. The alert banner still reduces the route
                    // viewport separately, below the Activity-level baseline.
                    val referenceHeight = if (keepImeStableRouteMetrics) {
                        cockpitViewportReferenceHeight(maxHeight, effectiveImeBottomInset)
                    } else {
                        maxHeight
                    }
                    val metrics = remember(maxWidth, referenceHeight) {
                        CockpitViewportMetrics(
                            widthDp = maxWidth.value,
                            heightDp = referenceHeight.value
                        )
                    }
                    CompositionLocalProvider(LocalCockpitMetrics provides metrics) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = metrics.outerPaddingH, vertical = metrics.outerPaddingV),
                            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
                        ) {
                            TopStatusStrip(
                                currentRoute = currentRoute,
                                vehicleState = vehicleState,
                                connectivity = connectivity,
                                mediaState = mediaState,
                                settings = settings,
                                strings = strings,
                                onToggleWifi = { viewModel.toggleWifi() },
                                onOpenWifiSettings = { viewModel.openWifiSettings() },
                                onToggleBt = { viewModel.toggleBluetooth() },
                                onOpenBtSettings = { viewModel.openBluetoothSettings() },
                                onNavigate = { viewModel.navigateTo(it) },
                                onEmergencyExitLongPress = { viewModel.triggerEmergencyFactoryExit() },
                                onOpenNotifications = { viewModel.handleNotificationBellClick() },
                                pendingNotificationCount = NotificationCenterPolicy.attentionCount(notificationEvents)
                            )

                            BoxWithConstraints(
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) {
                                val pageShellReferenceHeight = if (keepImeStableRouteMetrics) {
                                    cockpitViewportReferenceHeight(maxHeight, effectiveImeBottomInset)
                                } else {
                                    maxHeight
                                }
                                val pageShellMetrics = remember(maxWidth, pageShellReferenceHeight) {
                                    CockpitViewportMetrics(
                                        widthDp = maxWidth.value,
                                        heightDp = pageShellReferenceHeight.value
                                    )
                                }
                                CompositionLocalProvider(LocalCockpitMetrics provides pageShellMetrics) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.spacedBy(pageShellMetrics.sectionGap)
                                    ) {
                                        CockpitNavRail(
                                            currentRoute = currentRoute,
                                            strings = strings,
                                            showSettingsShortcut = !settings.topBarShowSettings,
                                            onNavigate = { viewModel.navigateTo(it) }
                                        )

                                        Column(
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
                                        ) {
                                            if (shouldShowGlobalVehicleAlertBanner(
                                                    hasActiveAlerts = activeAlerts.isNotEmpty(),
                                                    currentRoute = currentRoute
                                                )) {
                                                CompositionLocalProvider(LocalCockpitMetrics provides metrics) {
                                                    VehicleAlertCenterHost(
                                                        activeAlerts = activeAlerts,
                                                        vehicleState = vehicleState,
                                                        settings = settings,
                                                        strings = strings,
                                                        onOpenNotificationCenter = {
                                                            notificationFilter = NotificationFilter.ALL
                                                            notificationAnchorEventId = NotificationCenterPolicy
                                                                .visibleEvents(notificationEvents, NotificationFilter.ALL)
                                                                .firstOrNull()
                                                                ?.id
                                                            notificationAnchorScrollOffset = 0
                                                            notificationScrollRequestId++
                                                            viewModel.handleNotificationBellClick()
                                                        }
                                                    )
                                                }
                                            }

                                            CockpitPageViewport(
                                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                                widthMetricsOverrideDp = pageShellMetrics.widthDp,
                                                // Navigation preserves draft geometry; Phone keeps its normal tab and
                                                // toolbar geometry as the route viewport contracts. Its editable search
                                                // field is hosted by the Activity modal overlay, independently of alerts.
                                                // Actual route constraints remain reduced.
                                                preserveLayoutMetricsDuringIme = currentRoute == CockpitRoute.NAVIGATION ||
                                                    currentRoute == CockpitRoute.PHONE,
                                                imeBottomInsetOverride = if (
                                                    currentRoute == CockpitRoute.NAVIGATION ||
                                                    currentRoute == CockpitRoute.PHONE
                                                ) effectiveImeBottomInset else null
                                            ) {
                                                CockpitAnimatedContent(
                                                    targetState = currentRoute,
                                                    modifier = Modifier.fillMaxSize()
                                                ) { route ->
                                    when (route) {
                                        CockpitRoute.NOTIFICATION_CENTER -> NotificationCenterScreen(
                                            events = notificationEvents,
                                            filter = notificationFilter,
                                            onFilterChange = {
                                                if (notificationFilter != it) {
                                                    notificationAnchorEventId = null
                                                    notificationAnchorScrollOffset = 0
                                                    notificationFilter = it
                                                }
                                            },
                                            listState = notificationListState,
                                            anchorEventId = notificationAnchorEventId,
                                            anchorScrollOffset = notificationAnchorScrollOffset,
                                            scrollRequestId = notificationScrollRequestId,
                                            onScrollAnchorChange = { eventId, offset ->
                                                notificationAnchorEventId = eventId
                                                notificationAnchorScrollOffset = offset
                                            },
                                            settings = settings,
                                            strings = strings,
                                            onOpenEvent = { viewModel.openNotificationTarget(it) }
                                        )

                                        CockpitRoute.DASHBOARD -> DashboardScreen(
                                            vehicleState = vehicleState,
                                            mediaState = mediaState,
                                            liveTrip = liveTrip,
                                            settings = settings,
                                            previewLayout = previewLayout,
                                            strings = strings,
                                            loadAppIcon = { pkg, act -> viewModel.loadAppIconBitmap(pkg, act) },
                                            onApplyPreview = { viewModel.applyDashboardLayout(it) },
                                            onCancelPreview = { viewModel.previewDashboardLayout(null) },
                                            onSelectMediaSource = { source ->
                                                if (source == MediaSourceType.USB_MUSIC && !hasUsbStoragePermission) {
                                                    pendingUsbLibraryAction = "dashboard"
                                                    usbStoragePermissionLauncher.launch(
                                                        if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                                                        else Manifest.permission.READ_EXTERNAL_STORAGE
                                                    )
                                                } else {
                                                    viewModel.selectMediaSource(source)
                                                }
                                            },
                                            onPlayPause = { viewModel.mediaPlayPause() },
                                            onNext = { viewModel.dashboardMediaNext() },
                                            onPrev = { viewModel.dashboardMediaPrev() },
                                            onOpenFactoryMedia = { viewModel.openActiveFactoryMedia() },
                                            onLaunchNav = { viewModel.launchPreferredNavigation() },
                                            onLaunchPhoneLink = { viewModel.launchEasyConnected(7) },
                                            onNavigate = { viewModel.navigateTo(it) },
                                            preferredNavApp = preferredNavApp,
                                            connectivity = connectivity,
                                            onMediaStop = { viewModel.mediaStop() }
                                        )

                                        CockpitRoute.NAVIGATION -> NavigationScreen(
                                            navApps = navApps,
                                            savedDestinations = savedNavigationDestinations,
                                            connectivity = connectivity,
                                            hasGpsPermission = hasGpsPermission,
                                            settings = settings,
                                            strings = strings,
                                            loadAppIcon = { pkg, act -> viewModel.loadAppIconBitmap(pkg, act) },
                                            onLaunchPreferredNav = { viewModel.launchPreferredNavigation() },
                                            onSelectPreferredNav = { viewModel.selectPreferredNavPackage(it) },
                                            onOpenGpsSettings = { viewModel.openLocationSettings() },
                                            onRequestGpsPermission = {
                                                gpsPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                                            },
                                            onLaunchSearch = { query, lat, lon -> viewModel.launchNavigationSearch(query, lat, lon) },
                                            onLaunchCurrentLocation = { viewModel.launchCurrentGpsLocation() },
                                            onLaunchSavedDestination = { lat, lon, label ->
                                                viewModel.launchSavedNavigationDestination(lat, lon, label)
                                            },
                                            onSaveCurrentDestination = { name, lat, lon ->
                                                viewModel.saveNavigationDestination(name, lat, lon)
                                            },
                                            onRenameSavedDestination = { id, name ->
                                                viewModel.renameNavigationDestination(id, name)
                                            },
                                            onSetDestinationPinned = { id, pinned ->
                                                viewModel.setNavigationDestinationPinned(id, pinned)
                                            },
                                            onDeleteSavedDestination = { viewModel.deleteNavigationDestination(it) }
                                        )

                                CockpitRoute.APP_DRAWER -> AppDrawerScreen(
                                    apps = apps,
                                    language = settings.language,
                                    defaultStartTab = settings.appDrawerStartTab,
                                    strings = strings,
                                    loadAppIcon = { pkg, act -> viewModel.loadAppIconBitmap(pkg, act) },
                                    onLaunchApp = { viewModel.launchApp(it) },
                                    onToggleFavorite = { viewModel.toggleAppFavorite(it) },
                                    onOpenAppInfo = { viewModel.openAppInfo(it) },
                                    onRequestUninstall = { viewModel.requestUninstall(it) }
                                )

                                CockpitRoute.MEDIA -> MediaHubScreen(
                                    mediaState = mediaState,
                                    vehicleState = vehicleState,
                                    forceUsbMediaTab = forceUsbMediaTab,
                                    settings = settings,
                                    mcuAudio = mcuAudio,
                                    radioFavorites = radioFavorites,
                                    strings = strings,
                                    onSelectSource = { viewModel.selectMediaSource(it) },
                                    onPlayPause = { viewModel.mediaPlayPause() },
                                    onNext = { viewModel.mediaNext() },
                                    onPrev = { viewModel.mediaPrev() },
                                    onRadioSeekNext = { viewModel.radioSeekNext() },
                                    onRadioSeekPrev = { viewModel.radioSeekPrev() },
                                    onSwitchRadioBand = { viewModel.switchRadioBand(it) },
                                    onStartRadioAutoScan = { viewModel.startRadioAutoScan() },
                                    onStopRadioAutoScan = { viewModel.stopRadioAutoScan() },
                                    onBtPlayPause = { viewModel.btPlayPause() },
                                    onBtStop = { viewModel.btStop() },
                                    onBtNext = { viewModel.btNext() },
                                    onBtPrev = { viewModel.btPrev() },
                                    onBtMuteToggle = { viewModel.toggleBtMute() },
                                    onSetStreamMusicVolume = { viewModel.setStreamMusicVolume(it) },
                                    onAdjustStreamMusicVolume = { viewModel.adjustStreamMusicVolume(it) },
                                    onTuneFm = { viewModel.tuneFm(it) },
                                    onTuneAm = { viewModel.tuneAm(it) },
                                    onSaveRadioFavorite = { band, freq, lbl -> viewModel.saveRadioFavorite(band, freq, lbl) },
                                    onDeleteRadioFavorite = { viewModel.deleteRadioFavorite(it) },
                                    onOpenFactoryRadio = { viewModel.openFactoryRadio() },
                                    onOpenFactoryUsbMusic = { viewModel.openFactoryUsbMusic() },
                                    onSelectUsbTrack = { track, visibleQueue ->
                                        if (hasUsbStoragePermission) {
                                            viewModel.selectUsbTrack(track, visibleQueue)
                                        } else {
                                            pendingUsbSelection = track to visibleQueue
                                            usbStoragePermissionLauncher.launch(
                                                if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                                                else Manifest.permission.READ_EXTERNAL_STORAGE
                                            )
                                        }
                                    },
                                    onPlayUsbFolder = { folder ->
                                        if (hasUsbStoragePermission) viewModel.playUsbFolder(folder)
                                        else {
                                            pendingUsbLibraryAction = "folder"
                                            pendingUsbFolderPath = folder
                                            usbStoragePermissionLauncher.launch(
                                                if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                                                else Manifest.permission.READ_EXTERNAL_STORAGE
                                            )
                                        }
                                    },
                                    onPlayUsbAll = {
                                        if (hasUsbStoragePermission) viewModel.playAllUsbTracks()
                                        else {
                                            pendingUsbLibraryAction = "all"
                                            usbStoragePermissionLauncher.launch(
                                                if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                                                else Manifest.permission.READ_EXTERNAL_STORAGE
                                            )
                                        }
                                    },
                                    onOpenUsbPage = { folderPath ->
                                        if (hasUsbStoragePermission) {
                                            viewModel.openUsbPage(folderPath)
                                        } else {
                                            pendingUsbLibraryAction = "open"
                                            pendingUsbFolderPath = folderPath
                                            usbStoragePermissionLauncher.launch(
                                                if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                                                else Manifest.permission.READ_EXTERNAL_STORAGE
                                            )
                                        }
                                    },
                                    onRefreshUsbLibrary = {
                                        if (hasUsbStoragePermission) viewModel.refreshUsbLibrary()
                                        else {
                                            pendingUsbLibraryAction = "refresh"
                                            usbStoragePermissionLauncher.launch(
                                                if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                                                else Manifest.permission.READ_EXTERNAL_STORAGE
                                            )
                                        }
                                    },
                                    onUsbLocalPlayPause = { viewModel.toggleUsbLocalPlayback() },
                                    onUsbLocalNext = { viewModel.nextUsbLocalTrack() },
                                    onUsbLocalPrevious = { viewModel.previousUsbLocalTrack() },
                                    onCycleUsbQueueMode = { viewModel.cycleUsbQueueMode() },
                                    onSeekUsbPlayback = { viewModel.seekUsbPlayback(it) },
                                    usbStoragePermissionGranted = hasUsbStoragePermission,
                                    onRequestUsbStoragePermission = { folderPath ->
                                        pendingUsbLibraryAction = "open"
                                        pendingUsbFolderPath = folderPath
                                        usbStoragePermissionLauncher.launch(
                                            if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                                            else Manifest.permission.READ_EXTERNAL_STORAGE
                                        )
                                    },
                                    onSetUsbNavigationFolder = { viewModel.setUsbNavigationFolder(it) },
                                    onClearUsbNavigationSession = { viewModel.clearUsbNavigationSession() },
                                    onOpenFactoryBtMusic = { viewModel.openFactoryBtMusic() },
                                    onOpenFactoryVideo = { viewModel.openFactoryVideo() },
                                    onOpenFactoryPicture = { viewModel.openFactoryPicture() },
                                    onOpenFactoryAux = { viewModel.openFactoryAux() },
                                    onSetMcuSoundKey = { key, value -> viewModel.setMcuSoundKey(key, value) },
                                    onSetLoudnessBassReduction = { viewModel.setLoudnessBassReduction(it) },
                                    onApplyEqPreset = { viewModel.applyEqPreset(it) },
                                    onRestoreMcuAudio = { viewModel.restoreMcuAudio() },
                                    onTriggerBeep = { viewModel.triggerBeep() },
                                    onOpenFactorySound = { viewModel.openFactorySoundSettings() },
                                    onOpenFactoryEq = { viewModel.openFactoryEq() }
                                )

                                CockpitRoute.VEHICLE_DETAILS -> VehicleDetailsScreen(
                                    vehicleState = vehicleState,
                                    settings = settings,
                                    strings = strings,
                                    onOpenFactoryCarSettings = { viewModel.openFactoryCarSettings() },
                                    notificationTarget = notificationTarget?.takeIf { it.route == CockpitRoute.VEHICLE_DETAILS },
                                    onNotificationTargetConsumed = {
                                        notificationTarget?.let { viewModel.consumeNotificationTarget(it.requestId) }
                                    }
                                )

                                CockpitRoute.TRIP_MAINTENANCE -> TripAndMaintenanceScreen(
                                    vehicleState = vehicleState,
                                    liveTrip = liveTrip,
                                    tripHistory = tripHistory,
                                    tpmsHistory = tpmsHistory,
                                    fuelLogs = fuelLogs,
                                    maintenanceItems = maintenanceItems,
                                    maintenanceHistory = maintenanceHistory,
                                    notificationsPermissionGranted = hasNotificationPermission,
                                    onRequestNotificationPermission = {
                                        if (android.os.Build.VERSION.SDK_INT >= 33) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    factoryReminders = factoryReminders,
                                    zeroToHundredMs = zeroToHundredMs,
                                    zeroToHundredState = zeroToHundredState,
                                    settings = settings,
                                    strings = strings,
                                    onStartTrip = { viewModel.startManualTrip() },
                                    onEndTrip = { viewModel.endManualTrip() },
                                    onNewTrip = { viewModel.startNewTrip() },
                                    onArmZeroToHundred = { viewModel.armZeroToHundred() },
                                    onCancelZeroToHundred = { viewModel.cancelZeroToHundred() },
                                    onClearTrips = { viewModel.clearTrips() },
                                    onDeleteTrip = { viewModel.deleteTrip(it) },
                                    onAddFuelLog = { l, c, o, full, refillDateMs -> viewModel.addFuelLog(l, c, o, full, refillDateMs) },
                                    onDeleteFuelLog = { viewModel.deleteFuelLog(it) },
                                    onUpdateMaintenance = { viewModel.updateMaintenanceItem(it) },
                                    onToggleMaintenanceNotifications = { viewModel.toggleMaintenanceNotifications(it) },
                                    onRecordMaintenanceService = { item, date, odo, cost, workshop, notes ->
                                        viewModel.recordMaintenanceService(item, date, odo, cost, workshop, notes)
                                    },
                                    onUpdateMaintenanceServiceRecord = { id, date, odo, cost, workshop, notes ->
                                        viewModel.updateMaintenanceServiceRecord(id, date, odo, cost, workshop, notes)
                                    },
                                    onAddCustomMaintenance = { title, km, days ->
                                        viewModel.addCustomMaintenanceItem(title, km, days)
                                    },

                                    notificationTarget = notificationTarget?.takeIf { it.route == CockpitRoute.TRIP_MAINTENANCE },
                                    onNotificationTargetConsumed = {
                                        notificationTarget?.let { viewModel.consumeNotificationTarget(it.requestId) }
                                    }
                                )

                                CockpitRoute.PHONE -> PhoneScreen(
                                    probeSummary = phoneProbeSummary,
                                    favorites = phoneFavorites,
                                    settings = settings,
                                    directControlAvailable = mediaState.btControlAvailable,
                                    directControlProbeComplete = mediaState.btControlProbeComplete,
                                    replaceLeadingPlusWith00 = phonePlusAs00,
                                    onPlusModeChange = { viewModel.setPhonePlusAs00(it) },
                                    onOpenFactoryBtSettings = { viewModel.openFactoryBtSettings() },
                                    onLaunchPhoneLink = { viewModel.launchEasyConnected(7) },
                                    onDialNumber = { number, plusAs00 -> viewModel.dialPhoneNumber(number, plusAs00) },
                                    onCallCommand = { viewModel.sendPhoneCommand(it) },
                                    onAddFavorite = { n, p -> viewModel.addPhoneFavorite(n, p) },
                                    onUpdateFavorite = { id, n, p -> viewModel.updatePhoneFavorite(id, n, p) },
                                    onDeleteFavorite = { viewModel.deletePhoneFavorite(it) },
                                    onRefreshPhoneData = { viewModel.refreshPhoneData() },
                                    imeVisible = route == CockpitRoute.PHONE && effectiveImeBottomInsetDp > 1f,
                                    modifier = Modifier.fillMaxSize()
                                )

                                CockpitRoute.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    navApps = navApps,
                                    currentBrightness = currentBrightness,
                                    hasWriteSettingsPermission = viewModel.hasWriteSettingsPermission(),
                                    hasOverlayPermission = viewModel.hasOverlayPermission(),
                                    hasAccessibilityServiceConnected = accessibilityServiceConnected,
                                    ttsStatus = ttsStatus,
                                    strings = strings,
                                    onUpdateSettings = { viewModel.updateSettings(it) },
                                    onPreviewLayout = { layout ->
                                        viewModel.previewDashboardLayout(layout)
                                        viewModel.navigateTo(CockpitRoute.DASHBOARD)
                                    },
                                    onApplyLayout = { viewModel.applyDashboardLayout(it) },
                                    onLaunchScreensaver = { viewModel.showScreensaver() },
                                    onRefreshWeather = { viewModel.refreshWeather() },
                                    onSetWeatherUseVehicleLocation = { viewModel.setWeatherUseVehicleLocation(it) },
                                    onSelectWeatherCity = { city, lat, lon -> viewModel.selectWeatherCity(city, lat, lon) },
                                    onSetBrightness = { viewModel.setBrightness(it) },
                                    onRequestWriteSettingsPermission = { viewModel.requestWriteSettingsPermission(it) },
                                    onRestoreBrightness = { viewModel.restoreInitialBrightness() },
                                    onScreenOff = { viewModel.triggerScreenOff() },
                                    onTestArabicClip = { viewModel.testArabicClip(it) },
                                    onTestArabicToneOnly = { viewModel.testArabicToneOnly(it) },
                                    onSetFloatingReturn = { viewModel.setFloatingReturnEnabled(it) },
                                    onRequestOverlayPermission = { viewModel.requestOverlayPermission() },
                                    onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
                                    onEmergencyExit = { viewModel.triggerEmergencyFactoryExit() },
                                    onClearTrips = { viewModel.clearTrips() },
                                    onClearAlerts = { viewModel.clearAlertHistory() },
                                    onResetSettings = { viewModel.resetLauncherSettings() },
                                    backupUiState = backupUiState,
                                    onCreateCentralBackup = { moduleIds ->
                                        pendingBackupModuleIds = moduleIds
                                        centralBackupCreateLauncher.launch("QuickCockpit-Backup-" + System.currentTimeMillis() + ".qcbak")
                                    },
                                    onChooseCentralRestore = {
                                        centralBackupRestoreLauncher.launch(arrayOf("application/octet-stream", "application/zip", "*/*"))
                                    },
                                    onConfirmCentralRestore = { viewModel.confirmCentralRestore(it) },
                                    onDismissCentralRestorePreview = { viewModel.dismissCentralRestorePreview() },
                                    onChooseCentralBackupFolder = { centralBackupFolderLauncher.launch(null) },
                                    onToggleCentralAutoBackup = { viewModel.setCentralAutoBackupEnabled(it) },
                                    onSetCentralBackupRetention = { viewModel.setCentralBackupRetention(it) },
                                    onDismissCentralBackupMessage = { viewModel.dismissBackupMessage() },
                                    onRefreshCentralBackupStatus = { viewModel.refreshCentralBackupStatus() },
                                    onCreateCentralBackupFile = { file, moduleIds ->
                                        viewModel.createCentralBackup(file, moduleIds)
                                    },
                                    onPreviewCentralRestoreFile = { file ->
                                        viewModel.previewCentralRestore(file)
                                    },
                                    onChooseCentralBackupLocation = { location ->
                                        viewModel.configureCentralBackupFolder(location)
                                    },
                                    vehicleIlluminationOn = vehicleState.isIlluminationOn,
                                    hasLiveIlluminationSignal = hasLiveIlluminationSignal,
                                )

                                CockpitRoute.DIAGNOSTICS -> DiagnosticsScreen(
                                    settings = settings,
                                    vehicleState = vehicleState,
                                    adapters = adaptersList,
                                    rawFrames = rawFramesList,
                                    logs = logs,
                                    logFileStats = logFileStats,
                                    strings = strings,
                                    onToggleSimulationMode = { enabled -> viewModel.setSimulationMode(enabled) },
                                    onToggleInvertSeatbelt = { inverted -> viewModel.updateSettings { it.copy(invertSeatbeltPolarity = inverted) } },
                                    onApplySimPreset = { viewModel.applySimulationPreset(it) },
                                    onToggleSimDoor = { viewModel.toggleSimDoor(it) },
                                    onToggleSimLight = { viewModel.toggleSimLight(it) },
                                    onToggleSimSeatbelt = { viewModel.toggleSimSeatbelt() },
                                    onToggleSimRemoteKeyAnomaly = { viewModel.toggleSimRemoteKeyAnomaly(it) },
                                    onBuildExportText = { viewModel.exportSanitizedDiagnostics() },
                                    onShareZip = { viewModel.shareDiagnosticsZipIntent() },
                                    onExportUsb = { viewModel.exportDiagnosticsToUsb() },
                                    onClearLogs = { viewModel.clearDiagnosticLogs() }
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
                }

                LauncherFeedbackHost(
                    event = feedbackEvent,
                    onDismiss = { viewModel.dismissFeedback(it) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp)
                )

                if (screensaverVisible) {
                    ScreensaverOverlay(
                        vehicleState = vehicleState,
                        mediaState = mediaState,
                        liveTrip = liveTrip,
                        weather = weather,
                        settings = settings,
                        strings = strings,
                        onDismiss = { viewModel.dismissScreensaver() }
                    )
                }
            }
        }
        if (!screensaverVisible) {
            CockpitModalOverlayHost(state = modalHostState)
        }
        }
        }
    }
}

internal fun applyWindowBrightnessLock(
    win: Window?,
    preventAutoDim: Boolean,
    lockedBrightness: Float?,
    screensaverVisible: Boolean
) {
    if (win == null) return
    val keepScreenOn = preventAutoDim && !screensaverVisible
    if (keepScreenOn) {
        win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
        win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    val lp = win.attributes
    val target = if (preventAutoDim && lockedBrightness != null) {
        lockedBrightness
    } else {
        WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    }
    if (lp.screenBrightness != target) {
        lp.screenBrightness = target
        win.attributes = lp
    }
}
