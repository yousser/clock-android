package com.yousser.clock.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.yousser.clock.ui.MainActivity
import com.yousser.clock.data.Alarm
import com.yousser.clock.data.Store
import com.yousser.clock.data.TimerMode
import com.yousser.clock.data.TimerState
import java.time.ZonedDateTime

/**
 * Arms alarms with AlarmManager.setAlarmClock, which fires exactly and does not need
 * the exact-alarm permission. Each alarm has its own PendingIntent (request code = id).
 */
object Scheduler {
    const val ACTION_FIRE = "com.yousser.clock.action.FIRE"
    const val ACTION_TIMER = "com.yousser.clock.action.TIMER"
    const val EXTRA_ID = "alarm_id"
    const val EXTRA_SNOOZE = "snooze"
    private const val SNOOZE_REQUEST_OFFSET = 1_000_000
    private const val TIMER_REQUEST = 2_000_000

    private fun alarmManager(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)

    private fun fireIntent(ctx: Context, id: Int, snooze: Boolean): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java)
            .setAction(ACTION_FIRE)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_SNOOZE, snooze)
        val request = if (snooze) SNOOZE_REQUEST_OFFSET + id else id
        return PendingIntent.getBroadcast(
            ctx, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun nextTrigger(alarm: Alarm, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime =
        AlarmMath.nextTrigger(alarm.hour, alarm.minute, alarm.daysMask, now)

    fun schedule(ctx: Context, alarm: Alarm) {
        if (!alarm.enabled) {
            cancel(ctx, alarm.id)
            return
        }
        val at = nextTrigger(alarm).toInstant().toEpochMilli()
        alarmManager(ctx).setAlarmClock(
            AlarmManager.AlarmClockInfo(at, showIntent(ctx)),
            fireIntent(ctx, alarm.id, snooze = false)
        )
    }

    fun cancel(ctx: Context, id: Int) {
        alarmManager(ctx).cancel(fireIntent(ctx, id, snooze = false))
    }

    fun rescheduleAll(ctx: Context) {
        Store.alarms(ctx).forEach { schedule(ctx, it) }
    }

    /** The soonest enabled alarm, as epoch millis, or null when none is enabled. */
    fun soonestAlarm(ctx: Context): ZonedDateTime? =
        Store.alarms(ctx).filter { it.enabled }.map { nextTrigger(it) }.minOrNull()

    fun snooze(ctx: Context, id: Int, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        alarmManager(ctx).setAlarmClock(
            AlarmManager.AlarmClockInfo(at, showIntent(ctx)),
            fireIntent(ctx, id, snooze = true)
        )
    }

    private fun timerIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_TIMER)
        return PendingIntent.getBroadcast(
            ctx, TIMER_REQUEST, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun scheduleTimer(ctx: Context, endAtWall: Long) {
        alarmManager(ctx).setAlarmClock(AlarmManager.AlarmClockInfo(endAtWall, showIntent(ctx)), timerIntent(ctx))
    }

    fun cancelTimer(ctx: Context) {
        alarmManager(ctx).cancel(timerIntent(ctx))
    }

    /** After a reboot the timer alarm is gone; re-arm it when the timer is still running. */
    fun rearmTimer(ctx: Context, t: TimerState) {
        if (t.mode == TimerMode.RUNNING && t.endAtWall > System.currentTimeMillis()) {
            scheduleTimer(ctx, t.endAtWall)
        }
    }
}
