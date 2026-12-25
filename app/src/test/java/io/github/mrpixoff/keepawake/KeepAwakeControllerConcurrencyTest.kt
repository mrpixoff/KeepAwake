package io.github.mrpixoff.keepawake

import android.content.Context
import io.github.mrpixoff.keepawake.core.Constants
import io.github.mrpixoff.keepawake.core.Preset
import io.github.mrpixoff.keepawake.data.SystemSettingsGateway
import io.github.mrpixoff.keepawake.domain.KeepAwakeController
import io.github.mrpixoff.keepawake.domain.ScreenTimeoutManager
import io.github.mrpixoff.keepawake.fakes.FakeAppStateStore
import io.github.mrpixoff.keepawake.fakes.FakeClock
import io.github.mrpixoff.keepawake.fakes.FakeNotificationGuard
import io.github.mrpixoff.keepawake.fakes.FakeTimerScheduler
import io.github.mrpixoff.keepawake.fakes.FakeWriteSettingsGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class KeepAwakeControllerConcurrencyTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun simultaneous_starts_do_not_overwrite_the_original_timeout() {
        val store = FakeAppStateStore()
        val gateway = BlockingGateway(initialValue = 6_000)
        val controller = KeepAwakeController(
            context = context,
            store = store,
            timeoutManager = ScreenTimeoutManager(gateway, store),
            timer = FakeTimerScheduler(),
            clock = FakeClock(elapsedRealtimeMs = 1_000L),
            writeSettingsGuard = FakeWriteSettingsGuard(canWrite = true),
            notificationGuard = FakeNotificationGuard(granted = true)
        )
        val executor = Executors.newFixedThreadPool(2)
        try {
            val first = executor.submit<Result<Unit>> { controller.start(Preset.MIN_15) }
            assertTrue("First start should reach the system write", gateway.firstWriteEntered.await(5, TimeUnit.SECONDS))

            val second = executor.submit<Result<Unit>> { controller.start(Preset.MIN_30) }
            Thread.sleep(250)
            assertFalse("Second start must wait on the controller lock", second.isDone)

            gateway.releaseFirstWrite.countDown()
            assertTrue(first.get(5, TimeUnit.SECONDS).isSuccess)
            assertTrue(second.get(5, TimeUnit.SECONDS).isSuccess)

            assertTrue(store.state.isActive)
            assertEquals(Preset.MIN_30, store.state.preset)
            assertEquals(
                "Original timeout must stay the real system value",
                6_000,
                store.state.originalTimeoutMs
            )
            assertEquals(
                listOf(
                    Constants.INDEFINITE_TIMEOUT_MS.toInt(),
                    6_000,
                    Constants.INDEFINITE_TIMEOUT_MS.toInt()
                ),
                gateway.setCalls
            )
        } finally {
            gateway.releaseFirstWrite.countDown()
            executor.shutdownNow()
        }
    }

    /** Gateway whose first write blocks until the test releases it. */
    private class BlockingGateway(initialValue: Int) : SystemSettingsGateway {
        var value: Int = initialValue
        val setCalls: MutableList<Int> = Collections.synchronizedList(mutableListOf())
        val firstWriteEntered = CountDownLatch(1)
        val releaseFirstWrite = CountDownLatch(1)

        @Volatile
        private var blockNextWrite = true

        override fun getTimeoutMs(): Int = value

        override fun setTimeoutMs(value: Int): Boolean {
            if (blockNextWrite) {
                blockNextWrite = false
                firstWriteEntered.countDown()
                releaseFirstWrite.await(5, TimeUnit.SECONDS)
            }
            setCalls.add(value)
            this.value = value
            return true
        }
    }
}
