package com.example.service

/**
 * Tracks Quick Cockpit foreground transitions and intentional external app launches so
 * USB eject / Radio fallback (`onSourceChanged(0, 4099)`) only returns to the launcher when
 * the user was actively in the launcher (< 3000ms) and had not launched another app.
 */
class UsbEjectGuardPolicy(
    private val foregroundWindowMs: Long = 3_000L,
    private val externalLaunchSuppressionMs: Long = 3_000L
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

    @Synchronized
    fun onActivityResumed(nowMs: Long = System.currentTimeMillis()) {
        isForeground = true
        lastForegroundAtMs = nowMs
        lastUserExternalLaunchAtMs = 0L
    }

    @Synchronized
    fun onActivityPaused(nowMs: Long = System.currentTimeMillis()) {
        if (isForeground) {
            lastForegroundAtMs = nowMs
        }
        isForeground = false
    }

    @Synchronized
    fun onUserLaunchedExternalApp(nowMs: Long = System.currentTimeMillis()) {
        lastUserExternalLaunchAtMs = nowMs
    }

    @Synchronized
    fun shouldRecoverOnUsbEject(nowMs: Long = System.currentTimeMillis()): Boolean {
        val recentlyLaunchedExternal = lastUserExternalLaunchAtMs > 0L &&
            (nowMs - lastUserExternalLaunchAtMs) in 0L until externalLaunchSuppressionMs
        if (recentlyLaunchedExternal) return false
        if (isForeground) return true
        return lastForegroundAtMs > 0L && (nowMs - lastForegroundAtMs) in 0L until foregroundWindowMs
    }
}
