package io.github.mrpixoff.keepawake

import android.content.Context
import android.content.Intent
import io.github.mrpixoff.keepawake.core.Constants
import io.github.mrpixoff.keepawake.core.KeepAwakeState
import io.github.mrpixoff.keepawake.core.Preset
import io.github.mrpixoff.keepawake.domain.KeepAwakeController
import io.github.mrpixoff.keepawake.domain.ScreenTimeoutManager
import io.github.mrpixoff.keepawake.fakes.FakeAppStateStore
import io.github.mrpixoff.keepawake.fakes.FakeClock
import io.github.mrpixoff.keepawake.fakes.FakeNotificationGuard
import io.github.mrpixoff.keepawake.fakes.FakeSystemSettingsGateway
import io.github.mrpixoff.keepawake.fakes.FakeTimerScheduler
import io.github.mrpixoff.keepawake.fakes.FakeWriteSettingsGuard
import io.github.mrpixoff.keepawake.receiver.TimerExpiredReceiver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TimerExpiredReceiverTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val gateway = FakeSystemSettingsGateway(value = Constants.INDEFINITE_TIMEOUT_MS.toInt())
    private val store = FakeAppStateStore()
    private lateinit var controller: KeepAwakeController

    @Before
    fun setUp() {
        controller = KeepAwakeController(
            context = context,
            store = store,
            timeoutManager = ScreenTimeoutManager(gateway, store),
            timer = FakeTimerScheduler(),
            clock = FakeClock(elapsedRealtimeMs = 2_000L),
            writeSettingsGuard = FakeWriteSettingsGuard(canWrite = true),
            notificationGuard = FakeNotificationGuard(granted = true)
        )
        AppContainer.setControllerForTests(controller)
        store.state = KeepAwakeState.active(Preset.MIN_15, startedAtMs = 1_000L, originalTimeoutMs = 6_000)
    }

    @After
    fun tearDown() {
        AppContainer.setControllerForTests(null)
    }

    @Test
    fun alarm_broadcast_restores_original_timeout_after_process_restart() {
        TimerExpiredReceiver().onReceive(context, Intent(Constants.ACTION_TIMER_EXPIRED))

        assertEquals(listOf(6_000), gateway.setCalls)
        assertFalse(store.state.isActive)
    }

    @Test
    fun unrelated_action_is_ignored() {
        TimerExpiredReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        assertTrue(gateway.setCalls.isEmpty())
        assertTrue(store.state.isActive)
    }
}
