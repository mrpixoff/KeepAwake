package io.github.mrpixoff.keepawake.core

import android.os.SystemClock

/**
 * Monotonic time source used for the countdown.
 *
 * Wall-clock changes (time zone, NTP correction, user edits) must never move
 * the deadline, so all timer math goes through elapsed realtime instead of
 * [System.currentTimeMillis].
 */
interface Clock {
    fun elapsedRealtimeMs(): Long
}

class SystemClockImpl : Clock {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
}
