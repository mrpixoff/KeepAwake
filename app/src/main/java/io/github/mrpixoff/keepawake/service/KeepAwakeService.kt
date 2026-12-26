package io.github.mrpixoff.keepawake.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.mrpixoff.keepawake.AppContainer
import io.github.mrpixoff.keepawake.core.Constants
import io.github.mrpixoff.keepawake.core.Preset
import io.github.mrpixoff.keepawake.core.StopReason
import io.github.mrpixoff.keepawake.domain.KeepAwakeController
import io.github.mrpixoff.keepawake.receiver.BatteryReceiver
import io.github.mrpixoff.keepawake.receiver.ScreenOffReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class KeepAwakeService : Service() {
    private lateinit var controller: KeepAwakeController
    private var screenOffReceiver: BroadcastReceiver? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private var observerScope: CoroutineScope? = null
    private var hasBeenActive = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        controller = AppContainer.controller()
        NotificationHelper.createChannel(this)
        startForegroundCompat()
        syncWakeLock()

        screenOffReceiver = ScreenOffReceiver().also {
            registerSystemReceiver(it, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }
        batteryReceiver = BatteryReceiver().also {
            val filter = IntentFilter(Intent.ACTION_BATTERY_LOW)
            filter.addAction(Intent.ACTION_BATTERY_CHANGED)
            registerSystemReceiver(it, filter)
        }

        observerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope ->
            scope.launch {
                controller.state.collect { state ->
                    if (state.isActive) {
                        hasBeenActive = true
                        acquireWakeLock()
                    } else {
                        releaseWakeLock()
                        if (hasBeenActive) {
                            stopSelf()
                        }
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Constants.ACTION_START -> {
                if (!controller.state.value.isActive) {
                    val name = intent.getStringExtra(EXTRA_PRESET) ?: Preset.INDEFINITE.name
                    val preset = runCatching { Preset.valueOf(name) }.getOrDefault(Preset.INDEFINITE)
                    controller.start(preset)
                }
            }
            Constants.ACTION_STOP -> {
                controller.stop(StopReason.USER)
                stopSelf()
            }
            Constants.ACTION_TIMER_EXPIRED -> controller.onTimerFinished()
        }
        // Even if the state collector has not run yet, keep the lock in sync with
        // the authoritative controller state. This is what keeps the screen on
        // on shells (Realme UI / ColorOS) that reset large SCREEN_OFF_TIMEOUT values.
        syncWakeLock()
        startForegroundCompat()
        // A failed ACTION_START must not leave an idle foreground service behind.
        if (!controller.state.value.isActive && !hasBeenActive) {
            stopSelf()
        }
        return START_RESULT
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        screenOffReceiver?.let { unregisterReceiver(it) }
        batteryReceiver?.let { unregisterReceiver(it) }
        screenOffReceiver = null
        batteryReceiver = null
        observerScope?.cancel()
        observerScope = null
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (::controller.isInitialized) {
            controller.stop(StopReason.ERROR)
        }
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val notification = NotificationHelper.buildNotification(this, controller.state.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    /**
     * Registers a receiver that only listens to protected system broadcasts.
     *
     * On API 33+ `RECEIVER_NOT_EXPORTED` still receives system broadcasts while
     * hiding the receiver from other apps. On API 24-25 ContextCompat emulates
     * "not exported" by requiring senders to hold an app-private signature
     * permission, which would silently drop system broadcasts (screen off,
     * battery), so the legacy flag is used there. API 26-32 ignore the flag.
     */
    private fun registerSystemReceiver(receiver: BroadcastReceiver, filter: IntentFilter) {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.RECEIVER_NOT_EXPORTED
        } else {
            ContextCompat.RECEIVER_EXPORTED
        }
        ContextCompat.registerReceiver(this, receiver, filter, flags)
    }

    private fun syncWakeLock() {
        if (controller.state.value.isActive) acquireWakeLock() else releaseWakeLock()
    }

    /**
     * Safety net on top of `Settings.System.SCREEN_OFF_TIMEOUT`: some OEM skins
     * (Realme UI / ColorOS / MIUI) ignore unusually large timeout values or
     * silently reset them. A bright screen wake lock keeps the display on
     * regardless of the system timeout, until the mode is stopped.
     */
    @Suppress("DEPRECATION")
    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = null
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val lock = runCatching {
            powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                Constants.WAKE_LOCK_TAG
            ).apply { setReferenceCounted(false) }
        }.getOrNull() ?: run {
            Log.w(TAG, "Failed to create screen wake lock")
            return
        }
        val acquired = runCatching { lock.acquire() }.isSuccess && lock.isHeld
        if (!acquired) {
            runCatching { if (lock.isHeld) lock.release() }
            Log.w(TAG, "Failed to acquire screen wake lock")
            return
        }
        wakeLock = lock
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            runCatching { if (lock.isHeld) lock.release() }
        }
        wakeLock = null
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        const val EXTRA_PRESET = "preset"
        val START_RESULT: Int = START_NOT_STICKY

        /**
         * Starts the foreground service. The call can throw
         * `ForegroundServiceStartNotAllowedException` on Android 12+ (for
         * example when the app is in the background). Callers get a failed
         * [Result] instead of a crash and can roll back the controller state.
         */
        fun start(context: Context, preset: Preset): Result<Unit> = runCatching {
            val intent = Intent(context, KeepAwakeService::class.java)
                .setAction(Constants.ACTION_START)
                .putExtra(EXTRA_PRESET, preset.name)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context): Result<Unit> = runCatching {
            context.stopService(Intent(context, KeepAwakeService::class.java))
        }.map { Unit }

        private const val TAG = "KeepAwakeService"
    }
}
