package io.github.mrpixoff.keepawake

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeepAwakeServiceApi35Test {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val store = FakeAppStateStore()
    private lateinit var service: KeepAwakeService

    @Before
    fun setUp() {
        val controller = KeepAwakeController(
            context = context,
            store = store,
            timeoutManager = ScreenTimeoutManager(FakeSystemSettingsGateway(value = 6_000), store),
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
    }

    @Test
    fun api34_plus_startForeground_passes_the_explicit_special_use_type() {
        service.onStartCommand(
            Intent(context, KeepAwakeService::class.java)
                .setAction(Constants.ACTION_START)
                .putExtra(KeepAwakeService.EXTRA_PRESET, Preset.MIN_15.name),
            0,
            1
        )

        assertTrue(store.state.isActive)
        assertNotNull(Shadows.shadowOf(service).lastForegroundNotification)
        val shadow = Shadows.shadowOf(service)
        val field = shadow.javaClass.getDeclaredField("foregroundServiceType")
        field.isAccessible = true
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            field.getInt(shadow)
        )
    }
}
