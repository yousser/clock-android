package com.yousser.clock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yousser.clock.data.Store
import com.yousser.clock.data.TimerMode

/** AlarmManager alarms are cleared on reboot, so arm them again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                Scheduler.rescheduleAll(context)
                val saved = Store.timer(context)
                if (saved.mode == TimerMode.RUNNING && saved.endAtWall <= System.currentTimeMillis()) {
                    // The timer ended while the alarm was lost (reboot or app closed): say so once.
                    RingService.postTimerEnded(context)
                }
                Scheduler.rearmTimer(context, Store.timerSnapshot(context))
            }
        }
    }
}
