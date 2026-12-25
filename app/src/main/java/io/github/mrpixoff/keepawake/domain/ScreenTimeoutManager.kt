package io.github.mrpixoff.keepawake.domain

import android.util.Log
import io.github.mrpixoff.keepawake.core.Constants
import io.github.mrpixoff.keepawake.data.AppStateStore
import io.github.mrpixoff.keepawake.data.SystemSettingsGateway

/**
 * Isolated, device-independent logic around Settings.System.SCREEN_OFF_TIMEOUT.
 * All Android API calls are behind [SystemSettingsGateway], so this class is
 * fully unit-testable with a fake gateway.
 */
class ScreenTimeoutManager(
    private val gateway: SystemSettingsGateway,
    private val store: AppStateStore
) {
    fun captureOriginalIfNeeded(): Int? {
        val saved = store.load().originalTimeoutMs
        if (saved != null) return saved
        return gateway.getTimeoutMs().takeIf { it > 0 }
    }

    fun applyActiveTimeout(): Boolean {
        val value = Constants.INDEFINITE_TIMEOUT_MS
        if (value <= 0L || value > Int.MAX_VALUE) return false
        val requested = value.toInt()
        if (!gateway.setTimeoutMs(requested)) return false
        verifyApplied(requested, "active")
        return true
    }

    fun restoreOriginal(): Boolean {
        val original = store.load().originalTimeoutMs ?: return true
        if (!gateway.setTimeoutMs(original)) return false
        verifyApplied(original, "restore")
        return true
    }

    fun hasSavedOriginal(): Boolean = store.load().originalTimeoutMs != null

    fun currentTimeoutMs(): Int = gateway.getTimeoutMs()

    /**
     * Some OEM firmwares clamp unusually large timeout values. We cannot always
     * fix that (the WakeLock safety net covers it), but we log the mismatch so
     * field reports are diagnosable.
     */
    private fun verifyApplied(expected: Int, operation: String) {
        val actual = runCatching { gateway.getTimeoutMs() }.getOrNull() ?: return
        if (actual != expected) {
            Log.w(
                TAG,
                "SCREEN_OFF_TIMEOUT $operation requested=$expected but firmware reported=$actual"
            )
        }
    }

    private companion object {
        const val TAG = "KeepAwakeTimeout"
    }
}
