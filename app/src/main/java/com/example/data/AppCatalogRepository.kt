package com.example.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.model.AppCategory
import com.example.model.AppInfo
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
 * Dynamic app discovery, factory ZhongHong shortcuts, navigation app discovery,
 * Phone-Link/EasyConnected launch, APK USB install intent, and Emergency Factory UI exit.
 */
class AppCatalogRepository(
    private val context: Context,
    private val appPreferenceDao: AppPreferenceDao,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        const val FACTORY_HOME_PKG = "com.zhonghong.launcher"
        const val FACTORY_HOME_ACT = "com.zhonghong.launcher.activity.LauncherActivity"
        const val PKG_FILE_MANAGER = "com.estrongs.android.pop"
        const val PKG_BROWSER = "com.xbrowser.play"
        const val PKG_NESHAN = "org.rajman.neshan.traffic.tehran.navigator"
        const val PKG_POLNAV = "com.polstar.polnav6"
        const val PKG_GMAPS = "com.google.android.apps.maps"

        val PHONE_LINK_KEYWORDS = listOf("easyconn", "carbit", "cyberlink", "phonelink", "carlife")
        val NAV_CANDIDATE_PACKAGES = listOf(PKG_NESHAN, PKG_GMAPS, PKG_POLNAV, "com.waze", "ir.balad", "com.mapfactor.navigator")
    }

    private val _rawApps = MutableStateFlow<List<AppInfo>>(emptyList())
    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _navApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val navApps: StateFlow<List<AppInfo>> = _navApps.asStateFlow()

    private val _phoneLinkApp = MutableStateFlow<AppInfo?>(null)
    val phoneLinkApp: StateFlow<AppInfo?> = _phoneLinkApp.asStateFlow()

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
                            isPinnedToDashboard = pref.isPinned,
                            lastLaunchedMs = pref.lastLaunchedMs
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
            val isNav = lowerPkg in NAV_CANDIDATE_PACKAGES || lowerLbl.contains("map") || lowerLbl.contains("navi") || lowerLbl.contains("نشان")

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

    suspend fun toggleFavorite(app: AppInfo) {
        val key = "${app.packageName}/${app.activityName}"
        appPreferenceDao.upsert(
            AppPreferenceEntity(
                packageAndActivity = key,
                isFavorite = !app.isFavorite,
                isPinned = app.isPinnedToDashboard,
                lastLaunchedMs = app.lastLaunchedMs
            )
        )
    }

    suspend fun togglePinned(app: AppInfo) {
        val key = "${app.packageName}/${app.activityName}"
        appPreferenceDao.upsert(
            AppPreferenceEntity(
                packageAndActivity = key,
                isFavorite = app.isFavorite,
                isPinned = !app.isPinnedToDashboard,
                lastLaunchedMs = app.lastLaunchedMs
            )
        )
    }

    fun launchApp(app: AppInfo): Boolean {
        val ok = launchComponent(app.packageName, app.activityName)
        if (ok) {
            scope.launch(ioDispatcher) {
                val key = "${app.packageName}/${app.activityName}"
                appPreferenceDao.upsert(
                    AppPreferenceEntity(
                        packageAndActivity = key,
                        isFavorite = app.isFavorite,
                        isPinned = app.isPinnedToDashboard,
                        lastLaunchedMs = System.currentTimeMillis()
                    )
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
                context.startActivity(intent)
                true
            } else false
        } catch (_: Throwable) {
            false
        }
    }

    fun launchPackageOrAction(pkg: String? = null, action: String? = null, component: ComponentName? = null): Boolean {
        val pm = context.packageManager
        val candidates = mutableListOf<Intent>()
        if (component != null) {
            candidates.add(Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (action != null) {
            candidates.add(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (pkg != null) {
            pm.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                candidates.add(this)
            }
        }
        for (intent in candidates) {
            try {
                if (intent.resolveActivity(pm) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Throwable) {
            }
        }
        return false
    }

    fun launchNavigation(preferredPackage: String): Boolean {
        if (preferredPackage.isNotBlank()) {
            if (launchPackageOrAction(pkg = preferredPackage)) return true
        }
        val firstNav = _navApps.value.firstOrNull()
        if (firstNav != null && launchApp(firstNav)) return true
        return try {
            val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (geo.resolveActivity(context.packageManager) != null) {
                context.startActivity(geo)
                true
            } else false
        } catch (_: Throwable) {
            false
        }
    }

    fun launchEasyConnected(appType: Int = 7): Boolean {
        try {
            val ecIntent = Intent("net.easyconn.start.ec").apply {
                putExtra("ec_app_type", appType)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ecIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(ecIntent)
                return true
            }
        } catch (_: Throwable) {
        }
        val linkApp = _phoneLinkApp.value
        return if (linkApp != null) launchApp(linkApp) else false
    }

    fun launchEmergencyFactoryHome(): Boolean {
        if (launchComponent(FACTORY_HOME_PKG, FACTORY_HOME_ACT)) return true
        if (launchPackageOrAction(pkg = FACTORY_HOME_PKG)) return true
        if (launchPackageOrAction(action = Settings.ACTION_HOME_SETTINGS)) return true
        return launchPackageOrAction(action = Settings.ACTION_SETTINGS)
    }

    fun openAppInfo(packageName: String) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    fun requestUninstall(packageName: String) {
        try {
            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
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
                context.startActivity(intent)
                true
            } else false
        } catch (_: Throwable) {
            false
        }
    }

    // Factory shortcuts per Appendix F
    fun openFactoryUsbMusic() = launchPackageOrAction(pkg = "com.zhonghong.yzmusic", action = "com.zhonghong.usb_music_activity")
    fun openFactoryUsbMusicList() = launchPackageOrAction(action = "com.zhonghong.usb_music_list")
    fun openFactoryVideo() = launchPackageOrAction(pkg = "com.zhonghong.yzvideo", action = "com.zhonghong.video_activity")
    fun openFactoryRadio() = launchPackageOrAction(component = ComponentName("com.zh.yzradio", "com.zh.yzradio.MainActivity"), pkg = "com.zh.yzradio")
    fun openFactoryAux() = launchPackageOrAction(component = ComponentName("com.zh.auxin", "com.zh.auxin.MainActivity"), pkg = "com.zh.auxin")
    fun openFactoryPicture() = launchPackageOrAction(pkg = "com.zhonghong.yzpicture")
    fun openFactoryBtDialer() = launchPackageOrAction(action = "android.bluetooth_btdial", pkg = "com.zhonghong.bluetooth")
    fun openFactoryBtSettings() = launchPackageOrAction(action = "android.bluetooth_btsettings", pkg = "com.zhonghong.bluetooth")
    fun openFactoryBtMusic() = launchPackageOrAction(action = "android.bluetooth_btmusic", pkg = "com.zhonghong.bluetooth")
    fun openFactoryCarSettings() = launchPackageOrAction(component = ComponentName("com.zhonghong.carsetting", "com.zhonghong.carsetting.MainActivity"), pkg = "com.zhonghong.carsetting")
    fun openFactorySoundSettings() = launchPackageOrAction(action = "com.zhonghong.action.set", pkg = "com.zh.settings")
    fun openFactoryEqualizer() = launchPackageOrAction(action = "com.zhonghong.action.eq", pkg = "com.zh.settings")
    fun openFileManager() = launchPackageOrAction(pkg = PKG_FILE_MANAGER) || launchPackageOrAction(action = Intent.ACTION_GET_CONTENT)
    fun openBrowser() = launchPackageOrAction(pkg = PKG_BROWSER)
    fun openAndroidSettings() = launchPackageOrAction(action = Settings.ACTION_SETTINGS, pkg = "com.android.settings")
}
