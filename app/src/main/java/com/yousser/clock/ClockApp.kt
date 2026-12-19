package com.yousser.clock

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.yousser.clock.alarm.RingService
import com.yousser.clock.alarm.Scheduler

class ClockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(RingService.CHANNEL_ID, "المنبه والمؤقت", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "تنبيهات رنين المنبه والمؤقت"
                setSound(null, null)
                enableVibration(false)
            }
        )
        // Re-arming is idempotent: it keeps alarms working after an app update.
        Scheduler.rescheduleAll(this)
    }
}
