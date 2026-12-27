package com.example.service

/**
 * Tracks Quick Cockpit foreground transitions and intentional external app launches so
 * USB eject / Radio fallback only returns to the launcher when the user was actively in the
 * launcher and had not launched another app.
 */
class UsbEjectGuardPolicy(
    private val foregroundWindowMs: Long = 3_000L,
    private val externalLaunchSuppressionMs: Long = 3_000L,
    private val usbInsertionReturnWindowMs: Long = 15_000L,
    private val factoryWindowThrottleMs: Long = 500L
) {
    @Volatile
    var isForeground: Boolean = false
        private set

    @Volatile
    var lastForegroundAtMs: Long = 0L
        private set

    @Volatile
    var lastUserExternalLaunchAtMs: Long = 0L
        private set

    private var usbInsertionReturnUntilMs: Long = 0L
    private var lastFactoryWindowReturnAtMs: Long = 0L

    @Synchronized
    fun onActivityResumed(nowMs: Long = System.currentTimeMillis()) {
        isForeground = true
        lastForegroundAtMs = nowMs
        lastUserExternalLaunchAtMs = 0L
    }

    @Synchronized
    fun onActivityPaused(nowMs: Long = System.currentTimeMillis()) {
        if (isForeground) lastForegroundAtMs = nowMs
        isForeground = false
    }

    @Synchronized
    fun onUserLaunchedExternalApp(nowMs: Long = System.currentTimeMillis()) {
        lastUserExternalLaunchAtMs = nowMs
        usbInsertionReturnUntilMs = 0L
    }

    @Synchronized
    fun shouldRecoverOnUsbEject(nowMs: Long = System.currentTimeMillis()): Boolean {
        val recentlyLaunchedExternal = lastUserExternalLaunchAtMs > 0L &&
            (nowMs - lastUserExternalLaunchAtMs) in 0L until externalLaunchSuppressionMs
        if (recentlyLaunchedExternal) return false
        if (isForeground) return true
        return lastForegroundAtMs > 0L && (nowMs - lastForegroundAtMs) in 0L until foregroundWindowMs
    }

    @Synchronized
    fun onUsbMediaMounted(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!shouldRecoverOnUsbEject(nowMs)) return false
        usbInsertionReturnUntilMs = nowMs + usbInsertionReturnWindowMs
        lastFactoryWindowReturnAtMs = 0L
        return true
    }

    @Synchronized
    fun isUsbMediaReturnPending(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (usbInsertionReturnUntilMs == 0L) return false
        if (nowMs > usbInsertionReturnUntilMs) {
            usbInsertionReturnUntilMs = 0L
            lastFactoryWindowReturnAtMs = 0L
            return false
        }
        return true
    }

    @Synchronized
    fun shouldReturnAfterFactoryMusicWindow(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!isUsbMediaReturnPending(nowMs)) return false
        if (lastFactoryWindowReturnAtMs > 0L &&
            nowMs - lastFactoryWindowReturnAtMs < factoryWindowThrottleMs
        ) return false
        lastFactoryWindowReturnAtMs = nowMs
        return true
    }
}

internal fun isUsbMediaMountPath(path: String?): Boolean {
    val normalized = path?.trim()?.lowercase().orEmpty()
    return normalized.contains("udisk") ||
        normalized.contains("/usb") ||
        normalized.contains("usbotg")
}
