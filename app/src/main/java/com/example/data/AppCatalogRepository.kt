package com.example.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.LruCache
import androidx.core.content.FileProvider
import com.example.service.CockpitAccessibilityService
import com.example.model.AppCategory
import com.example.model.AppInfo
import com.example.vehicle.DiagnosticCenter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.File

/**
 * Dynamic app discovery, strictly package-scoped factory ZhongHong shortcuts,
 * cached real launcher icon rendering, navigation discovery, Phone-Link launch,
 * APK USB install intent, and Emergency Factory UI exit.
 */
class AppCatalogRepository(
    private val context: Context,
    private val appPreferenceDao: AppPreferenceDao,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val diagnostics: DiagnosticCenter? = null,
    private val onExternalLaunch: (() -> Unit)? = null
) {
    companion object {
        const val FACTORY_HOME_PKG = "com.zhonghong.launcher"
        const val FACTORY_HOME_ACT = "com.zhonghong.launcher.activity.LauncherActivity"
        const val PKG_FILE_MANAGER = "com.estrongs.android.pop"
        const val PKG_BROWSER = "com.xbrowser.play"
        const val PKG_NESHAN = "org.rajman.neshan.traffic.tehran.navigator"
        const val PKG_BALAD = "com.baladmaps"
        const val PKG_BALAD_LEGACY = "ir.balad"
        const val PKG_BALAD_OFFLINE = "ir.balad.offlinemaps"
        const val PKG_POLNAV = "com.polstar.polnav6"
        const val PKG_GMAPS = "com.google.android.apps.maps"
        const val PKG_GMAPS_LITE = "com.google.android.apps.mapslite"

        val PHONE_LINK_KEYWORDS = listOf("easyconn", "carbit", "cyberlink", "phonelink", "carlife")
        val NAV_CANDIDATE_PACKAGES = listOf(
            PKG_NESHAN,
            PKG_BALAD,
            PKG_BALAD_LEGACY,
            PKG_BALAD_OFFLINE,
            PKG_GMAPS,
            PKG_GMAPS_LITE,
            PKG_POLNAV,
            "com.waze",
            "com.mapfactor.navigator"
        )

        internal fun isNavigationPackage(
            packageName: String,
            label: String,
            geoSearchPackages: Set<String> = emptySet()
        ): Boolean {
            val lowerPackage = packageName.lowercase()
            val lowerLabel = label.lowercase()
            return lowerPackage in NAV_CANDIDATE_PACKAGES ||
                lowerPackage in geoSearchPackages ||
                lowerLabel.contains("map") ||
                lowerLabel.contains("navi") ||
                lowerLabel.contains("نشان")
        }
    }

    private val _rawApps = MutableStateFlow<List<AppInfo>>(emptyList())
    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _navApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val navApps: StateFlow<List<AppInfo>> = _navApps.asStateFlow()

    private val _phoneLinkApp = MutableStateFlow<AppInfo?>(null)
    val phoneLinkApp: StateFlow<AppInfo?> = _phoneLinkApp.asStateFlow()

    private val iconCache = LruCache<String, Bitmap>(72)

    fun start() {
        scope.launch(ioDispatcher) {
            refreshInstalledApps()
        }
        scope.launch {
            combine(_rawApps, appPreferenceDao.observeAll()) { list, prefs ->
                val map = prefs.associateBy { it.packageAndActivity }
                list.map { app ->
                    val key = "${app.packageName}/${app.activityName}"
                    val pref = map[key]
                    if (pref != null) {
                        app.copy(
                            isFavorite = pref.isFavorite,
                            lastLaunchedMs = pref.lastLaunchedMs,
                            launchCount = pref.launchCount
                        )
                    } else app
                }
            }.collect { merged ->
                _apps.value = merged
                _navApps.value = merged.filter { it.isNavigation }
                _phoneLinkApp.value = merged.firstOrNull { it.isPhoneLink }
            }
        }
    }

    fun refreshInstalledApps() {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        val geoSearchIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:0,0?q=nearby")
        ).addCategory(Intent.CATEGORY_DEFAULT)
        val geoSearchPackages = pm.queryIntentActivities(
            geoSearchIntent,
            PackageManager.MATCH_DEFAULT_ONLY
        ).mapNotNull { it.activityInfo?.packageName?.lowercase() }.toSet()
        val selfPkg = context.packageName

        val list = resolved.mapNotNull { info ->
            val actInfo = info.activityInfo ?: return@mapNotNull null
            if (actInfo.packageName == selfPkg) return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: actInfo.packageName
            val isSys = (actInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isZh = actInfo.packageName.startsWith("com.zhonghong") || actInfo.packageName.startsWith("com.zh.")
            val lowerPkg = actInfo.packageName.lowercase()
            val lowerLbl = label.lowercase()
            val isPhoneLink = PHONE_LINK_KEYWORDS.any { lowerPkg.contains(it) || lowerLbl.contains(it) }
            val isNav = isNavigationPackage(lowerPkg, lowerLbl, geoSearchPackages)

            val cat = when {
                isNav -> AppCategory.NAVIGATION
                isPhoneLink || lowerPkg.contains("bluetooth") || lowerPkg.contains("dial") -> AppCategory.PHONE
                lowerPkg.contains("music") || lowerPkg.contains("radio") || lowerPkg.contains("video") ||
                    lowerPkg.contains("aux") || lowerPkg.contains("picture") -> AppCategory.MEDIA
                lowerPkg.contains("settings") || lowerPkg.contains("carsetting") || isZh -> AppCategory.SYSTEM
                lowerPkg.contains("estrongs") || lowerPkg.contains("browser") || lowerPkg.contains("file") -> AppCategory.UTILITIES
                isSys -> AppCategory.SYSTEM
                else -> AppCategory.USER_APPS
            }

            AppInfo(
                packageName = actInfo.packageName,
                activityName = actInfo.name,
                label = label,
                category = cat,
                isSystemApp = isSys,
                isFactoryZhongHong = isZh,
                isPhoneLink = isPhoneLink,
                isNavigation = isNav
            )
        }.sortedBy { it.label.lowercase() }

        _rawApps.value = list
    }

    fun loadAppIconBitmap(packageName: String, activityName: String): Bitmap? {
        val cacheKey = "$packageName/$activityName"
        iconCache.get(cacheKey)?.let { return it }
        return try {
            val pm = context.packageManager
            val drawable = runCatching {
                pm.getActivityIcon(ComponentName(packageName, activityName))
            }.getOrNull() ?: runCatching {
                pm.getApplicationIcon(packageName)
            }.getOrNull() ?: return null

            val bmp = drawableToBitmap(drawable, 96)
            iconCache.put(cacheKey, bmp)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    private fun drawableToBitmap(drawable: Drawable, maxPx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            if (src.width <= maxPx && src.height <= maxPx) return src
            val scale = maxPx.toFloat() / maxOf(src.width, src.height).coerceAtLeast(1)
            return Bitmap.createScaledBitmap(
                src,
                (src.width * scale).toInt().coerceAtLeast(1),
                (src.height * scale).toInt().coerceAtLeast(1),
                true
            )
        }
        val w = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(maxPx) ?: maxPx
        val h = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(maxPx) ?: maxPx
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    suspend fun toggleFavorite(app: AppInfo): Boolean {
        val key = "${app.packageName}/${app.activityName}"
        return appPreferenceDao.setFavorite(
            key = key,
            isFavorite = !app.isFavorite
        )
    }

    fun launchApp(app: AppInfo): Boolean {
        val ok = launchComponent(app.packageName, app.activityName)
        if (ok) {
            scope.launch(ioDispatcher) {
                val key = "${app.packageName}/${app.activityName}"
                appPreferenceDao.recordLaunch(
                    key = key,
                    launchedAtMs = System.currentTimeMillis()
                )
            }
        }
        return ok
    }

    fun launchComponent(pkg: String, cls: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                component = ComponentName(pkg, cls)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                onExternalLaunch?.invoke()
                context.startActivity(intent)
                true
            } else false
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Strictly packages-scoped launch helper: never emits an unscoped custom Intent action
     * when `pkg` is supplied (prevents Android chooser / wrong gallery or player opening).
     */
    fun launchPackageOrAction(
        pkg: String? = null,
        action: String? = null,
        component: ComponentName? = null,
        fallbackPkgKeywords: List<String> = emptyList()
    ): Boolean {
        val pm = context.packageManager
        val candidates = mutableListOf<Intent>()
        if (component != null) {
            candidates.add(Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (action != null) {
            val actIntent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!pkg.isNullOrBlank()) {
                actIntent.setPackage(pkg)
            }
            candidates.add(actIntent)
        }
        if (!pkg.isNullOrBlank()) {
            pm.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                candidates.add(this)
            }
        }
        if (fallbackPkgKeywords.isNotEmpty()) {
            val matched = _rawApps.value.firstOrNull { app ->
                val lp = app.packageName.lowercase()
                (app.isFactoryZhongHong || lp.contains("zh") || lp.contains("car")) &&
                    fallbackPkgKeywords.any { kw -> lp.contains(kw.lowercase()) }
            }
            if (matched != null) {
                candidates.add(
                    Intent(Intent.ACTION_MAIN).apply {
                        setComponent(ComponentName(matched.packageName, matched.activityName))
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }

        for (intent in candidates) {
            try {
                if (intent.resolveActivity(pm) != null) {
                    onExternalLaunch?.invoke()
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Throwable) {
            }
        }
        diagnostics?.log(
            "AppCatalogRepository",
            "WARN",
            "Launch failed: pkg=$pkg, action=$action, cmp=${component?.flattenToShortString()}, keywords=$fallbackPkgKeywords"
        )
        return false
    }

    fun launchNavigation(preferredPackage: String): Boolean {
        if (preferredPackage.isNotBlank()) {
            if (launchPackageOrAction(pkg = preferredPackage)) return true
        }
        // Neshan is the preferred fallback for this launcher because its locally downloaded
        // maps keep working without a data connection.
        if (preferredPackage != PKG_NESHAN &&
            _navApps.value.any { it.packageName == PKG_NESHAN } &&
            launchPackageOrAction(pkg = PKG_NESHAN)
        ) return true
        val firstNav = _navApps.value.firstOrNull()
        if (firstNav != null && launchApp(firstNav)) return true
        return launchNavigationUri(Uri.parse("geo:0,0"), preferredPackage)
    }

    internal fun launchNavigationSearch(
        query: String,
        preferredPackage: String
    ): NavigationSearchLaunchResult {
        return launchProviderNavigationSearch(
            query = query,
            preferredPackage = preferredPackage,
            latitude = null,
            longitude = null,
            maxQueryLength = 160
        )
    }

    internal fun launchNearbyNavigationSearch(
        query: String,
        preferredPackage: String,
        latitude: Double?,
        longitude: Double?
    ): NavigationSearchLaunchResult {
        return launchProviderNavigationSearch(
            query = query,
            preferredPackage = preferredPackage,
            latitude = latitude,
            longitude = longitude,
            maxQueryLength = 100
        )
    }

    internal fun resolvePreferredNavigationPackage(preferredPackage: String): String? =
        NavigationProviderSelectionPolicy.resolvePackage(
            availablePackages = _navApps.value.map { it.packageName },
            preferredPackage = preferredPackage
        )

    private fun launchProviderNavigationSearch(
        query: String,
        preferredPackage: String,
        latitude: Double?,
        longitude: Double?,
        maxQueryLength: Int
    ): NavigationSearchLaunchResult {
        val selectedPackage = resolvePreferredNavigationPackage(preferredPackage)
            ?: return NavigationSearchLaunchResult.NO_HANDLER
        val plan = NavigationSearchIntentPolicy.createPlan(
            query = query,
            preferredPackage = selectedPackage,
            latitude = latitude,
            longitude = longitude,
            maxQueryLength = maxQueryLength
        )
        if (plan.query.isBlank()) return NavigationSearchLaunchResult.NO_HANDLER

        if (plan.transport == NavigationSearchTransport.ACCESSIBILITY_UI) {
            if (!CockpitAccessibilityService.isEnabled(context) ||
                CockpitAccessibilityService.instance == null
            ) {
                diagnostics?.log(
                    "AppCatalogRepository",
                    "WARN",
                    "Navigation search requires the connected Accessibility service: package=$selectedPackage"
                )
                return NavigationSearchLaunchResult.ACCESSIBILITY_REQUIRED
            }

            val launchIntent = createNavigationSearchAppLaunchIntent(
                packageName = selectedPackage,
                latitude = latitude,
                longitude = longitude
            ) ?: return NavigationSearchLaunchResult.NO_HANDLER
            val requestId = CockpitAccessibilityService.prepareNavigationSearch(
                packageName = selectedPackage,
                query = plan.query
            ) ?: return NavigationSearchLaunchResult.ACCESSIBILITY_REQUIRED

            return try {
                launchIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                context.startActivity(launchIntent)
                onExternalLaunch?.invoke()
                NavigationSearchLaunchResult.ACCESSIBILITY_STARTED
            } catch (failure: Throwable) {
                CockpitAccessibilityService.cancelNavigationSearch(requestId)
                diagnostics?.log(
                    "AppCatalogRepository",
                    "WARN",
                    "Navigation provider launch failed: package=$selectedPackage, error=${failure.javaClass.simpleName}"
                )
                NavigationSearchLaunchResult.LAUNCH_FAILED
            }
        }

        val intent = plan.intent ?: return plan.unresolvedResult
        if (intent.resolveActivity(context.packageManager) == null) {
            diagnostics?.log(
                "AppCatalogRepository",
                "WARN",
                "Selected navigation provider has no matching geo search handler: package=$selectedPackage"
            )
            return plan.unresolvedResult
        }
        return try {
            context.startActivity(intent)
            onExternalLaunch?.invoke()
            NavigationSearchLaunchResult.LAUNCHED
        } catch (failure: Throwable) {
            diagnostics?.log(
                "AppCatalogRepository",
                "WARN",
                "Navigation search handoff failed: package=$selectedPackage, error=${failure.javaClass.simpleName}"
            )
            NavigationSearchLaunchResult.LAUNCH_FAILED
        }
    }

    private fun createNavigationSearchAppLaunchIntent(
        packageName: String,
        latitude: Double?,
        longitude: Double?
    ): Intent? {
        val hasCoordinate = latitude != null && longitude != null &&
            latitude.isFinite() && latitude in -90.0..90.0 &&
            longitude.isFinite() && longitude in -180.0..180.0

        val centeredUri = if (hasCoordinate) {
            when (packageName) {
                PKG_NESHAN -> Uri.parse(
                    "https://nshn.ir/?lat=$latitude&lng=$longitude"
                )
                PKG_BALAD, PKG_BALAD_LEGACY, PKG_BALAD_OFFLINE -> Uri.parse(
                    "https://balad.ir/location?latitude=$latitude&longitude=$longitude&zoom=16"
                )
                else -> null
            }
        } else {
            null
        }

        if (centeredUri != null) {
            val centeredIntent = Intent(Intent.ACTION_VIEW, centeredUri).apply {
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (centeredIntent.resolveActivity(context.packageManager) != null) {
                return centeredIntent
            }
        }

        return context.packageManager.getLaunchIntentForPackage(packageName)
    }
    fun launchNavigationCoordinates(
        latitude: Double,
        longitude: Double,
        label: String,
        preferredPackage: String,
        originLatitude: Double? = null,
        originLongitude: Double? = null
    ): Boolean {
        if (!latitude.isFinite() || latitude !in -90.0..90.0 ||
            !longitude.isFinite() || longitude !in -180.0..180.0
        ) return false

        val validOrigin = originLatitude != null && originLongitude != null &&
            originLatitude.isFinite() && originLatitude in -90.0..90.0 &&
            originLongitude.isFinite() && originLongitude in -180.0..180.0
        val useNeshanFirst = preferredPackage.isBlank() || preferredPackage == PKG_NESHAN

        // Neshan's documented Android deep link is HTTPS nshn.ir/?lat=...&lng=...
        // For a saved destination, include the current fix as the route origin when available.
        if (useNeshanFirst && launchNeshanCoordinateUri(
                latitude = latitude,
                longitude = longitude,
                originLatitude = originLatitude.takeIf { validOrigin },
                originLongitude = originLongitude.takeIf { validOrigin }
            )
        ) return true

        val safeLabel = label.trim().take(36)
        val destination = if (safeLabel.isNotBlank()) {
            "$latitude,$longitude($safeLabel)"
        } else {
            "$latitude,$longitude"
        }
        return launchNavigationUri(
            Uri.parse("geo:0,0?q=${Uri.encode(destination)}"),
            preferredPackage
        )
    }

    private fun launchNeshanCoordinateUri(
        latitude: Double,
        longitude: Double,
        originLatitude: Double?,
        originLongitude: Double?
    ): Boolean {
        if (_navApps.value.none { it.packageName == PKG_NESHAN }) return false
        val uri = if (originLatitude != null && originLongitude != null) {
            Uri.parse(
                "https://nshn.ir/?origin=$originLatitude,$originLongitude" +
                    "&destination=$latitude,$longitude&vehicle=d"
            )
        } else {
            Uri.parse("https://nshn.ir/?lat=$latitude&lng=$longitude")
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(PKG_NESHAN)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            onExternalLaunch?.invoke()
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun launchNavigationUri(uri: Uri, preferredPackage: String): Boolean {
        val packageCandidates = buildList {
            if (preferredPackage.isNotBlank()) add(preferredPackage)
            if (PKG_NESHAN !in this) add(PKG_NESHAN)
            _navApps.value.forEach { app ->
                if (app.packageName !in this) add(app.packageName)
            }
        }
        for (packageName in packageCandidates) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                onExternalLaunch?.invoke()
                return true
            } catch (_: Throwable) {
            }
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) == null) return false
            context.startActivity(intent)
            onExternalLaunch?.invoke()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun launchEasyConnected(appType: Int = 7): Boolean {
        try {
            val linkPkg = _phoneLinkApp.value?.packageName
            val ecIntent = Intent("net.easyconn.start.ec").apply {
                if (!linkPkg.isNullOrBlank()) setPackage(linkPkg)
                putExtra("ec_app_type", appType)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ecIntent.resolveActivity(context.packageManager) != null) {
                onExternalLaunch?.invoke()
                context.startActivity(ecIntent)
                return true
            }
        } catch (_: Throwable) {
        }
        val linkApp = _phoneLinkApp.value
        return if (linkApp != null) launchApp(linkApp) else {
            diagnostics?.log("AppCatalogRepository", "WARN", "Phone-Link / EasyConnected app not installed")
            false
        }
    }

    fun launchEmergencyFactoryHome(): Boolean {
        if (launchComponent(FACTORY_HOME_PKG, FACTORY_HOME_ACT)) return true
        if (launchPackageOrAction(pkg = FACTORY_HOME_PKG)) return true
        if (launchPackageOrAction(action = Settings.ACTION_HOME_SETTINGS)) return true
        return launchPackageOrAction(action = Settings.ACTION_SETTINGS)
    }

    fun openAppInfo(packageName: String): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) == null) return false
            onExternalLaunch?.invoke()
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun requestUninstall(packageName: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) == null) return false
            onExternalLaunch?.invoke()
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun launchApkInstaller(apkFile: File): Boolean {
        return try {
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            } else {
                Uri.fromFile(apkFile)
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                onExternalLaunch?.invoke()
                context.startActivity(intent)
                true
            } else false
        } catch (_: Throwable) {
            false
        }
    }

    // Strictly scoped factory shortcuts with verified package keywords
    fun openFactoryUsbMusic() = launchPackageOrAction(
        pkg = "com.zhonghong.yzmusic",
        action = "com.zhonghong.usb_music_activity",
        fallbackPkgKeywords = listOf("yzmusic", "zhonghong.music")
    )

    fun openFactoryUsbMusicList() = launchPackageOrAction(
        pkg = "com.zhonghong.yzmusic",
        action = "com.zhonghong.usb_music_list",
        fallbackPkgKeywords = listOf("yzmusic", "zhonghong.music")
    )

    fun openFactoryVideo() = launchPackageOrAction(
        pkg = "com.zhonghong.yzvideo",
        action = "com.zhonghong.video_activity",
        fallbackPkgKeywords = listOf("yzvideo", "zhonghong.video")
    )

    fun openFactoryRadio() = launchPackageOrAction(
        component = ComponentName("com.zh.yzradio", "com.zh.yzradio.MainActivity"),
        pkg = "com.zh.yzradio",
        fallbackPkgKeywords = listOf("yzradio", "radio")
    )

    fun openFactoryAux() = launchPackageOrAction(
        component = ComponentName("com.zh.auxin", "com.zh.auxin.MainActivity"),
        pkg = "com.zh.auxin",
        fallbackPkgKeywords = listOf("auxin", "aux")
    )

    fun openFactoryPicture() = launchPackageOrAction(
        pkg = "com.zhonghong.yzpicture",
        fallbackPkgKeywords = listOf("yzpicture", "picture")
    )

    fun openFactoryBtDialer() = launchPackageOrAction(
        action = "android.bluetooth_btdial",
        pkg = "com.zhonghong.bluetooth",
        fallbackPkgKeywords = listOf("zhonghong.bluetooth")
    )

    fun openFactoryBtSettings() = launchPackageOrAction(
        action = "android.bluetooth_btsettings",
        pkg = "com.zhonghong.bluetooth",
        fallbackPkgKeywords = listOf("zhonghong.bluetooth")
    )

    fun openFactoryBtMusic() = launchPackageOrAction(
        action = "android.bluetooth_btmusic",
        pkg = "com.zhonghong.bluetooth",
        fallbackPkgKeywords = listOf("zhonghong.bluetooth")
    )

    fun openFactoryCarSettings() = launchPackageOrAction(
        component = ComponentName("com.zhonghong.carsetting", "com.zhonghong.carsetting.MainActivity"),
        pkg = "com.zhonghong.carsetting",
        fallbackPkgKeywords = listOf("carsetting")
    )

    fun openFactorySoundSettings() = launchPackageOrAction(
        action = "com.zhonghong.action.set",
        pkg = "com.zh.settings",
        fallbackPkgKeywords = listOf("zh.settings")
    )

    fun openFactoryEqualizer() = launchPackageOrAction(
        action = "com.zhonghong.action.eq",
        pkg = "com.zh.settings",
        fallbackPkgKeywords = listOf("zh.settings")
    )

    fun openFileManager() = launchPackageOrAction(pkg = PKG_FILE_MANAGER) || launchPackageOrAction(action = Intent.ACTION_GET_CONTENT)
    fun openBrowser() = launchPackageOrAction(pkg = PKG_BROWSER)
    fun openAndroidSettings() = launchPackageOrAction(action = Settings.ACTION_SETTINGS, pkg = "com.android.settings")
}
