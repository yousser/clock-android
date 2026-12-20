package com.yousser.clock

import android.app.Application
import com.yousser.clock.alarm.RingService
import com.yousser.clock.alarm.Scheduler

class ClockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RingService.createChannels(this)
        // Re-arming is idempotent: it keeps alarms working after an app update.
        Scheduler.rescheduleAll(this)
    }
}
