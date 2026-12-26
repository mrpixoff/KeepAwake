package io.github.mrpixoff.keepawake.domain

import android.content.Context
import io.github.mrpixoff.keepawake.core.Clock
import io.github.mrpixoff.keepawake.core.Constants
import io.github.mrpixoff.keepawake.core.KeepAwakeState
import io.github.mrpixoff.keepawake.core.Preset
import io.github.mrpixoff.keepawake.core.StopReason
import io.github.mrpixoff.keepawake.core.TimerScheduler
import io.github.mrpixoff.keepawake.data.AppStateStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth shared by Activity, Service and TileService.
 * State is mirrored to [AppStateStore] so it survives process death.
 *
 * Every transition that reads or writes the persisted state runs under one
 * lock: a tile click and a button tap arriving at the same moment must not
 * interleave `captureOriginal` / `applyActiveTimeout` and overwrite the
 * original timeout with the "indefinite" value.
 */
class KeepAwakeController(
    private val context: Context,
    private val store: AppStateStore,
    private val timeoutManager: ScreenTimeoutManager,
    private val timer: TimerScheduler,
    private val clock: Clock,
    private val writeSettingsGuard: WriteSettingsGuard,
    private val notificationGuard: NotificationGuard
) {
    private val transitionLock = Any()
    private val mutableState = MutableStateFlow(store.load())
    val state: StateFlow<KeepAwakeState> = mutableState.asStateFlow()

    fun start(preset: Preset): Result<Unit> = synchronized(transitionLock) {
        if (!writeSettingsGuard.canWrite(context)) {
            return Result.failure(SecurityException("WRITE_SETTINGS is not granted"))
        }
        if (store.load().isActive) {
            val stopResult = stop(StopReason.USER)
            if (stopResult.isFailure) return stopResult
        }
        val original = timeoutManager.captureOriginalIfNeeded()
            ?: return Result.failure(IllegalStateException("No system timeout to restore"))

        val newState = KeepAwakeState.active(
            preset = preset,
            startedAtMs = clock.elapsedRealtimeMs(),
            originalTimeoutMs = original
        )
        if (!store.save(newState)) {
            store.clear()
            mutableState.value = store.load()
            return Result.failure(IllegalStateException("Failed to persist state"))
        }
        if (!timeoutManager.applyActiveTimeout()) {
            store.clear()
            mutableState.value = store.load()
            return Result.failure(IllegalStateException("Failed to write SCREEN_OFF_TIMEOUT"))
        }

        mutableState.value = newState
        scheduleTimer(newState)
        return Result.success(Unit)
    }

    fun stop(reason: StopReason): Result<Unit> = synchronized(transitionLock) {
        if (!store.load().isActive) return Result.success(Unit)

        if (!timeoutManager.restoreOriginal()) {
            // Keep the saved original and the active state: losing them would make
            // every later restore impossible.
            mutableState.value = store.load()
            return Result.failure(IllegalStateException("Failed to restore SCREEN_OFF_TIMEOUT"))
        }
        timer.cancel()
        store.clear()
        mutableState.value = store.load()
        return Result.success(Unit)
    }

    fun onTimerFinished() {
        stop(StopReason.TIMER)
    }

    fun onScreenOff() {
        stop(StopReason.SCREEN_OFF)
    }

    fun onBatteryLow(levelPercent: Int) {
        if (levelPercent < Constants.LOW_BATTERY_THRESHOLD_PERCENT) {
            stop(StopReason.LOW_BATTERY)
        }
    }

    /**
     * Called on cold start / reboot. We always restore the original timeout
     * and drop the active state rather than trying to restart a foreground
     * service from the background.
     */
    fun restoreOnProcessStart() {
        synchronized(transitionLock) {
            if (!store.load().isActive) return
            if (!timeoutManager.restoreOriginal()) return
            timer.cancel()
            store.clear()
            mutableState.value = store.load()
        }
    }

    fun remainingMs(nowMs: Long = clock.elapsedRealtimeMs()): Long? {
        val deadline = mutableState.value.deadlineMs ?: return null
        return (deadline - nowMs).coerceAtLeast(0L)
    }

    fun canShowNotification(): Boolean = notificationGuard.isGranted(context)

    private fun scheduleTimer(state: KeepAwakeState) {
        if (state.deadlineMs == null) return
        val remaining = remainingMs() ?: return
        timer.start(remaining, onTick = {}, onFinish = { onTimerFinished() })
    }
}
