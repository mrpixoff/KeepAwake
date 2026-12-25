package io.github.mrpixoff.keepawake

import android.os.SystemClock
import io.github.mrpixoff.keepawake.core.SystemClockImpl
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SystemClockImplTest {

    @Test
    fun clock_tracks_elapsed_realtime_and_not_wall_clock() {
        val before = SystemClock.elapsedRealtime()
        val value = SystemClockImpl().elapsedRealtimeMs()
        val after = SystemClock.elapsedRealtime()

        assertTrue("Clock must read elapsedRealtime", value in before..after)
        assertTrue(
            "Elapsed realtime must not be epoch wall-clock time",
            abs(value - System.currentTimeMillis()) > 60_000L
        )
    }
}
