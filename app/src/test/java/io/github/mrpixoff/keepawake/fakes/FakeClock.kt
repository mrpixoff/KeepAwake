package io.github.mrpixoff.keepawake.fakes

import io.github.mrpixoff.keepawake.core.Clock

class FakeClock(var elapsedRealtimeMs: Long = 0L) : Clock {
    override fun elapsedRealtimeMs(): Long = elapsedRealtimeMs

    fun advanceBy(deltaMs: Long) {
        elapsedRealtimeMs += deltaMs
    }
}
