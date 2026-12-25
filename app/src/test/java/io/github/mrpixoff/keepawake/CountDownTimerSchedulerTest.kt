package io.github.mrpixoff.keepawake

import android.app.AlarmManager
import android.app.Application
import android.os.SystemClock
import io.github.mrpixoff.keepawake.core.Constants
import io.github.mrpixoff.keepawake.core.CountDownTimerScheduler
import io.github.mrpixoff.keepawake.receiver.TimerExpiredReceiver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CountDownTimerSchedulerTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)
    private val shadowAlarmManager: ShadowAlarmManager = Shadows.shadowOf(alarmManager)
    private lateinit var scheduler: CountDownTimerScheduler

    @Before
    fun setUp() {
        ShadowAlarmManager.reset()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        scheduler = CountDownTimerScheduler(context)
    }

    @After
    fun tearDown() {
        scheduler.cancel()
    }

    @Test
    fun start_schedules_an_immutable_wakeup_alarm_for_the_deadline() {
        val earliestTrigger = SystemClock.elapsedRealtime() + 900_000L

        scheduler.start(900_000L, onTick = {}, onFinish = {})

        val alarm = requireNotNull(shadowAlarmManager.peekNextScheduledAlarm()) { "Expected a scheduled alarm" }
        assertNotNull("Timer start must arm the AlarmManager safety net", alarm)
        assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, alarm.type)
        assertEquals(earliestTrigger, alarm.triggerAtTime)
        assertTrue("Alarm must be allowed to fire in Doze", alarm.isAllowWhileIdle)

        val pendingIntent = alarm.operation
        assertNotNull(pendingIntent)
        val shadowPendingIntent = Shadows.shadowOf(pendingIntent)
        assertTrue("PendingIntent must be immutable", shadowPendingIntent.isImmutable)
        val savedIntent = shadowPendingIntent.savedIntent
        assertEquals(Constants.ACTION_TIMER_EXPIRED, savedIntent.action)
        assertEquals(TimerExpiredReceiver::class.java.name, savedIntent.component?.className)
    }

    @Test
    fun cancel_removes_the_alarm() {
        scheduler.start(900_000L, onTick = {}, onFinish = {})
        assertNotNull(shadowAlarmManager.peekNextScheduledAlarm())

        scheduler.cancel()

        assertNull("Manual stop must cancel the alarm", shadowAlarmManager.peekNextScheduledAlarm())
    }

    @Test
    fun without_exact_alarm_permission_alarm_falls_back_to_inexact_idle_alarm() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)

        scheduler.start(60_000L, onTick = {}, onFinish = {})

        val alarm = requireNotNull(shadowAlarmManager.peekNextScheduledAlarm()) { "Expected a scheduled alarm" }
        assertNotNull("Fallback alarm must still be scheduled", alarm)
        assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, alarm.type)
        assertTrue(alarm.isAllowWhileIdle)
    }

    @Test
    fun rescheduling_replaces_the_previous_alarm() {
        scheduler.start(60_000L, onTick = {}, onFinish = {})
        scheduler.start(900_000L, onTick = {}, onFinish = {})

        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
    }
}
