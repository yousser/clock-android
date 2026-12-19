package com.yousser.clock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.yousser.clock.data.Store
import com.yousser.clock.data.TimerMode
import com.yousser.clock.data.TimerState

/** Receives AlarmManager fires for alarms and the timer. Starts RingService in the foreground. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Scheduler.ACTION_FIRE -> {
                val id = intent.getIntExtra(Scheduler.EXTRA_ID, -1)
                val snooze = intent.getBooleanExtra(Scheduler.EXTRA_SNOOZE, false)
                val alarm = Store.alarm(context, id)
                if (!snooze) {
                    if (alarm == null || !alarm.enabled) return
                    // Arm the next occurrence right away (repeating alarms, or one-time alarms are switched off).
                    if (alarm.daysMask == 0) {
                        Store.upsertAlarm(context, alarm.copy(enabled = false))
                        if (alarm.deleteAfterRing) Store.deleteAlarm(context, id)
                    } else {
                        Scheduler.schedule(context, alarm)
                    }
                }
                startRing(context, RingService.KIND_ALARM, id, snooze)
            }
            Scheduler.ACTION_TIMER -> {
                val t = Store.timer(context)
                if (t.mode != TimerMode.RUNNING) return
                Store.saveTimer(context, TimerState())
                startRing(context, RingService.KIND_TIMER, -1, false)
            }
        }
    }

    private fun startRing(context: Context, kind: String, id: Int, snooze: Boolean) {
        val svc = Intent(context, RingService::class.java)
            .putExtra(RingService.EXTRA_KIND, kind)
            .putExtra(RingService.EXTRA_ID, id)
            .putExtra(Scheduler.EXTRA_SNOOZE, snooze)
        try {
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(svc) else context.startService(svc)
        } catch (e: Exception) {
            // Background start was refused: post a full-screen notification instead, which still opens the ring screen.
            RingService.postFallback(context, kind, id)
        }
    }
}
