package com.example.vehicle

import android.annotation.SuppressLint
import android.os.IBinder
import kotlinx.coroutines.withTimeoutOrNull

data class CapabilityProbeResult(
    val supported: Boolean,
    val routeName: String,
    val details: String = ""
)

interface ExperimentalAdapterContract<S, A, R> {
    val adapterId: String
    fun isSupported(): Boolean
    suspend fun probe(): CapabilityProbeResult
    suspend fun readState(): Result<S>
    suspend fun perform(action: A): Result<R>
    suspend fun restore(previousState: S): Result<Unit>
}

class AdapterCircuitBreaker(
    private val maxFailures: Int = 3,
    private val cooldownMs: Long = 30_000L
) {
    private var consecutiveFailures = 0
    private var openedAtMs = 0L

    fun allowCall(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (consecutiveFailures < maxFailures) return true
        if (nowMs - openedAtMs >= cooldownMs) {
            consecutiveFailures = maxFailures - 1
            return true
        }
        return false
    }

    fun recordSuccess() {
        consecutiveFailures = 0
        openedAtMs = 0L
    }

    fun recordFailure(nowMs: Long = System.currentTimeMillis()) {
        consecutiveFailures++
        if (consecutiveFailures >= maxFailures) {
            openedAtMs = nowMs
        }
    }

    val isOpen: Boolean
        get() = consecutiveFailures >= maxFailures && (System.currentTimeMillis() - openedAtMs) < cooldownMs
}

object BinderHelper {

    @SuppressLint("PrivateApi")
    fun getSystemServiceBinder(serviceName: String): IBinder? {
        return try {
            val smClass = Class.forName("android.os.ServiceManager")
            val getService = smClass.getMethod("getService", String::class.java)
            getService.invoke(null, serviceName) as? IBinder
        } catch (_: Throwable) {
            null
        }
    }

    @SuppressLint("PrivateApi")
    fun getSystemProperty(key: String, defaultValue: String = ""): String {
        return try {
            val spClass = Class.forName("android.os.SystemProperties")
            val getMethod = spClass.getMethod("get", String::class.java, String::class.java)
            (getMethod.invoke(null, key, defaultValue) as? String) ?: defaultValue
        } catch (_: Throwable) {
            defaultValue
        }
    }

    suspend fun <T> withBoundedTimeout(
        timeoutMs: Long = 1500L,
        block: suspend () -> T
    ): T? {
        return withTimeoutOrNull(timeoutMs) {
            block()
        }
    }
}
