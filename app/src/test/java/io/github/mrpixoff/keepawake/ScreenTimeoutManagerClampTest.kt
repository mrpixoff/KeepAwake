package io.github.mrpixoff.keepawake

import io.github.mrpixoff.keepawake.core.KeepAwakeState
import io.github.mrpixoff.keepawake.core.Preset
import io.github.mrpixoff.keepawake.domain.ScreenTimeoutManager
import io.github.mrpixoff.keepawake.fakes.FakeAppStateStore
import io.github.mrpixoff.keepawake.fakes.FakeSystemSettingsGateway
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ScreenTimeoutManagerClampTest {

    @Before
    fun setUp() {
        ShadowLog.clear()
    }

    @After
    fun tearDown() {
        ShadowLog.clear()
    }

    @Test
    fun applyActiveTimeout_reads_back_and_logs_when_firmware_clamps_the_value() {
        val gateway = FakeSystemSettingsGateway(value = 6_000).apply { maxAllowedValue = 60_000 }
        val manager = ScreenTimeoutManager(gateway, FakeAppStateStore())

        assertTrue(manager.applyActiveTimeout())

        assertTrue("Writes must be followed by a verification read", gateway.getCalls >= 1)
        val logged = ShadowLog.getLogsForTag("KeepAwakeTimeout").any {
            it.msg.contains("requested=${Int.MAX_VALUE}") && it.msg.contains("reported=60000")
        }
        assertTrue("A clamped timeout must be logged, got: ${ShadowLog.getLogsForTag("KeepAwakeTimeout")}", logged)
    }

    @Test
    fun applyActiveTimeout_does_not_warn_when_firmware_accepts_the_value() {
        val gateway = FakeSystemSettingsGateway(value = 6_000)
        val manager = ScreenTimeoutManager(gateway, FakeAppStateStore())

        assertTrue(manager.applyActiveTimeout())

        assertTrue(ShadowLog.getLogsForTag("KeepAwakeTimeout").isEmpty())
    }

    @Test
    fun restoreOriginal_logs_when_firmware_clamps_the_restored_value() {
        val gateway = FakeSystemSettingsGateway(value = 6_000).apply { maxAllowedValue = 30_000 }
        val store = FakeAppStateStore().apply {
            state = KeepAwakeState.active(Preset.MIN_15, startedAtMs = 1_000L, originalTimeoutMs = 120_000)
        }
        val manager = ScreenTimeoutManager(gateway, store)

        assertFalse(
            "A clamped restore must fail so the saved original is kept for a retry",
            manager.restoreOriginal()
        )

        val logged = ShadowLog.getLogsForTag("KeepAwakeTimeout").any {
            it.msg.contains("restore") && it.msg.contains("requested=120000") && it.msg.contains("reported=30000")
        }
        assertTrue("A clamped restore must be logged, got: ${ShadowLog.getLogsForTag("KeepAwakeTimeout")}", logged)
        assertTrue(store.state.isActive)
        assertEquals(120_000, store.state.originalTimeoutMs)
    }
}
