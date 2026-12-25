package io.github.mrpixoff.keepawake.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.mrpixoff.keepawake.AppContainer
import io.github.mrpixoff.keepawake.core.Constants

/**
 * Safety-net alarm target. Fires at the timer deadline even if the process was
 * killed: creating the process runs [AppContainer]-backed restore logic, and
 * this receiver finishes the stop in case the controller is still active.
 */
class TimerExpiredReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Constants.ACTION_TIMER_EXPIRED) return
        AppContainer.controller().onTimerFinished()
    }
}
