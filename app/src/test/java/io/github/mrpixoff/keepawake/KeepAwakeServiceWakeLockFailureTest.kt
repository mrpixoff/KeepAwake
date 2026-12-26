package io.github.mrpixoff.keepawake

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import io.github.mrpixoff.keepawake.core.Constants
import io.github.mrpixoff.keepawake.core.Preset
import io.github.mrpixoff.keepawake.domain.KeepAwakeController
import io.github.mrpixoff.keepawake.domain.ScreenTimeoutManager
import io.github.mrpixoff.keepawake.fakes.FakeAppStateStore
import io.github.mrpixoff.keepawake.fakes.FakeClock
import io.github.mrpixoff.keepawake.fakes.FakeNotificationGuard
import io.github.mrpixoff.keepawake.fakes.FakeSystemSettingsGateway
import io.github.mrpixoff.keepawake.fakes.FakeTimerScheduler
import io.github.mrpixoff.keepawake.fakes.FakeWriteSettingsGuard
import io.github.mrpixoff.keepawake.service.KeepAwakeService
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowPowerManager
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], shadows = [KeepAwakeServiceWakeLockFailureTest.ThrowingPowerManagerShadow::class])
class KeepAwakeServiceWakeLockFailureTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val gateway = FakeSystemSettingsGateway(value = 6_000)
    private val store = FakeAppStateStore()
    private lateinit var service: KeepAwakeService

    @Before
    fun setUp() {
        wakeLockAttempts.set(0)
        val controller = KeepAwakeController(
            context = context,
            store = store,
            timeoutManager = ScreenTimeoutManager(gateway, store),
            timer = FakeTimerScheduler(),
            clock = FakeClock(elapsedRealtimeMs = 1_000L),
            writeSettingsGuard = FakeWriteSettingsGuard(canWrite = true),
            notificationGuard = FakeNotificationGuard(granted = true)
        )
        AppContainer.setControllerForTests(controller)
        service = Robolectric.buildService(KeepAwakeService::class.java).create().get()
    }

    @After
    fun tearDown() {
        AppContainer.setControllerForTests(null)
        ShadowPowerManager.clearWakeLocks()
    }

    @Test
    fun failed_wake_lock_is_not_cached_and_the_mode_still_starts() {
        val startIntent = Intent(context, KeepAwakeService::class.java)
            .setAction(Constants.ACTION_START)
            .putExtra(KeepAwakeService.EXTRA_PRESET, Preset.MIN_15.name)

        service.onStartCommand(startIntent, 0, 1)
        service.onStartCommand(startIntent, 0, 2)

        assertTrue("Mode must still activate when only the wake lock failed", store.state.isActive)
        assertTrue(
            "A failed wake lock must not be cached: later syncs should retry acquisition",
            wakeLockAttempts.get() >= 2
        )
        assertNull("No wake lock should be reported as held", ShadowPowerManager.getLatestWakeLock())
    }

    @Implements(PowerManager::class)
    class ThrowingPowerManagerShadow : ShadowPowerManager() {
        @Implementation
        override fun newWakeLock(flags: Int, tag: String): PowerManager.WakeLock {
            wakeLockAttempts.incrementAndGet()
            throw SecurityException("wake lock denied")
        }
    }

    companion object {
        val wakeLockAttempts = AtomicInteger(0)
    }
}
