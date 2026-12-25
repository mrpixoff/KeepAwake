package io.github.mrpixoff.keepawake.core

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CountDownTimer
import android.os.SystemClock
import android.util.Log
import io.github.mrpixoff.keepawake.receiver.TimerExpiredReceiver

interface TimerScheduler {
    fun start(durationMs: Long, onTick: (remainingMs: Long) -> Unit, onFinish: () -> Unit)
    fun cancel()
}

/**
 * In-process [CountDownTimer] plus an [AlarmManager] safety net.
 *
 * Aggressive OEM skins (Realme UI / ColorOS / HyperOS) may kill the app process
 * while the timer is running. The alarm survives process death and fires
 * [TimerExpiredReceiver] at the deadline, so the original `SCREEN_OFF_TIMEOUT`
 * is restored even if the foreground service was unloaded.
 */
class CountDownTimerScheduler(context: Context) : TimerScheduler {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    private val alarmIntent: PendingIntent = PendingIntent.getBroadcast(
        appContext,
        ALARM_REQUEST_CODE,
        Intent(appContext, TimerExpiredReceiver::class.java).setAction(Constants.ACTION_TIMER_EXPIRED),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    private var timer: CountDownTimer? = null

    override fun start(durationMs: Long, onTick: (remainingMs: Long) -> Unit, onFinish: () -> Unit) {
        cancel()
        val newTimer = object : CountDownTimer(durationMs, Constants.TIMER_TICK_INTERVAL_MS) {
            override fun onTick(millisUntilFinished: Long) {
                onTick(millisUntilFinished)
            }

            override fun onFinish() {
                timer = null
                onFinish()
            }
        }
        timer = newTimer
        newTimer.start()
        scheduleAlarm(durationMs)
    }

    override fun cancel() {
        timer?.cancel()
        timer = null
        runCatching { alarmManager?.cancel(alarmIntent) }
    }

    @SuppressLint("MissingPermission")
    private fun scheduleAlarm(durationMs: Long) {
        val manager = alarmManager ?: return
        val triggerAtMs = SystemClock.elapsedRealtime() + durationMs.coerceAtLeast(0L)
        try {
            val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                manager.canScheduleExactAlarms()
            if (exactAllowed) {
                manager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtMs,
                    alarmIntent
                )
            } else {
                // No exact-alarm permission: still fire while idle, just not to the millisecond.
                manager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtMs,
                    alarmIntent
                )
            }
        } catch (error: SecurityException) {
            // Permission can be revoked between the check and the call.
            Log.w(TAG, "Exact alarm rejected, falling back to inexact idle alarm", error)
            runCatching {
                manager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtMs,
                    alarmIntent
                )
            }
        }
    }

    private companion object {
        const val TAG = "KeepAwakeTimer"
        const val ALARM_REQUEST_CODE = 4201
    }
}
